package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.scores365.ScoresService;
import com.yasser.footballersmarket.scores365.dto.PlayerDetailsDto;
import com.yasser.footballersmarket.sofascore.dto.SearchPlayerEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// the pending player job's decisions, per player case: which 365 result is him, when he is flagged
// instead, and which write he gets (the writes themselves are PendingPlayerWriterIntegrationTest's)
@ExtendWith(MockitoExtension.class)
class PendingPlayerJobTest {
    private static final Long RAPID_ID = 19760L;
    private static final Long LEEDS = 63L;
    private static final Integer EXTERNAL_ID = 41001;

    @Mock
    private PendingPlayerRepository pendingPlayerRepository;
    @Mock
    private PlayerRepository playerRepository;
    @Mock
    private TeamRepository teamRepository;
    @Mock
    private ScoresService scoresService;
    @Mock
    private PendingPlayerWriter writer;

    private PendingPlayerJob job;

    @BeforeEach
    void setUp() {
        job = new PendingPlayerJob(pendingPlayerRepository, playerRepository, teamRepository, scoresService, writer);
        lenient().when(teamRepository.findById(LEEDS)).thenReturn(Optional.of(new Team(LEEDS, "Leeds", null)));
        lenient().when(playerRepository.findById(any())).thenReturn(Optional.empty());
    }

    // ---- which 365 result is him ----

    @Test
    void shouldTakeTheResultAtHisClubEvenWhenItIsNotTheFirst() {
        PendingPlayer pending = pending("J. Justin");
        // the real search for "Justin": a namesake at another club comes first
        givenSearch("J. Justin", result(99, "Justin Kluivert", "Bournemouth"), result(EXTERNAL_ID, "James Justin", "Leeds United"));
        givenDetails(EXTERNAL_ID, 7.1);

        job.process(pending);

        Player created = createdPlayer(pending);
        assertThat(created.getSofascoreId()).isEqualTo(EXTERNAL_ID);
        assertThat(created.getName()).isEqualTo("James Justin");
    }

    @Test
    void shouldFlagHimWhenNoResultIsAtHisClub() {
        PendingPlayer pending = pending("Rodri");
        givenSearch("Rodri", result(1, "James Rodriguez", "Atletico Nacional"), result(2, "Rodrygo", "Real Madrid"));

        job.process(pending);

        verify(writer).markFailed(eq(pending), contains("no 365 match at Leeds: James Rodriguez @ Atletico Nacional | Rodrygo @ Real Madrid"));
        verify(writer, never()).create(any(), any());
    }

    @Test
    void shouldFlagHimWhenTwoResultsAreAtHisClub() {
        // "Gabriel" at Arsenal is two people: guessing would create the wrong one
        PendingPlayer pending = pending("Gabriel");
        givenSearch("Gabriel", result(1, "Gabriel Magalhaes", "Leeds United"), result(2, "Gabriel Martinelli", "Leeds"));

        job.process(pending);

        verify(writer).markFailed(eq(pending), contains("ambiguous at Leeds: Gabriel Magalhaes @ Leeds United | Gabriel Martinelli @ Leeds"));
        verify(scoresService, never()).fetchPlayerEntityFromExternalService(any());
    }

    @Test
    void shouldFlagHimWhen365HasNoDetailsForTheMatch() {
        PendingPlayer pending = pending("J. Justin");
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));

        job.process(pending);

        verify(writer).markFailed(eq(pending), contains("365 details unavailable"));
    }

    @Test
    void shouldFlagHimWhenHisClubIsNotInTheTeamTable() {
        PendingPlayer pending = new PendingPlayer(RAPID_ID, "J. Justin", 777L, 1L, Instant.now());
        when(teamRepository.findById(777L)).thenReturn(Optional.empty());

        job.process(pending);

        verify(writer).markFailed(pending, "unknown team 777");
        verify(scoresService, never()).searchByPlayerName(anyString());
    }

    // ---- the player he becomes ----

    @Test
    void shouldCreateAFixturePlayerFrom365sCurrentData() {
        PendingPlayer pending = pending("J. Justin");
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));
        givenDetails(EXTERNAL_ID, 7.1);
        when(scoresService.playerPhotoUrl(EXTERNAL_ID)).thenReturn("photo");
        when(scoresService.clubPhotoUrl(5)).thenReturn("badge");

        job.process(pending);

        Player created = createdPlayer(pending);
        assertThat(created.getId()).isEqualTo(RAPID_ID);          // the id our fixtures know him by
        assertThat(created.getUpdatedBy()).isEqualTo("fixture");
        assertThat(created.getTeamId()).isEqualTo(LEEDS);
        assertThat(created.getMissedMatches()).isZero();
        assertThat(created.getRapidApiClub()).isEqualTo("Leeds");
        assertThat(created.getSofascoreClub()).isEqualTo("Leeds United");
        assertThat(created.getDateOfBirth()).isEqualTo(LocalDate.of(1998, 2, 23));
        assertThat(created.getNationality()).isEqualTo("England");
        assertThat(created.getPosition()).isEqualTo("Defender");
        assertThat(created.getPhotoUrl()).isEqualTo("photo");
        assertThat(created.getClubPhotoUrl()).isEqualTo("badge");
        assertThat(created.getLeagueStats().getRating()).isEqualTo(7.1);
        assertThat(created.getLeagueStats().getPlayer()).isSameAs(created);
    }

    @Test
    void shouldCreateHimWithoutLeagueStatsWhen365HasNone() {
        PendingPlayer pending = pending("J. Justin");
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));
        PlayerDetailsDto details = details();
        when(details.getLeagueStats()).thenReturn(null);
        when(scoresService.fetchPlayerEntityFromExternalService(EXTERNAL_ID)).thenReturn(details);

        job.process(pending);

        assertThat(createdPlayer(pending).getLeagueStats()).isNull();
    }

    @Test
    void shouldReKeyAPlaceholderSomeoneBoughtFromSearch() {
        PendingPlayer pending = pending("J. Justin");
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));
        givenDetails(EXTERNAL_ID, 7.1);
        Player placeholder = new Player(4829105736L, EXTERNAL_ID, "James Justin", null, "", "Leeds United", "sofascore_buy");
        when(playerRepository.findFirstBySofascoreId(EXTERNAL_ID)).thenReturn(placeholder);

        job.process(pending);

        ArgumentCaptor<Player> player = ArgumentCaptor.forClass(Player.class);
        verify(writer).createFromPlaceholder(eq(pending), player.capture(), eq(4829105736L));
        // 365's current stats, not the placeholder's copy
        assertThat(player.getValue().getLeagueStats().getRating()).isEqualTo(7.1);
        verify(writer, never()).create(any(), any());
    }

    @Test
    void shouldFlagHimWhenARealPlayerAlreadyHasThat365Id() {
        PendingPlayer pending = pending("J. Justin");
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));
        when(playerRepository.findFirstBySofascoreId(EXTERNAL_ID))
                .thenReturn(new Player(555L, EXTERNAL_ID, "James Justin", null, "Leeds", "Leeds United", "fixture"));

        job.process(pending);

        verify(writer).markFailed(pending, "365 id 41001 already belongs to player 555");
    }

    // ---- he exists already ----

    @Test
    void shouldDropHimFromTheQueueWhenHeExistsAlready() {
        PendingPlayer pending = pending("J. Justin");
        when(playerRepository.findById(RAPID_ID)).thenReturn(Optional.of(
                new Player(RAPID_ID, EXTERNAL_ID, "James Justin", null, "Leeds", "Leeds United", "fixture")));

        job.process(pending);

        verify(writer).dropAlreadyKnown(pending);
        verify(scoresService, never()).searchByPlayerName(anyString());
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
        verifyNoInteractions(scoresService);
    }

    // ---- the run ----

    @Test
    void shouldStopTheRunWithoutFlaggingAnyoneWhen365SearchIsDown() {
        PendingPlayer first = pending("J. Justin");
        PendingPlayer second = new PendingPlayer(2L, "B. Mbeumo", LEEDS, 1L, Instant.now());
        when(pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc()).thenReturn(List.of(first, second));
        when(scoresService.searchByPlayerName("J. Justin")).thenReturn(null);

        job.run();

        verify(writer, never()).markFailed(any(), any());
        verify(scoresService, never()).searchByPlayerName("B. Mbeumo");
    }

    @Test
    void shouldFlagAnUnexpectedErrorAndCarryOnWithTheNextPlayer() {
        PendingPlayer first = pending("J. Justin");
        PendingPlayer second = new PendingPlayer(2L, "B. Mbeumo", LEEDS, 1L, Instant.now());
        when(pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc()).thenReturn(List.of(first, second));
        when(scoresService.searchByPlayerName("J. Justin")).thenThrow(new IllegalStateException("boom"));
        givenSearch("B. Mbeumo", result(EXTERNAL_ID, "Bryan Mbeumo", "Leeds United"));
        givenDetails(EXTERNAL_ID, 7.4);

        job.run();

        verify(writer).markFailed(first, "error: boom");
        verify(writer).create(eq(second), any());
    }

    // ---- helpers ----

    private PendingPlayer pending(String lineupName) {
        return new PendingPlayer(RAPID_ID, lineupName, LEEDS, 1L, Instant.now());
    }

    private SearchPlayerEntity result(Integer id, String name, String club) {
        return new SearchPlayerEntity(id, name, club, 5, null, null);
    }

    private void givenSearch(String lineupName, SearchPlayerEntity... results) {
        when(scoresService.searchByPlayerName(lineupName)).thenReturn(List.of(results));
    }

    private void givenDetails(Integer externalId, double rating) {
        PlayerDetailsDto details = details();
        com.yasser.footballersmarket.scores365.dto.PlayerLeagueStats external =
                mock(com.yasser.footballersmarket.scores365.dto.PlayerLeagueStats.class);
        when(details.getLeagueStats()).thenReturn(external);
        when(scoresService.createLeagueStatsDto(external)).thenReturn(new PlayerLeagueStats(1, 0, 9, rating));
        when(scoresService.fetchPlayerEntityFromExternalService(externalId)).thenReturn(details);
    }

    private PlayerDetailsDto details() {
        PlayerDetailsDto details = mock(PlayerDetailsDto.class);
        lenient().when(details.getName()).thenReturn(null);   // falls back to the search result's full name
        lenient().when(details.getDateOfBirth()).thenReturn(LocalDate.of(1998, 2, 23));
        lenient().when(details.getNationality()).thenReturn("England");
        lenient().when(details.getPosition()).thenReturn("Defender");
        return details;
    }

    private Player createdPlayer(PendingPlayer pending) {
        ArgumentCaptor<Player> player = ArgumentCaptor.forClass(Player.class);
        verify(writer).create(eq(pending), player.capture());
        return player.getValue();
    }
}
