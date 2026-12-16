package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.rapidapi.RapidPlayersClient;
import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;
import com.yasser.footballersmarket.scores365.dto.PlayerDetailsDto;
import com.yasser.footballersmarket.seed.SeasonSeedJob;
import com.yasser.footballersmarket.sofascore.dto.SearchPlayerEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// the pending player job's decisions: what it does with each identity result, which stats he starts
// from, and the run. who he is on 365 is PlayerIdentityResolverTest's; the writes are
// PendingPlayerWriterIntegrationTest's
@ExtendWith(MockitoExtension.class)
class PendingPlayerJobTest {
    private static final Long RAPID_ID = 19760L;
    private static final Long LEEDS = 63L;
    private static final Long PLACEHOLDER_ID = 4829105736L;

    @Mock
    private PendingPlayerRepository pendingPlayerRepository;
    @Mock
    private PlayerRepository playerRepository;
    @Mock
    private TeamRepository teamRepository;
    @Mock
    private PlayerIdentityResolver resolver;
    @Mock
    private PendingPlayerWriter writer;
    @Mock
    private TransferWindow transferWindow;          // outside the window unless a test says so
    @Mock
    private RapidPlayersClient rapidPlayersClient;
    @Mock
    private SeasonSeedJob seasonSeedJob;            // not running unless a test says so
    private PendingPlayerJob job;

    @BeforeEach
    void setUp() {
        job = new PendingPlayerJob(pendingPlayerRepository, playerRepository, teamRepository, resolver, writer,
                transferWindow, rapidPlayersClient, seasonSeedJob);
        lenient().when(teamRepository.findById(LEEDS)).thenReturn(Optional.of(new Team(LEEDS, "Leeds", null)));
        lenient().when(playerRepository.findById(any())).thenReturn(Optional.empty());
        // the player the resolver builds: just his id and the stats the job chose
        lenient().when(resolver.newPlayer(any(), any(), any(), any())).thenAnswer(call -> {
            Player player = new Player();
            player.setId(call.getArgument(0));
            player.setLeagueStats(call.getArgument(3));
            return player;
        });
    }

    // ---- what each identity result leads to ----

    @Test
    void shouldCreateHimWhenTheResolverFindsHim() {
        PendingPlayer pending = pending("J. Justin");
        givenFound("J. Justin", null);

        assertThat(job.process(pending)).isTrue();

        assertThat(createdPlayer(pending).getId()).isEqualTo(RAPID_ID);
        verify(writer, never()).createFromPlaceholder(any(), any(), any());
    }

    @Test
    void shouldReKeyThePlaceholderTheResolverFound() {
        PendingPlayer pending = queuedAfter(0, 0, 7.1);
        givenFound("J. Justin", PLACEHOLDER_ID);

        job.process(pending);

        ArgumentCaptor<Player> player = ArgumentCaptor.forClass(Player.class);
        verify(writer).createFromPlaceholder(eq(pending), player.capture(), eq(PLACEHOLDER_ID));
        // the match that queued him, not the placeholder's copy
        assertThat(player.getValue().getLeagueStats().getRating()).isEqualTo(7.1);
        verify(writer, never()).create(any(), any());
    }

    @Test
    void shouldFlagHimWithTheResolversReason() {
        PendingPlayer pending = pending("Gabriel");
        when(resolver.resolve(eq("Gabriel"), any())).thenReturn(IdentityResult.flag("ambiguous at Leeds: ..."));

        assertThat(job.process(pending)).isTrue();

        verify(writer).markFailed(pending, "ambiguous at Leeds: ...");
        verify(writer, never()).create(any(), any());
    }

    @Test
    void shouldFlagHimWhenHisClubIsNotInTheTeamTable() {
        PendingPlayer pending = pending(RAPID_ID, "J. Justin", 777L);
        when(teamRepository.findById(777L)).thenReturn(Optional.empty());

        job.process(pending);

        verify(writer).markFailed(pending, "unknown team 777");
        verify(resolver, never()).resolve(anyString(), any());
    }

    // ---- the winter transfer window ----

    // signed from Benfica in January: his Portugal league, cup and CL games and his Leeds debut all
    // go into his league row, the rating weighted by games
    @Test
    void shouldTakeHisWholeRapidSeasonInTheWinterWindow() {
        PendingPlayer pending = pending("J. Justin");
        givenFound("J. Justin", null);
        when(transferWindow.isWinterWindowNow()).thenReturn(true);
        when(rapidPlayersClient.fetchSeasonEntries(RAPID_ID)).thenReturn(List.of(
                new PlayerStats("Benfica", 18, "Defender", "7.4", 5, 2),
                new PlayerStats("Benfica", 6, "Defender", "7.0", 1, null),
                new PlayerStats("Benfica", 0, "Defender", null, null, null),     // a cup squad he never played in
                new PlayerStats("Leeds", 1, "Defender", "6.5", 0, 0)));

        job.process(pending);

        PlayerLeagueStats stats = createdPlayer(pending).getLeagueStats();
        assertThat(stats.getTotalNumOfGames()).isEqualTo(25);
        assertThat(stats.getGoals()).isEqualTo(6);
        assertThat(stats.getAssists()).isEqualTo(2);
        assertThat(stats.getRating()).isCloseTo((18 * 7.4 + 6 * 7.0 + 6.5) / 25, within(1e-9));
    }

    @Test
    void shouldStartFromTheMatchThatQueuedHimWhenRapidShowsNoGameYet() {
        PendingPlayer pending = queuedAfter(1, 0, 6.5);
        givenFound("J. Justin", null);
        when(transferWindow.isWinterWindowNow()).thenReturn(true);
        when(rapidPlayersClient.fetchSeasonEntries(RAPID_ID)).thenReturn(List.of());

        job.process(pending);

        PlayerLeagueStats stats = createdPlayer(pending).getLeagueStats();
        assertThat(stats.getTotalNumOfGames()).isEqualTo(1);
        assertThat(stats.getGoals()).isEqualTo(1);
        assertThat(stats.getRating()).isEqualTo(6.5);
    }

    @Test
    void shouldStopTheRunWithoutFlaggingWhenRapidIsDownInTheWinterWindow() {
        PendingPlayer pending = pending("J. Justin");
        givenFound("J. Justin", null);
        when(transferWindow.isWinterWindowNow()).thenReturn(true);
        when(rapidPlayersClient.fetchSeasonEntries(RAPID_ID)).thenReturn(null);

        assertThat(job.process(pending)).isFalse();

        verify(writer, never()).create(any(), any());
        verify(writer, never()).markFailed(any(), any());
    }

    // ---- outside the window ----

    // his first game with us: the match that queued him is his base
    @Test
    void shouldStartFromTheMatchThatQueuedHimOutsideTheWindow() {
        PendingPlayer pending = queuedAfter(0, 1, 7.3);
        givenFound("J. Justin", null);

        job.process(pending);

        PlayerLeagueStats stats = createdPlayer(pending).getLeagueStats();
        assertThat(stats.getTotalNumOfGames()).isEqualTo(1);
        assertThat(stats.getAssists()).isEqualTo(1);
        assertThat(stats.getRating()).isEqualTo(7.3);
        verifyNoInteractions(rapidPlayersClient);
    }

    // ---- he exists already ----

    @Test
    void shouldDropHimFromTheQueueWhenHeExistsAlready() {
        PendingPlayer pending = pending("J. Justin");
        when(playerRepository.findById(RAPID_ID)).thenReturn(Optional.of(
                new Player(RAPID_ID, 41001, "James Justin", null, "Leeds", "Leeds United", "fixture")));

        job.process(pending);

        verify(writer).dropAlreadyKnown(pending);
        verifyNoInteractions(resolver);
    }

    // should not happen: a real row with no 365 id, a person fills it
    @Test
    void shouldFlagAnExistingPlayerWithNoExternalId() {
        PendingPlayer pending = pending("J. Justin");
        when(playerRepository.findById(RAPID_ID)).thenReturn(Optional.of(
                new Player(RAPID_ID, null, "James Justin", null, "Leeds", "Leeds United", "fixture")));

        job.process(pending);

        verify(writer).markFailed(pending, "player 19760 exists with no 365 id");
        verify(writer, never()).dropAlreadyKnown(any());
        verifyNoInteractions(resolver);
    }

    // ---- the run ----

    @Test
    void shouldWaitWhileTheSeasonSeedRuns() {
        when(seasonSeedJob.isRunning()).thenReturn(true);

        job.run();

        verifyNoInteractions(pendingPlayerRepository, resolver, writer);
    }

    @Test
    void shouldStopTheRunWithoutFlaggingAnyoneWhen365SearchIsDown() {
        PendingPlayer first = pending("J. Justin");
        PendingPlayer second = pending(2L, "B. Mbeumo", LEEDS);
        when(pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc()).thenReturn(List.of(first, second));
        when(resolver.resolve(eq("J. Justin"), any())).thenReturn(IdentityResult.unavailable());

        job.run();

        verify(writer, never()).markFailed(any(), any());
        verify(resolver, never()).resolve(eq("B. Mbeumo"), any());
    }

    @Test
    void shouldFlagAnUnexpectedErrorAndCarryOnWithTheNextPlayer() {
        PendingPlayer first = pending("J. Justin");
        PendingPlayer second = pending(2L, "B. Mbeumo", LEEDS);
        when(pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc()).thenReturn(List.of(first, second));
        when(resolver.resolve(eq("J. Justin"), any())).thenThrow(new IllegalStateException("boom"));
        givenFound("B. Mbeumo", null);

        job.run();

        verify(writer).markFailed(first, "error: boom");
        verify(writer).create(eq(second), any());
    }

    // ---- helpers ----

    // queued after a goalless 6.5 match
    private PendingPlayer pending(String lineupName) {
        return pending(RAPID_ID, lineupName, LEEDS);
    }

    private PendingPlayer pending(Long id, String lineupName, Long teamId) {
        return new PendingPlayer(id, lineupName, teamId, 1L, Instant.now(), 0, 0, 1, 6.5);
    }

    private PendingPlayer queuedAfter(int goals, int assists, double rating) {
        return new PendingPlayer(RAPID_ID, "J. Justin", LEEDS, 1L, Instant.now(), goals, assists, 1, rating);
    }

    private void givenFound(String lineupName, Long placeholderId) {
        IdentityResult found = IdentityResult.found(
                new SearchPlayerEntity(41001, "James Justin", "Leeds United", 5, null, null),
                mock(PlayerDetailsDto.class), placeholderId);
        when(resolver.resolve(eq(lineupName), any())).thenReturn(found);
    }

    private Player createdPlayer(PendingPlayer pending) {
        ArgumentCaptor<Player> player = ArgumentCaptor.forClass(Player.class);
        verify(writer).create(eq(pending), player.capture());
        return player.getValue();
    }
}
