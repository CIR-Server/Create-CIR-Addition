package stockbridge_test;

import appeng.api.ids.AEComponents;
import appeng.api.parts.PartHelper;
import appeng.api.util.AEColor;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import appeng.me.service.P2PService;
import appeng.parts.PartPlacement;
import appeng.parts.p2p.RedstoneP2PTunnelPart;
import com.cirserver.createciraddition.config.CirConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class RedstoneP2PGameTests {
    private static int power(RedstoneP2PTunnelPart part) {
        var tag = new CompoundTag();
        part.writeToNBT(tag, part.getLevel().registryAccess());
        return tag.getInt("power");
    }

    @GameTest(template = "hopper_counter", batch = "p2p_placement")
    public static void redstoneInputSamplesBeforeFirstUpdate(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var player = FakePlayerFactory.getMinecraft(level);
        var enabled = CirConfig.REDSTONE_P2P_SAMPLE_ON_PLACEMENT;
        boolean old = enabled.get();
        test.assertTrue(enabled.getDefault(), "Placement sampling must default to enabled");
        try {
            enabled.set(true);
            level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            var part = PartPlacement.placePart(player, level, AEParts.REDSTONE_P2P_TUNNEL.get(), null, pos, Direction.EAST);
            test.assertTrue(part != null && !part.isOutput() && power(part) == 15,
                    "Power missing on the placement tick before grid boot");
            test.assertTrue(part.isProvidingWeakPower() == 0, "Input emitted power");
            level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
            part.onNeighborChanged(level, pos, pos.east());
            test.assertTrue(power(part) == 0, "Normal updates no longer clear the signal");
            level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            var west = PartHelper.setPart(level, pos, Direction.WEST, null, AEParts.REDSTONE_P2P_TUNNEL.get());
            test.assertTrue(west != null && power(west) == 0, "Read the opposite face");
            enabled.set(false);
            var disabled = PartHelper.setPart(level, pos, Direction.EAST, player, AEParts.REDSTONE_P2P_TUNNEL.get());
            test.assertTrue(disabled != null && power(disabled) == 0, "Disabled patch still sampled");
            disabled.onNeighborChanged(level, pos, pos.east());
            test.assertTrue(power(disabled) == 15, "AE2 neighbor updates disabled by switch");
            enabled.set(true);
            var auto = PartHelper.setPart(level, pos, Direction.EAST, null, AEParts.REDSTONE_P2P_TUNNEL.get());
            test.assertTrue(auto != null && power(auto) == 15, "API placement did not sample");
            var settings = DataComponentMap.builder().set(AEComponents.EXPORTED_P2P_FREQUENCY, (short) 42).build();
            level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            var output = PartPlacement.placePart(player, level, AEParts.REDSTONE_P2P_TUNNEL.get(), settings, pos, Direction.UP);
            test.assertTrue(output != null && output.isOutput() && power(output) == 0,
                    "Restored output sampled its own neighbor");
        } finally {
            enabled.set(old);
        }
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "p2p_network", timeoutTicks = 220)
    public static void pairedOutputTracksAnAlreadyPoweredSource(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var player = FakePlayerFactory.getMinecraft(level);
        level.setBlockAndUpdate(pos.below(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        var cable = PartHelper.setPart(level, pos, null, player, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        test.assertTrue(cable != null, "No ME cable");
        var input = PartPlacement.placePart(player, level, AEParts.REDSTONE_P2P_TUNNEL.get(), null, pos, Direction.EAST);
        test.assertTrue(input != null && power(input) == 15, "Missing input before pairing");
        test.runAfterDelay(50, () -> {
            var grid = input.getMainNode().getGrid();
            test.assertTrue(grid != null, "Input failed to join the grid");
            var tunnels = P2PService.get(grid);
            short freq = tunnels.newFrequency();
            tunnels.updateFreq(input, freq);
            var settings = DataComponentMap.builder().set(AEComponents.EXPORTED_P2P_FREQUENCY, freq).build();
            var output = PartPlacement.placePart(player, level, AEParts.REDSTONE_P2P_TUNNEL.get(), settings, pos, Direction.WEST);
            test.assertTrue(output != null && output.isOutput(), "Missing output");
            test.runAfterDelay(70, () -> {
                test.assertTrue(output.getInput() == input && output.getMainNode().isActive(), "Tunnel not connected");
                test.assertTrue(output.isProvidingStrongPower() == 15 && output.isProvidingWeakPower() == 15,
                        "Constant signal did not reach paired output");
                level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
                test.runAfterDelay(5, () -> {
                    test.assertTrue(output.isProvidingStrongPower() == 0, "Signal stayed latched");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "hopper_counter", batch = "p2p_attune")
    public static void attunePoweredTunnel(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var player = FakePlayerFactory.getMinecraft(level);
        var enabled = CirConfig.REDSTONE_P2P_SAMPLE_ON_PLACEMENT;
        boolean old = enabled.get();
        try {
            enabled.set(true);
            level.setBlockAndUpdate(pos.east().below(), Blocks.STONE.defaultBlockState());
            level.setBlock(pos.east(), Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState()
                    .setValue(BlockStateProperties.POWER, 7), 2);
            var me = PartHelper.setPart(level, pos, Direction.EAST, player, AEParts.ME_P2P_TUNNEL.get());
            test.assertTrue(me != null && me.onUseItemOn(Items.REDSTONE.getDefaultInstance(), player,
                    InteractionHand.MAIN_HAND, Vec3.ZERO), "ME to redstone attunement failed");
            var placed = PartHelper.getPartHost(level, pos).getPart(Direction.EAST);
            test.assertTrue(placed instanceof RedstoneP2PTunnelPart input && power(input) == 7,
                    "Attunement lost analog signal");
        } finally {
            enabled.set(old);
        }
        test.succeed();
    }
}
