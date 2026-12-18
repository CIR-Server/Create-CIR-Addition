package com.cirserver.createciraddition.compat;

import com.cirserver.createciraddition.config.CirConfig;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.block.entity.BlockEntity;

/** One synchronous plan. Never consult world storage or retain a requester after dispatch. */
public final class StockBridgeRoute {
    private static final ThreadLocal<StockBridgeRoute> NEXT = new ThreadLocal<>();

    private final BlockEntity origin;
    private int firstBridge = -1;
    private int signal;
    private List<LogisticallyLinkedBehaviour> links;
    private List<LogisticallyLinkedBehaviour> local;

    private StockBridgeRoute(BlockEntity origin) {
        this.origin = origin;
    }

    public static <T> T from(BlockEntity origin, Supplier<T> request) {
        if (origin.getLevel() == null || origin.getLevel().isClientSide
                || !CirConfig.STOCK_BRIDGE_PREFER_NEARBY.get()) return request.get();
        StockBridgeRoute previous = NEXT.get();
        NEXT.set(new StockBridgeRoute(origin));
        try {
            return request.get();
        } finally {
            if (previous == null) NEXT.remove();
            else NEXT.set(previous);
        }
    }

    public static StockBridgeRoute take() {
        StockBridgeRoute current = NEXT.get();
        NEXT.remove(); // nested calls must supply their own origin
        return current;
    }

    private boolean nearby(BlockEntity source) {
        if (source.getLevel() != origin.getLevel()) return false;
        var a = origin.getBlockPos();
        var b = source.getBlockPos();
        return Math.abs((a.getX() >> 4) - (b.getX() >> 4))
             + Math.abs((a.getZ() >> 4) - (b.getZ() >> 4)) <= 1;
    }

    // Create appends bridges before its randomly selected links for identified inventories.
    // Divert only qualifying links as Create adds them. Never walk a network a second time.
    public List<LogisticallyLinkedBehaviour> destination(List<LogisticallyLinkedBehaviour> candidates,
                                                         LogisticallyLinkedBehaviour link) {
        if (firstBridge < 0) {
            if (link.blockEntity instanceof AbstractAEStockBridgeBlockEntity && !nearby(link.blockEntity)) {
                firstBridge = candidates.size();
                signal = link.redstonePower;
            }
        } else if (link.blockEntity instanceof PackagerLinkBlockEntity && link.redstonePower <= signal
                && nearby(link.blockEntity)) {
            if (local == null) {
                links = candidates;
                local = new ArrayList<>();
            }
            return local;
        }
        return candidates;
    }

    public void finish() {
        if (local != null) links.addAll(firstBridge, local);
    }
}
