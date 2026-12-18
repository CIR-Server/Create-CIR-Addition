package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.FunnelScan;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;
import com.simibubi.create.foundation.ICapabilityProvider;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemVaultBlockEntity.class, remap = false)
abstract class MixinVaultFunnelInvalidation implements FunnelScan.Vault {
    @Shadow protected ICapabilityProvider<IItemHandler> itemCapability;

    @Override
    public void cir$dirtyFunnelScan() {
        if (itemCapability != null && itemCapability.getCapability() instanceof FunnelScan.Owner owner) {
            var hint = owner.cir$scan(false);
            if (hint != null) hint.dirty();
        }
    }

    // Reuse Create's existing controller lookup. No extra searches, capability creation or block updates.
    @ModifyExpressionValue(method = "updateComparators", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/logistics/vault/ItemVaultBlockEntity;getControllerBE()Lcom/simibubi/create/content/logistics/vault/ItemVaultBlockEntity;"))
    private ItemVaultBlockEntity cir$vaultWrite(ItemVaultBlockEntity controller) {
        if (controller instanceof FunnelScan.Vault vault) vault.cir$dirtyFunnelScan();
        return controller;
    }

    @Inject(method = {"clearContent", "read", "notifyMultiUpdated", "setController", "removeController"},
            at = @At("HEAD"), require = 5)
    private void cir$forgetSlots(CallbackInfo ci) {
        cir$dirtyFunnelScan();
    }
}
