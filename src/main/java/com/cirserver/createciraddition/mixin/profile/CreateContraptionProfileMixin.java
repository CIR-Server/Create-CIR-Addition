package com.cirserver.createciraddition.mixin.profile;

import com.cirserver.createciraddition.diagnostics.CreateProfiler;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = AbstractContraptionEntity.class, remap = false)
abstract class CreateContraptionProfileMixin {
    @WrapMethod(method = "tick")
    private void cir$measureContraption(Operation<Void> original) {
        var contraption = (AbstractContraptionEntity) (Object) this;
        var session = CreateProfiler.current(contraption.level());
        if (session == null) {
            original.call();
            return;
        }
        long start = System.nanoTime();
        try {
            original.call();
        } finally {
            long elapsed = System.nanoTime() - start;
            session.record(CreateProfiler.Group.CONTRAPTIONS, contraption.level(), contraption.getUUID(),
                    String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(contraption.getType())),
                    contraption.blockPosition(), elapsed);
        }
    }
}
