package com.cirserver.createciraddition.mixin;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.cirserver.createciraddition.compat.StockBridgeDispatch;
import com.cirserver.createciraddition.compat.StockBridgeSnapshotAccess;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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

    // The upstream erase call is exclusive to MODULATE. Preserve the rest of a partial reservation.
    @Redirect(method = "extract", at = @At(value = "INVOKE",
        target = "Lcom/simibubi/create/content/logistics/packager/InventorySummary;erase(Lnet/minecraft/world/item/ItemStack;)Z"),
        require = 1)
    private boolean cir$invalidateReservedStock(InventorySummary stock, ItemStack requested) {
        var cache = (StockBridgeSnapshotAccess) (Object) this$0;
        if (!cache.cir$stockBridgeOptimizationEnabled()) {
            cache.cir$invalidateStockBridgeSnapshot();
            return stock.erase(requested);
        }
        boolean changed = StockBridgeDispatch.reserve(stock, requested, requested.getCount());
        if (changed) cache.cir$invalidateStockBridgeSnapshot();
        return changed;
    }
}
