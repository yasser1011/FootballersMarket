package com.yasser.footballersmarket.seed;

import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.playerstats.PendingPlayer;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;

import java.util.ArrayList;
import java.util.List;

// what one rapid page comes to, worked out by the job (with every 365 call) and written by
// SeasonSeedWriter in one transaction
public class SeedPage {
    // a player we have: his stats for this competition are replaced. club is where rapid has him
    // this season, null when he played for two clubs in it (the next fixture tells which is current)
    public record Update(Long playerId, PlayerLeagueStats stats, Team club) {}

    // a player we did not have, identified on 365. placeholderId: a sofascore_buy row to re-key
    public record Create(Player player, Long placeholderId) {}

    private final List<Update> updates = new ArrayList<>();
    private final List<Create> creates = new ArrayList<>();
    // not identified: queued already flagged, his season so far as his base
    private final List<PendingPlayer> flagged = new ArrayList<>();

    public List<Update> getUpdates() {
        return updates;
    }

    public List<Create> getCreates() {
        return creates;
    }

    public List<PendingPlayer> getFlagged() {
        return flagged;
    }
}
