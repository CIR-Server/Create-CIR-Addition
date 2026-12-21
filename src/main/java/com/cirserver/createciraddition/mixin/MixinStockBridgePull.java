package com.cirserver.createciraddition.mixin;

import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import com.cirserver.createciraddition.compat.StockBridgeParcel;
import com.cirserver.createciraddition.compat.StockBridgeSnapshotAccess;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.tom.stockbridge.ae.AEStockBridgeBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AEStockBridgeBlockEntity.class, remap = false)
abstract class MixinStockBridgePull {
    // Only wrap the staging-buffer fill. Do not change order planning, reservation,
    // routing, shortage policy, package IDs or AE2's power/statistics accounting.
    @WrapOperation(method = "pull", require = 1, at = @At(value = "INVOKE", target =
        "Lappeng/api/storage/StorageHelper;poweredExtraction(Lappeng/api/networking/energy/IEnergySource;Lappeng/api/storage/MEStorage;Lappeng/api/stacks/AEKey;JLappeng/api/networking/security/IActionSource;)J"))
    private long cir$fillCurrentParcel(IEnergySource power, MEStorage inventory, AEKey key,
            long capacity, IActionSource source, Operation<Long> original, @Local(argsOnly = true) PackagingRequest order) {
        if (key instanceof AEItemKey item && item.getMaxStackSize() > 1 && capacity > item.getMaxStackSize()
                && ((StockBridgeSnapshotAccess) (Object) this).cir$stockBridgeOptimizationEnabled()) {
            inventory = new StockBridgeParcel(inventory, item.getMaxStackSize());
        }
        long extracted = original.call(power, inventory, key, capacity, source);
        if (StockBridgeParcel.TRACE) {
            com.cirserver.createciraddition.CreateCIRAddition.LOGGER.info(
                    "[CIR] ME to Create order={} item={} remaining={} room={} extracted={} batching={}",
                    order.orderId(), key, order.getCount(), capacity, extracted, inventory instanceof StockBridgeParcel);
        }
        return extracted;
    }
}
