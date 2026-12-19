package com.yasser.footballersmarket.userprofile;

// a player in another user's squad, as anyone may see it: what he is worth now and how much the
// owner is up or down on him. what the owner paid is not part of it, only the difference
public record UserSquadPlayer(
        Long playerId,
        Integer externalId,      // his 365 id: the details page opens by it
        String name,
        String photoUrl,
        String club,
        String clubPhotoUrl,
        String position,
        Integer price,
        Integer profit           // price now minus the buy price; negative is a loss
) {}
