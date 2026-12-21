package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.sleep.MachineSleep;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BeltInventory.class, remap = false)
abstract class BeltActivityMixin implements MachineSleep.BeltBuffer {
    @Shadow @Final BeltBlockEntity belt;
    @Shadow @Final private List<?> items;
    @Shadow @Final List<?> toInsert;
    @Shadow @Final List<?> toRemove;
    @Override public boolean cir$empty() { return items.isEmpty() && toInsert.isEmpty() && toRemove.isEmpty(); }

    @Inject(method = {"addItem", "insert", "read", "eject", "ejectAll"}, at = @At("HEAD"), require = 5)
    private void cir$itemsChanged(CallbackInfo ci) {
        MachineSleep.activity(belt);
    }
}
