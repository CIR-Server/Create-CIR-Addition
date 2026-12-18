package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.StockBridgeRoute;
import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FactoryPanelBehaviour.class, remap = false)
abstract class MixinStockBridgePanel {
    @WrapOperation(method = "tryRestock", require = 1,
            at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/logistics/packagerLink/LogisticsManager;broadcastPackageRequest(Ljava/util/UUID;Lcom/simibubi/create/content/logistics/packagerLink/LogisticallyLinkedBehaviour$RequestType;Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;Lcom/simibubi/create/content/logistics/packager/IdentifiedInventory;Ljava/lang/String;)Z"))
    private boolean cir$broadcast(UUID freq, RequestType type, PackageOrderWithCrafts order,
                                  IdentifiedInventory ignored, String address, Operation<Boolean> call) {
        var origin = ((BlockEntityBehaviour) (Object) this).blockEntity;
        return StockBridgeRoute.from(origin, () -> call.call(freq, type, order, ignored, address));
    }

    @WrapOperation(method = "tickRequests", require = 1,
            at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/logistics/packagerLink/LogisticsManager;findPackagersForRequest(Ljava/util/UUID;Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;Lcom/simibubi/create/content/logistics/packager/IdentifiedInventory;Ljava/lang/String;)Lcom/google/common/collect/Multimap;"))
    private Multimap<PackagerBlockEntity, PackagingRequest> cir$panel(UUID freq, PackageOrderWithCrafts order,
            IdentifiedInventory ignored, String address, Operation<Multimap<PackagerBlockEntity, PackagingRequest>> call) {
        var origin = ((BlockEntityBehaviour) (Object) this).blockEntity;
        return StockBridgeRoute.from(origin, () -> call.call(freq, order, ignored, address));
    }
}
