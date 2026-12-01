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
                    {"team": {"id": 211, "name": "Benfica"}, "games": {"appearences": 18, "position": "Defender", "rating": "7.4"},
                     "goals": {"total": 5, "assists": 2}},
                    {"team": {"id": 63, "name": "Leeds"}, "games": {"appearences": 1, "position": "Defender", "rating": "6.5"},
                     "goals": {"total": 0, "assists": null}}
                  ]}]}
                """, PlayersApiResponse.class);

        assertThat(dto.hasErrors()).isFalse();
        assertThat(dto.getResponse().get(0).getStatistics())
                .extracting(PlayerStats::getTeam, PlayerStats::getNumOfGames, PlayerStats::getRating)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Benfica", 18, "7.4"),
                        org.assertj.core.groups.Tuple.tuple("Leeds", 1, "6.5"));
    }

    @Test
    void shouldSeeErrorsWhenTheApiRejectsTheRequest() throws Exception {
        PlayersApiResponse dto = objectMapper.readValue(
                "{\"errors\": {\"requests\": \"You have reached the request limit for the day\"}, \"response\": []}",
                PlayersApiResponse.class);

        assertThat(dto.hasErrors()).isTrue();
    }
}
