package com.yasser.footballersmarket.seed;

import com.yasser.footballersmarket.fixture.FixtureRepository;
import com.yasser.footballersmarket.fixture.FixtureResultConstants;
import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.playerstats.IdentityResult;
import com.yasser.footballersmarket.playerstats.PendingPlayer;
import com.yasser.footballersmarket.playerstats.PlayerIdentityResolver;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.playerstats.SeasonTotals;
import com.yasser.footballersmarket.rapidapi.RapidPlayersClient;
import com.yasser.footballersmarket.rapidapi.dto.PlayerResponse;
import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;
import com.yasser.footballersmarket.rapidapi.dto.PlayersApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.yasser.footballersmarket.fixture.tournament.TournamentCatalog.CHAMPIONS_LEAGUE_ID;
import static com.yasser.footballersmarket.fixture.tournament.TournamentCatalog.ENGLISH_LEAGUE_ID;
import static com.yasser.footballersmarket.fixture.tournament.TournamentCatalog.FRENCH_LEAGUE_ID;
import static com.yasser.footballersmarket.fixture.tournament.TournamentCatalog.GERMAN_LEAGUE_ID;
import static com.yasser.footballersmarket.fixture.tournament.TournamentCatalog.ITALIAN_LEAGUE_ID;
import static com.yasser.footballersmarket.fixture.tournament.TournamentCatalog.SPANISH_LEAGUE_ID;

// this season's base stats for every player in the leagues we track, from rapid's /players a league
// at a time. the fixtures add each match on top from then on. one-shot: on while seed.enabled, until
// every league is done (the log says so), then switched off.
//  - first run of the season: everyone's league and CL stats zeroed (SeasonSeedWriter); until his
//    league's run a player shows nothing, and a fixture in between adds to that -- his page then
//    overwrites it with a total that includes the match
//  - each run: up to seed.pages-per-run rapid requests (the rest of the 100/day is the fixtures'),
//    leagues in order, the CL once every league is done (it only updates players we have)
//  - a league is started only if all its pages fit in what is left of the run; one stopped by
//    rapid or 365 being down resumes from its next page
//  - per player on a page: his rapid total for this competition replaces his stats; someone we do
//    not have is identified on 365 and created (league runs only), or queued flagged for a person
//  - a league with a fixture live or finished-not-applied is left for another day: its match might
//    be counted twice. stats a fixture applied before his page are simply overwritten by a total
//    that includes that match
// 06:00 Istanbul: last night's matches are applied by then and nothing kicks off before midday
@Component
public class SeasonSeedJob {
    static final List<Long> LEAGUES = List.of(ENGLISH_LEAGUE_ID, SPANISH_LEAGUE_ID, ITALIAN_LEAGUE_ID,
            GERMAN_LEAGUE_ID, FRENCH_LEAGUE_ID);
    static final List<Long> LEAGUE_ORDER = List.of(ENGLISH_LEAGUE_ID, SPANISH_LEAGUE_ID, ITALIAN_LEAGUE_ID,
            GERMAN_LEAGUE_ID, FRENCH_LEAGUE_ID, CHAMPIONS_LEAGUE_ID);
    private static final Logger logger = LoggerFactory.getLogger(SeasonSeedJob.class);

    private final boolean enabled;
    private final int pagesPerRun;
    private final int season;
    private final long pauseMs;
    private final long newPlayerPauseMs;
    private final SeasonSeedProgressRepository progressRepository;
    private final SeasonSeedWriter writer;
    private final RapidPlayersClient rapidPlayersClient;
    private final PlayerRepository playerRepository;
    private final PlayerIdentityResolver resolver;
    private final FixtureRepository fixtureRepository;
    // the pending player job creates players too: it waits while this runs
    private final AtomicBoolean running = new AtomicBoolean(false);

    public SeasonSeedJob(@Value("${seed.enabled}") boolean enabled,
                         @Value("${seed.pages-per-run}") int pagesPerRun,
                         @Value("${rapidapi-season}") int season,
                         @Value("${seed.pause-between-requests-ms}") long pauseMs,
                         @Value("${seed.pause-between-new-players-ms}") long newPlayerPauseMs,
                         SeasonSeedProgressRepository progressRepository, SeasonSeedWriter writer,
                         RapidPlayersClient rapidPlayersClient, PlayerRepository playerRepository,
                         PlayerIdentityResolver resolver, FixtureRepository fixtureRepository) {
        this.enabled = enabled;
        this.pagesPerRun = pagesPerRun;
        this.season = season;
        this.pauseMs = pauseMs;
        this.newPlayerPauseMs = newPlayerPauseMs;
        this.progressRepository = progressRepository;
        this.writer = writer;
        this.rapidPlayersClient = rapidPlayersClient;
        this.playerRepository = playerRepository;
        this.resolver = resolver;
        this.fixtureRepository = fixtureRepository;
    }

    public boolean isRunning() {
        return running.get();
    }

    @Scheduled(cron = "0 0 6 * * *", zone = "Europe/Istanbul")
    public void run() {
        if (!enabled) return;
        if (!running.compareAndSet(false, true)) return;
        try {
            seed();
        } catch (InterruptedException e) {
            // shutting down: whatever was written stays, the next run resumes from it
            Thread.currentThread().interrupt();
        } finally {
            running.set(false);
        }
    }

    void seed() throws InterruptedException {
        writer.startSeasonIfNeeded(season, LEAGUE_ORDER);

        int budget = pagesPerRun;
        for (Long leagueId : LEAGUE_ORDER) {
            SeasonSeedProgress league = progressRepository.findById(leagueId).orElseThrow();
            if (league.isComplete()) continue;

            // the CL updates only players we have: every league must have created its players first
            if (CHAMPIONS_LEAGUE_ID.equals(leagueId) && !allComplete(LEAGUES)) {
                logger.info("season seed: CL waits until every league is done");
                return;
            }
            if (liveOrUnapplied(leagueId)) {
                logger.info("season seed: league {} has a fixture live or not applied yet, left for another day", leagueId);
                continue;
            }

            int used = seedLeague(leagueId, league.getLastPage(), budget);
            if (used < 0) return;
            budget -= used;
            if (budget <= 0) return;
        }
        if (allComplete(LEAGUE_ORDER)) {
            logger.info("season seed {}: every league done -- set seed.enabled=false", season);
        }
    }

    private boolean allComplete(List<Long> leagueIds) {
        return progressRepository.findAllById(leagueIds).stream().allMatch(SeasonSeedProgress::isComplete);
    }

    // the requests used, or -1 when the run has to stop: rapid or 365 down, or the league does not
    // fit in what is left of the budget
    private int seedLeague(Long leagueId, int lastPage, int budget) throws InterruptedException {
        int used = 0;
        int page = lastPage + 1;
        int totalPages;
        do {
            if (used >= budget) return used;
            if (used > 0) Thread.sleep(pauseMs);

            PlayersApiResponse response = rapidPlayersClient.fetchLeaguePage(leagueId, page);
            used++;
            if (response == null) {
                logger.warn("season seed: rapid unavailable at league {} page {}, stopping this run", leagueId, page);
                return -1;
            }
            totalPages = response.getTotalNoOfPages() == null ? 0 : response.getTotalNoOfPages();
            if (page == 1 && (response.getResponse() == null || response.getResponse().isEmpty())) {
                // a league with no players this season is a wrong season or league id, not a fact
                logger.error("season seed: league {} season {} has no players, stopping this run", leagueId, season);
                return -1;
            }
            // a league not started yet must fit whole in this run, so all its pages come from the
            // same few minutes: across days new players join the list and shift who is on which
            // page, and someone could be skipped. otherwise left for tomorrow.
            // not the CL: its list (94 pages) is longer than a run can ever be, and it changes only on
            // CL matchdays, so it runs across days -- finishing it before the next matchday is on us
            if (lastPage == 0 && page == 1 && totalPages > budget && !CHAMPIONS_LEAGUE_ID.equals(leagueId)) {
                logger.info("season seed: league {} needs {} pages, {} left in this run -- tomorrow",
                        leagueId, totalPages, budget);
                return -1;
            }

            SeedPage seedPage = buildPage(leagueId, response.getResponse());
            if (seedPage == null) {
                logger.warn("season seed: 365 search unavailable at league {} page {}, stopping this run", leagueId, page);
                return -1;
            }
            writer.applyPage(leagueId, page, totalPages, seedPage);
            page++;
        } while (page <= totalPages);

        writer.completeLeague(leagueId);
        return used;
    }

    // every 365 call for the page, with no transaction open. null when 365's search is down
    SeedPage buildPage(Long leagueId, List<PlayerResponse> players) throws InterruptedException {
        boolean championsLeague = CHAMPIONS_LEAGUE_ID.equals(leagueId);
        Map<Long, Player> known = playerRepository.findAllById(
                        players.stream().map(player -> player.getPlayer().getId()).toList())
                .stream()
                .collect(Collectors.toMap(Player::getId, Function.identity()));

        SeedPage seedPage = new SeedPage();
        boolean searched = false;
        for (PlayerResponse rapidPlayer : players) {
            Long rapidId = rapidPlayer.getPlayer().getId();
            List<PlayerStats> entries = rapidPlayer.getStatistics() == null ? List.of() : rapidPlayer.getStatistics();
            PlayerLeagueStats stats = SeasonTotals.of(entries, leagueId);
            // no game in it this season: nothing to write, the zeroing already covered him
            if (stats == null) continue;

            List<Team> clubs = clubsPlayedFor(entries, leagueId);
            Player existing = known.get(rapidId);
            if (existing != null) {
                // a placeholder's id is random: a match on a rapid id would be a coincidence
                if (SeasonSeedWriter.SOFASCORE_BUY.equals(existing.getUpdatedBy())) continue;
                seedPage.getUpdates().add(new SeedPage.Update(rapidId, stats, clubs.size() == 1 ? clubs.get(0) : null));
                continue;
            }
            // a CL opponent from a league we do not track would never get league stats
            if (championsLeague) continue;

            String name = rapidPlayer.getPlayer().getName();
            if (clubs.isEmpty()) {
                // games in the league but no team id: nothing to search 365 with. skipped, not thrown,
                // or this page would fail the same way every day
                logger.warn("season seed: player {} has games in league {} but no team, skipped", rapidId, leagueId);
                continue;
            }
            if (clubs.size() > 1) {
                // which of them is he at now? the search needs his club
                seedPage.getFlagged().add(flagged(rapidId, name, clubs.get(0), stats,
                        "played for " + clubs.size() + " clubs in league " + leagueId + " this season"));
                continue;
            }
            Team club = clubs.get(0);
            // a search and a details call per new player: spaced out, or 365 slows down and times
            // out on a page full of them (a local run of a whole league did)
            if (searched) Thread.sleep(newPlayerPauseMs);
            searched = true;
            IdentityResult identity = resolver.resolve(name, club);
            switch (identity.getStatus()) {
                case UNAVAILABLE:
                    return null;
                case FLAG:
                    seedPage.getFlagged().add(flagged(rapidId, name, club, stats, identity.getReason()));
                    break;
                case FOUND:
                    seedPage.getCreates().add(new SeedPage.Create(
                            resolver.newPlayer(rapidId, club, identity, stats), identity.getPlaceholderId()));
                    break;
            }
        }
        return seedPage;
    }

    // the clubs he played for in this competition this season, from rapid's own entries
    private static List<Team> clubsPlayedFor(List<PlayerStats> entries, Long leagueId) {
        return entries.stream()
                .filter(entry -> leagueId.equals(entry.getLeagueId()))
                .filter(entry -> entry.getNumOfGames() != null && entry.getNumOfGames() > 0)
                .filter(entry -> entry.getTeamId() != null)
                .collect(Collectors.toMap(PlayerStats::getTeamId,
                        entry -> new Team(entry.getTeamId(), entry.getTeam(), entry.getTeamLogo()),
                        (first, second) -> first, LinkedHashMap::new))
                .values().stream().toList();
    }

    // for a person to identify; once cleared, the pending job creates him from his season so far
    private static PendingPlayer flagged(Long rapidId, String name, Team club, PlayerLeagueStats stats, String reason) {
        PendingPlayer pending = new PendingPlayer(rapidId, name, club.getId(), null, Instant.now(),
                stats.getGoals(), stats.getAssists(), stats.getTotalNumOfGames(), stats.getRating());
        pending.markFailed(Instant.now(), "season seed: " + reason);
        return pending;
    }

    private boolean liveOrUnapplied(Long leagueId) {
        Instant now = Instant.now();
        return fixtureRepository.existsLiveOrUnapplied(leagueId, now,
                now.minus(FixtureResultConstants.LATEST_CHECK_AFTER_KICKOFF),
                FixtureResultConstants.EXCLUDED_FROM_RESULTS_POLL, FixtureResultConstants.FINISHED_STATUSES);
    }
}
