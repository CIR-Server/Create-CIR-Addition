package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
abstract class StoneShardsMixin {
    @Inject(method = "destroy", at = @At("HEAD"), cancellable = true, require = 1)
    private void cir$shards(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (MachineEffects.cobble && MachineEffects.skipShards(pos, state)) ci.cancel();
    }
}
