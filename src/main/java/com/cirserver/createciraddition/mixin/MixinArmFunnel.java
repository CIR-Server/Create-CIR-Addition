package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.config.ModuleManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.logistics.funnel.FunnelBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.InvManipulationBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.simibubi.create.content.kinetics.mechanicalArm.AllArmInteractionPointTypes$FunnelPoint", remap = false)
abstract class MixinArmFunnel {
    // The previous instruction fetched this exact block entity's filter.
    // No caching across simulation, transfer, block replacement or arm calls.
    @WrapOperation(method = "insert", require = 1, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/simibubi/create/foundation/blockEntity/behaviour/BlockEntityBehaviour;get(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lcom/simibubi/create/foundation/blockEntity/behaviour/BehaviourType;)Lcom/simibubi/create/foundation/blockEntity/behaviour/BlockEntityBehaviour;"))
    private BlockEntityBehaviour cir$reuseFunnel(BlockGetter world, BlockPos pos, BehaviourType<?> type,
            Operation<BlockEntityBehaviour> original, @Local FilteringBehaviour filter) {
        if (filter != null && world instanceof ServerLevel && type == InvManipulationBehaviour.TYPE
                && filter.blockEntity instanceof FunnelBlockEntity funnel && !funnel.isRemoved()
                && !funnel.isVirtual() && funnel.getLevel() == world && funnel.getBlockPos().equals(pos)
                && ModuleManager.isEnabled("create")) {
            return BlockEntityBehaviour.get(funnel, InvManipulationBehaviour.TYPE);
        }
        return original.call(world, pos, type);
    }
}
