package com.cirserver.createciraddition.compat;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Only for Flight Control 0.9.0's internal telemetry handlers on Sable 2.0.6. */
public final class FlightTelemetry {
    private FlightTelemetry() {}

    public static final String QUERY = "Lace/flight/physics/AttitudeTargetUtil;getContainingSubLevel("
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;)Ljava/lang/Object;";

    // Each patched call is inside an existing catch(Throwable). Keep that handler, including
    // availability transitions and DistanceCoupler's sync, without allocating a trace per miss.
    private static final class NoBody extends RuntimeException {
        private NoBody() { super(null, null, false, false); }
    }
    private static final NoBody NO_BODY = new NoBody();

    private record Access(MethodHandle byBlock, MethodHandle byPosition) {
        private static final Access API = resolve();

        private static Access resolve() {
            try {
                var lookup = MethodHandles.publicLookup();
                var helper = Class.forName("dev.ryanhcode.sable.Sable").getField("HELPER").get(null);
                var body = Class.forName("dev.ryanhcode.sable.sublevel.SubLevel");
                return new Access(
                        lookup.findVirtual(helper.getClass(), "getContaining", MethodType.methodType(body, BlockEntity.class))
                                .bindTo(helper).asType(MethodType.methodType(Object.class, BlockEntity.class)),
                        lookup.findVirtual(helper.getClass(), "getContaining", MethodType.methodType(body, Level.class, Vec3i.class))
                                .bindTo(helper).asType(MethodType.methodType(Object.class, Level.class, BlockPos.class)));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                CreateCIRAddition.LOGGER.warn("Using Flight Control's own Sable telemetry lookup", error);
                return null;
            }
        }
    }

    public static Object lookup(Level level, BlockPos pos, BlockEntity controller, Operation<Object> original) {
        if (!(level instanceof ServerLevel) || controller == null || pos == null || Access.API == null)
            return original.call(level, pos, controller);

        // Both overloads return a nullable SubLevel. Never retain the result across ticks or moves.
        Object result;
        try {
            result = Access.API.byBlock.invokeExact(controller);
            if (result == null) result = Access.API.byPosition.invokeExact(level, pos);
        } catch (Throwable error) {
            if (error instanceof Error fatal && !(fatal instanceof LinkageError)) throw fatal;
            return original.call(level, pos, controller);
        }
        if (result == null) throw NO_BODY;
        return result;
    }
}
