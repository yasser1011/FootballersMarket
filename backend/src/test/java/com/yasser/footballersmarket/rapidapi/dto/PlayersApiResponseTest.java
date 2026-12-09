package com.yasser.footballersmarket.rapidapi.dto;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// a rejected request comes back 200 with an empty response: without the errors block it would read
// as "no games this season"
class PlayersApiResponseTest {

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .build();

    @Test
    void shouldReadOnePlayersSeasonEntries() throws Exception {
        PlayersApiResponse dto = objectMapper.readValue("""
                {"errors": [], "paging": {"current": 1, "total": 1}, "response": [{
                  "player": {"id": 19760, "name": "J. Justin"},
                  "statistics": [
                    {"team": {"id": 211, "name": "Benfica"}, "league": {"id": 94, "name": "Primeira Liga"},
                     "games": {"appearences": 18, "position": "Defender", "rating": "7.4"},
                     "goals": {"total": 5, "assists": 2}},
                    {"team": {"id": 63, "name": "Leeds"}, "league": {"id": 39, "name": "Premier League"},
                     "games": {"appearences": 1, "position": "Defender", "rating": "6.5"},
                     "goals": {"total": 0, "assists": null}}
                  ]}]}
                """, PlayersApiResponse.class);

        assertThat(dto.hasErrors()).isFalse();
        assertThat(dto.getResponse().get(0).getStatistics())
                .extracting(PlayerStats::getTeamId, PlayerStats::getTeam, PlayerStats::getLeagueId,
                        PlayerStats::getNumOfGames, PlayerStats::getRating)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(211L, "Benfica", 94L, 18, "7.4"),
                        org.assertj.core.groups.Tuple.tuple(63L, "Leeds", 39L, 1, "6.5"));
    }

    // the api html-escapes names: "O&apos;Shea" would find nobody on 365
    @Test
    void shouldUnescapeThePlayersNames() throws Exception {
        PlayersApiResponse dto = objectMapper.readValue("""
                {"errors": [], "paging": {"current": 1, "total": 1}, "response": [{
                  "player": {"id": 17597, "name": "D. O&apos;Shea", "firstname": "Dara",
                             "lastname": "O&apos;Shea"},
                  "statistics": []}]}
                """, PlayersApiResponse.class);

        PlayerInfo player = dto.getResponse().get(0).getPlayer();
        assertThat(player.getName()).isEqualTo("D. O'Shea");
        assertThat(player.getLastname()).isEqualTo("O'Shea");
        assertThat(player.getFirstname()).isEqualTo("Dara");
    }

    // a league's players, a page at a time: the seed resumes from the page it reached
    @Test
    void shouldReadThePaging() throws Exception {
        PlayersApiResponse dto = objectMapper.readValue(
                "{\"errors\": [], \"paging\": {\"current\": 3, \"total\": 32}, \"response\": []}",
                PlayersApiResponse.class);

        assertThat(dto.getCurrentPage()).isEqualTo(3);
        assertThat(dto.getTotalNoOfPages()).isEqualTo(32);
    }

    @Test
    void shouldSeeErrorsWhenTheApiRejectsTheRequest() throws Exception {
        PlayersApiResponse dto = objectMapper.readValue(
                "{\"errors\": {\"requests\": \"You have reached the request limit for the day\"}, \"response\": []}",
                PlayersApiResponse.class);

        assertThat(dto.hasErrors()).isTrue();
    }
}
