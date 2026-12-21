package com.cirserver.createciraddition.mixin.sleep;

import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper")
public interface TickerAccess {
    @Accessor("ticker") TickingBlockEntity cir$current();
    @Invoker("rebind") void cir$bind(TickingBlockEntity replacement);
}
