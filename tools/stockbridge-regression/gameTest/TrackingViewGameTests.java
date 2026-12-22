package stockbridge_test;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.worldgen.ViewDelta;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class TrackingViewGameTests {
    private record Change(boolean add, ChunkPos pos) {}

    private static ChunkTrackingView view(int x, int z, int radius) {
        return ChunkTrackingView.of(new ChunkPos(x, z), radius);
    }

    private static void check(GameTestHelper test, ChunkTrackingView before, ChunkTrackingView after,
            boolean supported) {
        var expected = new ArrayList<Change>();
        var actual = new ArrayList<Change>();
        ChunkTrackingView.difference(before, after, p -> expected.add(new Change(true, p)),
                p -> expected.add(new Change(false, p)));
        Consumer<ChunkPos> add = p -> actual.add(new Change(true, p));
        Consumer<ChunkPos> drop = p -> actual.add(new Change(false, p));
        boolean handled = ViewDelta.tryDifference(before, after, add, drop);
        String move = before + " -> " + after;
        test.assertTrue(handled == supported, "Wrong tracking branch for " + move);
        if (!handled) {
            test.assertTrue(actual.isEmpty(), "Partial callbacks before fallback for " + move);
            ChunkTrackingView.difference(before, after, add, drop);
        }
        test.assertTrue(actual.equals(expected), "Tracking coordinates, direction or order changed for " + move);
    }

    @GameTest(template = "hopper_counter", batch = "worldgen_tracking")
    public static void flightDeltaPreservesInterleavedCallbacks(GameTestHelper test) {
        for (int r = 2; r <= 32; r++) {
            var start = view(-1, 0, r);
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) check(test, start, view(-1 + x, z, r), true);
            }
        }
        for (int r : new int[]{2, 10, 32}) {
            int touching = 2 * (r + 1);
            var start = view(0, 0, r);
            check(test, start, view(touching, touching, r), true);
            check(test, view(touching, touching, r), start, true);
            check(test, start, view(0, -touching, r), true);
            check(test, start, view(-touching, 1, r), true);
            check(test, start, view(r, -r - 1, r), true);
            check(test, start, view(touching + 1, 0, r), false);
            check(test, start, view(0, -touching - 1, r), false);
            check(test, view(-1_874_998, 1_874_998, r), view(-1_874_999, 1_874_999, r), true);
        }
        var v = view(9, -7, 10);
        check(test, ChunkTrackingView.EMPTY, v, false);
        check(test, v, ChunkTrackingView.EMPTY, false);
        check(test, v, view(9, -7, 11), false);
        check(test, view(0, 0, 1), view(1, 0, 1), false);
        check(test, view(0, 0, 33), view(1, 0, 33), false);
        test.succeed();
    }

    // Time only the delta with the same callbacks. No packet serialization or terrain generation.
    private static final class Timings {
        private static final int MOVES = 128;
        private final ChunkTrackingView[] route;
        private long digest;
        private final Consumer<ChunkPos> add = p -> digest = 31 * digest + p.toLong() + 1;
        private final Consumer<ChunkPos> drop = p -> digest = 31 * digest + p.toLong() - 1;
        private final long[] vanilla = new long[7], delta = new long[7];

        Timings(int r) {
            route = new ChunkTrackingView[]{view(0, 0, r), view(1, 0, r), view(2, 1, r), view(2, 2, r),
                    view(1, 3, r), view(0, 3, r), view(-1, 2, r), view(-1, 1, r)};
        }

        private long measure(boolean fast) {
            digest = 0;
            long start = System.nanoTime();
            for (int i = 0; i < MOVES; i++) {
                var from = route[i % route.length];
                var to = route[(i + 1) % route.length];
                if (fast) {
                    if (!ViewDelta.tryDifference(from, to, add, drop)) throw new AssertionError("Unexpected fallback");
                } else {
                    ChunkTrackingView.difference(from, to, add, drop);
                }
            }
            return System.nanoTime() - start;
        }

        void sample(GameTestHelper test, int pass) {
            boolean fastFirst = (pass & 1) != 0;
            long first = measure(fastFirst);
            long expected = digest;
            long second = measure(!fastFirst);
            test.assertTrue(digest == expected, "Benchmark callback digests differ");
            if (pass >= 0) {
                vanilla[pass] = fastFirst ? second : first;
                delta[pass] = fastFirst ? first : second;
            }
        }

        void report() {
            Arrays.sort(vanilla);
            Arrays.sort(delta);
            int radius = ((ChunkTrackingView.Positioned) route[0]).viewDistance();
            CreateCIRAddition.LOGGER.info("Tracking view radius {} median ns/move (7 x {}): vanilla {}, delta {}",
                    radius, MOVES, vanilla[vanilla.length / 2] / MOVES, delta[delta.length / 2] / MOVES);
        }
    }

    @GameTest(template = "hopper_counter", batch = "worldgen_tracking_bench")
    public static void flightDeltaTimingComparison(GameTestHelper test) {
        var standard = new Timings(10);
        var large = new Timings(32);
        // Warm both paths, alternate order and spread batches over ticks. Timing is
        // informational only: GC or concurrent tests must not make correctness flaky.
        for (int i = -4; i < 7; i++) {
            int pass = i;
            test.runAfterDelay(5 + i, () -> {
                standard.sample(test, pass);
                large.sample(test, pass);
                if (pass == 6) {
                    standard.report();
                    large.report();
                    test.succeed();
                }
            });
        }
    }
}
