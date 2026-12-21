package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.sleep.MachineSleep;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MillstoneBlockEntity.class, remap = false)
abstract class MillstoneActivityMixin {
    // Both the capability and direct belt insertion keep the original slot semantics.
    @WrapOperation(method = "<init>", require = 2, at = @At(value = "NEW",
            target = "(I)Lnet/neoforged/neoforge/items/ItemStackHandler;"))
    private ItemStackHandler cir$watch(int slots, Operation<ItemStackHandler> original) {
        return CirConfig.extremeEnabled() ? new MachineSleep.MillSlots(slots, (MillstoneBlockEntity) (Object) this)
                : original.call(slots);
    }

    @Inject(method = "clearContent", at = @At("HEAD"), require = 1)
    private void cir$cleared(CallbackInfo ci) { MachineSleep.activity((MillstoneBlockEntity) (Object) this); }
}
