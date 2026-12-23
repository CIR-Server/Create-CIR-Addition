package com.cirserver.createciraddition.quantum;

import com.cirserver.createciraddition.CreateCIRAddition;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Server-thread registry pass. Never requests tickets or waits for chunk generation. */
public final class QuantumScan {
    private static final int CHUNKS_PER_TICK = 48;
    private static final int CENTERS_PER_TICK = 64;
    private record Pass(ResourceKey<Level> dimension, Iterator<ChunkHolder> holders) {}
    private record Loaded(ResourceKey<Level> dimension, ChunkPos pos) {}
    private record Center(ResourceKey<Level> dimension, BlockPos pos) {}

    private static final ArrayDeque<Pass> initial = new ArrayDeque<>();
    private static final LinkedHashSet<Loaded> loads = new LinkedHashSet<>();
    private static final LinkedHashSet<Center> changes = new LinkedHashSet<>();
    private static boolean started;
    private static boolean failed;

    private QuantumScan() {}

    public static void reset() {
        initial.clear();
        loads.clear();
        changes.clear();
        started = failed = false;
    }

    public static void begin(MinecraftServer server) {
        reset();
        if (!QuantumGuard.isAe2Present()) return;
        try {
            for (ServerLevel level : server.getAllLevels()) {
                initial.add(new Pass(level.dimension(), holders(level)));
            }
            started = true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            fail(ex);
        }
    }

    public static boolean ready() {
        return started && !failed && initial.isEmpty() && loads.isEmpty() && changes.isEmpty();
    }

    // In 1.21.1 ChunkMap publishes a new clone when the visible map changes. The iterator
    // is over that snapshot. Recheck each position against getChunkNow as we drain it.
    @SuppressWarnings("unchecked")
    static Iterator<ChunkHolder> holders(ServerLevel level) throws ReflectiveOperationException {
        Method getChunks = ChunkMap.class.getDeclaredMethod("getChunks");
        getChunks.setAccessible(true);
        return ((Iterable<ChunkHolder>) getChunks.invoke(level.getChunkSource().chunkMap)).iterator();
    }

    public static void onChunkLoad(ChunkEvent.Load event) {
        if (failed || !QuantumLimiterSwitch.registering() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getChunk() instanceof LevelChunk chunk)) return;
        // The load event can run before FULL promotion. Do not query the world here.
        var key = new Loaded(level.dimension(), chunk.getPos());
        if (level.getServer().isSameThread()) {
            loads.add(key);
        } else {
            level.getServer().execute(() -> {
                if (QuantumLimiterSwitch.registering()) loads.add(key);
            });
        }
    }

    /** AE2 calls updateStatus on the center halfway through assembly, and again during teardown. */
    public static void changed(BlockEntity block) {
        if ((!QuantumLimiterSwitch.enabled() && !QuantumLimiterSwitch.registering())
                || !(block.getLevel() instanceof ServerLevel level)
                || !QuantumGuard.isCenter(block.getBlockState())) return;
        var key = new Center(level.dimension(), block.getBlockPos().immutable());
        if (level.getServer().isSameThread()) {
            changes.add(key);
        } else {
            level.getServer().execute(() -> {
                if (QuantumLimiterSwitch.enabled() || QuantumLimiterSwitch.registering()) changes.add(key);
            });
        }
    }

    public static void tick(MinecraftServer server) {
        boolean registering = QuantumLimiterSwitch.registering();
        if (!registering && !QuantumLimiterSwitch.enabled()) return;
        // A rejection can itself schedule a teardown. Process only this tick's original batch.
        for (int left = Math.min(changes.size(), CENTERS_PER_TICK); left > 0; left--) {
            Center key = changes.removeFirst();
            ServerLevel level = server.getLevel(key.dimension());
            if (level == null) continue;
            try {
                QuantumGuard.check(level, key.pos(), registering);
            } catch (RuntimeException | LinkageError ex) {
                if (registering) {
                    fail(ex);
                    return;
                }
                CreateCIRAddition.LOGGER.warn("Quantum ring check skipped at {}", key, ex);
            }
        }
        if (failed || (!registering && initial.isEmpty())) return;
        try {
            for (int left = CHUNKS_PER_TICK; left > 0; left--) {
                if (!initial.isEmpty()) {
                    Pass pass = initial.getFirst();
                    if (!pass.holders().hasNext()) {
                        initial.removeFirst();
                        continue;
                    }
                    ChunkPos pos = pass.holders().next().getPos();
                    scan(server.getLevel(pass.dimension()), pos);
                } else if (!loads.isEmpty()) {
                    Loaded key = loads.removeFirst();
                    scan(server.getLevel(key.dimension()), key.pos());
                } else {
                    break;
                }
            }
        } catch (RuntimeException | LinkageError ex) {
            fail(ex);
        }
    }

    static void scan(ServerLevel level, ChunkPos pos) {
        if (level == null) return;
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk != null) QuantumGuard.registerFormed(level, chunk);
    }

    private static void fail(Throwable ex) {
        failed = true;
        initial.clear();
        loads.clear();
        if (QuantumLimiterSwitch.enabled()) {
            CreateCIRAddition.LOGGER.error("Quantum ring startup scan failed. Live formation checks remain active.", ex);
        } else {
            CreateCIRAddition.LOGGER.error("Quantum ring registration failed. Limits remain suspended. "
                    + "Resolve the error, then use /cir quantumRing disable and /cir quantumRing enable.", ex);
        }
    }
}
