package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import com.cirserver.createciraddition.client.MachineVisuals;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.kinetics.steamEngine.PoweredShaftBlockEntity;
import com.simibubi.create.content.kinetics.steamEngine.SteamEngineBlockEntity;
import com.simibubi.create.content.kinetics.steamEngine.SteamEngineVisual;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SteamEngineVisual.class, remap = false)
abstract class EngineFrameMixin {
    @Unique private int cir$frame = MachineEffects.epoch - 1;
    @Unique private BlockPos cir$position;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void cir$locate(CallbackInfo ci, @Local(argsOnly = true) SteamEngineBlockEntity engine) {
        cir$position = MachineVisuals.fixedPosition(this, engine);
    }

    // The constructor, relighting and the steam engine's own tick always run normally.
    @WrapWithCondition(method = "beginFrame", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/steamEngine/SteamEngineVisual;animate()V"), require = 1)
    private boolean cir$animate(SteamEngineVisual visual, @Coerce Object context) {
        if (!MachineEffects.boiler) return true;
        int now = MachineEffects.epoch;
        if (cir$frame == now) return false;
        // Do not consume this tick's animation while off screen. Turning back must update immediately.
        if (cir$position != null && MachineVisuals.outside(context, cir$position)) return false;
        cir$frame = now;
        return true;
    }

    // A non-null angle means Create just resolved its target shaft in this very call.
    @WrapOperation(method = "animate", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/steamEngine/SteamEngineBlockEntity;getShaft()Lcom/simibubi/create/content/kinetics/steamEngine/PoweredShaftBlockEntity;"), require = 1)
    private PoweredShaftBlockEntity cir$sameShaft(SteamEngineBlockEntity engine, Operation<PoweredShaftBlockEntity> original,
                                                 @Local Float angle) {
        if (MachineEffects.boiler && angle != null && engine.getClass() == SteamEngineBlockEntity.class) {
            var shaft = engine.target.get();
            if (shaft != null && !shaft.isRemoved()) return shaft;
        }
        return original.call(engine);
    }
}
