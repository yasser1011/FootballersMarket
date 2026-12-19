package com.yasser.footballersmarket.seed;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.playerstats.PendingPlayerRepository;
import com.yasser.footballersmarket.playerstats.PendingPlayerWriter;
import com.yasser.footballersmarket.playerstats.PlayerChampionsLeagueStats;
import com.yasser.footballersmarket.playerstats.PlayerChampionsLeagueStatsRepository;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStatsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.yasser.footballersmarket.fixture.tournament.TournamentCatalog.CHAMPIONS_LEAGUE_ID;

// the season seed's db side, one short transaction each: the job does every rapid and 365 call
// before, with no transaction open. a separate bean so the job's calls go through the proxy
@Component
public class SeasonSeedWriter {
    static final String SOFASCORE = "sofascore";
    static final String SOFASCORE_BUY = "sofascore_buy";
    static final String FIXTURE_MAINTAINED = "fixture";
    private static final Logger logger = LoggerFactory.getLogger(SeasonSeedWriter.class);

    private final SeasonSeedProgressRepository progressRepository;
    private final PlayerRepository playerRepository;
    private final PlayerLeagueStatsRepository leagueStatsRepository;
    private final PlayerChampionsLeagueStatsRepository championsLeagueStatsRepository;
    private final PendingPlayerRepository pendingPlayerRepository;
    private final PendingPlayerWriter pendingPlayerWriter;
    private final TeamRepository teamRepository;

    public SeasonSeedWriter(SeasonSeedProgressRepository progressRepository, PlayerRepository playerRepository,
                            PlayerLeagueStatsRepository leagueStatsRepository,
                            PlayerChampionsLeagueStatsRepository championsLeagueStatsRepository,
                            PendingPlayerRepository pendingPlayerRepository, PendingPlayerWriter pendingPlayerWriter,
                            TeamRepository teamRepository) {
        this.progressRepository = progressRepository;
        this.playerRepository = playerRepository;
        this.leagueStatsRepository = leagueStatsRepository;
        this.championsLeagueStatsRepository = championsLeagueStatsRepository;
        this.pendingPlayerRepository = pendingPlayerRepository;
        this.pendingPlayerWriter = pendingPlayerWriter;
        this.teamRepository = teamRepository;
    }

    // once per season, before its first page: everyone's league and CL stats back to nothing (last
    // season's must not carry into this one), and a progress row per league. both in one
    // transaction, so progress rows for this season mean the zeroing happened. false when this
    // season's seed has started already
    @Transactional
    public boolean startSeasonIfNeeded(int season, List<Long> leagueIds) {
        if (progressRepository.existsBySeason(season)) return false;

        int league = leagueStatsRepository.zeroAll();
        int championsLeague = championsLeagueStatsRepository.zeroAll();
        for (Long leagueId : leagueIds) {
            SeasonSeedProgress progress = progressRepository.findById(leagueId).orElse(null);
            if (progress == null) {
                progressRepository.save(new SeasonSeedProgress(leagueId, season));
            } else {
                progress.restart(season);
            }
        }
        logger.info("season seed {}: started, {} league and {} CL stats rows zeroed", season, league, championsLeague);
        return true;
    }

    // one rapid page: every player on it written, and the page recorded, or none of it
    @Transactional
    public void applyPage(Long leagueId, int page, int totalPages, SeedPage seedPage) {
        boolean championsLeague = CHAMPIONS_LEAGUE_ID.equals(leagueId);
        // the clubs this page puts players at, first: a player shows his team's row, and a player
        // created at a club without a badge gives it his (see PendingPlayerWriter)
        if (!championsLeague) insertMissingTeams(seedPage);

        Map<Long, Player> players = playerRepository.findAllById(
                        seedPage.getUpdates().stream().map(SeedPage.Update::playerId).toList())
                .stream()
                .collect(Collectors.toMap(Player::getId, Function.identity()));
        for (SeedPage.Update update : seedPage.getUpdates()) {
            Player player = players.get(update.playerId());
            if (player == null) continue;
            if (championsLeague) {
                overwriteChampionsLeagueStats(player, update.stats());
            } else {
                overwriteLeagueStats(player, update);
            }
        }

        for (SeedPage.Create create : seedPage.getCreates()) {
            if (create.placeholderId() == null) {
                pendingPlayerWriter.insert(create.player());
            } else {
                pendingPlayerWriter.insertReplacingPlaceholder(create.player(), create.placeholderId());
            }
        }
        // a fixture may have queued him already: created now, nothing left for the job
        if (!seedPage.getCreates().isEmpty()) {
            pendingPlayerRepository.deleteByIdIn(
                    seedPage.getCreates().stream().map(create -> create.player().getId()).toList());
        }

        if (!seedPage.getFlagged().isEmpty()) pendingPlayerRepository.saveAll(seedPage.getFlagged());

        SeasonSeedProgress progress = progressRepository.findById(leagueId).orElseThrow();
        progress.pageWritten(page, totalPages);

        logger.info("season seed: league {} page {}/{} -- {} updated, {} created, {} flagged", leagueId, page,
                totalPages, seedPage.getUpdates().size(), seedPage.getCreates().size(), seedPage.getFlagged().size());
    }

    // discovery only stores the clubs of the fixtures it has seen, so early in its life most of the
    // seed's clubs have no row yet. an update carries rapid's club; a created player, the club he was
    // identified at (rapid's name, no logo: discovery fills it once the club plays a stored fixture)
    private void insertMissingTeams(SeedPage seedPage) {
        Map<Long, Team> clubs = new java.util.LinkedHashMap<>();
        for (SeedPage.Update update : seedPage.getUpdates()) {
            if (update.club() != null && update.club().getId() != null) clubs.putIfAbsent(update.club().getId(), update.club());
        }
        for (SeedPage.Create create : seedPage.getCreates()) {
            Player player = create.player();
            if (player.getTeamId() != null) {
                clubs.putIfAbsent(player.getTeamId(), new Team(player.getTeamId(), player.getRapidApiClub(), null));
            }
        }
        clubs.values().forEach(club -> teamRepository.insertIfMissing(club.getId(), club.getName(), club.getLogoUrl()));
    }

    @Transactional
    public void completeLeague(Long leagueId) {
        progressRepository.findById(leagueId).orElseThrow().complete(Instant.now());
        logger.info("season seed: league {} done", leagueId);
    }

    // rapid's total for him in this league replaces what he had. he played for this club this season,
    // so the fixtures maintain him from here on, at that club
    private void overwriteLeagueStats(Player player, SeedPage.Update update) {
        PlayerLeagueStats stats = update.stats();
        PlayerLeagueStats row = player.getLeagueStats();
        if (row == null) {
            row = new PlayerLeagueStats(stats.getGoals(), stats.getAssists(), stats.getTotalNumOfGames(),
                    stats.getRating(), player);
            player.setLeagueStats(row);
            leagueStatsRepository.save(row);
        } else {
            row.setGoals(stats.getGoals());
            row.setAssists(stats.getAssists());
            row.setTotalNumOfGames(stats.getTotalNumOfGames());
            row.setRating(stats.getRating());
        }

        if (update.club() != null) {
            player.setTeamId(update.club().getId());
            player.setRapidApiClub(update.club().getName());
        }
        player.setMissedMatches(0);
        if (player.getUpdatedBy() == null || SOFASCORE.equals(player.getUpdatedBy())) player.setUpdatedBy(FIXTURE_MAINTAINED);
    }

    // his CL total replaces his CL row; his club and who maintains him are the league run's business
    private void overwriteChampionsLeagueStats(Player player, PlayerLeagueStats stats) {
        PlayerChampionsLeagueStats row = player.getChampionsLeagueStats();
        if (row == null) {
            row = new PlayerChampionsLeagueStats(stats.getTotalNumOfGames(), stats.getGoals(), stats.getAssists(),
                    stats.getRating());
            row.setPlayer(player);
            player.setChampionsLeagueStats(row);
            championsLeagueStatsRepository.save(row);
        } else {
            row.setGoals(stats.getGoals());
            row.setAssists(stats.getAssists());
            row.setTotalNumOfGames(stats.getTotalNumOfGames());
            row.setRating(stats.getRating());
        }
    }
}
