package com.cirserver.createciraddition.compat;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Per bridge. The existing KeyCounter remains the only persistent source of quantities. */
public final class StockBridgeDispatch {
    private static final int QUIET_TICKS = 8;
    // A bridge polls every 20 ticks. A whole stack can be one burst from a larger job.
    // Include the boundary tick, even when the poll runs before the next push that tick.
    private static final int STACK_QUIET_TICKS = 21;

    // Request counts are mutable in this Create release. Unknown implementations keep native dispatch.
    private static final class CreateVersion {
        static final boolean SUPPORTED = net.neoforged.fml.ModList.get().getModContainerById("create")
                .map(mod -> "6.0.10".equals(mod.getModInfo().getVersion().toString())).orElse(false);
    }

    public static boolean supportedCreate() {
        return CreateVersion.SUPPORTED;
    }

    private static final class Window {
        long first;
        long last;
        Window(long now) { first = last = now; }
    }
    private final Map<AEItemKey, Window> windows = new HashMap<>();
    private long dirtyTick = Long.MIN_VALUE;

    public void reset() {
        windows.clear();
        dirtyTick = Long.MIN_VALUE;
    }

    public void pushed(AbstractAEStockBridgeBlockEntity bridge, AEItemKey key) {
        long now = bridge.getLevel().getGameTime();
        Window window = windows.get(key);
        if (window == null) windows.put(key, new Window(now));
        else window.last = now;
        if (dirtyTick != now) {
            dirtyTick = now;
            bridge.saveChanges();
        }
    }

    // Create's erase removes an entire component variant, regardless of the stack count.
    public static boolean reserve(InventorySummary stock, ItemStack stack, long quantity) {
        if (quantity <= 0 || stock == InventorySummary.EMPTY) return false;
        int count = stock.getCountOf(stack);
        if (count <= 0) return false;
        if (quantity >= count) return stock.erase(stack);
        stock.add(stack, -(int) quantity);
        return true;
    }

    public boolean poll(AbstractAEStockBridgeBlockEntity bridge, KeyCounter queue,
                        InventorySummary stock, int maxWait) {
        if (queue.isEmpty()) {
            if (!windows.isEmpty()) reset();
            return false;
        }
        long now = bridge.getLevel().getGameTime();
        List<AEItemKey> ready = null;
        for (var entry : queue) {
            if (!(entry.getKey() instanceof AEItemKey key) || entry.getLongValue() <= 0) continue;
            var stack = key.getReadOnlyStack();
            Window window = windows.get(key);
            int perSlot = Math.clamp(stack.getMaxStackSize(), 1, 64);
            int quiet = perSlot > 1 && entry.getLongValue() % perSlot == 0 ? STACK_QUIET_TICKS : QUIET_TICKS;
            // A loaded queue with no timestamp is already eligible. Never reset its timeout on reload.
            if (window != null && entry.getLongValue() < capacity(stack)
                    && now >= window.last && now - window.last < quiet
                    && now - window.first < maxWait) continue;
            if (ready == null) ready = new ArrayList<>();
            ready.add(key);
        }

        // Hide queued stock before publishing this poll, including material currently waiting to ship.
        // Keep the unclipped count for dispatch. Create may synchronously call back into the bridge.
        boolean sent = false;
        if (ready != null) {
            for (var key : ready) {
                ItemStack stack = key.toStack();
                int wanted = (int) Math.min(queue.get(key), Math.min(capacity(stack), stock.getCountOf(stack)));
                if (wanted <= 0) continue;
                int packed = send(bridge, stack, wanted);
                if (StockBridgeParcel.TRACE) {
                    com.mojang.logging.LogUtils.getLogger().info(
                        "[CIR] Create to ME bridge={} item={} pending={} requested={} shipped={}",
                        bridge.getBlockPos(), key, queue.get(key), wanted, packed);
                }
                if (packed <= 0) continue;
                queue.remove(key, packed);
                reserve(stock, stack, packed);
                sent = true;
                if (queue.get(key) <= 0) windows.remove(key);
                else {
                    Window window = windows.get(key);
                    if (window != null) window.first = now;
                }
            }
        }
        if (sent) queue.removeZeros();
        for (var entry : queue) {
            if (entry.getKey() instanceof AEItemKey key)
                reserve(stock, key.getReadOnlyStack(), entry.getLongValue());
        }
        return sent;
    }

    private static int capacity(ItemStack stack) {
        int perSlot = Math.clamp(stack.getMaxStackSize(), 1, 64);
        return stack.getItem().canFitInsideContainerItems() ? 9 * perSlot : perSlot;
    }

    private static int send(AbstractAEStockBridgeBlockEntity bridge, ItemStack stack, int wanted) {
        var behaviour = bridge.behaviour;
        var ignored = bridge.getInvId();
        // Same planning, RESTOCK backpressure and execution as broadcastPackageRequest.
        // Its boolean alone cannot distinguish zero, partial and complete extraction.
        for (int attempt = 0; attempt < 2 && wanted > 0; attempt++) {
            var order = PackageOrderWithCrafts.simple(List.of(new BigItemStack(stack, wanted)));
            var plan = StockBridgeRoute.from(bridge, () ->
                    LogisticsManager.findPackagersForRequest(behaviour.freqId, order, ignored, behaviour.recipeAddress));
            if (plan.isEmpty()) return 0;
            for (var packager : plan.keySet()) {
                if (packager.isTooBusyFor(RequestType.RESTOCK)) return 0;
            }
            int planned = 0;
            for (PackagingRequest part : plan.values()) {
                if (part.getCount() <= 0 || part.getCount() > wanted - planned
                        || !ItemStack.isSameItemSameComponents(stack, part.item())) return 0;
                planned += part.getCount();
            }
            if (planned < wanted) {
                // Re-plan the smaller order so its final-link flag and context are correct.
                wanted = planned;
                continue;
            }
            // Native packagers subtract actual transfers in place. Save the references before mutation.
            List<PackagingRequest> parts = List.copyOf(plan.values());
            LogisticsManager.performPackageRequests(plan);
            for (PackagingRequest part : parts) planned -= part.getCount();
            return Math.clamp(planned, 0, wanted);
        }
        return 0;
    }
}
