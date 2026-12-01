package com.yasser.footballersmarket.playerstats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PendingPlayerRepository extends JpaRepository<PendingPlayer, Long> {

    // what the pending player job still has to do: everyone not flagged as failed, oldest first
    List<PendingPlayer> findByFailedAtIsNullOrderByFirstSeenAtAsc();
}
