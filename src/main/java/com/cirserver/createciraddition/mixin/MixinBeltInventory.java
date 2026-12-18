package com.cirserver.createciraddition.mixin;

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
abstract class MixinBeltInventory {
    @Shadow @Final private List<?> items;
    @Shadow @Final BeltBlockEntity belt;

    // Insertions, removals, lazy items and direction reversals have run at this point.
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"),
            cancellable = true, require = 0)
    private void cir$skipEmptyTransport(CallbackInfo ci) {
        if (items.isEmpty() && !belt.getLevel().isClientSide) ci.cancel();
    }
}
