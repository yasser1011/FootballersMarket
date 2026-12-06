package com.yasser.footballersmarket.playerstats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PendingPlayerRepository extends JpaRepository<PendingPlayer, Long> {

    // what the pending player job still has to do: everyone not flagged as failed, oldest first
    List<PendingPlayer> findByFailedAtIsNullOrderByFirstSeenAtAsc();

    // queue rows of players the season seed created: nothing left for the job. unlike deleteById,
    // an id with no row is fine
    @Modifying
    @Query("delete from PendingPlayer p where p.id in :ids")
    int deleteByIdIn(@Param("ids") Collection<Long> ids);
}
