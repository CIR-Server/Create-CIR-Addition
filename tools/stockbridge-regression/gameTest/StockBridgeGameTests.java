package stockbridge_test;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.tom.stockbridge.ae.AERemoteItemKey;
import com.tom.stockbridge.ae.AEStockBridgeBlockEntity;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import com.tom.stockbridge.ae.VirtualPattern;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@Mod("stockbridge_test")
@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class StockBridgeGameTests {
    static final ItemStack IRON = new ItemStack(Items.IRON_INGOT);
    static final boolean BASELINE = Boolean.getBoolean("stockbridge.baseline");

    private static Object field(Object bridge, String name) {
        try {
            var f = AbstractAEStockBridgeBlockEntity.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(bridge);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private record Rig(AEStockBridgeBlockEntity bridge, PackagerBlockEntity packager, Container barrel) {
        void push(int n) {
            var pattern = VirtualPattern.of(AEItemKey.of(IRON));
            var input = new KeyCounter();
            input.add(AERemoteItemKey.of(IRON), 1);
            for (int i = 0; i < n; i++) {
                if (!bridge.pushPattern(pattern, new KeyCounter[]{input})) throw new AssertionError("pattern refused");
            }
        }

        long pending() {
            return ((KeyCounter) field(bridge, "itemRequests")).get(AEItemKey.of(IRON));
        }

        List<Integer> parcels() {
            List<Integer> result = new ArrayList<>();
            if (!packager.heldBox.isEmpty()) result.add(contents(packager.heldBox));
            for (BigItemStack next : packager.queuedExitingPackages) result.add(contents(next.stack));
            return result;
        }

        static int contents(ItemStack box) {
            if (!"AE".equals(PackageItem.getAddress(box))) throw new AssertionError("wrong address");
            var slots = PackageItem.getContents(box);
            int total = 0;
            for (int i = 0; i < slots.getSlots(); i++) {
                var stack = slots.getStackInSlot(i);
                if (stack.isEmpty()) continue;
                if (!ItemStack.isSameItemSameComponents(stack, IRON)) throw new AssertionError("mixed item");
                total += stack.getCount();
            }
            return total;
        }
    }

    private static Rig setup(GameTestHelper test, int amount) {
        var level = test.getLevel();
        var p = test.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(p.west(), Blocks.BARREL.defaultBlockState());
        var barrel = (Container) level.getBlockEntity(p.west());
        for (int i = 0; amount > 0; i++, amount -= 64) barrel.setItem(i, IRON.copyWithCount(Math.min(amount, 64)));
        level.setBlockAndUpdate(p, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:packager"))
                .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(p.above(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:stock_link"))
                .defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        var packager = (PackagerBlockEntity) level.getBlockEntity(p);
        var link = (PackagerLinkBlockEntity) level.getBlockEntity(p.above());
        test.assertTrue(link != null && link.getPackager() == packager, "stock link unattached");
        var pos = p.south(2);
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("createstockbridge:ae_bridge")).defaultBlockState());
        var bridge = (AEStockBridgeBlockEntity) level.getBlockEntity(pos);
        bridge.behaviour.freqId = link.behaviour.freqId;
        bridge.behaviour.recipeAddress = "AE";
        LogisticallyLinkedBehaviour.keepAlive(link.behaviour);
        return new Rig(bridge, packager, barrel);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 290)
    public static void oneStackPerPoll(GameTestHelper test) {
        Rig rig = setup(test, 576);
        // Sixteen pushes every five ticks corresponds to exactly one stack per Stock Bridge poll.
        for (int i = 0; i < 36; i++) test.runAtTickTime(5 + 5 * i, () -> rig.push(16));
        test.runAtTickTime(245, () -> {
            var sizes = rig.parcels();
            System.out.println("STOCK-BRIDGE one-stack-per-poll=" + sizes);
            test.assertTrue(rig.pending() == 0 && rig.barrel.isEmpty()
                    && sizes.stream().mapToInt(Integer::intValue).sum() == 576, "lost stock");
            test.assertTrue(BASELINE ? sizes.size() >= 9 : sizes.equals(List.of(576)), "unexpected one-stack split");
            test.succeed();
        });
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 300)
    public static void trickleDeadline(GameTestHelper test) {
        Rig rig = setup(test, 60);
        for (int i = 0; i < 60; i++) test.runAtTickTime(5 + 4 * i, () -> rig.push(1));
        test.runAtTickTime(230, () -> {
            if (!BASELINE) test.assertTrue(rig.parcels().size() == 1 && rig.pending() > 0, "continuous pushes starved");
        });
        test.runAtTickTime(280, () -> {
            // Baseline queues can reach Create's RESTOCK backpressure threshold in this fixture.
            int packed = rig.parcels().stream().mapToInt(Integer::intValue).sum();
            System.out.println("STOCK-BRIDGE trickle=" + rig.parcels() + " remaining=" + rig.pending());
            test.assertTrue(packed + rig.pending() == 60 && (BASELINE || rig.pending() == 0), "trickle lost items");
            test.succeed();
        });
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 130)
    public static void busyPackagerAndReload(GameTestHelper test) {
        Rig rig = setup(test, 64);
        test.runAtTickTime(5, () -> {
            rig.packager.heldBox = new ItemStack(Items.PAPER);
            for (int i = 0; i < 10; i++) {
                rig.packager.queuedExitingPackages.add(new BigItemStack(new ItemStack(Items.PAPER), 1));
            }
            rig.push(32);
        });
        test.runAtTickTime(55, () -> {
            test.assertTrue(rig.pending() == 32 && rig.barrel.countItem(Items.IRON_INGOT) == 64,
                    "busy packager drained stock");
            var bridge = rig.bridge;
            var saved = bridge.saveWithFullMetadata(test.getLevel().registryAccess());
            var restored = new AEStockBridgeBlockEntity(bridge.getType(), bridge.getBlockPos(), bridge.getBlockState());
            restored.loadWithComponents(saved, test.getLevel().registryAccess());
            test.assertTrue(((KeyCounter) field(restored, "itemRequests")).get(AEItemKey.of(IRON)) == 32,
                    "lost persisted queue");
            rig.packager.heldBox = ItemStack.EMPTY;
            rig.packager.queuedExitingPackages.clear();
        });
        test.runAtTickTime(112, () -> {
            test.assertTrue(rig.pending() == 0 && rig.parcels().equals(List.of(32))
                    && rig.barrel.countItem(Items.IRON_INGOT) == 32, "incorrect retry after congestion");
            test.succeed();
        });
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 160)
    public static void redstoneStrict(GameTestHelper test) {
        redstone(test, false, 64);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 160)
    public static void redstonePartial(GameTestHelper test) {
        redstone(test, true, 64);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 160)
    public static void redstoneStrictMultiPackage(GameTestHelper test) {
        redstone(test, false, 640);
    }

    private static void redstone(GameTestHelper test, boolean partial, int demand) {
        var level = test.getLevel();
        var p = test.absolutePos(new BlockPos(1, 3, 1));
        level.setBlockAndUpdate(p.below(2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:creative_energy_cell")).defaultBlockState());
        level.setBlockAndUpdate(p.below(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:drive")).defaultBlockState());
        var drive = (appeng.blockentity.storage.DriveBlockEntity) level.getBlockEntity(p.below());
        drive.getInternalInventory().setItemDirect(0, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:item_storage_cell_1k"))));
        level.setBlockAndUpdate(p, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("createstockbridge:ae_bridge")).defaultBlockState());
        var bridge = (AEStockBridgeBlockEntity) level.getBlockEntity(p);
        level.setBlockAndUpdate(p.east(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:packager"))
                .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        var packager = (PackagerBlockEntity) level.getBlockEntity(p.east());
        var reqPos = p.south(2);
        level.setBlockAndUpdate(reqPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(reqPos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:redstone_requester")).defaultBlockState());
        var requester = (com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterBlockEntity) level.getBlockEntity(reqPos);
        requester.behaviour.freqId = bridge.behaviour.freqId;
        requester.encodedTargetAdress = "AE";
        requester.allowPartialRequests = partial;
        requester.encodedRequest = com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.simple(
                List.of(new BigItemStack(IRON.copy(), demand)));
        LogisticallyLinkedBehaviour.keepAlive(bridge.behaviour);
        var rig = new Rig(bridge, packager, null);
        var key = AEItemKey.of(IRON);
        var action = appeng.api.networking.security.IActionSource.empty();
        test.runAtTickTime(42, () -> {
            test.assertTrue(bridge.getMainNode().isActive(), "no powered ME connection");
            var storage = bridge.getMainNode().getGrid().getStorageService().getInventory();
            test.assertTrue(storage.insert(key, 23, Actionable.MODULATE, action) == 23, "could not fill ME drive");
        });
        test.runAtTickTime(56, () -> {
            test.assertTrue(requester.getAccurateSummary().getCountOf(IRON) == 23, "requester cannot see ME items");
            requester.triggerRequest();
            System.out.println("STOCK-BRIDGE redstone partial=" + partial + " demand=" + demand + " first=" + rig.parcels());
            test.assertTrue(rig.parcels().equals(partial ? List.of(23) : List.of()), "wrong first pulse");
            test.assertTrue(rig.pending() == 0, "REDSTONE entered RESTOCK");
        });
        test.runAtTickTime(81, () -> {
            var storage = bridge.getMainNode().getGrid().getStorageService().getInventory();
            test.assertTrue(storage.insert(key, demand - 23, Actionable.MODULATE, action) == demand - 23, "could not refill ME drive");
        });
        test.runAtTickTime(115, () -> {
            test.assertTrue(rig.parcels().equals(partial ? List.of(23) : List.of()), "delivery without pulse");
            requester.triggerRequest();
            System.out.println("STOCK-BRIDGE redstone partial=" + partial + " demand=" + demand + " second=" + rig.parcels());
            var expected = partial ? List.of(23, 41) : demand == 640 ? List.of(576, 64) : List.of(64);
            test.assertTrue(rig.parcels().equals(expected), "wrong second pulse");
            test.assertTrue(rig.pending() == 0, "duplicate pipeline");
            test.succeed();
        });
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 270)
    public static void continuousRequests(GameTestHelper test) {
        Rig rig = setup(test, 640);
        // 576 real pushPattern calls over 141 ticks, then a 64-item tail.
        for (int i = 0; i < 40; i++) test.runAtTickTime(6 + i * 4, () -> rig.push(16));
        test.runAtTickTime(221, () -> {
            var sizes = rig.parcels();
            System.out.println("STOCK-BRIDGE parcels=" + sizes + " pending=" + rig.pending());
            test.assertTrue(rig.pending() == 0 && rig.barrel.isEmpty(), "incomplete transfer " + sizes);
            test.assertTrue(sizes.stream().mapToInt(Integer::intValue).sum() == 640, "item conservation");
            test.assertTrue(BASELINE ? sizes.size() > 2 : sizes.equals(List.of(576, 64)), "unexpected split " + sizes);
            test.succeed();
        });
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 150)
    public static void shortageAndRetry(GameTestHelper test) {
        Rig rig = setup(test, 23);
        test.runAtTickTime(5, () -> rig.push(64));
        test.runAtTickTime(53, () -> {
            System.out.println("STOCK-BRIDGE shortage parcels=" + rig.parcels() + " pending=" + rig.pending());
            test.assertTrue(rig.parcels().equals(List.of(23)) && rig.pending() == (BASELINE ? 0 : 41), "wrong shortage accounting");
            rig.barrel.setItem(0, IRON.copyWithCount(41));
            rig.barrel.setChanged();
        });
        test.runAtTickTime(108, () -> {
            test.assertTrue(rig.pending() == 0 && rig.parcels().equals(BASELINE ? List.of(23) : List.of(23,41)),
                    "wrong retry " + rig.parcels());
            test.succeed();
        });
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 90)
    public static void partialReservation(GameTestHelper test) {
        Rig rig = setup(test, 64);
        test.runAtTickTime(42, () -> {
            var summary = (InventorySummary) field(rig.bridge, "items");
            var storage = (MEStorage) field(rig.bridge, "inventory");
            var key = AERemoteItemKey.of(IRON);
            ItemStack named = IRON.copy();
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep separate"));
            summary.add(named, 7);
            test.assertTrue(storage.extract(key, 5, Actionable.SIMULATE, null) == 5 && summary.getCountOf(IRON) == 64,
                    "simulation changed stock");
            test.assertTrue(storage.extract(key, 5, Actionable.MODULATE, null) == 5, "reservation failed");
            var visible = new KeyCounter();
            storage.getAvailableStacks(visible);
            System.out.println("STOCK-BRIDGE after 64-5 remaining=" + visible.get(key));
            test.assertTrue(visible.get(key) == (BASELINE ? 0 : 59) && visible.get(AERemoteItemKey.of(named)) == 7,
                    "wrong count or mismatched component");
            test.succeed();
        });
    }
}
