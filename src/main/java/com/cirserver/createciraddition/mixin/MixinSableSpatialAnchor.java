package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.SableAnchorGuard;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.common.world.chunk.TicketSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AE2's block ticket controller is used by spatial anchors. Leave releaseChunk and other controllers alone. */
@Pseudo
@Mixin(targets = "appeng.server.services.ChunkLoadingService", remap = false)
abstract class MixinSableSpatialAnchor {
    @Inject(method = "forceChunk(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/ChunkPos;)Z",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void cir$denyPlotTicket(ServerLevel level, BlockPos owner, ChunkPos target,
                                    CallbackInfoReturnable<Boolean> cir) {
        // AE2 adds the target to its internal set and updates power usage only on success.
        if (SableAnchorGuard.blocks(level, target)) cir.setReturnValue(false);
    }

    @ModifyExpressionValue(method = "validateTickets(Lnet/minecraft/server/level/ServerLevel;Lnet/neoforged/neoforge/common/world/chunk/TicketHelper;)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/world/chunk/TicketHelper;getBlockTickets()Ljava/util/Map;"),
            require = 1)
    private Map<BlockPos, TicketSet> cir$filterPlotTickets(Map<BlockPos, TicketSet> tickets,
                                                          ServerLevel level, TicketHelper helper) {
        return SableAnchorGuard.validate(level, helper, tickets);
    }
}
