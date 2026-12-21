package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.IdleRenderer;
import com.cirserver.createciraddition.sleep.MachineSleep;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevent a shader or resource reload from recreating a hidden instance. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.impl.visualization.storage.BlockEntityStorage", remap = false)
abstract class FlywheelStorageMixin {
    @Shadow @Final private Long2ObjectMap<?> posLookup;

    @ModifyReturnValue(method = "willAccept(Lnet/minecraft/world/level/block/entity/BlockEntity;)Z",
            at = @At("RETURN"), require = 1)
    private boolean cir$acceptVisible(boolean original, BlockEntity be) {
        return original && (!(be instanceof MachineSleep.Member member) || !member.cir$hidden());
    }

    // Sable 2.0.6 delegates directly to Storage.remove, bypassing the position index.
    // Stay on Flywheel's queue thread and never remove a replacement at the same position.
    @Inject(method = "remove(Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At("RETURN"), require = 1)
    private void cir$forgetDeletedVisual(BlockEntity be, CallbackInfo ci) {
        if (!(be instanceof MachineSleep.Member member) || !member.cir$hidden()) return;
        long pos = be.getBlockPos().asLong();
        Object visual = posLookup.get(pos);
        if (visual != null && IdleRenderer.deletedSableVisual(visual, be) && posLookup.get(pos) == visual)
            posLookup.remove(pos);
    }
}
