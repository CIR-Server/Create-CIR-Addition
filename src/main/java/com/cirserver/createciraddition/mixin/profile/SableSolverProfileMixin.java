package com.cirserver.createciraddition.mixin.profile;

import com.cirserver.createciraddition.diagnostics.CreateProfiler;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "dev.ryanhcode.sable.physics.impl.rapier.RapierPhysicsPipeline", remap = false)
abstract class SableSolverProfileMixin {
    @Shadow @Final private ServerLevel level;

    @WrapMethod(method = "physicsTick", require = 0)
    private void cir$measureSolver(double timestep, Operation<Void> original) {
        var session = CreateProfiler.current(level);
        if (session == null) {
            original.call(timestep);
            return;
        }
        long start = System.nanoTime();
        try {
            original.call(timestep);
        } finally {
            session.record(CreateProfiler.Group.SABLE_SOLVER, level, 0, "Rapier", null,
                    System.nanoTime() - start);
        }
    }
}
