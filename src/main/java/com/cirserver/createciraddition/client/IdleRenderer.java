package com.cirserver.createciraddition.client;

import com.cirserver.createciraddition.CreateCIRAddition;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;

/** Resolve the embedded client JARs once. No linkage from server code or work per rendered frame. */
public final class IdleRenderer {
    private IdleRenderer() {}

    private static final Bindings API = bind();
    private static boolean failed;

    private record Bindings(MethodHandle renderer, MethodHandle enter, MethodHandle reload, MethodHandle leave,
                            MethodHandle manager, MethodHandle blocks, MethodHandle add, MethodHandle remove) {}

    private static Bindings bind() {
        try {
            var lookup = MethodHandles.publicLookup();
            var renderer = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
            var device = Class.forName("net.caffeinemc.mods.sodium.client.gl.device.RenderDevice");
            var manager = Class.forName("dev.engine_room.flywheel.api.visualization.VisualizationManager");
            var visuals = Class.forName("dev.engine_room.flywheel.api.visualization.VisualManager");
            var action = MethodType.methodType(void.class);
            var queue = MethodType.methodType(void.class, Object.class);
            return new Bindings(
                    lookup.findStatic(renderer, "instanceNullable", MethodType.methodType(renderer)),
                    lookup.findStatic(device, "enterManagedCode", action),
                    lookup.findVirtual(renderer, "reload", action),
                    lookup.findStatic(device, "exitManagedCode", action),
                    lookup.findStatic(manager, "get", MethodType.methodType(manager, LevelAccessor.class)),
                    lookup.findVirtual(manager, "blockEntities", MethodType.methodType(visuals)),
                    lookup.findVirtual(visuals, "queueAdd", queue),
                    lookup.findVirtual(visuals, "queueRemove", queue));
        } catch (ReflectiveOperationException | LinkageError e) {
            CreateCIRAddition.LOGGER.warn("Sodium/Flywheel idle visibility unavailable", e);
            return null;
        }
    }

    static boolean available() { return API != null && !failed; }

    // Resolve only if a removal actually left an entry behind. No frame or tick polling.
    private record VisualFields(Field owner, Field deleted) {
        private static final VisualFields FIELDS = resolve();

        private static VisualFields resolve() {
            if (!ModList.get().isLoaded("sable")) return null;
            try {
                var type = Class.forName("dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual");
                var owner = type.getDeclaredField("blockEntity");
                var deleted = type.getSuperclass().getDeclaredField("deleted");
                return owner.trySetAccessible() && deleted.trySetAccessible() && deleted.getType() == boolean.class
                        ? new VisualFields(owner, deleted) : null;
            } catch (ReflectiveOperationException | LinkageError | SecurityException ignored) {
                return null;
            }
        }
    }

    public static boolean deletedSableVisual(Object visual, BlockEntity owner) {
        var fields = VisualFields.FIELDS;
        if (fields == null || !fields.owner.getDeclaringClass().isInstance(visual)) return false;
        try {
            return fields.owner.get(visual) == owner && fields.deleted.getBoolean(visual);
        } catch (IllegalAccessException ignored) {
            return false;
        }
    }

    static boolean change(BlockEntity block, boolean hide) {
        if (API == null) return false;
        try {
            Object manager = API.manager.invoke(block.getLevel());
            if (manager == null) return false;
            Object blocks = API.blocks.invoke(manager);
            if (hide) API.remove.invoke(blocks, block);
            else API.add.invoke(blocks, block);
            return true;
        } catch (Throwable ex) {
            failure(ex);
            return false;
        }
    }

    // Mirror Sodium's LevelRenderer onReload boundary. No Iris shader setting is changed.
    static boolean refresh() {
        if (!available()) return false;
        try {
            Object renderer = API.renderer.invoke();
            if (renderer == null) return false;
            API.enter.invoke();
            try { API.reload.invoke(renderer); }
            finally { API.leave.invoke(); }
            return true;
        } catch (Throwable ex) {
            failure(ex);
            return false;
        }
    }

    private static void failure(Throwable ex) {
        if (ex instanceof Error fatal && !(fatal instanceof LinkageError)) throw fatal;
        if (!failed) CreateCIRAddition.LOGGER.warn("Restoring normal Create rendering", ex);
        failed = true;
    }
}
