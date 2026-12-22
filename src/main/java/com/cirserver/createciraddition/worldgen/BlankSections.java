package com.cirserver.createciraddition.worldgen;

import com.cirserver.createciraddition.CreateCIRAddition;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * One bounded handoff per ChunkMap. An empty section has no coordinates or world state.
 * A worker may donate one fresh array per actual storage miss. Poll never waits for a worker.
 * No section that was ever used by a chunk goes back into the queue.
 */
public final class BlankSections implements UnaryOperator<Optional<CompoundTag>> {
    private static final int MAX_PENDING = 32;
    private final MinecraftServer server;
    private final Registry<Biome> biomes;
    private final int count;
    private final ConcurrentLinkedQueue<LevelChunkSection[]> ready = new ConcurrentLinkedQueue<>();
    private final AtomicInteger pending = new AtomicInteger();
    private volatile boolean failed;

    public BlankSections(MinecraftServer server, Registry<Biome> biomes, int count) {
        this.server = server;
        this.biomes = biomes;
        this.count = count;
    }

    public boolean compatible(Registry<Biome> registry, int height) {
        return registry == biomes && count == height;
    }

    @Override
    public Optional<CompoundTag> apply(Optional<CompoundTag> data) {
        // thenApply may also run inline on a cache hit or on the caller's thread.
        if (data.isPresent() || failed || server.isSameThread()) return data;
        if (pending.get() >= MAX_PENDING) return data;
        if (pending.incrementAndGet() > MAX_PENDING) {
            pending.decrementAndGet();
            return data;
        }
        try {
            LevelChunkSection[] sections = new LevelChunkSection[count];
            for (int i = 0; i < count; i++) sections[i] = new LevelChunkSection(biomes);
            ready.add(sections);
        } catch (RuntimeException ex) {
            pending.decrementAndGet();
            failed = true;
            CreateCIRAddition.LOGGER.warn("Skipping parallel blank section preparation for this dimension", ex);
        }
        return data;
    }

    public LevelChunkSection[] take() {
        LevelChunkSection[] result = ready.poll();
        if (result != null) pending.decrementAndGet();
        return result;
    }
}
