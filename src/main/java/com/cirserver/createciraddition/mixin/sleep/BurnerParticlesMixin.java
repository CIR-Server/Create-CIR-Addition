package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlazeBurnerBlockEntity.class, remap = false)
abstract class BurnerParticlesMixin {
    @WrapWithCondition(method = "tick", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/processing/burner/BlazeBurnerBlockEntity;spawnParticles(Lcom/simibubi/create/content/processing/burner/BlazeBurnerBlock$HeatLevel;D)V"))
    private boolean cir$boilerSmoke(BlazeBurnerBlockEntity burner, BlazeBurnerBlock.HeatLevel heat, double burst) {
        if (!MachineEffects.boiler || (MachineEffects.epoch + burner.getBlockPos().hashCode() & 3) == 0) return true;
        var level = burner.getLevel();
        return level == null || !level.isClientSide || !(level.getBlockState(burner.getBlockPos().above()).getBlock() instanceof FluidTankBlock);
    }
}
