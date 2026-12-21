package cir_extreme_tests;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.network.MachineSleepPayload;
import com.cirserver.createciraddition.sleep.MachineSleep;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("neoforge_carpet_test")
@PrefixGameTestTemplate(false)
public class MachineBoundaryTests {
    private static BlockState create(String path) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", path)).defaultBlockState();
    }
    private enum Scenario { PLACE, BREAK, SOURCE, PLAYER, RESTORE, MULTIPLE, CLOCK, SPAN, GANTRY, BEARING, BELT }
    private static final BlockState MOTOR = create("creative_motor").setValue(BlockStateProperties.FACING,Direction.EAST);
    private static final BlockState SHAFT = create("shaft").setValue(BlockStateProperties.AXIS,Direction.Axis.X);

    @GameTest(template = "hopper_counter", batch = "cir_boundaries", timeoutTicks = 1440)
    public static void machineBoundaries(GameTestHelper test) {
        var w = test.getLevel();
        ChunkPos origin = new ChunkPos(test.absolutePos(BlockPos.ZERO));
        for (Scenario check : Scenario.values()) {
            var chunk = new ChunkPos(origin.x + 3 + check.ordinal()%4, origin.z + 3 + check.ordinal()/4);
            w.setChunkForced(chunk.x,chunk.z,true);
            // Forced chunk tickets are asynchronous. Get the terrain before starting the motor clock.
            w.getChunk(chunk.x, chunk.z);
            BlockPos pos = chunk.getMiddleBlockPosition(120).east(check == Scenario.SPAN ? 5 : 0);
            var signal = pos.east().above();
            var extra = pos.above(5);
            test.runAtTickTime(20, () -> {
                w.setBlockAndUpdate(pos, MOTOR);
                w.setBlockAndUpdate(pos.east(), create("clutch").setValue(BlockStateProperties.AXIS,Direction.Axis.X));
                w.setBlockAndUpdate(pos.east(2), SHAFT);
                w.setBlockAndUpdate(pos.east(3), SHAFT);
                switch (check) {
                    case MULTIPLE -> w.setBlockAndUpdate(extra, MOTOR);
                    case BREAK -> w.setBlockAndUpdate(extra, Blocks.GLASS.defaultBlockState());
                    case GANTRY -> w.setBlockAndUpdate(pos.east(4),create("gantry_shaft").setValue(BlockStateProperties.FACING,Direction.EAST));
                    case BEARING -> w.setBlockAndUpdate(extra, create("mechanical_bearing"));
                    case BELT -> {
                        var end = pos.east(3).south(3);
                        w.setBlockAndUpdate(end,SHAFT);
                        BeltConnectorItem.createBelts(w,pos.east(3),end);
                    }
                    default -> {}
                }
            });
            test.runAtTickTime(60, () -> {
                test.assertTrue(speed(w,pos.east(2)) != 0, check + " rig did not start");
                w.setBlockAndUpdate(signal,Blocks.REDSTONE_BLOCK.defaultBlockState());
                test.assertTrue(speed(w,pos.east(2)) == 0, check + " not cut");
            });
            if (check == Scenario.CLOCK) {
                for (int t=80;t<=1300;t+=20) {
                    test.runAtTickTime(t, () -> w.removeBlock(signal,false));
                    test.runAtTickTime(t+10, () -> w.setBlockAndUpdate(signal,Blocks.REDSTONE_BLOCK.defaultBlockState()));
                }
            }
            test.runAtTickTime(1330, () -> {
                var levelChunk = w.getChunkAt(pos);
                boolean expected = CirConfig.extremeEnabled() && switch(check) {
                    case MULTIPLE, SPAN, BEARING, GANTRY, CLOCK -> false;
                    default -> true;
                };
                test.assertTrue(MachineSleep.asleep(levelChunk)==expected, "unexpected " + check + " sleep, expected=" + expected);
                if (!expected) return;
                switch (check) {
                    case PLACE -> w.setBlockAndUpdate(extra, Blocks.GLASS.defaultBlockState());
                    case BREAK -> w.removeBlock(extra,false);
                    case SOURCE -> w.setBlockAndUpdate(extra,MOTOR);
                    case PLAYER -> {
                        var player = FakePlayerFactory.getMinecraft(w);
                        var enter = new EntityEvent.EnteringSection(player, SectionPos.of(pos.west(16)).asLong(), SectionPos.of(pos).asLong());
                        MachineSleep.entered(enter);
                    }
                    case RESTORE -> ((KineticBlockEntity)w.getBlockEntity(pos.east(2))).setSpeed(16);
                    case BELT -> {
                        var belt = (BeltBlockEntity)w.getBlockEntity(pos.east(3));
                        belt.getInventory().addItem(new TransportedItemStack(new ItemStack(Items.WHEAT)));
                    }
                    default -> throw new AssertionError(check);
                }
                test.assertFalse(MachineSleep.asleep(levelChunk), check + " did not wake immediately");
            });
            test.runAtTickTime(1345, () -> w.setChunkForced(chunk.x,chunk.z,false));
        }
        test.runAtTickTime(1350,test::succeed);
    }

    private static float speed(ServerLevel world, BlockPos pos) {
        return ((KineticBlockEntity)world.getBlockEntity(pos)).getSpeed();
    }

    @GameTest(template = "hopper_counter", batch = "cir_boundaries")
    public static void packetBoundaries(GameTestHelper test) {
        var dimension = test.getLevel().dimension().location();
        var at = new BlockPos(-34,60,7);
        var group = new MachineSleepPayload(dimension,ChunkPos.asLong(at),List.of(at,at.above()));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MachineSleepPayload.CODEC.encode(buffer,group);
            test.assertTrue(MachineSleepPayload.CODEC.decode(buffer).equals(group), "sleep payload roundtrip");
            try {
                new MachineSleepPayload(dimension,ChunkPos.asLong(at),List.of(at.east(16)));
                test.fail("cross-chunk payload accepted");
            } catch (IllegalArgumentException expected) {}
            buffer.writeResourceLocation(dimension).writeLong(0L);
            buffer.writeVarInt(257);
            try {
                MachineSleepPayload.CODEC.decode(buffer);
                test.fail("oversized payload accepted");
            } catch (IllegalArgumentException expected) {}
        } finally { buffer.release(); }
        test.succeed();
    }
}
