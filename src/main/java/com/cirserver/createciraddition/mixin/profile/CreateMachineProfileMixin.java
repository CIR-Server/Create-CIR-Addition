package com.cirserver.createciraddition.mixin.profile;

import com.cirserver.createciraddition.diagnostics.CreateProfiler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SmartBlockEntityTicker.class, remap = false)
abstract class CreateMachineProfileMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/foundation/blockEntity/SmartBlockEntity;tick()V"))
    private void cir$measureTicker(SmartBlockEntity blockEntity, Operation<Void> original) {
        var level = blockEntity.getLevel();
        var session = CreateProfiler.current(level);
        if (session == null) {
            original.call(blockEntity);
            return;
        }
        long start = System.nanoTime();
        try {
            original.call(blockEntity);
        } finally {
            long elapsed = System.nanoTime() - start;
            var pos = blockEntity.getBlockPos();
            session.record(CreateProfiler.Group.MACHINES, level, pos.asLong(),
                    String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType())), pos, elapsed);
        }
    }
}
