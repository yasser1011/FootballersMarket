package com.yasser.footballersmarket.userprofile;

import com.yasser.footballersmarket.matchpredictions.dto.PredictionHistoryItem;
import com.yasser.footballersmarket.worldcup.dto.UserPredictionHistoryItem;

// one settled pick in a user's history, club or world cup: kind says which, and only that item is
// set. the two keep their own shapes, the ones the club and world cup history already used
public record PredictionHistoryEntry(String kind, PredictionHistoryItem club, UserPredictionHistoryItem worldCup) {
    public static final String CLUB = "club";
    public static final String WORLD_CUP = "worldCup";

    public static PredictionHistoryEntry club(PredictionHistoryItem item) {
        return new PredictionHistoryEntry(CLUB, item, null);
    }

    public static PredictionHistoryEntry worldCup(UserPredictionHistoryItem item) {
        return new PredictionHistoryEntry(WORLD_CUP, null, item);
    }
}
