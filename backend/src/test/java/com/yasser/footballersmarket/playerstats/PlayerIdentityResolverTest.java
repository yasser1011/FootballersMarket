package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.scores365.ScoresService;
import com.yasser.footballersmarket.scores365.dto.PlayerDetailsDto;
import com.yasser.footballersmarket.sofascore.dto.SearchPlayerEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// which 365 result a rapid player is, or why a person has to decide
@ExtendWith(MockitoExtension.class)
class PlayerIdentityResolverTest {
    private static final Long RAPID_ID = 19760L;
    private static final Team LEEDS = new Team(63L, "Leeds", null);
    private static final Integer EXTERNAL_ID = 41001;

    @Mock
    private PlayerRepository playerRepository;
    @Mock
    private ScoresService scoresService;
    private PlayerIdentityResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new PlayerIdentityResolver(playerRepository, scoresService);
    }

    // ---- which 365 result is him ----

    @Test
    void shouldTakeTheResultAtHisClubEvenWhenItIsNotTheFirst() {
        // the real search for "Justin": a namesake at another club comes first
        givenSearch("J. Justin", result(99, "Justin Kluivert", "Bournemouth"), result(EXTERNAL_ID, "James Justin", "Leeds United"));
        PlayerDetailsDto details = givenDetails(EXTERNAL_ID);

        IdentityResult identity = resolver.resolve("J. Justin", LEEDS);

        assertThat(identity.getStatus()).isEqualTo(IdentityResult.Status.FOUND);
        assertThat(identity.getMatch().getId()).isEqualTo(EXTERNAL_ID);
        assertThat(identity.getDetails()).isSameAs(details);
        assertThat(identity.getPlaceholderId()).isNull();
    }

    @Test
    void shouldFlagHimWhenNoResultIsAtHisClub() {
        givenSearch("Rodri", result(1, "James Rodriguez", "Atletico Nacional"), result(2, "Rodrygo", "Real Madrid"));

        IdentityResult identity = resolver.resolve("Rodri", LEEDS);

        assertFlagged(identity, "no 365 match at Leeds: James Rodriguez @ Atletico Nacional | Rodrygo @ Real Madrid");
    }

    @Test
    void shouldFlagHimWhenTheSearchFindsNobody() {
        givenSearch("Rodri");

        assertFlagged(resolver.resolve("Rodri", LEEDS), "no 365 match at Leeds: no results");
    }

    @Test
    void shouldFlagHimWhenTwoResultsAreAtHisClub() {
        // "Gabriel" at Arsenal is two people: guessing would create the wrong one
        givenSearch("Gabriel", result(1, "Gabriel Magalhaes", "Leeds United"), result(2, "Gabriel Martinelli", "Leeds"));

        IdentityResult identity = resolver.resolve("Gabriel", LEEDS);

        assertFlagged(identity, "ambiguous at Leeds: Gabriel Magalhaes @ Leeds United | Gabriel Martinelli @ Leeds");
        verify(scoresService, never()).fetchPlayerEntityFromExternalService(any());
    }

    @Test
    void shouldFlagHimWhen365HasNoDetailsForTheMatch() {
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));

        assertFlagged(resolver.resolve("J. Justin", LEEDS), "365 details unavailable for 41001");
    }

    @Test
    void shouldBeUnavailableWhen365SearchIsDown() {
        when(scoresService.searchByPlayerName("J. Justin")).thenReturn(null);

        assertThat(resolver.resolve("J. Justin", LEEDS).getStatus()).isEqualTo(IdentityResult.Status.UNAVAILABLE);
    }

    // ---- his 365 id in our db ----

    @Test
    void shouldFindThePlaceholderSomeoneBoughtFromSearch() {
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));
        givenDetails(EXTERNAL_ID);
        when(playerRepository.findFirstBySofascoreId(EXTERNAL_ID))
                .thenReturn(new Player(4829105736L, EXTERNAL_ID, "James Justin", null, "", "Leeds United", "sofascore_buy"));

        IdentityResult identity = resolver.resolve("J. Justin", LEEDS);

        assertThat(identity.getStatus()).isEqualTo(IdentityResult.Status.FOUND);
        assertThat(identity.getPlaceholderId()).isEqualTo(4829105736L);
    }

    @Test
    void shouldFlagHimWhenARealPlayerAlreadyHasThat365Id() {
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));
        when(playerRepository.findFirstBySofascoreId(EXTERNAL_ID))
                .thenReturn(new Player(555L, EXTERNAL_ID, "James Justin", null, "Leeds", "Leeds United", "fixture"));

        assertFlagged(resolver.resolve("J. Justin", LEEDS), "365 id 41001 already belongs to player 555");
    }

    // ---- the player he becomes ----

    @Test
    void shouldBuildAFixturePlayerFrom365sDetails() {
        givenSearch("J. Justin", result(EXTERNAL_ID, "James Justin", "Leeds United"));
        givenDetails(EXTERNAL_ID);
        when(scoresService.playerPhotoUrl(EXTERNAL_ID)).thenReturn("photo");
        when(scoresService.clubPhotoUrl(5)).thenReturn("badge");
        PlayerLeagueStats stats = new PlayerLeagueStats(1, 0, 1, 7.2);

        Player created = resolver.newPlayer(RAPID_ID, LEEDS, resolver.resolve("J. Justin", LEEDS), stats);

        assertThat(created.getId()).isEqualTo(RAPID_ID);          // the id our fixtures know him by
        assertThat(created.getSofascoreId()).isEqualTo(EXTERNAL_ID);
        assertThat(created.getName()).isEqualTo("James Justin");   // 365 gave no name: the search result's
        assertThat(created.getUpdatedBy()).isEqualTo("fixture");
        assertThat(created.getTeamId()).isEqualTo(63L);
        assertThat(created.getMissedMatches()).isZero();
        assertThat(created.getRapidApiClub()).isEqualTo("Leeds");
        assertThat(created.getSofascoreClub()).isEqualTo("Leeds United");
        assertThat(created.getDateOfBirth()).isEqualTo(LocalDate.of(1998, 2, 23));
        assertThat(created.getNationality()).isEqualTo("England");
        assertThat(created.getPosition()).isEqualTo("Defender");
        assertThat(created.getPhotoUrl()).isEqualTo("photo");
        assertThat(created.getClubPhotoUrl()).isEqualTo("badge");
        assertThat(created.getLeagueStats()).isSameAs(stats);
        assertThat(created.getLeagueStats().getPlayer()).isSameAs(created);
    }

    // ---- helpers ----

    private void assertFlagged(IdentityResult identity, String reason) {
        assertThat(identity.getStatus()).isEqualTo(IdentityResult.Status.FLAG);
        assertThat(identity.getReason()).isEqualTo(reason);
    }

    private SearchPlayerEntity result(Integer id, String name, String club) {
        return new SearchPlayerEntity(id, name, club, 5, null, null);
    }

    private void givenSearch(String name, SearchPlayerEntity... results) {
        when(scoresService.searchByPlayerName(name)).thenReturn(List.of(results));
    }

    private PlayerDetailsDto givenDetails(Integer externalId) {
        PlayerDetailsDto details = mock(PlayerDetailsDto.class);
        lenient().when(details.getName()).thenReturn(null);
        lenient().when(details.getDateOfBirth()).thenReturn(LocalDate.of(1998, 2, 23));
        lenient().when(details.getNationality()).thenReturn("England");
        lenient().when(details.getPosition()).thenReturn("Defender");
        when(scoresService.fetchPlayerEntityFromExternalService(externalId)).thenReturn(details);
        return details;
    }
}
