package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.FunnelScan;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.VersionedInventoryWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

// A single empty-prefix hint per inventory. Nothing is registered globally or persisted.
@Mixin(value = VersionedInventoryWrapper.class, remap = false)
abstract class MixinFunnelSource implements FunnelScan.Owner {
    @Unique private FunnelScan cir$cursor;

    @Override
    public FunnelScan cir$scan(boolean create) {
        if (create && cir$cursor == null) cir$cursor = new FunnelScan();
        return cir$cursor;
    }
}
