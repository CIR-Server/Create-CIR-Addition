package cir_extreme_tests;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.sleep.IdleRenderState;
import com.cirserver.createciraddition.sleep.MachineSleep;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("neoforge_carpet_test")
@PrefixGameTestTemplate(false)
public class MachineSleepGameTests {
    private static BlockState create(String path) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", path)).defaultBlockState();
    }

    @GameTest(template = "hopper_counter", batch = "cir_sleep", timeoutTicks = 1500)
    public static void quietClutch(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        var at = new ChunkPos(test.absolutePos(BlockPos.ZERO));
        var pos = at.getMiddleBlockPosition(155);
        var chunk = level.getChunkAt(pos);
        var owner = (MachineSleep.Chunk) chunk;
        var signal = pos.east().above();
        var motor = create("creative_motor").setValue(BlockStateProperties.FACING, Direction.UP);
        level.setBlockAndUpdate(pos, motor);
        level.setBlockAndUpdate(pos.above(), create("clutch").setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        for (int y = 2; y < 34; y++)
            level.setBlockAndUpdate(pos.above(y), create("shaft").setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        level.setBlockAndUpdate(pos.above(34), create("millstone"));
        var mill = (MillstoneBlockEntity) level.getBlockEntity(pos.above(34));
        var gate = (KineticBlockEntity) level.getBlockEntity(pos.above());
        var shaft = (KineticBlockEntity) level.getBlockEntity(pos.above(3));
        var ticker = (TickingBlockEntity) owner.cir$ticker(pos.above(3));
        test.runAtTickTime(35, () -> {
            test.assertTrue(gate.getSpeed() != 0 && shaft.getSpeed() != 0 && mill.getSpeed() != 0, "not transmitting");
            level.setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
            test.assertTrue(shaft.getSpeed() == 0 && mill.getSpeed() == 0, "did not stop");
            test.assertTrue((owner.cir$machine() != null) == CirConfig.extremeEnabled(), "wrong armed state " + gate.getOrCreateNetwork().members.size());
        });
        test.runAtTickTime(145, () -> {
            mill.outputInv.setStackInSlot(0, new ItemStack(Items.WHEAT, 4));
            mill.outputInv.extractItem(0, 2, false);
        });
        test.runAtTickTime(900, () -> mill.outputInv.extractItem(0, 1, true));
        test.runAtTickTime(1344, () -> {
            test.assertFalse(MachineSleep.asleep(chunk), "slept before 1200 quiet ticks");
            test.assertTrue((owner.cir$machine() != null) == CirConfig.extremeEnabled(), "lost candidate");
            if (Boolean.getBoolean("cir.bench")) bench("awake", ticker);
        });
        test.runAtTickTime(1352, () -> {
            test.assertTrue(CirConfig.extremeEnabled() == MachineSleep.asleep(chunk), "wrong sleep state after 1200 ticks, gate=" + owner.cir$machine());
            if (Boolean.getBoolean("cir.bench")) bench("after", ticker);
            test.assertTrue(mill.outputInv.getStackInSlot(0).getCount() == 2, "lost inventory");
            level.removeBlock(signal, false);
            test.assertFalse(MachineSleep.asleep(chunk), "failed to wake on clutch");
        });
        test.runAtTickTime(1365, () -> {
            test.assertTrue(shaft.getSpeed() != 0 && mill.getSpeed() != 0, "failed to resume");
            test.succeed();
        });
    }

    private static void bench(String phase, TickingBlockEntity ticker) {
        long[] samples = new long[9];
        for (int run = -3; run < samples.length; run++) {
            long start = System.nanoTime();
            for (int i = 0; i < 10000; i++) ticker.tick();
            if (run >= 0) samples[run] = System.nanoTime() - start;
        }
        java.util.Arrays.sort(samples);
        System.out.println("CIR shaft wrapper " + phase + " ns/call median " + samples[4] / 10000.0);
    }

    @GameTest(template = "hopper_counter", batch = "cir_sleep")
    public static void idleRenderBoundaries(GameTestHelper test) {
        var f = new IdleRenderState();
        test.assertFalse(f.sample(0,59,false) || f.sample(5000,59,false) || f.sample(5001,60,false), "early hint");
        test.assertFalse(f.sample(6000,59,false), "timer not reset");
        test.assertTrue(f.sample(11001,59,false), "no hint");
        test.assertFalse(f.sample(12000,59,false) || f.sample(25000,59,false), "duplicate hint");
        test.assertFalse(IdleRenderState.far(-3,3,0,0), "hid inside radius");
        test.assertTrue(IdleRenderState.far(-4,0,0,0), "missed outside radius");
        test.succeed();
    }
}
