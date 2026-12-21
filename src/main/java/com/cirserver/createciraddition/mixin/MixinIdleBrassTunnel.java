package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.config.ModuleManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.logistics.tunnel.BrassTunnelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BrassTunnelBlockEntity.class, remap = false)
abstract class MixinIdleBrassTunnel {
    @Shadow ItemStack stackToDistribute;
    @Shadow private boolean syncedOutputActive;

    // The timer still decrements. A synchronized empty tunnel may still have work.
    @WrapOperation(method = "tick", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/belt/BeltHelper;getSegmentBE(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;"))
    private BeltBlockEntity cir$skipIdleLookup(LevelAccessor world, BlockPos pos, Operation<BeltBlockEntity> original) {
        if (!syncedOutputActive && stackToDistribute.isEmpty() && world instanceof ServerLevel
                && ModuleManager.isEnabled("create") && !((BrassTunnelBlockEntity) (Object) this).isVirtual()) return null;
        return original.call(world, pos);
    }
}
