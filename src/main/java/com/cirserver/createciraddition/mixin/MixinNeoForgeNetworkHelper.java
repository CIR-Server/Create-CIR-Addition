package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.CreateCIRAddition;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client-side crash guard for Create's contraption storage sync.
 *
 * <p>Create 6.0.10's {@code MountedStorageManager.tick} runs on the client as well and, when a
 * gantry/contraption carrying storage moves, reaches
 * {@code NeoForgeNetworkHelper.sendToClientsTrackingEntity}. Sending a clientbound payload from
 * the client throws {@code IllegalStateException: Cannot send clientbound payloads on the
 * client} and the game dies with "Ticking entity".
 *
 * <p>The helper is the single funnel for that packet, so cancel it on the client only. Dedicated
 * servers never match this branch and keep their normal sync behaviour.
 */
@Pseudo
@Mixin(
   targets = {"net.createmod.catnip.platform.NeoForgeNetworkHelper"},
   remap = false
)
public class MixinNeoForgeNetworkHelper {
   @Inject(
      method = {"sendToClientsTrackingEntity"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void cir$skipClientboundOnClient(CallbackInfo ci) {
      if (FMLEnvironment.dist == Dist.CLIENT) {
         CreateCIRAddition.LOGGER.debug(
            "Create CIR Addition: suppressed clientbound contraption payload on client");
         ci.cancel();
      }
   }
}
