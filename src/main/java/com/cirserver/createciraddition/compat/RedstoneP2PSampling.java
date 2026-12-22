package com.cirserver.createciraddition.compat;

import appeng.api.parts.IPart;
import appeng.parts.p2p.RedstoneP2PTunnelPart;
import com.cirserver.createciraddition.config.CirConfig;
import net.minecraft.server.level.ServerLevel;

/** Runs only from the optional AE2 placement and attunement hooks. */
public final class RedstoneP2PSampling {
    private RedstoneP2PSampling() {}

    public static void sample(IPart part) {
        if (!(part instanceof RedstoneP2PTunnelPart input) || input.isOutput()
                || !(input.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !CirConfig.REDSTONE_P2P_SAMPLE_ON_PLACEMENT.get()) return;

        var side = input.getSide();
        var host = input.getHost();
        if (side == null || host == null || host.getPart(side) != input || input.getBlockEntity().isRemoved()) return;
        var pos = input.getBlockEntity().getBlockPos();
        var source = pos.relative(side);
        if (!level.hasChunkAt(source)) return;

        // AE2 handles wire direction, caches the input even before grid boot,
        // and notifies connected outputs only when their power actually changes.
        input.onNeighborChanged(level, pos, source);
    }
}
