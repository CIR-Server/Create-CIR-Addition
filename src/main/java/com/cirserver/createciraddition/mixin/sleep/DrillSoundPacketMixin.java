package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineSounds;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.LevelEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class DrillSoundPacketMixin {
    // Both invocations are after PacketUtils.ensureRunningOnSameThread.
    @WrapWithCondition(method = "handleSoundEvent", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V"))
    private boolean cir$drillHit(ClientLevel level, Player player, double x, double y, double z,
                                 Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed) {
        return !MachineSounds.hit(level, x, y, z, sound, category, volume, pitch, seed);
    }

    @WrapOperation(method = "handleLevelEvent", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;levelEvent(ILnet/minecraft/core/BlockPos;I)V"))
    private void cir$drillEvent(ClientLevel level, int type, BlockPos pos, int data, Operation<Void> original) {
        boolean marked = type == LevelEvent.PARTICLES_DESTROY_BLOCK && MachineSounds.beginBreak(level, pos, data);
        try {
            original.call(level, type, pos, data);
        } finally {
            if (marked) MachineSounds.endBreak();
        }
    }
}
