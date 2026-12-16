package com.yasser.footballersmarket.playerstats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PlayerChampionsLeagueStatsRepository extends JpaRepository<PlayerChampionsLeagueStats, Long> {
    // as PlayerLeagueStatsRepository.zeroAll, for the CL rows
    @Modifying
    @Query("update PlayerChampionsLeagueStats s set s.goals = 0, s.assists = 0, s.totalNumOfGames = 0, s.rating = null")
    int zeroAll();
}
