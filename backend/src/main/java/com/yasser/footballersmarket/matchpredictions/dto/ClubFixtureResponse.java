package com.yasser.footballersmarket.matchpredictions.dto;

import java.time.Instant;

// a predictable (important) club fixture as the prediction card shows it. position is the league
// table place frozen at discovery: null for the champions league, which has no table of ours
public record ClubFixtureResponse(
        Long id,
        Instant date,
        Long leagueId,
        String round,
        String status,
        TeamInfo home,
        TeamInfo away,
        Integer homeGoals,
        Integer awayGoals,
        Long winnerTeamId
) {
    public record TeamInfo(Long id, String name, String logoUrl, Integer position) {}
}
