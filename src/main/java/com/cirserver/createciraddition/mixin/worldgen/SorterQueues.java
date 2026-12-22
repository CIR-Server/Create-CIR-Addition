package com.cirserver.createciraddition.mixin.worldgen;

import java.util.Map;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.util.thread.ProcessorHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ChunkTaskPriorityQueueSorter.class, remap = false)
public interface SorterQueues {
    @Accessor("queues")
    Map<ProcessorHandle<?>, ChunkTaskPriorityQueue<?>> cir$queues();
}
