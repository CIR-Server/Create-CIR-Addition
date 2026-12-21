package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.config.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   targets = {"com.simibubi.create.foundation.blockEntity.SmartBlockEntity"},
   remap = false
)
public abstract class MixinSmartBlockEntity {
   @Unique
   private int cir$syncCounter = 0;
   @Unique
   private static final int SYNC_INTERVAL = 3;

   public MixinSmartBlockEntity() {
   }

   @Inject(
      method = {"sendData"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void cir$onSendData(CallbackInfo ci) {
      if (ModuleManager.isEnabled("create")) {
         this.cir$syncCounter++;
         if (this.cir$syncCounter >= 2147483646) {
            this.cir$syncCounter = 0;
         }

         if (this.cir$syncCounter % 3 != 0) {
            ci.cancel();
         }
      }
   }

   @Inject(
      method = {"notifyUpdate"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void cir$onNotifyUpdate(CallbackInfo ci) {
      if (ModuleManager.isEnabled("create")) {
         if (this.cir$syncCounter % 3 != 0) {
            ci.cancel();
         }
      }
   }
}
