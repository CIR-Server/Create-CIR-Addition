package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.quantum.QuantumScan;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "appeng.blockentity.qnb.QuantumBridgeBlockEntity", remap = false)
public abstract class MixinQuantumBridge {
    @Inject(method = "updateStatus", at = @At("TAIL"), require = 1)
    private void cir$onStatusUpdate(CallbackInfo ci) {
        // The center is part five of nine. Do not modify the world during assembly or unload.
        QuantumScan.changed((BlockEntity) (Object) this);
    }
}
