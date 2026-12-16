package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SeasonTotalsTest {
    private static final Long PREMIER_LEAGUE = 39L;
    private static final Long FA_CUP = 45L;
    private static final Long CHAMPIONS_LEAGUE = 2L;

    // loaned mid-season inside the league: both clubs' league games count, the cups do not
    @Test
    void shouldSumOnlyThatLeaguesEntriesAcrossClubs() {
        PlayerLeagueStats totals = SeasonTotals.of(List.of(
                entry(PREMIER_LEAGUE, 10, "7.0", 2, 1),
                entry(PREMIER_LEAGUE, 5, "6.4", 0, 1),
                entry(FA_CUP, 2, "8.0", 3, 0),
                entry(CHAMPIONS_LEAGUE, 4, "7.5", 1, 0)), PREMIER_LEAGUE);

        assertThat(totals.getTotalNumOfGames()).isEqualTo(15);
        assertThat(totals.getGoals()).isEqualTo(2);
        assertThat(totals.getAssists()).isEqualTo(2);
        assertThat(totals.getRating()).isCloseTo((10 * 7.0 + 5 * 6.4) / 15, within(1e-9));
    }

    @Test
    void shouldSumEveryEntryWhenNoLeagueIsGiven() {
        PlayerLeagueStats totals = SeasonTotals.of(List.of(
                entry(PREMIER_LEAGUE, 10, "7.0", 2, 1),
                entry(FA_CUP, 2, "8.0", 3, 0)));

        assertThat(totals.getTotalNumOfGames()).isEqualTo(12);
        assertThat(totals.getGoals()).isEqualTo(5);
        assertThat(totals.getRating()).isCloseTo((10 * 7.0 + 2 * 8.0) / 12, within(1e-9));
    }

    // named in the squad, never played: no game, so nothing to start him from
    @Test
    void shouldBeNullWhenHeHasNoGameInThatLeague() {
        assertThat(SeasonTotals.of(List.of(
                entry(PREMIER_LEAGUE, 0, null, null, null),
                entry(FA_CUP, 3, "7.0", 1, 0)), PREMIER_LEAGUE)).isNull();
    }

    // games the api did not rate still count as games, but not towards the rating
    @Test
    void shouldWeightTheRatingOnlyByRatedGames() {
        PlayerLeagueStats totals = SeasonTotals.of(List.of(
                entry(PREMIER_LEAGUE, 4, "7.0", 0, 0),
                entry(PREMIER_LEAGUE, 2, null, 1, 0)), PREMIER_LEAGUE);

        assertThat(totals.getTotalNumOfGames()).isEqualTo(6);
        assertThat(totals.getRating()).isEqualTo(7.0);
    }

    private PlayerStats entry(Long leagueId, Integer games, String rating, Integer goals, Integer assists) {
        return new PlayerStats(63L, "Leeds", leagueId, games, rating, goals, assists);
    }
}
