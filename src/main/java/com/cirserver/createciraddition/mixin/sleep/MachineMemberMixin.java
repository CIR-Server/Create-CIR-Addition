package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.sleep.MachineSleep;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KineticBlockEntity.class, remap = false)
abstract class MachineMemberMixin implements MachineSleep.Member {
    @Unique private MachineSleep cir$owner;
    @Unique private volatile boolean cir$hidden;
    @Override public MachineSleep cir$owner() { return cir$owner; }
    @Override public void cir$owner(MachineSleep value) { cir$owner = value; }
    @Override public boolean cir$hidden() { return cir$hidden; }
    @Override public void cir$hidden(boolean value) { cir$hidden = value; }

    // These are topology changes, not per-tick polls. Wake before Create propagates motion.
    @Inject(method = {"setSpeed", "setSource", "setNetwork", "removeSource", "clearKineticInformation",
            "warnOfMovement", "onSpeedChanged"}, at = @At("HEAD"), require = 7)
    private void cir$networkChanged(CallbackInfo ci) {
        if (cir$owner != null) cir$owner.invalidate();
    }
}
