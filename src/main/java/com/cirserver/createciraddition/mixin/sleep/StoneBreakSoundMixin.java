package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineSounds;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(LevelRenderer.class)
abstract class StoneBreakSoundMixin {
    @WrapWithCondition(method = "levelEvent", require = 1, slice = @Slice(
            from = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/SoundType;getBreakSound()Lnet/minecraft/sounds/SoundEvent;"),
            to = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addDestroyBlockEffect(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;playLocalSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
    private boolean cir$stoneBreak(ClientLevel level, BlockPos pos, SoundEvent sound, SoundSource category,
                                   float volume, float pitch, boolean delayed) {
        return !MachineSounds.stoneBreak(level, pos, sound, category, volume, pitch, delayed);
    }
}
