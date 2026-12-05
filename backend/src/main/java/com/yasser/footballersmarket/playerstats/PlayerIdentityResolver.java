package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.player.ClubNames;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.scores365.ScoresService;
import com.yasser.footballersmarket.scores365.dto.PlayerDetailsDto;
import com.yasser.footballersmarket.sofascore.dto.SearchPlayerEntity;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

// who a rapid player we have no row for is on 365, for the pending player job and the season seed:
//  1. search 365 by his rapid name and keep the results at his club (ClubNames) -- the first result
//     is often a namesake elsewhere. none, or two at his club -> FLAG
//  2. that 365 id in our db: on nobody -> FOUND; on a sofascore_buy placeholder (bought from search
//     before we knew his rapid id) -> FOUND with the placeholder to re-key; on a real player -> FLAG
//  3. 365 details for him: birth date, nationality, position. missing -> FLAG
// 365 calls only, no writes: the caller decides what a flag means and does every write. called with
// no transaction open
@Component
public class PlayerIdentityResolver {
    static final String SOFASCORE_BUY = "sofascore_buy";
    static final String FIXTURE_MAINTAINED = "fixture";

    private final PlayerRepository playerRepository;
    private final ScoresService scoresService;

    public PlayerIdentityResolver(PlayerRepository playerRepository, ScoresService scoresService) {
        this.playerRepository = playerRepository;
        this.scoresService = scoresService;
    }

    public IdentityResult resolve(String name, Team team) {
        List<SearchPlayerEntity> results = scoresService.searchByPlayerName(name);
        if (results == null) return IdentityResult.unavailable();

        List<SearchPlayerEntity> atHisClub = results.stream()
                .filter(result -> ClubNames.sameClub(team.getName(), result.getTeamName()))
                .toList();
        if (atHisClub.isEmpty()) {
            return IdentityResult.flag("no 365 match at " + team.getName() + ": " + describe(results));
        }
        if (atHisClub.size() > 1) {
            return IdentityResult.flag("ambiguous at " + team.getName() + ": " + describe(atHisClub));
        }
        SearchPlayerEntity match = atHisClub.get(0);

        // a real player (not a placeholder) already holding this 365 id: two rows for one person
        // would follow, so a person has to decide which id is right
        Player sameExternalId = playerRepository.findFirstBySofascoreId(match.getId());
        if (sameExternalId != null && !SOFASCORE_BUY.equals(sameExternalId.getUpdatedBy())) {
            return IdentityResult.flag("365 id " + match.getId() + " already belongs to player " + sameExternalId.getId());
        }

        PlayerDetailsDto details = scoresService.fetchPlayerEntityFromExternalService(match.getId());
        if (details == null) return IdentityResult.flag("365 details unavailable for " + match.getId());

        return IdentityResult.found(match, details, sameExternalId == null ? null : sameExternalId.getId());
    }

    // the player a FOUND result becomes: keyed by his rapid id, at the club rapid saw him at, as 365
    // describes him, and maintained by our fixtures from his next match on, on top of leagueStats
    public Player newPlayer(Long rapidId, Team team, IdentityResult found, PlayerLeagueStats leagueStats) {
        SearchPlayerEntity match = found.getMatch();
        PlayerDetailsDto details = found.getDetails();

        Player player = new Player();
        player.setId(rapidId);
        player.setSofascoreId(match.getId());
        player.setName(details.getName() != null ? details.getName() : match.getName());
        player.setDateOfBirth(details.getDateOfBirth());
        player.setNationality(details.getNationality());
        player.setPosition(details.getPosition());
        player.setRapidApiClub(team.getName());
        player.setSofascoreClub(match.getTeamName());
        player.setPhotoUrl(scoresService.playerPhotoUrl(match.getId()));
        player.setClubPhotoUrl(scoresService.clubPhotoUrl(match.getTeamId()));
        player.setUpdatedBy(FIXTURE_MAINTAINED);
        player.setTeamId(team.getId());
        player.setMissedMatches(0);
        player.setExternallyRefreshedAt(Instant.now());
        if (leagueStats != null) {
            leagueStats.setPlayer(player);
            player.setLeagueStats(leagueStats);
        }
        return player;
    }

    private static String describe(List<SearchPlayerEntity> results) {
        if (results.isEmpty()) return "no results";
        return results.stream()
                .map(result -> result.getName() + " @ " + result.getTeamName())
                .collect(Collectors.joining(" | "));
    }
}
