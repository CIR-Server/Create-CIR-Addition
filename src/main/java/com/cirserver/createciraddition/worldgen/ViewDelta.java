package com.cirserver.createciraddition.worldgen;

import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

/** Same-radius tracking moves. No world, player, tickets or pending sends are cached. */
public final class ViewDelta {
    private static final int MAX_DISTANCE = 32;
    private static final AtomicReferenceArray<int[]> EXTENTS = new AtomicReferenceArray<>(MAX_DISTANCE + 1);
    private static final int[] UNSUPPORTED = new int[0];

    private ViewDelta() {}

    /** A false result guarantees that neither callback ran, so the original call is safe. */
    public static boolean tryDifference(ChunkTrackingView oldView, ChunkTrackingView newView,
            Consumer<ChunkPos> add, Consumer<ChunkPos> drop) {
        if (!(oldView instanceof ChunkTrackingView.Positioned from)
                || !(newView instanceof ChunkTrackingView.Positioned to)) return false;
        int radius = from.viewDistance();
        if (radius < 2 || radius > MAX_DISTANCE || radius != to.viewDistance()) return false;
        ChunkPos a = from.center();
        ChunkPos b = to.center();
        if (a.equals(b)) return true;
        int edge = radius + 1;
        // Vanilla uses a different order (all drops, then all adds) for disjoint squares.
        if (Math.abs((long) a.x - b.x) > edge * 2 || Math.abs((long) a.z - b.z) > edge * 2) return false;
        int[] extents = EXTENTS.get(radius);
        if (extents == null) {
            extents = buildExtents(radius);
            EXTENTS.set(radius, extents);
        }
        if (extents == UNSUPPORTED) return false;

        // Vanilla emits callbacks in ascending X, then ascending Z, including disjoint
        // intervals inside intersecting squares. Never group by callback type.
        int lastX = Math.max(a.x, b.x) + edge;
        for (int x = Math.min(a.x, b.x) - edge; x <= lastX; x++) {
            int dxA = Math.abs(x - a.x);
            int dxB = Math.abs(x - b.x);
            if (dxA > edge) {
                emit(x, b.z - extents[dxB], b.z + extents[dxB], add);
            } else if (dxB > edge) {
                emit(x, a.z - extents[dxA], a.z + extents[dxA], drop);
            } else {
                int loA = a.z - extents[dxA], hiA = a.z + extents[dxA];
                int loB = b.z - extents[dxB], hiB = b.z + extents[dxB];
                if (loA < loB) emit(x, loA, Math.min(hiA, loB - 1), drop);
                if (loB < loA) emit(x, loB, Math.min(hiB, loA - 1), add);
                if (hiA > hiB) emit(x, Math.max(loA, hiB + 1), hiA, drop);
                if (hiB > hiA) emit(x, Math.max(loB, hiA + 1), hiB, add);
            }
        }
        return true;
    }

    private static void emit(int x, int low, int high, Consumer<ChunkPos> action) {
        for (int z = low; z <= high; z++) action.accept(new ChunkPos(x, z));
    }

    // Derive the padded shape from the installed game once per radius. A different
    // implementation with holes or asymmetric columns must use the original loop.
    private static int[] buildExtents(int radius) {
        var shape = ChunkTrackingView.of(new ChunkPos(0, 0), radius);
        int edge = radius + 1;
        int[] extents = new int[edge + 1];
        for (int x = 0; x <= edge; x++) {
            if (shape.contains(edge + 1, x) || shape.contains(edge + 1, -x)
                    || shape.contains(-edge - 1, x) || shape.contains(-edge - 1, -x)) return UNSUPPORTED;
            int height = edge;
            while (height >= 0 && !shape.contains(x, height)) height--;
            if (height < 0) return UNSUPPORTED;
            for (int z = 0; z <= edge + 1; z++) {
                boolean inside = z <= height;
                if (shape.contains(x, z) != inside || shape.contains(x, -z) != inside
                        || shape.contains(-x, z) != inside || shape.contains(-x, -z) != inside) {
                    return UNSUPPORTED;
                }
            }
            extents[x] = height;
        }
        return extents;
    }
}
