package com.yasser.footballersmarket.fixture;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.yasser.footballersmarket.fixture.dto.FixtureResponseDto;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// the dto is read straight from api json, so these pin the shapes the api really sends
class FixtureResponseDtoTest {

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .build();

    @Test
    void shouldReadMinutesRatingAndTeamOfEachPlayersBlock() throws Exception {
        String json = """
                {"errors": [], "response": [{
                  "fixture": {"id": 99, "status": {"short": "FT"}},
                  "players": [{
                    "team": {"id": 42, "name": "Arsenal"},
                    "players": [
                      {"player": {"id": 1, "name": "Saka"},
                       "statistics": [{"games": {"minutes": 90, "rating": "7.9"}, "goals": {"total": 1, "assists": 0}}]},
                      {"player": {"id": 2, "name": "Sub"},
                       "statistics": [{"games": {"minutes": 0, "rating": "0"}, "goals": {"total": null, "assists": null}}]}
                    ]}]
                }]}
                """;

        FixtureResponseDto dto = objectMapper.readValue(json, FixtureResponseDto.class);

        FixtureResponseDto.Response.TeamPlayers block = dto.response()[0].players().get(0);
        assertThat(block.team().id()).isEqualTo(42L);
        assertThat(block.players()).hasSize(2);
        assertThat(block.players().get(0).statistics().get(0).games().minutes()).isEqualTo(90);
        assertThat(block.players().get(0).statistics().get(0).games().rating()).isEqualTo("7.9");
        assertThat(block.players().get(1).statistics().get(0).games().minutes()).isZero();
    }

    // a real response, trimmed to ten players: Leeds 1-1 Manchester United, 18 Oct 2026
    @Test
    void shouldReadARealFixtureResponsesPlayers() throws Exception {
        FixtureResponseDto dto;
        try (var json = getClass().getResourceAsStream("/fixture/fixture_players_1557432.json")) {
            dto = objectMapper.readValue(json, FixtureResponseDto.class);
        }

        var leeds = dto.response()[0].players().get(0);
        var manUnited = dto.response()[0].players().get(1);
        assertThat(leeds.team().id()).isEqualTo(63L);
        // both name shapes come in one match: the pending player job searches 365 with either
        assertThat(manUnited.players()).extracting(entry -> entry.player().name())
                .contains("M. de Ligt", "Bruno Fernandes", "Lisandro Martínez");

        // an unused sub: 0 minutes and rating "0" -- and substitute is false, like everyone's, so
        // minutes is the only way to tell he did not play
        var aaronson = leeds.players().get(1).statistics().get(0).games();
        assertThat(aaronson.minutes()).isZero();
        assertThat(FixtureApiMapping.appeared(aaronson)).isFalse();
        // on for the last 9 minutes: he played
        var longstaff = leeds.players().get(2).statistics().get(0).games();
        assertThat(FixtureApiMapping.appeared(longstaff)).isTrue();
        assertThat(FixtureApiMapping.matchRating(longstaff)).isEqualTo(6.24);
    }

    @Test
    void shouldSeeNoErrorsWhenTheApiSendsAnEmptyArray() throws Exception {
        FixtureResponseDto dto = objectMapper.readValue("{\"errors\": [], \"response\": []}", FixtureResponseDto.class);

        assertThat(dto.errors().size()).isZero();
    }

    @Test
    void shouldSeeErrorsWhenTheApiSendsAnObject() throws Exception {
        // the api rejects a bad request with HTTP 200 and an object of messages
        FixtureResponseDto dto = objectMapper.readValue(
                "{\"errors\": {\"ids\": \"too many ids\"}, \"response\": []}", FixtureResponseDto.class);

        assertThat(dto.errors().size()).isPositive();
    }

    // the api html-escapes names; the pending job searches 365 with this one
    @Test
    void shouldUnescapeAPlayersName() throws Exception {
        String json = """
                {"errors": [], "response": [{
                  "fixture": {"id": 99, "status": {"short": "FT"}},
                  "players": [{"team": {"id": 57, "name": "Ipswich"},
                    "players": [{"player": {"id": 17597, "name": "D. O&apos;Shea"}, "statistics": []}]}]
                }]}
                """;

        FixtureResponseDto dto = objectMapper.readValue(json, FixtureResponseDto.class);

        assertThat(dto.response()[0].players().get(0).players().get(0).player().name()).isEqualTo("D. O'Shea");
    }
}
