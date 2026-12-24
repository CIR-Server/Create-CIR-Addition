package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineSounds;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.fluids.tank.BoilerData;
import net.minecraft.core.Vec3i;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BoilerData.class, remap = false)
abstract class BoilerSoundMixin {
    // After Create's per-side sound pool. Neither trains nor backtanks use this callback.
    @WrapWithCondition(method = "lambda$new$0", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
    private boolean cir$boilerHiss(Level level, double x, double y, double z, SoundEvent sound, SoundSource source,
                                   float volume, float pitch, boolean delayed) {
        return !MachineSounds.hiss(level, x, y, z, sound, source, volume, pitch, delayed);
    }

    @WrapWithCondition(method = "lambda$new$0", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/AllSoundEvents$SoundEntry;playAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/Vec3i;FFZ)V"))
    private boolean cir$boilerSteam(AllSoundEvents.SoundEntry sound, Level level, Vec3i pos,
                                    float volume, float pitch, boolean delayed) {
        return !MachineSounds.steam(sound, level, pos, volume, pitch, delayed);
    }
}
