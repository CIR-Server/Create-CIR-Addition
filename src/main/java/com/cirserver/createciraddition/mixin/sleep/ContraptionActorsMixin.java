package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import com.cirserver.createciraddition.client.MachineVisuals;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer;
import com.simibubi.create.foundation.virtualWorld.VirtualRenderWorld;
import java.util.List;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only the fallback draw path. The authoritative actor list and the Flywheel plan are untouched here. */
@Mixin(value = ContraptionEntityRenderer.class, remap = false)
abstract class ContraptionActorsMixin {
    @ModifyExpressionValue(method = "renderActors", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/contraptions/Contraption;getActors()Ljava/util/List;"), require = 1)
    private static List<?> cir$drawList(List<?> original, Level level, VirtualRenderWorld renderWorld,
                                       Contraption contraption) {
        if (!MachineEffects.cobble || !(contraption instanceof MachineEffects.DrillBank bank)
                || !bank.cir$drillBank() || !MachineVisuals.supported(level)) return original;
        return bank.cir$fallback(original, level);
    }
}
