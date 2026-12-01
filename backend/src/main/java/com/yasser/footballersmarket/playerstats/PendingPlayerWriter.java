package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.time.Instant;

// the db side of the pending player job, one short transaction per player: the job does every 365
// call before, with no transaction open, and a failure here rolls back that player alone.
// a separate bean so the job's calls go through the transactional proxy
@Component
public class PendingPlayerWriter {
    private static final Logger logger = LoggerFactory.getLogger(PendingPlayerWriter.class);

    @PersistenceContext
    private EntityManager entityManager;
    private final PendingPlayerRepository pendingPlayerRepository;

    public PendingPlayerWriter(PendingPlayerRepository pendingPlayerRepository) {
        this.pendingPlayerRepository = pendingPlayerRepository;
    }

    // a brand-new player: inserted under his rapid id, his league stats row with him (cascade)
    @Transactional
    public void create(PendingPlayer pending, Player player) {
        entityManager.persist(player);
        pendingPlayerRepository.deleteById(pending.getId());
        logger.info("pending player {} ({}) created", pending.getId(), player.getName());
    }

    // he was bought from search before we knew him, so he exists under a random placeholder id the
    // fixtures can never match. re-keyed onto his rapid id: the new row first (built from 365's
    // current data), then everything pointing at the placeholder moves over, then the placeholder
    // goes. his league stats are not moved but replaced by 365's current ones: matches he played
    // while he was a placeholder were never counted by our fixtures
    @Transactional
    public void createFromPlaceholder(PendingPlayer pending, Player player, Long placeholderId) {
        entityManager.persist(player);
        entityManager.flush();   // the rows below point at him by foreign key

        moveReferences(placeholderId, player.getId());
        entityManager.createNativeQuery("delete from player_league_stats where player_id = :old")
                .setParameter("old", placeholderId).executeUpdate();
        deletePlayerRow(placeholderId);

        pendingPlayerRepository.deleteById(pending.getId());
        logger.info("pending player {} ({}) created from placeholder {}", pending.getId(), player.getName(), placeholderId);
    }

    // nothing to create: he exists already
    @Transactional
    public void dropAlreadyKnown(PendingPlayer pending) {
        pendingPlayerRepository.deleteById(pending.getId());
        logger.info("pending player {} already exists, dropped from the queue", pending.getId());
    }

    @Transactional
    public void markFailed(PendingPlayer pending, String reason) {
        pending.markFailed(Instant.now(), reason);
        pendingPlayerRepository.save(pending);
        logger.warn("pending player {} ({}) failed: {}", pending.getId(), pending.getName(), reason);
    }

    // every row that points at a player by id, except his league stats (handled by each caller)
    private void moveReferences(Long from, Long to) {
        moveOwnership(from, to);
        // stats rows keyed by the player id (@MapsId) and the rating history: their key moves
        for (String table : new String[]{"player_champions_league_stats", "player_world_cup_stats",
                "player_match_rating", "rating"}) {
            entityManager.createNativeQuery("update " + table + " set player_id = :new where player_id = :old")
                    .setParameter("new", to).setParameter("old", from).executeUpdate();
        }
    }

    // what users own and have traded: through the entities, so the table names stay hibernate's
    private void moveOwnership(Long from, Long to) {
        entityManager.createQuery("update PlayerUserCurrentBought h set h.playerId = :new where h.playerId = :old")
                .setParameter("new", to).setParameter("old", from).executeUpdate();
        entityManager.createQuery("update Transaction t set t.playerId = :new where t.playerId = :old")
                .setParameter("new", to).setParameter("old", from).executeUpdate();
    }

    private void deletePlayerRow(Long playerId) {
        entityManager.createNativeQuery("delete from player where id = :id")
                .setParameter("id", playerId).executeUpdate();
    }
}
