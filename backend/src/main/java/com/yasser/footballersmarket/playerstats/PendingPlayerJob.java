package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.player.ClubNames;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.rapidapi.RapidPlayerSeasonClient;
import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;
import com.yasser.footballersmarket.scores365.ScoresService;
import com.yasser.footballersmarket.scores365.dto.PlayerDetailsDto;
import com.yasser.footballersmarket.sofascore.dto.SearchPlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

// turns the players the stats handler queued (seen playing in a league fixture, no row under their
// rapid id) into rows the fixtures maintain from then on. per player:
//  0. a row under his rapid id appeared meanwhile (a seed run) -> dropped, or flagged if it has no 365 id
//  1. search 365 by his lineup name and keep the results at his club (ClubNames) -- the first result
//     is often a namesake elsewhere. none, or two at his club -> flagged for a manual look
//  2. that 365 id in our db: on nobody -> a new player; on a sofascore_buy placeholder (bought from
//     search before we knew his rapid id) -> the placeholder is re-keyed; on a real player -> flagged
//  3. 365 details for him: birth date, nationality, position. his stats start from the fixture that
//     queued him; in the winter transfer window from rapid's whole season for him (TransferWindow)
//  4. one transaction (PendingPlayerWriter): created or re-keyed under his rapid id, queue row deleted
// every 365 call happens with no transaction open. a failed player is flagged once and skipped until
// someone clears failedAt; 365 being down stops the run without flagging anyone
@Component
public class PendingPlayerJob {
    static final String SOFASCORE_BUY = "sofascore_buy";
    static final String FIXTURE_MAINTAINED = "fixture";
    private static final Logger logger = LoggerFactory.getLogger(PendingPlayerJob.class);

    private final PendingPlayerRepository pendingPlayerRepository;
    private final PlayerRepository playerRepository;
    private final TeamRepository teamRepository;
    private final ScoresService scoresService;
    private final PendingPlayerWriter writer;
    private final TransferWindow transferWindow;
    private final RapidPlayerSeasonClient rapidPlayerSeasonClient;

    public PendingPlayerJob(PendingPlayerRepository pendingPlayerRepository, PlayerRepository playerRepository,
                            TeamRepository teamRepository, ScoresService scoresService, PendingPlayerWriter writer,
                            TransferWindow transferWindow, RapidPlayerSeasonClient rapidPlayerSeasonClient) {
        this.pendingPlayerRepository = pendingPlayerRepository;
        this.playerRepository = playerRepository;
        this.teamRepository = teamRepository;
        this.scoresService = scoresService;
        this.writer = writer;
        this.transferWindow = transferWindow;
        this.rapidPlayerSeasonClient = rapidPlayerSeasonClient;
    }

    // hourly, at :45 -- between the results polls (:00, :30) that fill the queue
    @Scheduled(cron = "0 45 * * * *", zone = "Europe/Istanbul")
    public void run() {
        List<PendingPlayer> queue = pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc();
        if (queue.isEmpty()) return;
        logger.info("pending players: {} to create", queue.size());

        for (PendingPlayer pending : queue) {
            try {
                if (!process(pending)) {
                    logger.warn("pending players: 365 search or rapid unavailable, stopping this run");
                    return;
                }
            } catch (Exception e) {
                // one player's unexpected error must not hold back the rest, nor be retried every hour
                logger.error("pending player {} failed unexpectedly", pending.getId(), e);
                writer.markFailed(pending, "error: " + e.getMessage());
            }
        }
    }

    // false only when 365's search or rapid could not be reached: the run stops, nobody is flagged
    boolean process(PendingPlayer pending) {
        Player existing = playerRepository.findById(pending.getId()).orElse(null);
        if (existing != null) {
            alreadyKnown(pending, existing);
            return true;
        }

        Team team = pending.getTeamId() == null ? null : teamRepository.findById(pending.getTeamId()).orElse(null);
        if (team == null || team.getName() == null) {
            writer.markFailed(pending, "unknown team " + pending.getTeamId());
            return true;
        }

        List<SearchPlayerEntity> results = scoresService.searchByPlayerName(pending.getName());
        if (results == null) return false;

        List<SearchPlayerEntity> atHisClub = results.stream()
                .filter(result -> ClubNames.sameClub(team.getName(), result.getTeamName()))
                .toList();
        if (atHisClub.isEmpty()) {
            writer.markFailed(pending, "no 365 match at " + team.getName() + ": " + describe(results));
            return true;
        }
        if (atHisClub.size() > 1) {
            writer.markFailed(pending, "ambiguous at " + team.getName() + ": " + describe(atHisClub));
            return true;
        }
        SearchPlayerEntity match = atHisClub.get(0);

        // a real player (not a placeholder) already holding this 365 id: two rows for one person
        // would follow, so a person has to decide which id is right
        Player sameExternalId = playerRepository.findFirstBySofascoreId(match.getId());
        if (sameExternalId != null && !SOFASCORE_BUY.equals(sameExternalId.getUpdatedBy())) {
            writer.markFailed(pending, "365 id " + match.getId() + " already belongs to player " + sameExternalId.getId());
            return true;
        }

        PlayerDetailsDto details = scoresService.fetchPlayerEntityFromExternalService(match.getId());
        if (details == null) {
            writer.markFailed(pending, "365 details unavailable for " + match.getId());
            return true;
        }

        // his base is the fixture that queued him: his first game with us. in the winter window he may
        // have played for another club this season, so rapid's whole season for him replaces it --
        // unless rapid shows no game for him yet
        PlayerLeagueStats leagueStats = pending.firstMatchStats();
        if (transferWindow.isWinterWindowNow()) {
            List<PlayerStats> season = rapidPlayerSeasonClient.fetchSeasonEntries(pending.getId());
            if (season == null) return false;
            PlayerLeagueStats seasonTotals = seasonTotals(season);
            if (seasonTotals != null) leagueStats = seasonTotals;
        }

        Player player = newPlayer(pending, team, match, details, leagueStats);
        if (sameExternalId != null) {
            writer.createFromPlaceholder(pending, player, sameExternalId.getId());
        } else {
            writer.create(pending, player);
        }
        return true;
    }

    // he was created meanwhile (a seed run): nothing left to create. a real row with no 365 id
    // should not exist -- flagged so a person fills it
    private void alreadyKnown(PendingPlayer pending, Player existing) {
        if (existing.getSofascoreId() == null) {
            writer.markFailed(pending, "player " + existing.getId() + " exists with no 365 id");
        } else {
            writer.dropAlreadyKnown(pending);
        }
    }

    // as 365 reports him now, at the club the fixture saw him at: maintained by our fixtures from his
    // next match on, on top of 365's current season numbers
    private Player newPlayer(PendingPlayer pending, Team team, SearchPlayerEntity match, PlayerDetailsDto details,
                             PlayerLeagueStats leagueStats) {
        Player player = new Player();
        player.setId(pending.getId());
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

    // every entry summed into one league row -- league, cups and CL alike (telling them apart is
    // parked). the rating is weighted by games, as the fixtures add to it. null when he has no game
    static PlayerLeagueStats seasonTotals(List<PlayerStats> entries) {
        int games = 0, goals = 0, assists = 0, ratedGames = 0;
        double ratingSum = 0;
        for (PlayerStats entry : entries) {
            int entryGames = entry.getNumOfGames() == null ? 0 : entry.getNumOfGames();
            if (entryGames == 0) continue;
            games += entryGames;
            goals += entry.getGoals() == null ? 0 : entry.getGoals();
            assists += entry.getAssists() == null ? 0 : entry.getAssists();
            if (entry.getRating() != null) {
                ratingSum += Double.parseDouble(entry.getRating()) * entryGames;
                ratedGames += entryGames;
            }
        }
        if (games == 0) return null;
        return new PlayerLeagueStats(goals, assists, games, ratedGames == 0 ? null : ratingSum / ratedGames);
    }

    private static String describe(List<SearchPlayerEntity> results) {
        if (results.isEmpty()) return "no results";
        return results.stream()
                .map(result -> result.getName() + " @ " + result.getTeamName())
                .collect(Collectors.joining(" | "));
    }
}
