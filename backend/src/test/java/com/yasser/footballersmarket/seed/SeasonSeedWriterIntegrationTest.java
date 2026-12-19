package com.yasser.footballersmarket.seed;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.player.PlayerService;
import com.yasser.footballersmarket.playerstats.PendingPlayer;
import com.yasser.footballersmarket.playerstats.PendingPlayerRepository;
import com.yasser.footballersmarket.playerstats.PlayerChampionsLeagueStats;
import com.yasser.footballersmarket.playerstats.PlayerChampionsLeagueStatsRepository;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStatsRepository;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtService;
import com.yasser.footballersmarket.testcotainer.BaseIntegrationTest;
import com.yasser.footballersmarket.transaction.TransactionService;
import com.yasser.footballersmarket.user.UserService;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// the season seed's writes against postgres: the zeroing at the start of a season, and a page of
// players overwritten, created, re-keyed from a placeholder and queued flagged
class SeasonSeedWriterIntegrationTest extends BaseIntegrationTest {
    private static final Long PREMIER_LEAGUE = 39L;
    private static final Long CHAMPIONS_LEAGUE = 2L;
    private static final Long ARSENAL = 42L;

    @Autowired
    private SeasonSeedWriter writer;
    @Autowired
    private SeasonSeedProgressRepository progressRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private PlayerLeagueStatsRepository leagueStatsRepository;
    @Autowired
    private PlayerChampionsLeagueStatsRepository championsLeagueStatsRepository;
    @Autowired
    private PendingPlayerRepository pendingPlayerRepository;
    @Autowired
    private UserService userService;
    @Autowired
    private PlayerUserCurrentBoughtService playerUserCurrentBoughtService;
    @Autowired
    private TransactionService transactionService;
    @Autowired
    private WorldCupPredictionRepository worldCupPredictionRepository;
    @Autowired
    private TeamRepository teamRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        playerUserCurrentBoughtService.deleteAll();
        transactionService.deleteAll();
        worldCupPredictionRepository.deleteAll();
        userService.deleteAll();
        pendingPlayerRepository.deleteAll();
        progressRepository.deleteAll();
        championsLeagueStatsRepository.deleteAll();
        leagueStatsRepository.deleteAll();
        playerService.deleteAll();
    }

    // ---- the start of a season ----

    @Test
    void shouldZeroEveryonesStatsAtTheStartOfASeason() {
        givenPlayer(1L, "fixture", 7.4, 7.9);
        givenPlayer(2L, "sofascore", 6.9, null);
        givenPlayer(3L, "sofascore_buy", 7.0, 6.8);

        assertThat(writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE, CHAMPIONS_LEAGUE))).isTrue();

        for (Long id : List.of(1L, 2L, 3L)) {
            Player player = loaded(id);
            assertThat(player.getLeagueStats().getTotalNumOfGames()).isZero();
            assertThat(player.getLeagueStats().getGoals()).isZero();
            assertThat(player.getLeagueStats().getRating()).isNull();
        }
        assertThat(loaded(1L).getChampionsLeagueStats().getTotalNumOfGames()).isZero();
        assertThat(loaded(1L).getChampionsLeagueStats().getRating()).isNull();
        assertThat(loaded(3L).getChampionsLeagueStats().getRating()).isNull();
        assertThat(progressRepository.findAll()).extracting(SeasonSeedProgress::getLeagueId)
                .containsExactlyInAnyOrder(PREMIER_LEAGUE, CHAMPIONS_LEAGUE);
    }

    // a second run must not wipe what the first one wrote
    @Test
    void shouldNotZeroAgainOnceTheSeasonHasStarted() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        givenPlayer(1L, "fixture", 7.4, null);

        assertThat(writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE))).isFalse();

        assertThat(loaded(1L).getLeagueStats().getRating()).isEqualTo(7.4);
    }

    @Test
    void shouldRestartLastSeasonsProgressForANewSeason() {
        writer.startSeasonIfNeeded(2025, List.of(PREMIER_LEAGUE));
        writer.completeLeague(PREMIER_LEAGUE);

        assertThat(writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE))).isTrue();

        SeasonSeedProgress progress = progressRepository.findById(PREMIER_LEAGUE).orElseThrow();
        assertThat(progress.getSeason()).isEqualTo(2026);
        assertThat(progress.getLastPage()).isZero();
        assertThat(progress.isComplete()).isFalse();
    }

    // ---- a page ----

    @Test
    void shouldOverwriteAPlayerWeHaveAndMoveHimToHisClub() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        givenPlayer(1L, "sofascore", 6.0, null);
        SeedPage page = new SeedPage();
        page.getUpdates().add(new SeedPage.Update(1L, new PlayerLeagueStats(5, 4, 14, 7.4), new Team(ARSENAL, "Arsenal", null)));

        writer.applyPage(PREMIER_LEAGUE, 1, 3, page);

        Player saka = loaded(1L);
        assertThat(saka.getLeagueStats().getTotalNumOfGames()).isEqualTo(14);
        assertThat(saka.getLeagueStats().getGoals()).isEqualTo(5);
        assertThat(saka.getLeagueStats().getRating()).isEqualTo(7.4);
        assertThat(saka.getTeamId()).isEqualTo(ARSENAL);
        assertThat(saka.getRapidApiClub()).isEqualTo("Arsenal");
        assertThat(saka.getUpdatedBy()).isEqualTo("fixture");
        SeasonSeedProgress progress = progressRepository.findById(PREMIER_LEAGUE).orElseThrow();
        assertThat(progress.getLastPage()).isEqualTo(1);
        assertThat(progress.getTotalPages()).isEqualTo(3);
    }

    @Test
    void shouldMakeAnOldPlayerWithNoMarkerFixtureMaintained() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        givenPlayer(1L, null, 6.0, null);
        SeedPage page = new SeedPage();
        page.getUpdates().add(new SeedPage.Update(1L, new PlayerLeagueStats(1, 0, 3, 6.8), new Team(ARSENAL, "Arsenal", null)));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        assertThat(loaded(1L).getUpdatedBy()).isEqualTo("fixture");
    }

    @Test
    void shouldCreateTheRowOfAClubWeHaveNoneFor() {
        // discovery has not stored a fixture of this club yet
        Long bologna = 900500L;
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        givenPlayer(1L, "fixture", 6.0, null);
        SeedPage page = new SeedPage();
        page.getUpdates().add(new SeedPage.Update(1L, new PlayerLeagueStats(1, 0, 3, 6.8),
                new Team(bologna, "Bologna", "https://media.api-sports.io/football/teams/500.png")));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        Team created = teamRepository.findById(bologna).orElseThrow();
        assertThat(created.getName()).isEqualTo("Bologna");
        assertThat(created.getLogoUrl()).isEqualTo("https://media.api-sports.io/football/teams/500.png");
        assertThat(loaded(1L).getTeamId()).isEqualTo(bologna);
    }

    @Test
    void shouldLeaveTheRowOfAClubWeHaveAsItIs() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        Team arsenal = new Team(ARSENAL, "Arsenal", "https://api-football/42.png");
        arsenal.setBadgeUrl("https://365/arsenal.png");
        teamRepository.save(arsenal);
        givenPlayer(1L, "fixture", 6.0, null);
        SeedPage page = new SeedPage();
        page.getUpdates().add(new SeedPage.Update(1L, new PlayerLeagueStats(1, 0, 3, 6.8),
                new Team(ARSENAL, "Arsenal FC", "https://other/42.png")));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        Team kept = teamRepository.findById(ARSENAL).orElseThrow();
        assertThat(kept.getName()).isEqualTo("Arsenal");
        assertThat(kept.getLogoUrl()).isEqualTo("https://api-football/42.png");
        assertThat(kept.getBadgeUrl()).isEqualTo("https://365/arsenal.png");
    }

    @Test
    void shouldGiveAClubWithoutABadgeTheBadgeOfThePlayerCreatedThere() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        teamRepository.save(new Team(ARSENAL, "Arsenal", "https://api-football/42.png"));
        Player created = newPlayer(7L, 2007, 7.1);
        created.setClubPhotoUrl("https://365/arsenal.png");
        SeedPage page = new SeedPage();
        page.getCreates().add(new SeedPage.Create(created, null));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        assertThat(teamRepository.findById(ARSENAL).orElseThrow().getBadgeUrl()).isEqualTo("https://365/arsenal.png");
    }

    @Test
    void shouldCreateTheClubOfANewPlayerWithHisBadge() {
        Long newClub = 900746L;
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        Player created = newPlayer(7L, 2007, 7.1);
        created.setTeamId(newClub);
        created.setRapidApiClub("Sunderland");
        created.setClubPhotoUrl("https://365/sunderland.png");
        SeedPage page = new SeedPage();
        page.getCreates().add(new SeedPage.Create(created, null));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        Team club = teamRepository.findById(newClub).orElseThrow();
        assertThat(club.getName()).isEqualTo("Sunderland");
        assertThat(club.getBadgeUrl()).isEqualTo("https://365/sunderland.png");
    }

    @Test
    void shouldNotReplaceABadgeTheClubHasAlready() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        Team arsenal = new Team(ARSENAL, "Arsenal", "https://api-football/42.png");
        arsenal.setBadgeUrl("https://365/arsenal.png");
        teamRepository.save(arsenal);
        Player created = newPlayer(7L, 2007, 7.1);
        created.setClubPhotoUrl("https://365/arsenal-women.png");
        SeedPage page = new SeedPage();
        page.getCreates().add(new SeedPage.Create(created, null));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        assertThat(teamRepository.findById(ARSENAL).orElseThrow().getBadgeUrl()).isEqualTo("https://365/arsenal.png");
    }

    @Test
    void shouldGiveAPlayerWithNoStatsRowOne() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE, CHAMPIONS_LEAGUE));
        playerService.savePlayersList(List.of(new Player(1L, 1001, "No Stats", LocalDate.of(2000, 1, 1),
                "Arsenal", "Arsenal", "fixture")));
        SeedPage league = new SeedPage();
        league.getUpdates().add(new SeedPage.Update(1L, new PlayerLeagueStats(1, 0, 3, 6.8), null));
        SeedPage championsLeague = new SeedPage();
        championsLeague.getUpdates().add(new SeedPage.Update(1L, new PlayerLeagueStats(0, 1, 2, 7.0), null));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, league);
        writer.applyPage(CHAMPIONS_LEAGUE, 1, 1, championsLeague);

        Player player = loaded(1L);
        assertThat(player.getLeagueStats().getTotalNumOfGames()).isEqualTo(3);
        assertThat(player.getChampionsLeagueStats().getTotalNumOfGames()).isEqualTo(2);
        assertThat(player.getChampionsLeagueStats().getAssists()).isEqualTo(1);
    }

    @Test
    void shouldCreateANewPlayerAndDropHisQueueRow() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        pendingPlayerRepository.save(new PendingPlayer(7L, "N. Madueke", ARSENAL, 1L, Instant.now(), 0, 0, 1, 6.5));
        SeedPage page = new SeedPage();
        page.getCreates().add(new SeedPage.Create(newPlayer(7L, 2007, 7.1), null));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        assertThat(loaded(7L).getLeagueStats().getRating()).isEqualTo(7.1);
        assertThat(pendingPlayerRepository.findById(7L)).isEmpty();
    }

    @Test
    void shouldReKeyAPlaceholderOntoHisRapidId() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        Player placeholder = new Player(4829105736L, 2007, "Noni Madueke", LocalDate.of(2002, 3, 10),
                "", "Arsenal", "sofascore_buy");
        placeholder.setLeagueStats(new PlayerLeagueStats(4829105736L, 0, 0, 4, 6.0, placeholder));
        playerService.savePlayersList(List.of(placeholder));
        SeedPage page = new SeedPage();
        page.getCreates().add(new SeedPage.Create(newPlayer(7L, 2007, 7.1), 4829105736L));

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        assertThat(playerRepository.findById(4829105736L)).isEmpty();
        assertThat(loaded(7L).getLeagueStats().getRating()).isEqualTo(7.1);
    }

    @Test
    void shouldQueueAFlaggedPlayerWithHisSeason() {
        writer.startSeasonIfNeeded(2026, List.of(PREMIER_LEAGUE));
        PendingPlayer flagged = new PendingPlayer(7L, "Gabriel", ARSENAL, null, Instant.now(), 1, 0, 12, 7.0);
        flagged.markFailed(Instant.now(), "season seed: ambiguous at Arsenal");
        SeedPage page = new SeedPage();
        page.getFlagged().add(flagged);

        writer.applyPage(PREMIER_LEAGUE, 1, 1, page);

        PendingPlayer stored = pendingPlayerRepository.findById(7L).orElseThrow();
        assertThat(stored.getFailureReason()).isEqualTo("season seed: ambiguous at Arsenal");
        assertThat(stored.baseStats().getTotalNumOfGames()).isEqualTo(12);
        // flagged: the job leaves him until a person clears it
        assertThat(pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc()).isEmpty();
    }

    // ---- helpers ----

    private void givenPlayer(Long id, String updatedBy, Double leagueRating, Double championsLeagueRating) {
        Player player = new Player(id, 1000 + id.intValue(), "Player " + id, LocalDate.of(2000, 1, 1),
                "Arsenal", "Arsenal", updatedBy);
        player.setLeagueStats(new PlayerLeagueStats(id, 6, 3, 30, leagueRating, player));
        if (championsLeagueRating != null) {
            player.setChampionsLeagueStats(new PlayerChampionsLeagueStats(id, 8, 2, 1, championsLeagueRating, player));
        }
        playerService.savePlayersList(List.of(player));
    }

    private Player newPlayer(Long id, Integer externalId, double leagueRating) {
        Player player = new Player(id, externalId, "Noni Madueke", LocalDate.of(2002, 3, 10),
                "Arsenal", "Arsenal", "fixture");
        player.setTeamId(ARSENAL);
        PlayerLeagueStats stats = new PlayerLeagueStats(3, 2, 10, leagueRating);
        stats.setPlayer(player);
        player.setLeagueStats(stats);
        return player;
    }

    // inside a transaction, so his stats relations load
    private Player loaded(Long id) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Player player = playerRepository.findById(id).orElseThrow();
            if (player.getLeagueStats() != null) player.getLeagueStats().getRating();
            if (player.getChampionsLeagueStats() != null) player.getChampionsLeagueStats().getRating();
            return player;
        });
    }
}
