package com.yasser.footballersmarket.playerstats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PlayerChampionsLeagueStatsRepository extends JpaRepository<PlayerChampionsLeagueStats, Long> {
    // as PlayerLeagueStatsRepository.zeroAll, for the CL rows
    @Modifying
    @Query("update PlayerChampionsLeagueStats s set s.goals = 0, s.assists = 0, s.totalNumOfGames = 0, s.rating = null")
    int zeroAll();

    @Modifying
    @Query("delete from PlayerChampionsLeagueStats pcl where pcl.player in (select p from Player p where p.sofascoreId = ?1)")
    void deletePlayerClStatsBySofascoreId(Integer sofascoreId);

    @Modifying
    @Query("delete from PlayerChampionsLeagueStats pcl where pcl.player in (select p from Player p where p.sofascoreId in ?1)")
    void deleteAllPlayersClStatsBySofascoreIds(List<Integer> sofascoreIds);
}
