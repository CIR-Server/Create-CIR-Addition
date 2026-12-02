package com.cirserver.createciraddition.mixin;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.cirserver.createciraddition.compat.StockBridgeSnapshotAccess;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity$BridgeStorage", remap = false)
public abstract class MixinStockBridgeStorage {
    @Shadow @Final private AbstractAEStockBridgeBlockEntity this$0;

    @Inject(method = "getAvailableStacks", at = @At("HEAD"), cancellable = true, require = 1)
    private void cir$reuseStockKeys(KeyCounter out, CallbackInfo ci) {
        var cache = (StockBridgeSnapshotAccess) (Object) this$0;
        if (cache.cir$stockBridgeOptimizationEnabled()) {
            cache.cir$copyStockBridgeSnapshot(out);
            ci.cancel();
        }
    }

    // Exactly after a real reservation erases stock; simulations and inserts remain untouched.
    @Inject(method = "extract", at = @At(value = "INVOKE",
        target = "Lcom/simibubi/create/content/logistics/packager/InventorySummary;erase(Lnet/minecraft/world/item/ItemStack;)Z",
        shift = At.Shift.AFTER), require = 1)
    private void cir$invalidateReservedStock(AEKey key, long amount, Actionable mode,
        IActionSource source, CallbackInfoReturnable<Long> cir) {
        ((StockBridgeSnapshotAccess) (Object) this$0).cir$invalidateStockBridgeSnapshot();
    }
}
