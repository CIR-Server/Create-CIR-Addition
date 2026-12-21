package com.cirserver.createciraddition.mixin;

import appeng.me.cells.BasicCellInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CirMixinPlugin adds NeoEcoAE's optional StorageListingVersion interface
 * only for the audited pair of versions. Use the cell itself as its identity.
 */
@Mixin(value = BasicCellInventory.class, remap = false)
public abstract class MixinBasicCellListing {
    @Unique private long cir$cellListingVersion;

    @Unique
    public long neoecoae$listingVersion() {
        return cir$cellListingVersion;
    }

    // In AE2 19.2.20 both innerInsert and extract call saveChanges after changing
    // the live map but before the host is notified. persist() can be deferred.
    // Never publish a delta: on change NeoEcoAE must enumerate this cell again.
    @Inject(method = "saveChanges()V", at = @At("HEAD"), require = 1)
    private void cir$invalidateCellListing(CallbackInfo ci) {
        cir$cellListingVersion++;
    }
}
