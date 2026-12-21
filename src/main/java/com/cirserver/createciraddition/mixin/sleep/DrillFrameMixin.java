package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.render.ActorVisual;
import com.simibubi.create.content.contraptions.render.ContraptionVisual;
import com.simibubi.create.content.kinetics.drill.DrillActorVisual;
import java.util.ArrayList;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only filter the list supplied to Flywheel's frame plan. The tick plan always sees every actor. */
@Mixin(value = ContraptionVisual.class, remap = false)
abstract class DrillFrameMixin {
    @Shadow @Final protected List<ActorVisual> actors;
    @Unique private List<ActorVisual> cir$betweenTicks;
    @Unique private int cir$actorCount;
    @Unique private int cir$frame;

    @Inject(method = "setupChildren", at = @At("RETURN"), require = 1)
    private void cir$collect(CallbackInfo ci, @Local(argsOnly = true) Contraption contraption) {
        cir$betweenTicks = null;
        if (!MachineEffects.dense(contraption)) return;
        var remaining = new ArrayList<ActorVisual>();
        for (var actor : actors) {
            if (((Object) actor).getClass() != DrillActorVisual.class) remaining.add(actor);
        }
        if (remaining.size() == actors.size()) return;
        cir$betweenTicks = remaining;
        cir$actorCount = actors.size();
        cir$frame = MachineEffects.epoch - 1;
    }

    // Create 6.0.10's planFrame supplier runs after beginFrame, including any child rebuild.
    @ModifyReturnValue(method = "lambda$planFrame$2()Ljava/util/List;", at = @At("RETURN"), require = 1)
    private List<ActorVisual> cir$dispatch(List<ActorVisual> all) {
        if (cir$betweenTicks == null || !MachineEffects.cobble || all != actors || all.size() != cir$actorCount) return all;
        int now = MachineEffects.epoch;
        if (cir$frame == now) return cir$betweenTicks;
        cir$frame = now;
        return all;
    }
}
