package com.cirserver.createciraddition.client;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.simibubi.create.content.kinetics.steamEngine.SteamEngineBlockEntity;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.fml.ModList;
import org.joml.FrustumIntersection;

/** Flywheel is nested in Create. Resolve once and keep mod-specific types off the server and compile class paths. */
public final class MachineVisuals {
    private MachineVisuals() {}

    private static final MethodHandle SUPPORTS = resolve("dev.engine_room.flywheel.api.visualization.VisualizationManager",
            "supportsVisualization", boolean.class, true, LevelAccessor.class);
    private static final MethodHandle POSITION = resolve("dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual",
            "getVisualPosition", BlockPos.class, false);
    private static final MethodHandle FRUSTUM = resolve("dev.engine_room.flywheel.api.visual.DynamicVisual$Context",
            "frustum", FrustumIntersection.class, false);
    private static volatile boolean shaders = true;
    private static volatile boolean failed;

    private static MethodHandle resolve(String owner, String name, Class<?> result, boolean isStatic, Class<?>... args) {
        try {
            var lookup = MethodHandles.publicLookup();
            var type = Class.forName(owner);
            var signature = MethodType.methodType(result, args);
            return isStatic ? lookup.findStatic(type, name, signature) : lookup.findVirtual(type, name, signature);
        } catch (ReflectiveOperationException | LinkageError error) {
            unavailable(error);
            return null;
        }
    }

    public static boolean supported(Level level) {
        if (failed || SUPPORTS == null || !(level instanceof ClientLevel)) return false;
        try {
            return (boolean) SUPPORTS.invokeExact((LevelAccessor) level);
        } catch (Throwable error) {
            unavailable(error);
            return false;
        }
    }

    private static final class Sable {
        private static final boolean LOADED = ModList.get().isLoaded("sable");
        private static final String TYPE = "dev.ryanhcode.sable.api.sublevel.SubLevelContainer";
        private static final MethodHandle BOUNDS = LOADED ? resolve(TYPE, "inBounds", boolean.class, false, BlockPos.class) : null;
        private static final MethodHandle CONTAINER = BOUNDS == null ? null
                : resolve(TYPE, "getContainer", BOUNDS.type().parameterType(0), true, Level.class);
    }

    /** Run at visual construction only. Moving or unrecognized coordinate spaces retain normal animation. */
    public static BlockPos fixedPosition(Object visual, SteamEngineBlockEntity engine) {
        if (failed || POSITION == null || FRUSTUM == null || engine.isVirtual()
                || engine.getClass() != SteamEngineBlockEntity.class || !(engine.getLevel() instanceof ClientLevel)) return null;
        try {
            if (Sable.LOADED) {
                if (Sable.CONTAINER == null) return null;
                Object plots = Sable.CONTAINER.invoke(engine.getLevel());
                if (plots == null || (boolean) Sable.BOUNDS.invoke(plots, engine.getBlockPos())) return null;
            }
            return (BlockPos) POSITION.invoke(visual);
        } catch (Throwable error) {
            unavailable(error);
            return null;
        }
    }

    private static final class Iris {
        private static final boolean LOADED = ModList.get().isLoaded("iris");
        private static final String TYPE = "net.irisshaders.iris.api.v0.IrisApi";
        private static final MethodHandle ACTIVE = LOADED ? resolve(TYPE, "isShaderPackInUse", boolean.class, false) : null;
        private static final MethodHandle INSTANCE = ACTIVE == null ? null
                : resolve(TYPE, "getInstance", ACTIVE.type().parameterType(0), true);
    }

    // Ask Iris on the client thread. Its shadow frustum need not coincide with the main camera.
    static void sampleShaders() {
        if (failed) return;
        try {
            shaders = Iris.LOADED && (Iris.INSTANCE == null || (boolean) Iris.ACTIVE.invoke(Iris.INSTANCE.invoke()));
        } catch (Throwable error) {
            unavailable(error);
        }
    }

    /** Match the inflated box in SteamEngineBlockEntity, including the extended linkage and shaft. */
    public static boolean outside(Object context, BlockPos pos) {
        if (shaders || failed) return false;
        try {
            var frustum = (FrustumIntersection) FRUSTUM.invoke(context);
            float x = pos.getX(), y = pos.getY(), z = pos.getZ();
            return frustum != null && !frustum.testAab(x - 2, y - 2, z - 2, x + 3, y + 3, z + 3);
        } catch (Throwable error) {
            unavailable(error);
            return false;
        }
    }

    private static void unavailable(Throwable error) {
        if (error instanceof Error fatal && !(fatal instanceof LinkageError)) throw fatal;
        if (!failed) CreateCIRAddition.LOGGER.warn("Falling back to normal Create actor draws and engine bounds", error);
        failed = true;
    }
}
