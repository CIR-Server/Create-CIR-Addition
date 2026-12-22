package com.cirserver.createciraddition.mixin.worldgen;

import com.cirserver.createciraddition.worldgen.TerrainPressure;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChunkTaskPriorityQueue.class, remap = false)
abstract class PlayerTicketQueueMixin implements TerrainPressure.Admission {
    @Shadow private volatile int firstQueue;
    @Unique private volatile int cir$limit = TerrainPressure.NORMAL;

    @Override
    public void cir$playerAdmission(int limit) {
        cir$limit = Math.clamp(limit, 2, TerrainPressure.NORMAL);
    }

    // Only the bound player queue changes. All dispatch, cancellation, release and wake-up stay vanilla.
    @ModifyExpressionValue(method = "pop", at = @At(value = "FIELD",
        target = "Lnet/minecraft/server/level/ChunkTaskPriorityQueue;maxTasks:I"))
    private int cir$admit(int original) {
        // PlayerTicketTracker uses the distance to the nearest player as its priority.
        // Keep all four vanilla slots near arrivals, teleports and dimension changes.
        if (original != TerrainPressure.NORMAL || cir$limit == original) return original;
        return firstQueue <= 3 ? original : cir$limit;
    }
}
