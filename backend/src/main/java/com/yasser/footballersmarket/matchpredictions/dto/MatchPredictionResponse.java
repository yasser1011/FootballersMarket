package com.yasser.footballersmarket.matchpredictions.dto;

// one of the caller's own picks. winnerTeamId null = a predicted draw; awardedPoints is set once the
// fixture is settled (negative for a wrong pick)
public record MatchPredictionResponse(
        Long fixtureId,
        Long winnerTeamId,
        Integer homeScore,
        Integer awayScore,
        Integer awardedPoints,
        boolean settled
) {}
