package com.cirserver.createciraddition.mixin.profile;

import com.cirserver.createciraddition.diagnostics.CreateProfiler;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.kinetics.RotationPropagator;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = RotationPropagator.class, remap = false)
abstract class CreateKineticProfileMixin {
    @WrapMethod(method = {"handleAdded", "handleRemoved"})
    private static void cir$measurePropagation(Level level, BlockPos pos, KineticBlockEntity blockEntity,
                                               Operation<Void> original) {
        var session = CreateProfiler.current(level);
        if (session == null || blockEntity == null) {
            original.call(level, pos, blockEntity);
            return;
        }
        long start = System.nanoTime();
        try {
            original.call(level, pos, blockEntity);
        } finally {
            long elapsed = System.nanoTime() - start;
            session.record(CreateProfiler.Group.KINETICS, level, pos.asLong(),
                    String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType())), pos, elapsed);
        }
    }
}
