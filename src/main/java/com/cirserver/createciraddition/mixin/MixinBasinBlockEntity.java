package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.config.ModuleManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BasinBlockEntity.class, remap = false)
abstract class MixinBasinBlockEntity {
    // Both behaviour lookups follow the same outlet lookup with no transfer in between.
    // Reuse only during this call, including when the outlet is changed next tick.
    @WrapOperation(method = "tryClearingSpoutputOverflow", require = 2, at = @At(value = "INVOKE",
        target = "Lcom/simibubi/create/foundation/blockEntity/behaviour/BlockEntityBehaviour;get(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lcom/simibubi/create/foundation/blockEntity/behaviour/BehaviourType;)Lcom/simibubi/create/foundation/blockEntity/behaviour/BlockEntityBehaviour;"))
    private BlockEntityBehaviour cir$useOutlet(BlockGetter level, BlockPos pos, BehaviourType<?> type,
            Operation<BlockEntityBehaviour> original, @Local BlockEntity outlet) {
        if (level instanceof ServerLevel && outlet.getLevel() == level && !outlet.isRemoved()
                && outlet.getBlockPos().equals(pos) && ModuleManager.isEnabled("create")) {
            return BlockEntityBehaviour.get(outlet, type);
        }
        return original.call(level, pos, type);
    }
}
