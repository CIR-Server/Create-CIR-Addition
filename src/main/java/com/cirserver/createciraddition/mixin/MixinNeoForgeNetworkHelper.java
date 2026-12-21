package com.cirserver.createciraddition.mixin;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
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
 * <p>Inspect the entity's logical side. A single-player server also runs in the client JVM
 * and must deliver its contraption and mounted-storage updates to the local player.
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
   private void cir$skipClientboundOnClient(Entity entity, CustomPacketPayload payload, CallbackInfo ci) {
      if (entity.level().isClientSide) ci.cancel();
   }
}
