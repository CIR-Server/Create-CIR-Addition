package com.cirserver.createciraddition.mixin;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.cirserver.createciraddition.compat.StockBridgeSnapshotAccess;
import com.cirserver.createciraddition.compat.StockBridgeSnapshots;
import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.config.ModuleManager;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.tom.stockbridge.ae.AERemoteItemKey;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = AbstractAEStockBridgeBlockEntity.class, remap = false)
public abstract class MixinStockBridgeBlockEntity implements StockBridgeSnapshotAccess {
    @Shadow protected InventorySummary items;
    @Shadow private void remountStorage() { throw new AssertionError("shadow"); }
    @Unique private final StockBridgeSnapshots<AEKey> cir$stockSnapshots = new StockBridgeSnapshots<>();

    @Override
    public boolean cir$stockBridgeOptimizationEnabled() {
        var level = ((BlockEntity) (Object) this).getLevel();
        boolean enabled = level != null && !level.isClientSide && ModuleManager.isEnabled("create")
            && CirConfig.STOCK_BRIDGE_OPTIMIZATION.get();
        if (!enabled) cir$stockSnapshots.clear();
        return enabled;
    }

    @Unique
    private Map<AEKey, Long> cir$readStockSnapshot() {
        Map<AEKey, Long> result = new HashMap<>();
        if (items != null) {
            for (var item : items.getStacks()) {
                if (!item.stack.isEmpty()) {
                    result.merge(AERemoteItemKey.of(item.stack), (long) item.count, Long::sum);
                }
            }
        }
        return result;
    }

    @Override
    public void cir$copyStockBridgeSnapshot(KeyCounter out) {
        cir$stockSnapshots.available(items, this::cir$readStockSnapshot).forEach(out::add);
    }

    @Override
    public void cir$invalidateStockBridgeSnapshot() {
        cir$stockSnapshots.invalidate();
    }

    // Only the unconditional poll remount is replaced. Online/priority updates remain native.
    @Redirect(method = "tick", at = @At(value = "INVOKE",
        target = "Lcom/tom/stockbridge/ae/AbstractAEStockBridgeBlockEntity;remountStorage()V"), require = 1)
    private void cir$remountChangedStock(AbstractAEStockBridgeBlockEntity bridge) {
        if (!cir$stockBridgeOptimizationEnabled()
            || cir$stockSnapshots.refresh(items, this::cir$readStockSnapshot)) {
            remountStorage();
        }
    }
}
