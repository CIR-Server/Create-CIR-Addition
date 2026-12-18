package com.cirserver.createciraddition.mixin;

import com.tom.stockbridge.util.StockBridgeInventory;
import net.minecraft.world.SimpleContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = StockBridgeInventory.class, remap = false)
abstract class MixinStockBridgeInventory {
    @Shadow private SimpleContainer insert;
    @Unique private boolean cir$knownEmpty;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void cir$watchBuffer(CallbackInfo ci) {
        insert.addListener(buffer -> cir$knownEmpty = false);
    }

    @Inject(method = "read", at = @At("RETURN"), require = 1)
    private void cir$reload(CallbackInfo ci) {
        cir$knownEmpty = false;
    }

    // InvWrapper changes notify SimpleContainer. Never cache a nonempty or blocked input.
    @Inject(method = "isInsertEmpty", at = @At("HEAD"), cancellable = true, require = 1)
    private void cir$skipEmptySlots(CallbackInfoReturnable<Boolean> ci) {
        if (cir$knownEmpty) ci.setReturnValue(true);
    }

    @Inject(method = "isInsertEmpty", at = @At("RETURN"), require = 1)
    private void cir$rememberEmpty(CallbackInfoReturnable<Boolean> ci) {
        cir$knownEmpty = ci.getReturnValueZ();
    }
}
