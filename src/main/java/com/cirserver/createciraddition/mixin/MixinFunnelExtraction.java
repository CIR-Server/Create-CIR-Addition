package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.FunnelScan;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.InvManipulationBehaviour;
import com.simibubi.create.foundation.item.ItemHelper;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = InvManipulationBehaviour.class, remap = false)
abstract class MixinFunnelExtraction {
    @WrapOperation(method = "extract(Lcom/simibubi/create/foundation/item/ItemHelper$ExtractionCountMode;ILjava/util/function/Predicate;)Lnet/minecraft/world/item/ItemStack;",
            require = 0, at = @At(value = "INVOKE", target = "Lcom/simibubi/create/foundation/item/ItemHelper;extract(Lnet/neoforged/neoforge/items/IItemHandler;Ljava/util/function/Predicate;Lcom/simibubi/create/foundation/item/ItemHelper$ExtractionCountMode;IZ)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack cir$skipEmptyPrefix(IItemHandler inventory, Predicate<ItemStack> filter,
            ItemHelper.ExtractionCountMode mode, int amount, boolean simulate, Operation<ItemStack> original) {
        var behaviour = (InvManipulationBehaviour) (Object) this;
        if (!(behaviour.blockEntity instanceof FunnelScan.Fixed funnel))
            return original.call(inventory, filter, mode, amount, simulate);
        var source = FunnelScan.source(inventory);
        if (!(source instanceof FunnelScan.Owner owner) || !funnel.cir$fixedFunnel())
            return original.call(inventory, filter, mode, amount, simulate);

        var cursor = owner.cir$scan(true);
        var view = cursor.begin(inventory, source);
        var result = original.call(view, filter, mode, amount, simulate);
        cursor.finish(view);
        return result;
    }
}
