package com.cirserver.createciraddition.mixin.profile;

import com.cirserver.createciraddition.diagnostics.CreateProfiler;
import com.cirserver.createciraddition.diagnostics.SableDiagnostics;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "dev.ryanhcode.sable.sublevel.ServerSubLevel", remap = false)
abstract class SableStructureProfileMixin {
    @Shadow public abstract ServerLevel getLevel();

    @WrapMethod(method = "tick", require = 0)
    private void cir$measureStructure(Operation<Void> original) {
        var level = getLevel();
        var session = CreateProfiler.current(level);
        if (session == null) {
            original.call();
            return;
        }
        long start = System.nanoTime();
        try {
            original.call();
        } finally {
            SableDiagnostics.recordStructure(session, level, this, System.nanoTime() - start);
        }
    }
}
