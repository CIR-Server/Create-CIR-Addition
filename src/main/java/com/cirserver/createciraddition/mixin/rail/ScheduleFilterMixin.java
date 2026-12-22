package com.cirserver.createciraddition.mixin.rail;

import com.cirserver.createciraddition.rail.RailQueries;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.schedule.destination.FetchPackagesInstruction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {DestinationInstruction.class, FetchPackagesInstruction.class}, remap = false)
public abstract class ScheduleFilterMixin {
    @WrapOperation(method = "start", at = @At(value = "INVOKE", target = "Ljava/lang/String;matches(Ljava/lang/String;)Z"))
    private boolean cir$match(String name, String regex, Operation<Boolean> original) {
        return RailQueries.enabled() ? RailQueries.matches(name, regex) : original.call(name, regex);
    }
}
