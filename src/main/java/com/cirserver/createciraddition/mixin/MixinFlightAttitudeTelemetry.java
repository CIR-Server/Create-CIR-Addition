package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.FlightTelemetry;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"ace.flight.block.AttitudeHoldBlockEntity", "ace.flight.block.HudProjectorBlockEntity"}, remap = false)
abstract class MixinFlightAttitudeTelemetry {
    @WrapOperation(method = "refreshDisplayedAttitude", at = @At(value = "INVOKE", target = FlightTelemetry.QUERY), require = 1)
    private static Object cir$body(Level level, BlockPos pos, BlockEntity controller, Operation<Object> original) {
        return FlightTelemetry.lookup(level, pos, controller, original);
    }
}
