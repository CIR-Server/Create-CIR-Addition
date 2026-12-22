package com.cirserver.createciraddition.mixin.worldgen;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.worldgen.FlightTracker;
import com.cirserver.createciraddition.worldgen.TerrainPressure;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ChunkMap.class, remap = false)
abstract class TerrainPressureMixin {
    @Shadow @Final ServerLevel level;
    @Unique private int cir$fresh;
    @Unique private int cir$elapsed;
    @Unique private TerrainPressure cir$pressure;
    @Unique private TerrainPressure.Admission cir$admission;

    @Inject(method = "createEmptyChunk", at = @At("RETURN"))
    private void cir$countFresh(ChunkPos pos, CallbackInfoReturnable<ChunkAccess> ci) {
        cir$fresh++;
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    private void cir$pace(BooleanSupplier hasTime, CallbackInfo ci) {
        if (++cir$elapsed < 10) return;
        cir$elapsed = 0;
        int fresh = cir$fresh;
        cir$fresh = 0;
        if (cir$pressure == null && fresh < 8) return;

        var server = level.getServer();
        var clock = server.tickRateManager();
        if (fresh < 8 || !CirConfig.SPEC.isLoaded() || !CirConfig.TERRAIN_BACKPRESSURE.get()
                || clock.isFrozen() || clock.isSprinting() || level.players().isEmpty()) {
            if (cir$pressure != null) {
                cir$admission.cir$playerAdmission(TerrainPressure.NORMAL);
                cir$pressure = null;
            }
            return;
        }

        if (cir$admission == null) {
            // Bind by ownership, never by queue name, priority or the number 4 alone.
            var owner = ((ChunkMap) (Object) this).getDistanceManager();
            if (!(owner instanceof DistanceTickets tickets)
                    || !(tickets.cir$playerTickets() instanceof SorterQueues sorter)
                    || sorter.cir$queues().size() != 1
                    || !(sorter.cir$queues().values().iterator().next() instanceof TerrainPressure.Admission queue)) return;
            cir$admission = queue;
        }
        if (cir$pressure == null) cir$pressure = new TerrainPressure();
        boolean fast = CirConfig.FAST_FLIGHT_TRACKING.get();
        if (fast) {
            for (var player : level.players()) {
                if (!FlightTracker.isFast(player)) {
                    fast = false;
                    break;
                }
            }
        }
        int limit = cir$pressure.sample(fresh, server.getCurrentSmoothedTickTime(), clock.millisecondsPerTick(), fast);
        // A distant explorer must not impose the lowest rate on ordinary players in the same dimension.
        if (!fast && level.players().size() > 1) limit = Math.max(3, limit);
        cir$admission.cir$playerAdmission(limit);
    }
}
