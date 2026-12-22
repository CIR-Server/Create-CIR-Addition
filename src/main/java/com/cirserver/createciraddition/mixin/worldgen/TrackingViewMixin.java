package com.cirserver.createciraddition.mixin.worldgen;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.worldgen.FlightTracker;
import com.cirserver.createciraddition.worldgen.ViewDelta;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChunkMap.class, remap = false)
abstract class TrackingViewMixin {
    @WrapOperation(method = "applyChunkTrackingView", require = 1, allow = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkTrackingView;difference("
                    + "Lnet/minecraft/server/level/ChunkTrackingView;Lnet/minecraft/server/level/ChunkTrackingView;"
                    + "Ljava/util/function/Consumer;Ljava/util/function/Consumer;)V"))
    private void cir$movingViewDelta(ChunkTrackingView before, ChunkTrackingView after,
            Consumer<ChunkPos> add, Consumer<ChunkPos> drop, Operation<Void> original,
            @Local(argsOnly = true) ServerPlayer player) {
        if (CirConfig.SPEC.isLoaded() && CirConfig.FAST_FLIGHT_TRACKING.get()
                && FlightTracker.isFast(player) && ViewDelta.tryDifference(before, after, add, drop)) return;
        original.call(before, after, add, drop);
    }
}
