package com.cirserver.createciraddition.mixin;

import appeng.parts.p2p.P2PTunnelPart;
import com.cirserver.createciraddition.compat.RedstoneP2PSampling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "appeng.parts.p2p.P2PTunnelPart", remap = false)
abstract class MixinRedstoneP2PAttunement {
    @Inject(method = "onUseItemOn", at = @At("RETURN"), require = 0)
    private void cir$sampleAttunedP2P(CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ()) return;
        // A tuning item replaces the part. A memory card can change its role in place.
        // Resolve the final part only after AE2 has finished assigning the frequency.
        var prior = (P2PTunnelPart<?>) (Object) this;
        var host = prior.getHost();
        if (host != null && prior.getSide() != null) {
            RedstoneP2PSampling.sample(host.getPart(prior.getSide()));
        }
    }
}
