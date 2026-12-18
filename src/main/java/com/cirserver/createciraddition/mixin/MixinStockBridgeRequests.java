package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.StockBridgeRoute;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.StockCheckingBlockEntity;
import java.util.UUID;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Redstone requesters and stock tickers share StockCheckingBlockEntity.
@Mixin(value = StockCheckingBlockEntity.class, remap = false)
abstract class MixinStockBridgeRequests {
    @WrapOperation(method = "broadcastPackageRequest(Lcom/simibubi/create/content/logistics/packagerLink/LogisticallyLinkedBehaviour$RequestType;Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;Lcom/simibubi/create/content/logistics/packager/IdentifiedInventory;Ljava/lang/String;)Z", require = 1,
            at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/logistics/packagerLink/LogisticsManager;broadcastPackageRequest(Ljava/util/UUID;Lcom/simibubi/create/content/logistics/packagerLink/LogisticallyLinkedBehaviour$RequestType;Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;Lcom/simibubi/create/content/logistics/packager/IdentifiedInventory;Ljava/lang/String;)Z"))
    private boolean cir$broadcast(UUID freq, RequestType type, PackageOrderWithCrafts order,
                                  IdentifiedInventory ignored, String address, Operation<Boolean> call) {
        var origin = (BlockEntity) (Object) this;
        return StockBridgeRoute.from(origin, () -> call.call(freq, type, order, ignored, address));
    }
}
