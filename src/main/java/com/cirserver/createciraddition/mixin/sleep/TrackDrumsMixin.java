package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ControlledContraptionEntity.class, remap = false)
abstract class TrackDrumsMixin {
    @Unique private int cir$session;

    @Inject(method = "tickContraption", at = @At("TAIL"), require = 1)
    private void cir$observe(CallbackInfo ci) {
        if (!MachineEffects.cobble || cir$session == MachineEffects.generation) return;
        var entity = (ControlledContraptionEntity)(Object)this;
        if (!entity.level().isClientSide || entity.getContraption() == null) return;
        if (MachineEffects.dense(entity.getContraption())) MachineEffects.track(entity);
        cir$session = MachineEffects.generation;
    }
}
