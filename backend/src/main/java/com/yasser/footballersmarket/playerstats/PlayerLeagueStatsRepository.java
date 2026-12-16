package com.yasser.footballersmarket.playerstats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PlayerLeagueStatsRepository extends JpaRepository<PlayerLeagueStats, Long> {
    // the season seed's start: every league row back to nothing, so last season's numbers are gone
    // before this season's are written
    @Modifying
    @Query("update PlayerLeagueStats s set s.goals = 0, s.assists = 0, s.totalNumOfGames = 0, s.rating = null")
    int zeroAll();

    @Modifying
    @Query("delete from PlayerLeagueStats pl where pl.player in (select p from Player p where p.sofascoreId = ?1)")
    void deletePlayerLeagueStatsBySofascoreId(Integer playerSofascoreId);
}
