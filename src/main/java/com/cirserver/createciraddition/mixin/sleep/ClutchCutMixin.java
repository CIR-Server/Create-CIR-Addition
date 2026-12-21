package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.sleep.MachineSleep;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.transmission.ClutchBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ClutchBlock.class, remap = false)
abstract class ClutchCutMixin {
    @WrapOperation(method = "neighborChanged", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/transmission/ClutchBlock;detachKinetics(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Z)V"))
    private void cir$cut(ClutchBlock clutch, Level world, BlockPos pos, boolean wasPowered, Operation<Void> original) {
        var cut = !wasPowered && CirConfig.extremeEnabled() && world instanceof ServerLevel level
                ? MachineSleep.beforeCut(level, pos) : null;
        original.call(clutch, world, pos, wasPowered);
        if (cut != null) cut.afterCut();
    }
}
