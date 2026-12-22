package com.cirserver.createciraddition.mixin;

import appeng.api.parts.IPart;
import com.cirserver.createciraddition.compat.RedstoneP2PSampling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"appeng.parts.PartPlacement", "appeng.api.parts.PartHelper"}, remap = false)
abstract class MixinRedstoneP2PPlacement {
    // Wait for collision checks and any saved output settings. CableBusContainer.addPart
    // also runs while reading NBT, before the final input/output role is known.
    @Inject(method = {"placePart", "setPart"}, at = @At("RETURN"), require = 0)
    private static void cir$samplePlacedP2P(CallbackInfoReturnable<IPart> result) {
        RedstoneP2PSampling.sample(result.getReturnValue());
    }
}
