package com.yasser.footballersmarket.seed;

import com.yasser.footballersmarket.fixture.FixtureRepository;
import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.playerstats.IdentityResult;
import com.yasser.footballersmarket.playerstats.PendingPlayer;
import com.yasser.footballersmarket.playerstats.PlayerIdentityResolver;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.rapidapi.RapidPlayersClient;
import com.yasser.footballersmarket.rapidapi.dto.PlayerInfo;
import com.yasser.footballersmarket.rapidapi.dto.PlayerResponse;
import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;
import com.yasser.footballersmarket.rapidapi.dto.PlayersApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// the seed's decisions: which leagues a run takes on, what each player on a page becomes, and when a
// run stops. the writes themselves are SeasonSeedWriterIntegrationTest's
@ExtendWith(MockitoExtension.class)
class SeasonSeedJobTest {
    private static final Long PREMIER_LEAGUE = 39L;
    private static final Long LA_LIGA = 140L;
    private static final Long CHAMPIONS_LEAGUE = 2L;
    private static final Long ARSENAL = 42L;
    private static final Long CHELSEA = 49L;

    @Mock
    private SeasonSeedProgressRepository progressRepository;
    @Mock
    private SeasonSeedWriter writer;
    @Mock
    private RapidPlayersClient rapidPlayersClient;
    @Mock
    private PlayerRepository playerRepository;
    @Mock
    private PlayerIdentityResolver resolver;
    @Mock
    private FixtureRepository fixtureRepository;

    // the progress table: completeLeague marks a league done in it
    private final Map<Long, SeasonSeedProgress> progress = new HashMap<>();
    // the player table, as findAllById sees it
    private final List<Player> known = new ArrayList<>();

    @BeforeEach
    void setUp() {
        SeasonSeedJob.LEAGUE_ORDER.forEach(id -> progress.put(id, new SeasonSeedProgress(id, 2026)));
        lenient().when(progressRepository.findById(anyLong()))
                .thenAnswer(call -> Optional.ofNullable(progress.get(call.<Long>getArgument(0))));
        lenient().when(progressRepository.findAllById(any())).thenAnswer(call -> {
            List<SeasonSeedProgress> rows = new ArrayList<>();
            call.<Iterable<Long>>getArgument(0).forEach(id -> rows.add(progress.get(id)));
            return rows;
        });
        lenient().doAnswer(call -> {
            progress.get(call.<Long>getArgument(0)).complete(Instant.now());
            return null;
        }).when(writer).completeLeague(anyLong());
        lenient().when(playerRepository.findAllById(any())).thenAnswer(call -> {
            List<Long> ids = new ArrayList<>();
            call.<Iterable<Long>>getArgument(0).forEach(ids::add);
            return known.stream().filter(player -> ids.contains(player.getId())).toList();
        });
        // the other leagues are done unless a test says otherwise
        List.of(LA_LIGA, 135L, 78L, 61L, CHAMPIONS_LEAGUE).forEach(this::done);
    }

    // ---- what each player on a page becomes ----

    @Test
    void shouldOverwriteAPlayerWeHaveWithHisLeagueTotalAndClub() {
        givenKnown(player(1L, "fixture"));
        givenPages(PREMIER_LEAGUE, page(1, 1, rapidPlayer(1L, "B. Saka",
                entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 14, "7.4", 5, 4),
                entry(ARSENAL, "Arsenal", 2L, 5, "7.8", 2, 1))));        // CL: not in his league row

        job(60).run();

        SeedPage written = writtenPage(PREMIER_LEAGUE, 1, 1);
        SeedPage.Update update = written.getUpdates().get(0);
        assertThat(update.playerId()).isEqualTo(1L);
        assertThat(update.stats().getTotalNumOfGames()).isEqualTo(14);
        assertThat(update.stats().getGoals()).isEqualTo(5);
        assertThat(update.club().getId()).isEqualTo(ARSENAL);
        verify(writer).completeLeague(PREMIER_LEAGUE);
        verifyNoInteractions(resolver);
    }

    @Test
    void shouldLeaveHisClubAloneWhenHePlayedForTwoInTheLeague() {
        givenKnown(player(1L, "fixture"));
        givenPages(PREMIER_LEAGUE, page(1, 1, rapidPlayer(1L, "R. Sterling",
                entry(CHELSEA, "Chelsea", PREMIER_LEAGUE, 3, "6.5", 0, 0),
                entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 8, "6.9", 1, 2))));

        job(60).run();

        SeedPage.Update update = writtenPage(PREMIER_LEAGUE, 1, 1).getUpdates().get(0);
        assertThat(update.stats().getTotalNumOfGames()).isEqualTo(11);
        assertThat(update.club()).isNull();
    }

    @Test
    void shouldSkipAPlayerWithNoGameAndAPlaceholderWhoseIdMatches() {
        givenKnown(player(2L, "sofascore_buy"));
        givenPages(PREMIER_LEAGUE, page(1, 1,
                rapidPlayer(1L, "Unused Sub", entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 0, null, null, null)),
                rapidPlayer(2L, "Random Id", entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 4, "7.0", 0, 0))));

        job(60).run();

        SeedPage written = writtenPage(PREMIER_LEAGUE, 1, 1);
        assertThat(written.getUpdates()).isEmpty();
        assertThat(written.getCreates()).isEmpty();
        verifyNoInteractions(resolver);
    }

    @Test
    void shouldCreateANewPlayerFrom365WithHisLeagueTotal() {
        givenPages(PREMIER_LEAGUE, page(1, 1, rapidPlayer(7L, "N. Madueke",
                entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 10, "7.1", 3, 2))));
        IdentityResult found = mock(IdentityResult.class);
        when(found.getStatus()).thenReturn(IdentityResult.Status.FOUND);
        when(found.getPlaceholderId()).thenReturn(555L);
        when(resolver.resolve(eq("N. Madueke"), any())).thenReturn(found);
        Player built = new Player();
        when(resolver.newPlayer(eq(7L), any(), eq(found), any())).thenReturn(built);

        job(60).run();

        SeedPage.Create create = writtenPage(PREMIER_LEAGUE, 1, 1).getCreates().get(0);
        assertThat(create.player()).isSameAs(built);
        assertThat(create.placeholderId()).isEqualTo(555L);
        // searched at the club rapid has him at
        ArgumentCaptor<Team> club = ArgumentCaptor.forClass(Team.class);
        ArgumentCaptor<PlayerLeagueStats> stats = ArgumentCaptor.forClass(PlayerLeagueStats.class);
        verify(resolver).newPlayer(eq(7L), club.capture(), eq(found), stats.capture());
        assertThat(club.getValue().getId()).isEqualTo(ARSENAL);
        assertThat(club.getValue().getName()).isEqualTo("Arsenal");
        assertThat(stats.getValue().getTotalNumOfGames()).isEqualTo(10);
    }

    @Test
    void shouldQueueHimFlaggedWithHisSeasonWhen365CannotTellWhoHeIs() {
        givenPages(PREMIER_LEAGUE, page(1, 1, rapidPlayer(7L, "Gabriel",
                entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 12, "7.0", 1, 0))));
        IdentityResult flagged = flag("ambiguous at Arsenal: ...");
        when(resolver.resolve(eq("Gabriel"), any())).thenReturn(flagged);

        job(60).run();

        PendingPlayer queued = writtenPage(PREMIER_LEAGUE, 1, 1).getFlagged().get(0);
        assertThat(queued.getId()).isEqualTo(7L);
        assertThat(queued.getTeamId()).isEqualTo(ARSENAL);
        assertThat(queued.getFailedAt()).isNotNull();
        assertThat(queued.getFailureReason()).isEqualTo("season seed: ambiguous at Arsenal: ...");
        assertThat(queued.baseStats().getTotalNumOfGames()).isEqualTo(12);
        assertThat(queued.baseStats().getGoals()).isEqualTo(1);
    }

    @Test
    void shouldQueueANewPlayerFlaggedWhenHePlayedForTwoClubsInTheLeague() {
        givenPages(PREMIER_LEAGUE, page(1, 1, rapidPlayer(7L, "J. Sancho",
                entry(CHELSEA, "Chelsea", PREMIER_LEAGUE, 2, "6.4", 0, 0),
                entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 5, "6.8", 0, 1))));

        job(60).run();

        PendingPlayer queued = writtenPage(PREMIER_LEAGUE, 1, 1).getFlagged().get(0);
        assertThat(queued.getFailureReason()).isEqualTo("season seed: played for 2 clubs in league 39 this season");
        verifyNoInteractions(resolver);
    }

    // rapid gave his games but no team: skipped, and the rest of the page still written
    @Test
    void shouldSkipANewPlayerWithNoTeamAndWriteTheRestOfThePage() {
        givenPages(PREMIER_LEAGUE, page(1, 1,
                rapidPlayer(7L, "No Team", entry(null, null, PREMIER_LEAGUE, 3, "6.9", 0, 0)),
                someone(8L, PREMIER_LEAGUE)));

        job(60).run();

        SeedPage written = writtenPage(PREMIER_LEAGUE, 1, 1);
        assertThat(written.getUpdates()).extracting(SeedPage.Update::playerId).containsExactly(8L);
        assertThat(written.getCreates()).isEmpty();
        assertThat(written.getFlagged()).isEmpty();
        verifyNoInteractions(resolver);
    }

    // ---- the champions league ----

    @Test
    void shouldUpdateOnlyPlayersWeHaveInTheChampionsLeague() {
        progress.put(CHAMPIONS_LEAGUE, new SeasonSeedProgress(CHAMPIONS_LEAGUE, 2026));
        done(PREMIER_LEAGUE);
        givenKnown(player(1L, "fixture"));
        givenPages(CHAMPIONS_LEAGUE, page(1, 1,
                rapidPlayer(1L, "B. Saka", entry(ARSENAL, "Arsenal", CHAMPIONS_LEAGUE, 5, "7.8", 2, 1)),
                rapidPlayer(9L, "Unknown Opponent", entry(500L, "Club Brugge", CHAMPIONS_LEAGUE, 6, "7.0", 1, 0))));

        job(60).run();

        SeedPage written = writtenPage(CHAMPIONS_LEAGUE, 1, 1);
        assertThat(written.getUpdates()).extracting(SeedPage.Update::playerId).containsExactly(1L);
        assertThat(written.getUpdates().get(0).stats().getTotalNumOfGames()).isEqualTo(5);
        assertThat(written.getCreates()).isEmpty();
        assertThat(written.getFlagged()).isEmpty();
        verifyNoInteractions(resolver);
    }

    @Test
    void shouldLeaveTheChampionsLeagueUntilEveryLeagueIsDone() {
        progress.put(CHAMPIONS_LEAGUE, new SeasonSeedProgress(CHAMPIONS_LEAGUE, 2026));
        // the premier league waits for another day: its fixture is still live
        when(fixtureRepository.existsLiveOrUnapplied(eq(PREMIER_LEAGUE), any(), any(), any(), any())).thenReturn(true);

        job(60).run();

        verifyNoInteractions(rapidPlayersClient);
    }

    // ---- a run ----

    @Test
    void shouldStartTheSeasonBeforeAnything() {
        givenPages(PREMIER_LEAGUE, page(1, 1));

        job(60).run();

        verify(writer).startSeasonIfNeeded(2026, SeasonSeedJob.LEAGUE_ORDER);
    }

    @Test
    void shouldDoNothingWhenDisabled() throws Exception {
        new SeasonSeedJob(false, 60, 2026, 0, 0, progressRepository, writer, rapidPlayersClient, playerRepository,
                resolver, fixtureRepository).run();

        verifyNoInteractions(writer, rapidPlayersClient);
    }

    @Test
    void shouldWriteEveryPageAndCarryOnWithTheNextLeague() {
        progress.put(LA_LIGA, new SeasonSeedProgress(LA_LIGA, 2026));
        givenPages(PREMIER_LEAGUE, page(1, 2, someone(1L, PREMIER_LEAGUE)), page(2, 2, someone(2L, PREMIER_LEAGUE)));
        givenPages(LA_LIGA, page(1, 1, someone(3L, LA_LIGA)));

        job(60).run();

        verify(writer).applyPage(eq(PREMIER_LEAGUE), eq(1), eq(2), any());
        verify(writer).applyPage(eq(PREMIER_LEAGUE), eq(2), eq(2), any());
        verify(writer).completeLeague(PREMIER_LEAGUE);
        verify(writer).applyPage(eq(LA_LIGA), eq(1), eq(1), any());
        verify(writer).completeLeague(LA_LIGA);
    }

    @Test
    void shouldNotStartALeagueThatDoesNotFitInWhatIsLeft() {
        givenPages(PREMIER_LEAGUE, page(1, 32, someone(1L, PREMIER_LEAGUE)));

        job(20).run();

        verify(writer, never()).applyPage(any(), anyInt(), anyInt(), any());
        verify(rapidPlayersClient, times(1)).fetchLeaguePage(anyLong(), anyInt());
    }

    @Test
    void shouldStartTheChampionsLeagueEvenWhenItDoesNotFitAndFinishItNextRun() {
        progress.put(CHAMPIONS_LEAGUE, new SeasonSeedProgress(CHAMPIONS_LEAGUE, 2026));
        done(PREMIER_LEAGUE);
        givenPages(CHAMPIONS_LEAGUE, page(1, 3, someone(1L, CHAMPIONS_LEAGUE)),
                page(2, 3, someone(2L, CHAMPIONS_LEAGUE)), page(3, 3, someone(3L, CHAMPIONS_LEAGUE)));
        doAnswer(call -> {
            progress.get(CHAMPIONS_LEAGUE).pageWritten(call.getArgument(1), call.getArgument(2));
            return null;
        }).when(writer).applyPage(eq(CHAMPIONS_LEAGUE), anyInt(), anyInt(), any());

        job(2).run();

        verify(writer).applyPage(eq(CHAMPIONS_LEAGUE), eq(1), eq(3), any());
        verify(writer).applyPage(eq(CHAMPIONS_LEAGUE), eq(2), eq(3), any());
        verify(writer, never()).completeLeague(any());

        job(2).run();

        verify(writer).applyPage(eq(CHAMPIONS_LEAGUE), eq(3), eq(3), any());
        verify(writer).completeLeague(CHAMPIONS_LEAGUE);
    }

    @Test
    void shouldResumeALeagueFromItsNextPage() {
        progress.get(PREMIER_LEAGUE).pageWritten(4, 6);
        givenPages(PREMIER_LEAGUE, null, null, null, null,
                page(5, 6, someone(1L, PREMIER_LEAGUE)), page(6, 6, someone(2L, PREMIER_LEAGUE)));

        job(60).run();

        verify(rapidPlayersClient, never()).fetchLeaguePage(PREMIER_LEAGUE, 1);
        verify(writer).applyPage(eq(PREMIER_LEAGUE), eq(5), eq(6), any());
        verify(writer).completeLeague(PREMIER_LEAGUE);
    }

    @Test
    void shouldStopAtTheBudgetInTheMiddleOfAResumedLeague() {
        progress.get(PREMIER_LEAGUE).pageWritten(1, 10);
        givenPages(PREMIER_LEAGUE, null, page(2, 10, someone(1L, PREMIER_LEAGUE)),
                page(3, 10, someone(2L, PREMIER_LEAGUE)), page(4, 10, someone(3L, PREMIER_LEAGUE)));

        job(2).run();

        verify(rapidPlayersClient, times(2)).fetchLeaguePage(anyLong(), anyInt());
        verify(writer, never()).completeLeague(any());
    }

    @Test
    void shouldStopTheRunWithoutWritingWhenRapidIsDown() {
        progress.put(LA_LIGA, new SeasonSeedProgress(LA_LIGA, 2026));
        when(rapidPlayersClient.fetchLeaguePage(PREMIER_LEAGUE, 1)).thenReturn(null);

        job(60).run();

        verify(writer, never()).applyPage(any(), anyInt(), anyInt(), any());
        verify(rapidPlayersClient, never()).fetchLeaguePage(eq(LA_LIGA), anyInt());
    }

    @Test
    void shouldStopTheRunAndLeaveThePageUnwrittenWhen365IsDown() {
        givenPages(PREMIER_LEAGUE, page(1, 2, rapidPlayer(7L, "N. Madueke",
                entry(ARSENAL, "Arsenal", PREMIER_LEAGUE, 10, "7.1", 3, 2))));
        IdentityResult unavailable = unavailable();
        when(resolver.resolve(anyString(), any())).thenReturn(unavailable);

        job(60).run();

        verify(writer, never()).applyPage(any(), anyInt(), anyInt(), any());
        verify(rapidPlayersClient, never()).fetchLeaguePage(PREMIER_LEAGUE, 2);
    }

    @Test
    void shouldStopWhenTheLeagueHasNoPlayersThisSeason() {
        givenPages(PREMIER_LEAGUE, page(1, 0));

        job(60).run();

        verify(writer, never()).applyPage(any(), anyInt(), anyInt(), any());
        verify(writer, never()).completeLeague(any());
    }

    @Test
    void shouldSkipALeagueWithALiveFixtureAndCarryOn() {
        progress.put(LA_LIGA, new SeasonSeedProgress(LA_LIGA, 2026));
        when(fixtureRepository.existsLiveOrUnapplied(eq(PREMIER_LEAGUE), any(), any(), any(), any())).thenReturn(true);
        givenPages(LA_LIGA, page(1, 1, someone(3L, LA_LIGA)));

        job(60).run();

        verify(rapidPlayersClient, never()).fetchLeaguePage(eq(PREMIER_LEAGUE), anyInt());
        verify(writer).completeLeague(LA_LIGA);
    }

    // ---- helpers ----

    private SeasonSeedJob job(int pagesPerRun) {
        return new SeasonSeedJob(true, pagesPerRun, 2026, 0, 0, progressRepository, writer, rapidPlayersClient,
                playerRepository, resolver, fixtureRepository);
    }

    private void done(Long leagueId) {
        progress.get(leagueId).complete(Instant.now());
    }

    // pages[i] is page i+1; null for pages the test never expects to be asked for
    private void givenPages(Long leagueId, PlayersApiResponse... pages) {
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] != null) lenient().when(rapidPlayersClient.fetchLeaguePage(leagueId, i + 1)).thenReturn(pages[i]);
        }
    }

    private PlayersApiResponse page(int current, int total, PlayerResponse... players) {
        return new PlayersApiResponse(Arrays.asList(players), total);
    }

    private PlayerResponse rapidPlayer(Long id, String name, PlayerStats... entries) {
        return new PlayerResponse(new PlayerInfo(id, name, null, null, null, null, null, null, null), List.of(entries));
    }

    // a player we have, with one league game
    private PlayerResponse someone(Long id, Long leagueId) {
        givenKnown(player(id, "fixture"));
        return rapidPlayer(id, "Player " + id, entry(ARSENAL, "Arsenal", leagueId, 1, "7.0", 0, 0));
    }

    private PlayerStats entry(Long teamId, String team, Long leagueId, Integer games, String rating, Integer goals,
                              Integer assists) {
        return new PlayerStats(teamId, team, leagueId, games, rating, goals, assists);
    }

    private void givenKnown(Player player) {
        known.add(player);
    }

    private Player player(Long id, String updatedBy) {
        return new Player(id, 1000 + id.intValue(), "Player " + id, null, "Arsenal", "Arsenal", updatedBy);
    }

    private IdentityResult flag(String reason) {
        IdentityResult result = mock(IdentityResult.class);
        when(result.getStatus()).thenReturn(IdentityResult.Status.FLAG);
        when(result.getReason()).thenReturn(reason);
        return result;
    }

    private IdentityResult unavailable() {
        IdentityResult result = mock(IdentityResult.class);
        when(result.getStatus()).thenReturn(IdentityResult.Status.UNAVAILABLE);
        return result;
    }

    private SeedPage writtenPage(Long leagueId, int page, int total) {
        ArgumentCaptor<SeedPage> written = ArgumentCaptor.forClass(SeedPage.class);
        verify(writer).applyPage(eq(leagueId), eq(page), eq(total), written.capture());
        return written.getValue();
    }
}
