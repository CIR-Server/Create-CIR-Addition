package com.cirserver.createciraddition.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BeltBlockEntity.class, remap = false)
public abstract class MixinBeltBlockEntity {
    // The passenger cleanup is the last operation in Create 6.0.10. Keep all
    // belt initialization, inventory ticks and regular entity transport intact.
    @Inject(method = "tick", at = @At(value = "NEW", target = "java/util/ArrayList"),
            cancellable = true, require = 0)
    private void cir$skipEmptyPassengerLoop(CallbackInfo ci) {
        var belt = (BeltBlockEntity) (Object) this;
        if (!belt.getLevel().isClientSide && belt.passengers != null && belt.passengers.isEmpty()) ci.cancel();
    }
}
