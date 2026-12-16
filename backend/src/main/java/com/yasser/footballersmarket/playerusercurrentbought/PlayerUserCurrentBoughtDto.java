package com.yasser.footballersmarket.playerusercurrentbought;

import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.playerstats.PlayerWorldCupStats;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class PlayerUserCurrentBoughtDto {
    private Long id;
    private Integer externalServicePlayerId;
    private String name;
    private String photoUrl;
    private String externalServicePlayerClub;
    private String clubPhotoUrl;
    private String nationality;
    private LocalDate dateOfBirth;
    private String position;
    private String updatedBy;
    private Integer totalGoals;
    private Integer totalAssists;
    private Double avgRating;
    private Integer buyPrice;
    private Integer price;
    private Boolean areClubStatsUpdated;
    private PlayerLeagueStats leagueStats;
    // when the player was bought; the sell lock unlocks 48h after this (world cup mode only).
    // null for holdings bought before the column existed.
    private LocalDateTime boughtAt;
    // tournament stats (incl. the WC rating) for squad players who are WC participants; null otherwise
    private PlayerWorldCupStats worldCupStats;
    // out of his club's squad MISSED_MATCHES_TO_FLAG league games in a row: the squad marks him, as
    // his details page does (PlayerDetailsResDto.isFlagged)
    private boolean flagged;

    public PlayerUserCurrentBoughtDto(){}

    public PlayerUserCurrentBoughtDto(Long playerId, Integer externalServicePlayerId, String playerName, String playerPhotoUrl, String externalServicePlayerClub, String clubPhotoUrl, String nationality, LocalDate dateOfBirth, String position, String updatedBy, Integer goals, Integer assists, Double rating, Integer buyPrice, Integer price, Boolean areClubStatsUpdated, PlayerLeagueStats playerLeagueStats, LocalDateTime boughtAt, PlayerWorldCupStats worldCupStats) {
        this.id = playerId;
        this.externalServicePlayerId = externalServicePlayerId;
        this.externalServicePlayerClub = externalServicePlayerClub;
        this.clubPhotoUrl = clubPhotoUrl;
        this.nationality = nationality;
        this.dateOfBirth = dateOfBirth;
        this.position = position;
        this.updatedBy = updatedBy;
        this.totalGoals = goals;
        this.totalAssists = assists;
        this.avgRating = rating;
        this.buyPrice = buyPrice;
        this.price = price;
        this.name = playerName;
        this.photoUrl = playerPhotoUrl;
        this.areClubStatsUpdated = areClubStatsUpdated;
        this.leagueStats = playerLeagueStats;
        this.boughtAt = boughtAt;
        this.worldCupStats = worldCupStats;
    }

    public Long getId() {
        return id;
    }

    public Integer getExternalServicePlayerId() {
        return externalServicePlayerId;
    }

    public Boolean getAreClubStatsUpdated() {
        return areClubStatsUpdated;
    }

    public String getName() {
        return name;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public String getExternalServicePlayerClub() {
        return externalServicePlayerClub;
    }

    public String getClubPhotoUrl() {
        return clubPhotoUrl;
    }

    public String getNationality() {
        return nationality;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public String getPosition() {
        return position;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public Integer getTotalGoals() {
        return totalGoals;
    }

    public Integer getTotalAssists() {
        return totalAssists;
    }

    public Double getAvgRating() {
        return avgRating;
    }

    public Integer getBuyPrice() {
        return buyPrice;
    }

    public Integer getPrice() {
        return price;
    }

    public PlayerLeagueStats getLeagueStats() {
        return leagueStats;
    }

    public LocalDateTime getBoughtAt() {
        return boughtAt;
    }

    public PlayerWorldCupStats getWorldCupStats() {
        return worldCupStats;
    }

    public boolean isFlagged() {
        return flagged;
    }

    public void setFlagged(boolean flagged) {
        this.flagged = flagged;
    }
}
