package stockbridge_test;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.mixin.worldgen.DistanceTickets;
import com.cirserver.createciraddition.mixin.worldgen.SorterQueues;
import com.cirserver.createciraddition.worldgen.BlankSections;
import com.cirserver.createciraddition.worldgen.FlightTracker;
import com.cirserver.createciraddition.worldgen.TerrainPressure;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class ChunkPreparationGameTests {
    private static class Tickets extends ChunkTaskPriorityQueue<Integer> {
        Tickets(int cap) {
            super("test", cap);
        }

        void enqueue(int id, int priority) {
            submit(Optional.of(id), id, priority);
            submit(Optional.empty(), id, priority);
        }

        int runNext() {
            var work = pop();
            if (work == null) return -1;
            int[] id = {-1};
            work.forEach(entry -> entry.ifLeft(value -> id[0] = value).ifRight(Runnable::run));
            return id[0];
        }

        void releaseTicket(int id, boolean cancel) {
            release(id, cancel);
        }
    }

    @GameTest(template = "hopper_counter", batch = "terrain_pressure")
    public static void throttleOnlyPlayerAdmission(GameTestHelper test) {
        test.assertTrue(!CirConfig.TERRAIN_BACKPRESSURE.getDefault(), "Changing throughput must be opt-in");
        var distance = test.getLevel().getChunkSource().chunkMap.getDistanceManager();
        var sorter = ((DistanceTickets) distance).cir$playerTickets();
        var actual = ((SorterQueues) sorter).cir$queues();
        test.assertTrue(actual.size() == 1 && actual.values().iterator().next() instanceof TerrainPressure.Admission,
                "Could not bind the vanilla player queue");

        var policy = new TerrainPressure();
        test.assertTrue(policy.sample(16, 55, 50, false) == 4, "Transient overload triggered");
        test.assertTrue(policy.sample(16, 55, 50, false) == 3, "Sustained overload ignored");
        test.assertTrue(policy.sample(16, 55, 50, true) == 3, "Single fast sample throttled the queue");
        test.assertTrue(policy.sample(16, 55, 50, true) == 2, "Flight cap ignored");
        test.assertTrue(policy.sample(16, 46, 50, false) == 3, "Mixed group still throttled as flyers");
        test.assertTrue(policy.sample(16, 40, 50, false) == 3 && policy.sample(16, 40, 50, false) == 4,
                "Recovery hysteresis failed");
        test.assertTrue(policy.sample(16, 40, 33, false) == 4 && policy.sample(16, 50, 33, false) == 2,
                "Custom tick rate ignored");
        test.assertTrue(policy.sample(0, 120, 50, false) == 4, "Throttle persisted without new terrain");

        Tickets player = new Tickets(4);
        Tickets other = new Tickets(4);
        Tickets custom = new Tickets(6);
        for (int i = 0; i < 7; i++) {
            player.enqueue(i, i == 6 ? 4 : 5);
            other.enqueue(i, 5);
            custom.enqueue(i, 5);
        }
        Tickets nearby = new Tickets(4);
        ((TerrainPressure.Admission) nearby).cir$playerAdmission(2);
        for (int i = 0; i < 5; i++) nearby.enqueue(i, Math.min(i, 3));
        for (int i = 0; i < 4; i++)
            test.assertTrue(nearby.runNext() == i, "Limited an arrival or teleport");
        test.assertTrue(nearby.runNext() < 0, "Near player tasks exceeded vanilla cap");

        var limits = (TerrainPressure.Admission) player;
        limits.cir$playerAdmission(2);
        ((TerrainPressure.Admission) custom).cir$playerAdmission(2);
        test.assertTrue(player.runNext() == 6 && player.runNext() == 0 && player.runNext() < 0, "Priority or cap lost");
        player.releaseTicket(1, true);
        player.releaseTicket(6, false);
        test.assertTrue(player.runNext() == 2, "Cancellation or wake-up lost");
        limits.cir$playerAdmission(4);
        test.assertTrue(player.runNext() == 3 && player.runNext() == 4 && player.runNext() < 0, "Recovery lost tasks");
        player.releaseTicket(0, false);
        test.assertTrue(player.runNext() == 5 && !player.hasWork(), "Final ticket missing");
        for (int i = 0; i < 6; i++) {
            test.assertTrue(custom.runNext() == i, "Custom cap changed");
            if (i < 4) test.assertTrue(other.runNext() == i, "Unbound queue changed");
        }
        test.assertTrue(other.runNext() < 0 && custom.runNext() < 0, "Vanilla limits bypassed");
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "blank_sections")
    public static void readyOnlyAfterStorageMiss(GameTestHelper test) {
        var level = test.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        int height = level.getSectionsCount();
        var blank = new BlankSections(level.getServer(), biomes, height);
        test.assertTrue(CirConfig.PREPARE_CHUNK_SECTIONS.getDefault(), "Unexpected config default");
        test.assertTrue(!FlightTracker.fastEnough(1.249 * 1.249) && FlightTracker.fastEnough(1.25 * 1.25)
                && FlightTracker.fastEnough(2.0), "Wrong 25 blocks per second boundary");
        test.assertTrue(!blank.compatible(biomes, height + 1), "Changed world height accepted");
        blank.apply(Optional.empty());
        test.assertTrue(blank.take() == null, "Inline completion did extra work");
        var existing = Optional.of(new CompoundTag());
        test.assertTrue(CompletableFuture.supplyAsync(() -> blank.apply(existing)).join() == existing
                && blank.take() == null, "Existing chunk read changed");
        CompletableFuture<?>[] misses = new CompletableFuture<?>[48];
        for (int i = 0; i < misses.length; i++)
            misses[i] = CompletableFuture.runAsync(() -> blank.apply(Optional.empty()));
        CompletableFuture.allOf(misses).join();
        var used = new HashSet<>();
        for (int i = 0; i < 32; i++) {
            var sections = blank.take();
            test.assertTrue(sections != null && sections.length == height, "Wrong section count");
            for (var section : sections) {
                test.assertTrue(used.add(section) && section.hasOnlyAir()
                        && section.getNoiseBiome(0, 0, 0).is(Biomes.PLAINS), "Shared or dirty sections");
                section.setBlockState(0, 0, 0, Blocks.STONE.defaultBlockState());
            }
        }
        test.assertTrue(blank.take() == null, "Unbounded backlog");
        test.succeed();
    }

    // Exercise the transformed storage path in an isolated, freshly generated GameTest world.
    @GameTest(template = "hopper_counter", batch = "blank_sections_integration")
    public static void loadFreshChunksAndToggle(GameTestHelper test) throws ReflectiveOperationException {
        var source = test.getLevel().getChunkSource();
        var setting = CirConfig.PREPARE_CHUNK_SECTIONS;
        boolean old = setting.get();
        var slot = Arrays.stream(ChunkMap.class.getDeclaredFields())
                .filter(field -> field.getType() == BlankSections.class).findFirst().orElseThrow();
        slot.setAccessible(true);
        var seen = new HashSet<>();
        try {
            for (int i = 0; i < 16; i++) {
                boolean active = i < 8 || i >= 12;
                setting.set(active);
                int x = 4021 + i, z = -3114;
                var chunk = source.getChunk(x, z, ChunkStatus.EMPTY, true);
                test.assertTrue(chunk != null && chunk.getPos().equals(new ChunkPos(x, z)), "Missing chunk " + i);
                test.assertTrue((slot.get(source.chunkMap) != null) == active, "Wrong live preparation state");
                for (var section : chunk.getSections())
                    test.assertTrue(section.hasOnlyAir() && seen.add(section), "Fresh chunks shared sections");
            }
        } finally {
            setting.set(old);
        }
        test.succeed();
    }

    // Compare the fingerprint between two fresh isolated runs with identical mods and opposite config.
    // Expensive terrain generation is opt-in and never happens in the shipping mod.
    @GameTest(template = "hopper_counter", batch = "terrain_parity", timeoutTicks = 1200)
    public static void compareNetherTerrain(GameTestHelper test) {
        if (Boolean.getBoolean("cir.verifyTerrain")) {
            var level = test.getLevel().getServer().getLevel(Level.NETHER);
            test.assertTrue(level != null, "Missing Nether test dimension");
            for (var phase : new ChunkStatus[]{ChunkStatus.NOISE, ChunkStatus.SURFACE, ChunkStatus.CARVERS,
                    ChunkStatus.FEATURES, ChunkStatus.FULL}) {
                // Complete the whole window before sampling. Adjacent feature placement can cross chunk borders.
                // Generate the surrounding feature ring in a fixed order too. Promoting to FULL
                // would otherwise let adjacent basalt columns race across the boundary.
                int border = phase == ChunkStatus.FULL ? 0 : 1;
                for (int cx = -41 - border; cx <= -39 + border; cx++) {
                    for (int cz = 32 - border; cz <= 34 + border; cz++)
                        level.getChunkSource().getChunk(cx, cz, phase, true);
                }
                long states = 7, biomes = 13;
                int occupied = 0;
                var seen = new HashSet<>();
                for (int cx = -41; cx <= -39; cx++) {
                    for (int cz = 32; cz <= 34; cz++) {
                        var chunk = level.getChunkSource().getChunk(cx, cz, phase, true);
                        test.assertTrue(chunk != null && chunk.getPos().equals(new ChunkPos(cx, cz)), "Missing chunk");
                        for (var section : chunk.getSections()) {
                            test.assertTrue(seen.add(section), "Shared sections in generated terrain");
                            for (int y = 0; y < 16; y++) {
                                for (int z = 0; z < 16; z++) {
                                    for (int x = 0; x < 16; x++) {
                                        var state = section.getBlockState(x, y, z);
                                        if (!state.isAir()) occupied++;
                                        states = states * 31 + Block.getId(state);
                                        if (((x | y | z) & 3) == 0) {
                                            var biome = section.getNoiseBiome(x / 4, y / 4, z / 4);
                                            biomes = biomes * 31 + biome.unwrapKey().orElseThrow().location().hashCode();
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                test.assertTrue(occupied > 0, "No terrain generated");
                CreateCIRAddition.LOGGER.info("Nether 3x3 phase={} prepared={} seed={} states={} biomes={} occupied={}",
                        phase, CirConfig.PREPARE_CHUNK_SECTIONS.get(), level.getSeed(), states, biomes, occupied);
            }
        }
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "blank_sections_bench")
    public static void measureMainThreadConstruction(GameTestHelper test) {
        var level = test.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        int height = level.getSectionsCount();
        var blank = new BlankSections(level.getServer(), biomes, height);
        var pos = new ChunkPos(5, 5);
        long[][] samples = new long[2][9];
        for (int round = -4; round < samples[0].length; round++) {
            CompletableFuture.runAsync(() -> {
                for (int i = 0; i < 32; i++) blank.apply(Optional.empty());
            }).join();
            for (int order = 0; order < 2; order++) {
                int mode = order ^ (round & 1);
                long start = System.nanoTime();
                for (int i = 0; i < 32; i++) {
                    var chunk = mode == 0 ? new ProtoChunk(pos, UpgradeData.EMPTY, level, biomes, null)
                            : new ProtoChunk(pos, UpgradeData.EMPTY, blank.take(), new ProtoChunkTicks<>(),
                                    new ProtoChunkTicks<>(), level, biomes, null);
                    if (chunk.getSectionsCount() != height || !chunk.getSection(i % height).hasOnlyAir())
                        throw new AssertionError("Invalid empty chunk");
                }
                if (round >= 0) samples[mode][round] = System.nanoTime() - start;
            }
        }
        for (var row : samples) Arrays.sort(row);
        CreateCIRAddition.LOGGER.info("Blank ProtoChunk median main-thread ns/chunk: standard {}, prepared {}",
                samples[0][4] / 32, samples[1][4] / 32);
        test.succeed();
    }
}
