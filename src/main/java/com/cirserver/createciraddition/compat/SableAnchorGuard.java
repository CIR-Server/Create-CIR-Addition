package com.cirserver.createciraddition.compat;

import com.cirserver.createciraddition.config.CirConfig;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.common.world.chunk.TicketSet;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Do not turn Sable's reserved storage coordinates into vanilla ticking chunks. */
public final class SableAnchorGuard {
    private static final Logger LOGGER = LogManager.getLogger("Create CIR Addition");
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    private SableAnchorGuard() {}

    private static Object plots(ServerLevel level) {
        if (!CirConfig.SPEC.isLoaded() || !CirConfig.SABLE_ANCHOR_GUARD.get() || Access.API == null) {
            return null;
        }
        try {
            return Access.API.container.invoke(level);
        } catch (Throwable error) {
            warn(error);
            return null;
        }
    }

    private static boolean reserved(Object container, int x, int z) {
        try {
            return (boolean) Access.API.inBounds.invoke(container, x, z);
        } catch (Throwable error) {
            warn(error);
            return false;
        }
    }

    /** Independent of the AE2 setting. Unknown plot bounds are not safe for machine sleep. */
    public static boolean confirmedTerrain(ServerLevel level, ChunkPos pos) {
        if (!net.neoforged.fml.ModList.get().isLoaded("sable")) return true;
        try {
            var api = Access.API;
            if (api == null) return false;
            Object container = api.container.invoke(level);
            return container != null && !(boolean) api.inBounds.invoke(container, pos.x, pos.z);
        } catch (Throwable error) {
            warn(error);
            return false;
        }
    }

    public static boolean blocks(ServerLevel level, ChunkPos target) {
        Object container = plots(level);
        return container != null && reserved(container, target.x, target.z);
    }

    public static Map<BlockPos, TicketSet> validate(ServerLevel level, TicketHelper helper,
                                                     Map<BlockPos, TicketSet> original) {
        if (original.isEmpty()) return original;
        Object container = plots(level);
        if (container == null) return original;

        // TicketHelper removes from saved data only. AE2 reads a separate snapshot and would
        // otherwise re-register stale targets in SpatialAnchorBlockEntity.registerChunk.
        Map<BlockPos, TicketSet> filtered = null;
        int removed = 0;
        for (var entry : original.entrySet()) {
            BlockPos owner = entry.getKey();
            TicketSet tickets = entry.getValue();
            LongOpenHashSet keep = null;
            for (var it = tickets.ticking().iterator(); it.hasNext();) {
                long pos = it.nextLong();
                if (!reserved(container, ChunkPos.getX(pos), ChunkPos.getZ(pos))) continue;
                if (keep == null) keep = new LongOpenHashSet(tickets.ticking());
                keep.remove(pos);
                helper.removeTicket(owner, pos, true);
                removed++;
            }
            if (keep != null) {
                if (filtered == null) filtered = new LinkedHashMap<>(original);
                if (keep.isEmpty() && tickets.nonTicking().isEmpty()) filtered.remove(owner);
                else filtered.put(owner, new TicketSet(tickets.nonTicking(), keep));
            }
        }
        if (filtered == null) return original;
        LOGGER.info("Removed {} stale AE2 spatial anchor ticking tickets in Sable storage in {}",
                removed, level.dimension().location());
        return filtered;
    }

    private static void warn(Throwable error) {
        if (error instanceof Error fatal && !(fatal instanceof LinkageError)) throw fatal;
        if (WARNED.compareAndSet(false, true)) {
            LOGGER.warn("Cannot determine Sable plot bounds. Leaving unclassified AE2 tickets unchanged", error);
        }
    }

    // Link just the server overload. Never resolve ClientLevel or cache a world across restarts.
    private record Access(MethodHandle container, MethodHandle inBounds) {
        static final Access API = find();

        static Access find() {
            try {
                var lookup = MethodHandles.publicLookup();
                Class<?> base = Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer");
                Class<?> server = Class.forName("dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer");
                return new Access(lookup.findStatic(base, "getContainer", MethodType.methodType(server, ServerLevel.class)),
                        lookup.findVirtual(base, "inBounds", MethodType.methodType(boolean.class, int.class, int.class)));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                warn(error);
                return null;
            }
        }
    }
}
