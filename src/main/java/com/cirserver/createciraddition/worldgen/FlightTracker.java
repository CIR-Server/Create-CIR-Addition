package com.cirserver.createciraddition.worldgen;

import net.minecraft.server.level.ServerPlayer;

/** Read the movement already recorded by the server, only when a player's tracking view changes. */
public final class FlightTracker {
    private static final double BLOCKS_PER_TICK = 25.0 / 20.0;

    private FlightTracker() {}

    public static boolean isFast(ServerPlayer player) {
        boolean airborne = player.isFallFlying() || player.getAbilities().flying
            || (!player.onGround() && !player.isInWaterOrBubble() && !player.isInLava());
        return airborne && fastEnough(player.getKnownMovement().lengthSqr());
    }

    public static boolean fastEnough(double distanceSquared) {
        return distanceSquared >= BLOCKS_PER_TICK * BLOCKS_PER_TICK;
    }
}
