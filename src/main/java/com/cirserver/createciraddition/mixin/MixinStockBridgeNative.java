package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.StockBridgeRoute;
import com.cirserver.createciraddition.compat.StockBridgeIdle;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import java.util.Collection;
import java.util.List;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.tom.stockbridge.block.entity.BridgeBehaviour;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BridgeBehaviour.class, remap = false)
abstract class MixinStockBridgeNative {
    @WrapOperation(method = "requestItem", require = 1,
            at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/logistics/packagerLink/LogisticsManager;broadcastPackageRequest(Ljava/util/UUID;Lcom/simibubi/create/content/logistics/packagerLink/LogisticallyLinkedBehaviour$RequestType;Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;Lcom/simibubi/create/content/logistics/packager/IdentifiedInventory;Ljava/lang/String;)Z"))
    private boolean cir$broadcast(UUID freq, RequestType type, PackageOrderWithCrafts order,
                                  IdentifiedInventory ignored, String address, Operation<Boolean> call) {
        var origin = ((BlockEntityBehaviour) (Object) this).blockEntity;
        return StockBridgeRoute.from(origin, () -> call.call(freq, type, order, ignored, address));
    }

    @ModifyExpressionValue(method = "getItems", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/logistics/packagerLink/LogisticallyLinkedBehaviour;getAllPresent(Ljava/util/UUID;Z)Ljava/util/Collection;"))
    private Collection<LogisticallyLinkedBehaviour> cir$checkLinks(Collection<LogisticallyLinkedBehaviour> links,
            @Share("idleStock") LocalRef<InventorySummary> previous) {
        if (((BlockEntityBehaviour) (Object) this).blockEntity instanceof StockBridgeIdle.Owner owner) {
            previous.set(owner.cir$unchangedStock(links));
            if (previous.get() != null) return List.of();
        }
        return links;
    }

    @Inject(method = "getItems", at = @At("RETURN"), cancellable = true, require = 1)
    private void cir$reuseStock(CallbackInfoReturnable<InventorySummary> ci,
            @Share("idleStock") LocalRef<InventorySummary> previous) {
        if (previous.get() != null) ci.setReturnValue(previous.get());
    }
}
