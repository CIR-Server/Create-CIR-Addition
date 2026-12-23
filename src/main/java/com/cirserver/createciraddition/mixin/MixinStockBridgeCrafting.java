package com.cirserver.createciraddition.mixin;

import appeng.api.config.Actionable;
import appeng.crafting.CraftingTreeNode;
import appeng.crafting.CraftingTreeProcess;
import appeng.crafting.inv.CraftingSimulationState;
import com.cirserver.createciraddition.compat.StockBridgeCraftingSupport;
import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.config.ModuleManager;
import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.sugar.Local;
import com.tom.stockbridge.ae.AERemoteItemKey;
import com.tom.stockbridge.ae.VirtualPattern;
import java.util.ArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Only AE2's alternative-pattern loop runs here, after available ME inputs are deducted. */
@Mixin(value = CraftingTreeNode.class, remap = false)
abstract class MixinStockBridgeCrafting {
    @Shadow @Final private long amount;

    @ModifyReceiver(method = StockBridgeCraftingSupport.REQUEST, require = 1, allow = 1,
            at = @At(value = "INVOKE", target = "Ljava/util/ArrayList;iterator()Ljava/util/Iterator;"))
    private ArrayList<CraftingTreeProcess> cir$preferCrafting(ArrayList<CraftingTreeProcess> candidates,
            @Local(argsOnly = true) CraftingSimulationState inventory,
            @Local(argsOnly = true) long requestedAmount) {
        // Use AE2's remaining request argument and per-craft amount instead of a compiler-specific local.
        long totalRequestedItems = requestedAmount * amount;
        // Do not touch a single-pattern plan, non-bridge priorities, or a bridge already ranked last.
        if (totalRequestedItems <= 0) return candidates;
        VirtualPattern bridge = null;
        for (int i = 0; i < candidates.size(); i++) {
            var details = ((StockBridgeProcessAccess) candidates.get(i)).cir$pattern();
            if (details instanceof VirtualPattern virtual) {
                bridge = virtual;
            } else if (bridge != null) {
                // Stock Bridge exports exactly one remote input for one output. Reuse its exact
                // component-sensitive key in the current branch, never access live inventories here.
                if (!ModuleManager.isEnabled("create") || !CirConfig.SPEC.isLoaded()
                        || !CirConfig.STOCK_BRIDGE_OPTIMIZATION.get()
                        || !CirConfig.STOCK_BRIDGE_PREFER_CRAFTING.get()) return candidates;
                var inputs = bridge.getInputs();
                var outputs = bridge.getOutputs();
                if (inputs.length != 1 || inputs[0].getMultiplier() != 1
                        || outputs.size() != 1 || outputs.get(0).amount() != 1) return candidates;
                var options = inputs[0].getPossibleInputs();
                if (options.length != 1 || options[0].amount() != 1) return candidates;
                var key = options[0].what();
                if (!(key instanceof AERemoteItemKey)
                        || inventory.extract(key, totalRequestedItems, Actionable.SIMULATE) >= totalRequestedItems) {
                    return candidates;
                }

                // Stable partition just this attempt. AE2 may retry CRAFT_LESS with the same tree.
                // Keeping the original bridge processes lets AE2 cover any shortfall in ingredients.
                var ordered = new ArrayList<CraftingTreeProcess>(candidates.size());
                for (var process : candidates) {
                    var pattern = ((StockBridgeProcessAccess) process).cir$pattern();
                    if (!(pattern instanceof VirtualPattern)) ordered.add(process);
                }
                for (var process : candidates) {
                    if (((StockBridgeProcessAccess) process).cir$pattern() instanceof VirtualPattern) ordered.add(process);
                }
                return ordered;
            }
        }
        return candidates;
    }
}
