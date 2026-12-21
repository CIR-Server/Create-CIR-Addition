package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.sleep.MachineSleep;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.kinetics.base.IRotate;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
abstract class MachineChunkMixin implements MachineSleep.Chunk {
    @Shadow @Final private Map<BlockPos, ?> tickersInLevel;
    @Unique private MachineSleep cir$sleep;
    @Unique private int cir$lastCut = -40;
    @Override public boolean cir$quietEdge(int now) {
        int interval = now - cir$lastCut;
        cir$lastCut = now;
        return interval >= 40;
    }
    @Override public MachineSleep cir$machine() { return cir$sleep; }
    @Override public void cir$machine(MachineSleep machine) { cir$sleep = machine; }
    @Override public Object cir$ticker(BlockPos pos) { return tickersInLevel.get(pos); }

    @ModifyExpressionValue(method = "setBlockState", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState cir$invalidate(BlockState before, @Local(argsOnly = true) BlockState next) {
        if (cir$sleep != null && before != next && (!before.is(next.getBlock()) || before.getBlock() instanceof IRotate))
            cir$sleep.invalidate();
        return before;
    }

    @Inject(method = "setBlockEntity", at = @At("HEAD"), require = 1)
    private void cir$installed(BlockEntity entity, CallbackInfo ci) {
        if (cir$sleep != null) cir$sleep.invalidate();
    }

    @Inject(method = "removeBlockEntity", at = @At("HEAD"), require = 1)
    private void cir$removed(BlockPos pos, CallbackInfo ci) {
        if (cir$sleep != null) cir$sleep.invalidate();
    }
}
