package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.simibubi.create.content.kinetics.steamEngine.SteamEngineBlockEntity;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SteamEngineBlockEntity.class, remap = false)
abstract class EngineSteamMixin {
    @Unique private int cir$jets;

    // Preserve angle tracking and boiler sound queuing in spawnParticles.
    @WrapWithCondition(method = "spawnParticles", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean cir$steam(Level level, ParticleOptions effect, double x, double y, double z, double dx, double dy, double dz) {
        return !MachineEffects.boiler || ((cir$jets++ + ((SteamEngineBlockEntity)(Object)this).getBlockPos().hashCode()) & 3) == 0;
    }
}
