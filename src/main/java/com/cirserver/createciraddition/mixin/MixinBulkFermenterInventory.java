package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.FunnelScan;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "com.jesz.createdieselgenerators.content.bulk_fermenter.BulkFermenterInventoryWrapper", remap = false)
abstract class MixinBulkFermenterInventory implements FunnelScan.Wrapped {
    @Shadow private IItemHandlerModifiable itemHandler;

    @Override public IItemHandler cir$inventory() { return itemHandler; }
}
