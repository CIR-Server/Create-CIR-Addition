package com.cirserver.createciraddition.mixin.sleep;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Reuse renderItems' zero-length return before building any matrices. Never modify the belt. */
@Mixin(value = BeltRenderer.class, remap = false)
abstract class BeltRenderMixin {
    @ModifyExpressionValue(method = "renderItems", at = @At(value = "FIELD",
            target = "Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;beltLength:I"), require = 1)
    private int cir$emptyLength(int length, BeltBlockEntity belt) {
        // Only controllers reach this read. Keep Create's final interpolated handoff visible.
        if (length == 0 || belt.isVirtual() || belt.getClass() != BeltBlockEntity.class) return length;
        var inventory = belt.getInventory();
        return inventory != null && inventory.getTransportedItems().isEmpty() && inventory.getLazyClientItem() == null
                ? 0 : length;
    }
}
