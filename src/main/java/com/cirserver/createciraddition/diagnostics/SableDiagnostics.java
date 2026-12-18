package com.cirserver.createciraddition.diagnostics;

import com.cirserver.createciraddition.CreateCIRAddition;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.joml.Vector3dc;

import static java.lang.invoke.MethodType.methodType;

/** Links Sable only on demand so ordinary Create installations can use both commands. */
public final class SableDiagnostics {
    private static boolean profileFailed;
    private static boolean ticketsFailed;
    private static boolean plotFailed;

    private SableDiagnostics() {}

    public static void recordStructure(CreateProfiler.Session session, ServerLevel level, Object structure, long nanos) {
        if (profileFailed || StructureAccess.INSTANCE == null) {
            return;
        }
        try {
            var info = StructureAccess.INSTANCE.read(structure);
            session.record(CreateProfiler.Group.SABLE_STRUCTURES, level, info.id(),
                    info.name().isBlank() ? info.id().toString() : info.name(), info.position(), nanos);
        } catch (RuntimeException | LinkageError error) {
            profileFailed = true;
            CreateCIRAddition.LOGGER.warn("Sable structure profiling is unavailable", error);
        }
    }

    static Snapshot snapshot(ServerLevel level) {
        var access = TicketAccess.INSTANCE;
        var description = StructureAccess.INSTANCE;
        if (access == null || description == null || ticketsFailed) {
            return null;
        }
        try {
            Object container = invoke(access.container, level);
            if (container == null) {
                return new Snapshot(Map.of(), Map.of());
            }
            Map<UUID, LongSet> chunks = new HashMap<>();
            Object system = invoke(access.physics, container);
            if (system != null) {
                Object manager = invoke(access.manager, system);
                var records = (Long2ObjectMap<?>) access.forcedChunks.get(manager);
                for (var entry : records.long2ObjectEntrySet()) {
                    for (Object ticket : (Set<?>) entry.getValue()) {
                        UUID owner = (UUID) access.ticketOwner.get(ticket);
                        chunks.computeIfAbsent(owner, id -> new LongOpenHashSet()).add(entry.getLongKey());
                    }
                }
            }
            Map<UUID, Structure> structures = new HashMap<>();
            for (Object item : (Iterable<?>) invoke(access.structures, container)) {
                Structure info = description.read(item);
                structures.put(info.id, info);
            }
            return new Snapshot(chunks, structures);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            ticketsFailed = true;
            CreateCIRAddition.LOGGER.warn("Sable chunk ticket reporting is unavailable", error);
            return null;
        }
    }

    static UUID structureAtPlot(ServerLevel level, BlockPos plotPos) {
        var access = TicketAccess.INSTANCE;
        if (access == null || StructureAccess.INSTANCE == null || plotFailed) {
            return null;
        }
        try {
            var container = invoke(access.container, level);
            if (container != null) {
                Object plot = invoke(access.plot, container, new ChunkPos(plotPos));
                if (plot != null) {
                    Object subLevel = invoke(access.plotOwner, plot);
                    return (UUID) invoke(StructureAccess.INSTANCE.id, subLevel);
                }
            }
            return null;
        } catch (RuntimeException | LinkageError error) {
            plotFailed = true;
            CreateCIRAddition.LOGGER.warn("Could not identify the Sable structure for a Power Loader", error);
            return null;
        }
    }

    private static Object invoke(MethodHandle method, Object... arguments) {
        try {
            return method.invokeWithArguments(arguments);
        } catch (RuntimeException | Error error) {
            throw error;
        } catch (Throwable error) {
            throw new IllegalStateException(error);
        }
    }

    record Snapshot(Map<UUID, LongSet> chunks, Map<UUID, Structure> structures) {}

    record Structure(UUID id, String name, BlockPos position) {}

    private record StructureAccess(MethodHandle id, MethodHandle name, MethodHandle pose, MethodHandle position) {
        private static final StructureAccess INSTANCE = find();

        private static StructureAccess find() {
            try {
                Class<?> type = Class.forName("dev.ryanhcode.sable.sublevel.SubLevel");
                Class<?> pose = Class.forName("dev.ryanhcode.sable.companion.math.Pose3dc");
                var lookup = MethodHandles.publicLookup();
                return new StructureAccess(lookup.findVirtual(type, "getUniqueId", methodType(UUID.class)),
                        lookup.findVirtual(type, "getName", methodType(String.class)),
                        lookup.findVirtual(type, "logicalPose", methodType(pose)),
                        lookup.findVirtual(pose, "position", methodType(Vector3dc.class)));
            } catch (ReflectiveOperationException | LinkageError error) {
                CreateCIRAddition.LOGGER.warn("Could not link Sable's structure API", error);
                return null;
            }
        }

        private Structure read(Object item) {
            UUID uuid = (UUID) invoke(id, item);
            String customName = (String) invoke(name, item);
            var xyz = (Vector3dc) invoke(position, invoke(pose, item));
            return new Structure(uuid, customName == null ? "" : customName,
                    BlockPos.containing(xyz.x(), xyz.y(), xyz.z()));
        }
    }

    private record TicketAccess(MethodHandle container, MethodHandle structures, MethodHandle plot,
                                MethodHandle plotOwner, MethodHandle physics, MethodHandle manager,
                                Field forcedChunks, Field ticketOwner) {
        private static final TicketAccess INSTANCE = find();

        private static TicketAccess find() {
            try {
                Class<?> base = Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer");
                Class<?> server = Class.forName("dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer");
                Class<?> plot = Class.forName("dev.ryanhcode.sable.sublevel.plot.LevelPlot");
                Class<?> physics = Class.forName("dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem");
                Class<?> manager = Class.forName("dev.ryanhcode.sable.sublevel.system.ticket.PhysicsChunkTicketManager");
                Class<?> ticket = Class.forName("dev.ryanhcode.sable.sublevel.system.ticket.InhabitedChunkTicket");
                Field forcedChunks = manager.getDeclaredField("forcedInhabitedChunks");
                Field ticketOwner = ticket.getDeclaredField("uuid");
                forcedChunks.setAccessible(true);
                ticketOwner.setAccessible(true);
                // Resolve the server overload without linking its ClientLevel sibling.
                var lookup = MethodHandles.publicLookup();
                Class<?> subLevel = Class.forName("dev.ryanhcode.sable.sublevel.SubLevel");
                return new TicketAccess(lookup.findStatic(base, "getContainer", methodType(server, ServerLevel.class)),
                        lookup.findVirtual(server, "getAllSubLevels", methodType(List.class)),
                        lookup.findVirtual(base, "getPlot", methodType(plot, ChunkPos.class)),
                        lookup.findVirtual(plot, "getSubLevel", methodType(subLevel)),
                        lookup.findVirtual(server, "physicsSystem", methodType(physics)),
                        lookup.findVirtual(physics, "getTicketManager", methodType(manager)), forcedChunks, ticketOwner);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                CreateCIRAddition.LOGGER.warn("Could not link Sable's chunk tickets", error);
                return null;
            }
        }
    }
}
