package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.StockBridgeRoute;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LogisticsManager.class, remap = false)
abstract class MixinStockBridgePlan {
    @Inject(method = "findPackagersForRequest", at = @At("HEAD"), require = 1)
    private static void cir$begin(CallbackInfoReturnable<?> ci, @Share("route") LocalRef<StockBridgeRoute> route) {
        route.set(StockBridgeRoute.take());
    }

    // Only the two availableLinks.add calls. Skip item stacks, group members and usedLinks.
    @WrapOperation(method = "findPackagersForRequest", require = 2, at = {
            @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 2),
            @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 3)})
    private static boolean cir$choose(List<LogisticallyLinkedBehaviour> candidates, Object link, Operation<Boolean> add,
                                      @Share("route") LocalRef<StockBridgeRoute> route) {
        var plan = route.get();
        if (plan != null) candidates = plan.destination(candidates, (LogisticallyLinkedBehaviour) link);
        return add.call(candidates, link);
    }

    @Inject(method = "findPackagersForRequest", require = 1,
            at = @At(value = "NEW", target = "org/apache/commons/lang3/mutable/MutableBoolean", ordinal = 0))
    private static void cir$finish(CallbackInfoReturnable<?> ci, @Share("route") LocalRef<StockBridgeRoute> route) {
        if (route.get() != null) route.get().finish();
    }
}
