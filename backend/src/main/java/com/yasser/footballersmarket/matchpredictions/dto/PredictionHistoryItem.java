package com.yasser.footballersmarket.matchpredictions.dto;

import java.time.Instant;

// a settled pick next to the match's real result, for a user's public history
public record PredictionHistoryItem(
        Long fixtureId,
        Long leagueId,
        String round,
        Instant date,
        ClubFixtureResponse.TeamInfo home,
        ClubFixtureResponse.TeamInfo away,
        Integer homeGoals,
        Integer awayGoals,
        Long winnerTeamId,
        Long predictedWinnerTeamId,
        Integer predictedHomeScore,
        Integer predictedAwayScore,
        Integer awardedPoints
) {}
