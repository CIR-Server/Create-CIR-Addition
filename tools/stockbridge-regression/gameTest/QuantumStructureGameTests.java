package stockbridge_test;

import appeng.blockentity.qnb.QuantumBridgeBlockEntity;
import appeng.core.definitions.AEBlocks;
import com.cirserver.createciraddition.quantum.QuantumBridgeData;
import com.cirserver.createciraddition.quantum.QuantumGuard;
import com.cirserver.createciraddition.quantum.QuantumLimiterSwitch;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class QuantumStructureGameTests {
    @GameTest(template = "hopper_counter", batch = "quantum_structure", timeoutTicks = 175)
    public static void onlyCompleteQuantumRingsAreRegistered(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        QuantumLimiterSwitch.disable(server);
        var data = QuantumBridgeData.get(level);
        BlockPos center = test.absolutePos(new BlockPos(1, 2, 1));
        BlockPos edge = center.north();
        BlockPos lone = center.above(3);
        BlockPos panel = lone.east();
        var ring = AEBlocks.QUANTUM_RING.block().defaultBlockState();
        var chamber = AEBlocks.QUANTUM_LINK.block().defaultBlockState();
        Runnable cleanup = () -> {
            QuantumLimiterSwitch.disable(server);
            for (var pos : BlockPos.betweenClosed(center.north().west(), center.south().east())) {
                level.removeBlock(pos.immutable(), false);
            }
            level.removeBlock(lone, false);
            level.removeBlock(panel, false);
            level.removeBlock(panel.below(), false);
            data.remove(center);
            data.remove(lone);
            data.remove(panel);
        };
        Consumer<Runnable> guarded = action -> {
            try {
                action.run();
            } catch (RuntimeException | Error ex) {
                cleanup.run();
                throw ex;
            }
        };
        guarded.accept(() -> {
            data.remove(center);
            data.remove(lone);
            data.remove(panel);
            for (var pos : BlockPos.betweenClosed(center.north().west(), center.south().east())) {
                level.setBlockAndUpdate(pos.immutable(), center.equals(pos) ? chamber : ring);
            }
            level.setBlockAndUpdate(lone, chamber);
            level.setBlockAndUpdate(panel.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(panel, Blocks.OAK_SIGN.defaultBlockState());
            var sign = (SignBlockEntity) level.getBlockEntity(panel);
            sign.updateText(text -> text.setMessage(0, Component.literal("ae2:quantum_link")), true);
        });
        test.runAtTickTime(20, () -> guarded.accept(() -> {
            var bridge = (QuantumBridgeBlockEntity) level.getBlockEntity(center);
            test.assertTrue(bridge.isFormed() && bridge.getCluster() != null, "AE2 did not assemble the ring");
            test.assertTrue(!data.contains(center), "disabled limiter changed the registry");
            test.assertTrue(QuantumLimiterSwitch.start(server), "could not start registration");
        }));
        test.runAtTickTime(90, () -> guarded.accept(() -> {
            test.assertTrue(data.contains(center), "initial pass missed a previously formed ring");
            data.remove(center);
            QuantumGuard.scanLoadedBridges(level);
            test.assertTrue(data.contains(center) && !data.contains(lone) && !data.contains(panel),
                    "scan missed a bridge or registered a lone chamber or text panel");
            var bridge = (QuantumBridgeBlockEntity) level.getBlockEntity(center);
            // AE2 uses disconnect(false) on chunk unload. Its visual formed bit can stay set.
            bridge.disconnect(false);
            data.purgeStale(level);
            test.assertTrue(data.contains(center), "disconnect purged a physically complete ring");
            data.remove(center);
            QuantumGuard.scanLoadedBridges(level);
            test.assertTrue(!data.contains(center), "stale visual formed bit registered a disconnected center");
            data.add(center);
        }));
        test.runAtTickTime(100, () -> guarded.accept(() -> {
            test.assertTrue(data.contains(center), "unload callback erased the registry entry");
            ((QuantumBridgeBlockEntity) level.getBlockEntity(center)).neighborUpdate(center);
        }));
        test.runAtTickTime(110, () -> guarded.accept(() -> {
            var bridge = (QuantumBridgeBlockEntity) level.getBlockEntity(center);
            test.assertTrue(bridge.getCluster() != null, "AE2 did not reconnect the ring");
            level.removeBlock(edge, false);
        }));
        test.runAtTickTime(120, () -> guarded.accept(() -> {
            test.assertTrue(!data.contains(center), "broken ring still consumed quota");
            level.setBlockAndUpdate(edge, ring);
        }));
        test.runAtTickTime(140, () -> guarded.accept(() -> {
            test.assertTrue(data.contains(center), "formation hook missed a repaired ring");
            QuantumLimiterSwitch.disable(server);
            test.assertTrue(data.contains(center), "disable erased a registered ring");
            cleanup.run();
            test.succeed();
        }));
    }
}
