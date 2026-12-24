package com.cirserver.createciraddition.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.cirserver.createciraddition.compat.StockBridgeDispatch;
import com.cirserver.createciraddition.compat.StockBridgeIdle;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import java.util.Collection;
import com.cirserver.createciraddition.compat.StockBridgeSnapshotAccess;
import com.cirserver.createciraddition.compat.StockBridgeSnapshots;
import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.config.ModuleManager;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.tom.stockbridge.ae.AERemoteItemKey;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import com.tom.stockbridge.ae.VirtualPattern;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractAEStockBridgeBlockEntity.class, remap = false)
public abstract class MixinStockBridgeBlockEntity implements StockBridgeSnapshotAccess, StockBridgeIdle.Owner {
    @Unique private final StockBridgeIdle cir$idle = new StockBridgeIdle();
    @Unique private boolean cir$polling;

    @Inject(method = "tick", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/tom/stockbridge/block/entity/BridgeBehaviour;getItems()Lcom/simibubi/create/content/logistics/packager/InventorySummary;"))
    private void cir$beginPoll(CallbackInfo ci) {
        // Gate both summary reuse and the idle poll cancellation before entering getItems().
        cir$polling = cir$stockBridgeOptimizationEnabled();
        if (!cir$polling) cir$idle.wake();
    }

    @Override
    public InventorySummary cir$unchangedStock(Collection<LogisticallyLinkedBehaviour> links) {
        // External callers of getItems always receive an independent summary.
        if (!cir$polling) return null;
        cir$polling = false;
        if (items == null || !itemRequests.isEmpty()) {
            cir$idle.wake();
            return null;
        }
        return cir$idle.unchanged((AbstractAEStockBridgeBlockEntity) (Object) this, links) ? items : null;
    }

    @Inject(method = "onMainNodeStateChanged", at = @At("RETURN"), require = 1)
    private void cir$wakeGrid(CallbackInfo ci) {
        cir$idle.wake();
    }

    @Shadow protected InventorySummary items;
    @Shadow private KeyCounter itemRequests;
    @Unique private final StockBridgeDispatch cir$dispatch = new StockBridgeDispatch();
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
        cir$idle.wake();
        cir$stockSnapshots.invalidate();
    }

    @Unique
    private boolean cir$batchEnabled() {
        return cir$stockBridgeOptimizationEnabled() && CirConfig.STOCK_BRIDGE_BATCH_MAX_WAIT.get() > 0
            && StockBridgeDispatch.supportedCreate();
    }

    @Inject(method = "pushPattern", at = @At("RETURN"), require = 1)
    private void cir$recordPush(IPatternDetails pattern, KeyCounter[] inputs, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ()) cir$idle.wake();
        if (result.getReturnValueZ() && pattern instanceof VirtualPattern virtual && cir$batchEnabled()
                && itemRequests.get(virtual.getResult()) > 0) {
            cir$dispatch.pushed((AbstractAEStockBridgeBlockEntity) (Object) this, virtual.getResult());
        }
    }

    @Inject(method = "read", at = @At("RETURN"), require = 1)
    private void cir$afterLoad(CallbackInfo ci) {
        cir$idle.wake();
        cir$dispatch.reset();
        cir$stockSnapshots.clear();
    }

    // Keep the original tick cadence and the fresh Create summary. Replace only the poll tail.
    @Inject(method = "tick", at = @At(value = "FIELD",
            target = "Lcom/tom/stockbridge/ae/AbstractAEStockBridgeBlockEntity;items:Lcom/simibubi/create/content/logistics/packager/InventorySummary;",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER), cancellable = true, require = 1)
    private void cir$batchPoll(CallbackInfo ci) {
        cir$polling = false;
        if (cir$idle.sleeping() && itemRequests.isEmpty()) {
            ci.cancel();
            return;
        }
        if (!cir$batchEnabled()) {
            cir$dispatch.reset();
            return;
        }
        var bridge = (AbstractAEStockBridgeBlockEntity) (Object) this;
        boolean sent = cir$dispatch.poll(bridge, itemRequests, items, CirConfig.STOCK_BRIDGE_BATCH_MAX_WAIT.get());
        if (cir$stockSnapshots.refresh(items, this::cir$readStockSnapshot)) remountStorage();
        if (sent) {
            bridge.sendPulseNextSync();
            bridge.notifyUpdate();
        }
        ci.cancel();
    }

    // With batching disabled, retain the snapshot-only path and native queue processing.
    @Redirect(method = "tick", at = @At(value = "INVOKE",
        target = "Lcom/tom/stockbridge/ae/AbstractAEStockBridgeBlockEntity;remountStorage()V"), require = 1)
    private void cir$remountChangedStock(AbstractAEStockBridgeBlockEntity bridge) {
        if (!cir$stockBridgeOptimizationEnabled()
            || cir$stockSnapshots.refresh(items, this::cir$readStockSnapshot)) {
            remountStorage();
        }
    }
}
