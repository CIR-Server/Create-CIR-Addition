package cir_extreme_tests;

import com.simibubi.create.content.contraptions.MountedStorageManager;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("neoforge_carpet_test")
@PrefixGameTestTemplate(false)
public class MachineNetworkTests {
    @GameTest(template = "hopper_counter", batch = "cir_chain")
    public static void mountedCooldownExpires(GameTestHelper test) throws Exception {
        var manager = new MountedStorageManager();
        manager.initialize();
        var cooldown = MountedStorageManager.class.getDeclaredField("syncCooldown");
        cooldown.setAccessible(true);
        for (int interval : new int[] {8, 20, 40}) {
            cooldown.setInt(manager, interval);
            for (int i = interval; i > 0; i--) {
                manager.tick(null);
                test.assertTrue(cooldown.getInt(manager) == i - 1, "mounted storage cooldown was rearmed");
            }
            manager.tick(null);
            test.assertTrue(cooldown.getInt(manager) == 0, "empty storage reset cooldown");
        }
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "cir_chain")
    public static void flightTelemetryRejectsGround(GameTestHelper test) throws Exception {
        var mods = net.neoforged.fml.ModList.get();
        if (mods.isLoaded("create_flight_control") && mods.isLoaded("sable")) {
            var level = test.getLevel();
            var pos = test.absolutePos(BlockPos.ZERO).above(9);
            var controller = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create_flight_control:altitude_hold"));
            test.assertTrue(controller != Blocks.AIR, "no altitude controller");
            level.setBlockAndUpdate(pos, controller.defaultBlockState());
            var owner = level.getBlockEntity(pos);
            test.assertTrue(owner != null, "missing flight block");
            try {
                com.cirserver.createciraddition.compat.FlightTelemetry.lookup(level, pos, owner, args -> {
                    throw new AssertionError("telemetry fell back to reflection on ground");
                });
                test.fail("detected a body on solid ground");
            } catch (RuntimeException absent) {
                test.assertTrue(absent.getClass().getName().endsWith("FlightTelemetry$NoBody")
                        && absent.getStackTrace().length == 0, "unexpected telemetry failure");
            }
            var refresh = owner.getClass().getDeclaredMethod("refreshDisplayedAltitude",
                    net.minecraft.world.level.Level.class, BlockPos.class, Object.class);
            refresh.setAccessible(true);
            refresh.invoke(owner, level, pos, null);
            level.removeBlock(pos, false);
        }
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "cir_chain")
    @SuppressWarnings("unchecked")
    public static void basinResolvesReplacement(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        BlockPos pos = test.absolutePos(BlockPos.ZERO).above(8);
        BlockPos dest = pos.below().east();
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:basin"));
        level.setBlockAndUpdate(dest, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BasinBlock.FACING, Direction.EAST));
        var basin = (BasinBlockEntity) level.getBlockEntity(pos);
        var buffer = BasinBlockEntity.class.getDeclaredField("spoutputBuffer");
        buffer.setAccessible(true);
        var pending = (List<ItemStack>) buffer.get(basin);
        var flush = BasinBlockEntity.class.getDeclaredMethod("tryClearingSpoutputOverflow");
        flush.setAccessible(true);
        for (int n = 1; n <= 2; n++) {
            pending.add(new ItemStack(Items.COBBLESTONE, n));
            flush.invoke(basin);
            var barrel = (Container) level.getBlockEntity(dest);
            test.assertTrue(pending.isEmpty() && barrel.countItem(Items.COBBLESTONE) == n,
                    "outlet was delayed or a stale container received the output");
            barrel.clearContent();
            level.removeBlock(dest, false);
            level.setBlockAndUpdate(dest, Blocks.BARREL.defaultBlockState());
        }
        level.removeBlock(pos, false);
        level.removeBlock(dest, false);
        test.succeed();
    }
}
