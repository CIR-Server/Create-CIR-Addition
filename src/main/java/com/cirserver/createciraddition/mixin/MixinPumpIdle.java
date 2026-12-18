package com.cirserver.createciraddition.mixin;

import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.createmod.catnip.data.Couple;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PumpBlockEntity.class, remap = false)
abstract class MixinPumpIdle {
    @Shadow Couple<MutableBoolean> sidesToUpdate;

    // After flow and orientation updates, skip only the two empty pressure callbacks.
    @Inject(method = "tick", at = @At(value = "FIELD",
            target = "Lcom/simibubi/create/content/fluids/pump/PumpBlockEntity;sidesToUpdate:Lnet/createmod/catnip/data/Couple;"),
            cancellable = true, require = 0)
    private void cir$skipCleanSides(CallbackInfo ci) {
        if (sidesToUpdate.getFirst().isFalse() && sidesToUpdate.getSecond().isFalse()) ci.cancel();
    }
}
