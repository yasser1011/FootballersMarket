package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;

import java.util.List;

// rapid's season entries for a player (one per club and competition) summed into one league row.
// the rating is weighted by games, the way the fixtures add to it; entries with no game are skipped
// (a squad he was named in but never played for would otherwise count)
public final class SeasonTotals {

    private SeasonTotals() {}

    // every entry: league, cups and CL alike (telling them apart is parked). null when he has no game
    public static PlayerLeagueStats of(List<PlayerStats> entries) {
        return sum(entries, null);
    }

    // only one competition's entries -- several when he played for two clubs in it. null when he has
    // no game in it
    public static PlayerLeagueStats of(List<PlayerStats> entries, Long leagueId) {
        return sum(entries, leagueId);
    }

    private static PlayerLeagueStats sum(List<PlayerStats> entries, Long leagueId) {
        int games = 0, goals = 0, assists = 0, ratedGames = 0;
        double ratingSum = 0;
        for (PlayerStats entry : entries) {
            if (leagueId != null && !leagueId.equals(entry.getLeagueId())) continue;
            int entryGames = entry.getNumOfGames() == null ? 0 : entry.getNumOfGames();
            if (entryGames == 0) continue;
            games += entryGames;
            goals += entry.getGoals() == null ? 0 : entry.getGoals();
            assists += entry.getAssists() == null ? 0 : entry.getAssists();
            if (entry.getRating() != null) {
                ratingSum += Double.parseDouble(entry.getRating()) * entryGames;
                ratedGames += entryGames;
            }
        }
        if (games == 0) return null;
        return new PlayerLeagueStats(goals, assists, games, ratedGames == 0 ? null : ratingSum / ratedGames);
    }
}
