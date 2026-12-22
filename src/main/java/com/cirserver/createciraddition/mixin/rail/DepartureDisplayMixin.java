package com.cirserver.createciraddition.mixin.rail;

import com.cirserver.createciraddition.rail.RailQueries;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.display.GlobalTrainDisplayData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {GlobalTrainDisplayData.class}, remap = false)
public abstract class DepartureDisplayMixin {
    @WrapOperation(method = "lambda$prepare$1", at = @At(value = "INVOKE", target = "Ljava/lang/String;matches(Ljava/lang/String;)Z"))
    private static boolean cir$match(String name, String regex, Operation<Boolean> original) {
        return RailQueries.enabled() ? RailQueries.matches(name, regex) : original.call(name, regex);
    }
}
