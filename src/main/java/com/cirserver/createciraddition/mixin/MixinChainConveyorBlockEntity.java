package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.config.ModuleManager;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorRoutingTable;
import java.util.Collections;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Create 6.0.10 already routes only looping packages at an exit tangent. It probes the
 * far end of every branch on every tick before checking that tangent. Defer just the
 * capacity probe. The travelling loop, frogports, reversals and advertisements stay native.
 */
@Mixin(value = ChainConveyorBlockEntity.class, remap = false)
abstract class MixinChainConveyorBlockEntity {
    // The wheel loop is server-thread-only. Each candidate consumes this position
    // immediately, before any world access. No retained peer, package, route or capacity.
    @Unique private BlockPos cir$pendingPeer;

    @ModifyExpressionValue(method = "tick", require = 1,
            slice = @Slice(from = @At(value = "FIELD", target =
                    "Lcom/simibubi/create/content/kinetics/chainConveyor/ChainConveyorBlockEntity;loopPorts:Ljava/util/Map;")),
            at = @At(value = "FIELD", target =
                    "Lcom/simibubi/create/content/kinetics/chainConveyor/ChainConveyorBlockEntity;connections:Ljava/util/Set;"))
    private Set<BlockPos> cir$skipUnroutedBranches(Set<BlockPos> branches) {
        var wheel = (ChainConveyorBlockEntity) (Object) this;
        // Local delivery has already run. An empty native table can return only ZERO.
        if (wheel.routingTable.getClass() == ChainConveyorRoutingTable.class
                && wheel.routingTable.entriesByDistance.isEmpty() && !wheel.isVirtual()
                && wheel.getLevel() instanceof ServerLevel && ModuleManager.isEnabled("create"))
            return Collections.emptySet();
        return branches;
    }

    @WrapOperation(method = "tick", require = 1,
            slice = @Slice(from = @At(value = "FIELD", target =
                    "Lcom/simibubi/create/content/kinetics/chainConveyor/ChainConveyorBlockEntity;loopPorts:Ljava/util/Map;")),
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity cir$deferWheelCapacity(Level level, BlockPos peer, Operation<BlockEntity> original) {
        if (level instanceof ServerLevel && !((ChainConveyorBlockEntity) (Object) this).isVirtual()
                && ModuleManager.isEnabled("create")) {
            cir$pendingPeer = peer;
            return null;
        }
        cir$pendingPeer = null;
        return original.call(level, peer);
    }

    @ModifyExpressionValue(method = "tick", require = 1,
            slice = @Slice(from = @At(value = "INVOKE", target =
                    "Lcom/simibubi/create/content/kinetics/chainConveyor/ChainConveyorBlockEntity;canAcceptMorePackagesFromOtherConveyor()Z")),
            at = @At(value = "INVOKE", target =
                    "Lcom/simibubi/create/content/kinetics/chainConveyor/ChainConveyorBlockEntity;loopThresholdCrossed(FFF)Z"))
    private boolean cir$checkCrossedExit(boolean crossed) {
        BlockPos peer = cir$pendingPeer;
        cir$pendingPeer = null;
        if (!crossed || peer == null) return crossed;
        var level = ((ChainConveyorBlockEntity) (Object) this).getLevel();
        // Preserve Create's handling of a missing endpoint and in-line delivery ports.
        // A full wheel keeps the package circulating without looking up another route.
        return !(level.getBlockEntity(peer) instanceof ChainConveyorBlockEntity target)
                || target.canAcceptMorePackagesFromOtherConveyor();
    }
}
