package com.yasser.footballersmarket.rapidapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class PlayerStats {
    private Long teamId;
    private String team;
    private String teamLogo;
    // the competition this entry counts: one entry per club and competition he played in
    private Long leagueId;
    private Integer numOfGames;
    private String position;
    // returned as string from Api
    private String rating;
    private Integer goals;
    private Integer assists;

    @SuppressWarnings("unchecked")
    @JsonProperty("team")
    private void getTeamName(Map<String,Object> team) {
        this.teamId = asLong(team.get("id"));
        this.team = (String)team.get("name");
        this.teamLogo = (String)team.get("logo");
    }

    @JsonProperty("league")
    private void getLeagueData(Map<String,Object> league) {
        this.leagueId = asLong(league.get("id"));
    }

    private static Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    @SuppressWarnings("unchecked")
    @JsonProperty("games")
    private void getGamesData(Map<String,Object> games) {
        this.numOfGames = (Integer)games.get("appearences");
        this.position = (String)games.get("position");
        this.rating = (String) games.get("rating");
    }

    @SuppressWarnings("unchecked")
    @JsonProperty("goals")
    private void getGoalsData(Map<String,Object> goals) {
        this.goals = (Integer)goals.get("total");
        this.assists = (Integer)goals.get("assists");
    }

    public PlayerStats(){}

    public PlayerStats(String team, Integer numOfGames, String position, String rating, Integer goals, Integer assists) {
        this.team = team;
        this.numOfGames = numOfGames;
        this.position = position;
        this.rating = rating;
        this.goals = goals;
        this.assists = assists;
    }

    public PlayerStats(String team, String teamLogo, Integer numOfGames, String position, String rating, Integer goals, Integer assists) {
        this.team = team;
        this.teamLogo = teamLogo;
        this.numOfGames = numOfGames;
        this.position = position;
        this.rating = rating;
        this.goals = goals;
        this.assists = assists;
    }

    // for tests: an entry of one club in one competition
    public PlayerStats(Long teamId, String team, Long leagueId, Integer numOfGames, String rating, Integer goals, Integer assists) {
        this.teamId = teamId;
        this.team = team;
        this.leagueId = leagueId;
        this.numOfGames = numOfGames;
        this.rating = rating;
        this.goals = goals;
        this.assists = assists;
    }

    public Long getTeamId() {
        return teamId;
    }

    public Long getLeagueId() {
        return leagueId;
    }

    public String getTeam() {
        return team;
    }

    public Integer getNumOfGames() {
        return numOfGames;
    }

    public String getPosition() {
        return position;
    }

    public String getRating() {
        return rating;
    }

    public Integer getGoals() {
        return goals;
    }

    public Integer getAssists() {
        return assists;
    }

    public String getTeamLogo() {
        return teamLogo;
    }
}
