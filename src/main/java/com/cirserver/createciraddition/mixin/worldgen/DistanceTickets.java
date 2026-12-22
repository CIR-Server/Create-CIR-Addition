package com.cirserver.createciraddition.mixin.worldgen;

import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = DistanceManager.class, remap = false)
public interface DistanceTickets {
    @Accessor("ticketThrottler")
    ChunkTaskPriorityQueueSorter cir$playerTickets();
}
