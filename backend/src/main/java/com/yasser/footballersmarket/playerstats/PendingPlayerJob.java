package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.rapidapi.RapidPlayersClient;
import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;
import com.yasser.footballersmarket.seed.SeasonSeedJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

// turns the players the stats handler queued (seen playing in a league fixture, no row under their
// rapid id) into rows the fixtures maintain from then on. per player:
//  0. a row under his rapid id appeared meanwhile (a seed run) -> dropped, or flagged if it has no 365 id
//  1. who he is on 365 (PlayerIdentityResolver): found, flagged for a manual look, or 365 down
//  2. his stats start from the fixture that queued him; in the winter transfer window from rapid's
//     whole season for him (TransferWindow)
//  3. one transaction (PendingPlayerWriter): created or re-keyed under his rapid id, queue row deleted
// every 365 and rapid call happens with no transaction open. a failed player is flagged once and
// skipped until someone clears failedAt; 365 or rapid being down stops the run without flagging anyone
@Component
public class PendingPlayerJob {
    private static final Logger logger = LoggerFactory.getLogger(PendingPlayerJob.class);

    private final PendingPlayerRepository pendingPlayerRepository;
    private final PlayerRepository playerRepository;
    private final TeamRepository teamRepository;
    private final PlayerIdentityResolver resolver;
    private final PendingPlayerWriter writer;
    private final TransferWindow transferWindow;
    private final RapidPlayersClient rapidPlayersClient;
    private final SeasonSeedJob seasonSeedJob;

    public PendingPlayerJob(PendingPlayerRepository pendingPlayerRepository, PlayerRepository playerRepository,
                            TeamRepository teamRepository, PlayerIdentityResolver resolver, PendingPlayerWriter writer,
                            TransferWindow transferWindow, RapidPlayersClient rapidPlayersClient,
                            SeasonSeedJob seasonSeedJob) {
        this.pendingPlayerRepository = pendingPlayerRepository;
        this.playerRepository = playerRepository;
        this.teamRepository = teamRepository;
        this.resolver = resolver;
        this.writer = writer;
        this.transferWindow = transferWindow;
        this.rapidPlayersClient = rapidPlayersClient;
        this.seasonSeedJob = seasonSeedJob;
    }

    // hourly, at :45 -- between the results polls (:00, :30) that fill the queue
    @Scheduled(cron = "0 45 * * * *", zone = "Europe/Istanbul")
    public void run() {
        // the seed creates players too: the same one inserted by both would fail one of them, and
        // the seed has his whole season. the queue waits for the next hour
        if (seasonSeedJob.isRunning()) {
            logger.info("pending players: season seed running, skipping this run");
            return;
        }
        List<PendingPlayer> queue = pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc();
        if (queue.isEmpty()) return;
        logger.info("pending players: {} to create", queue.size());

        for (PendingPlayer pending : queue) {
            try {
                if (!process(pending)) {
                    logger.warn("pending players: 365 search or rapid unavailable, stopping this run");
                    return;
                }
            } catch (Exception e) {
                // one player's unexpected error must not hold back the rest, nor be retried every hour
                logger.error("pending player {} failed unexpectedly", pending.getId(), e);
                writer.markFailed(pending, "error: " + e.getMessage());
            }
        }
    }

    // false only when 365's search or rapid could not be reached: the run stops, nobody is flagged
    boolean process(PendingPlayer pending) {
        Player existing = playerRepository.findById(pending.getId()).orElse(null);
        if (existing != null) {
            alreadyKnown(pending, existing);
            return true;
        }

        Team team = pending.getTeamId() == null ? null : teamRepository.findById(pending.getTeamId()).orElse(null);
        if (team == null || team.getName() == null) {
            writer.markFailed(pending, "unknown team " + pending.getTeamId());
            return true;
        }

        IdentityResult identity = resolver.resolve(pending.getName(), team);
        switch (identity.getStatus()) {
            case UNAVAILABLE:
                return false;
            case FLAG:
                writer.markFailed(pending, identity.getReason());
                return true;
            case FOUND:
                break;
        }

        // his base is the fixture that queued him: his first game with us. in the winter window he may
        // have played for another club this season, so rapid's whole season for him replaces it --
        // unless rapid shows no game for him yet
        PlayerLeagueStats leagueStats = pending.baseStats();
        if (transferWindow.isWinterWindowNow()) {
            List<PlayerStats> season = rapidPlayersClient.fetchSeasonEntries(pending.getId());
            if (season == null) return false;
            PlayerLeagueStats seasonTotals = SeasonTotals.of(season);
            if (seasonTotals != null) leagueStats = seasonTotals;
        }

        Player player = resolver.newPlayer(pending.getId(), team, identity, leagueStats);
        if (identity.getPlaceholderId() != null) {
            writer.createFromPlaceholder(pending, player, identity.getPlaceholderId());
        } else {
            writer.create(pending, player);
        }
        return true;
    }

    // he was created meanwhile (a seed run): nothing left to create. a real row with no 365 id
    // should not exist -- flagged so a person fills it
    private void alreadyKnown(PendingPlayer pending, Player existing) {
        if (existing.getSofascoreId() == null) {
            writer.markFailed(pending, "player " + existing.getId() + " exists with no 365 id");
        } else {
            writer.dropAlreadyKnown(pending);
        }
    }
}
