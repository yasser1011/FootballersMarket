package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.scores365.dto.PlayerDetailsDto;
import com.yasser.footballersmarket.sofascore.dto.SearchPlayerEntity;

// what PlayerIdentityResolver found for a player, for its caller to act on: the pending job flags
// its queue row, the seed queues him flagged. match, details and placeholderId are set only when
// FOUND, reason only when FLAG
public class IdentityResult {
    public enum Status {
        // exactly one 365 result at his club, with details
        FOUND,
        // no way to tell who he is without a person: no or two results at his club, the 365 id
        // already on a real player, or 365 has no details for him
        FLAG,
        // 365's search could not be reached: the caller stops its run, nobody is flagged
        UNAVAILABLE
    }

    private final Status status;
    private final SearchPlayerEntity match;
    private final PlayerDetailsDto details;
    // a sofascore_buy row already holding his 365 id, to be re-keyed onto his rapid id
    private final Long placeholderId;
    private final String reason;

    private IdentityResult(Status status, SearchPlayerEntity match, PlayerDetailsDto details, Long placeholderId,
                           String reason) {
        this.status = status;
        this.match = match;
        this.details = details;
        this.placeholderId = placeholderId;
        this.reason = reason;
    }

    static IdentityResult found(SearchPlayerEntity match, PlayerDetailsDto details, Long placeholderId) {
        return new IdentityResult(Status.FOUND, match, details, placeholderId, null);
    }

    static IdentityResult flag(String reason) {
        return new IdentityResult(Status.FLAG, null, null, null, reason);
    }

    static IdentityResult unavailable() {
        return new IdentityResult(Status.UNAVAILABLE, null, null, null, null);
    }

    public Status getStatus() {
        return status;
    }

    public SearchPlayerEntity getMatch() {
        return match;
    }

    public PlayerDetailsDto getDetails() {
        return details;
    }

    public Long getPlaceholderId() {
        return placeholderId;
    }

    public String getReason() {
        return reason;
    }
}
