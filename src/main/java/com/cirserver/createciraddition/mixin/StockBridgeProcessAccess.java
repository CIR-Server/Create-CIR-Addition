package com.cirserver.createciraddition.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.CraftingTreeProcess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = CraftingTreeProcess.class, remap = false)
public interface StockBridgeProcessAccess {
    @Accessor("details")
    IPatternDetails cir$pattern();
}
