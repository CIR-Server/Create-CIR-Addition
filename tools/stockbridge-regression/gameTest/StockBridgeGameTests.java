package stockbridge_test;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorPackage;
import com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import com.simibubi.create.content.logistics.funnel.FunnelBlockEntity;
import com.simibubi.create.content.logistics.funnel.FunnelBlock;
import com.simibubi.create.content.logistics.funnel.FunnelMovementBehaviour;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;
import com.simibubi.create.content.contraptions.mounted.MountedContraption;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.foundation.item.ItemHelper.ExtractionCountMode;
import net.minecraft.world.level.block.EntityBlock;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.tom.stockbridge.ae.AERemoteItemKey;
import com.tom.stockbridge.ae.AEStockBridgeBlockEntity;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import com.tom.stockbridge.ae.VirtualPattern;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterBlockEntity;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.InvManipulationBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.VersionedInventoryWrapper;
import net.createmod.catnip.data.Pair;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.apache.commons.lang3.mutable.MutableBoolean;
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

        List<Integer> parcels() { return parcels(IRON); }

        List<Integer> parcels(ItemStack requested) {
            List<Integer> result = new ArrayList<>();
            if (!packager.heldBox.isEmpty()) result.add(contents(packager.heldBox, requested));
            for (BigItemStack next : packager.queuedExitingPackages) result.add(contents(next.stack, requested));
            return result;
        }

        static int contents(ItemStack box, ItemStack requested) {
            if (!"AE".equals(PackageItem.getAddress(box))) throw new AssertionError("wrong address");
            var slots = PackageItem.getContents(box);
            int total = 0;
            for (int i = 0; i < slots.getSlots(); i++) {
                var stack = slots.getStackInSlot(i);
                if (stack.isEmpty()) continue;
                if (!ItemStack.isSameItemSameComponents(stack, requested)) throw new AssertionError("mixed item");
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

    @GameTest(template = "hopper_counter", timeoutTicks = 160)
    public static void redstoneCobble1600(GameTestHelper test) {
        redstone(test, false, 1600);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 160)
    public static void redstonePartialCobble1600(GameTestHelper test) {
        redstone(test, true, 1600);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 160)
    public static void redstoneLimitedExtraction(GameTestHelper test) {
        redstone(test, false, 1600, true);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 160)
    public static void redstoneLimitedPartial(GameTestHelper test) {
        redstone(test, true, 1600, true);
    }

    // Use the packager's actual output stack. Place it on the final stretch of the chain,
    // then let Create resolve the address and start the frogport's receiving animation.
    private static void receive384(GameTestHelper test, Rig rig, ItemStack expected) {
        var level = test.getLevel();
        var start = test.absolutePos(BlockPos.ZERO).above(24);
        var east = new BlockPos(5, 0, 0);
        var port = new BlockPos(2, -1, 0);
        var wheel = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:chain_conveyor")).defaultBlockState();
        level.setBlockAndUpdate(start, wheel);
        level.setBlockAndUpdate(start.offset(east), wheel);
        level.setBlockAndUpdate(start.offset(port),
                BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:package_frogport")).defaultBlockState());
        try {
            var source = (ChainConveyorBlockEntity) level.getBlockEntity(start);
            var chain = new ChainConveyorBlockEntity(source.getType(), start, wheel) {
                @Override public float getSpeed() { return 16; }
            };
            level.setBlockEntity(chain);
            var end = (ChainConveyorBlockEntity) level.getBlockEntity(start.offset(east));
            chain.connections.add(east);
            end.connections.add(east.multiply(-1));
            chain.prepareStats();
            end.prepareStats();
            var frog = (FrogportBlockEntity) level.getBlockEntity(start.offset(port));
            chain.travelPorts.put(port, new ChainConveyorBlockEntity.ConnectedPort(1, east, "AE"));
            var parcel = rig.packager.heldBox;
            test.assertTrue(!parcel.isEmpty() && rig.packager.queuedExitingPackages.isEmpty(), "extra parcel in queue");
            rig.packager.heldBox = ItemStack.EMPTY;
            chain.addTravellingPackage(new ChainConveyorPackage(.99f, parcel), east);
            chain.tick();
            test.assertTrue(frog.isAnimationInProgress() && !frog.currentlyDepositing
                    && Rig.contents(frog.animatedPackage, expected) == 384
                    && chain.getTravellingPackages().get(east).isEmpty() && end.getLoopingPackages().isEmpty(),
                    "frogport did not receive exactly one intact shipment");
            System.out.println("STOCK-BRIDGE frogport received 1 parcel with 384 " + expected);
        } finally {
            level.removeBlock(start.offset(port), false);
            level.removeBlock(start, false);
            level.removeBlock(start.offset(east), false);
        }
    }

    private static ItemStack rawDiamond() {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("createoreexcavation:raw_diamond"));
        return new ItemStack(item == Items.AIR ? Items.DIAMOND : item);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 180)
    public static void rawDiamond384FromME(GameTestHelper test) {
        redstone(test, false, 384);
    }

    @GameTest(template = "hopper_counter", timeoutTicks = 200)
    public static void rawDiamond384FromCreate(GameTestHelper test) {
        var rig = setup(test, 0);
        var stack = rawDiamond();
        for (int i = 0; i < 6; i++) rig.barrel.setItem(i, stack.copyWithCount(64));
        var key = AEItemKey.of(stack);
        var pattern = VirtualPattern.of(key);
        var input = new KeyCounter();
        input.add(AERemoteItemKey.of(stack), 1);
        // Pick a phase where each 20-tick poll sees the previous burst 10 ticks after arrival.
        long now = test.getLevel().getGameTime();
        int phase = Math.abs(rig.bridge.getBlockPos().hashCode()) % 20;
        int start = 3 + (int) Math.floorMod(phase - 10 - now - 3, 20L);
        for (int b = 0; b < 6; b++) test.runAtTickTime(start + 20 * b, () -> {
            for (int i = 0; i < 64; i++)
                test.assertTrue(rig.bridge.pushPattern(pattern, new KeyCounter[]{input}), "bridge refused pattern");
        });
        test.runAtTickTime(184, () -> {
            var packed = rig.parcels(stack);
            System.out.println("STOCK-BRIDGE Create -> ME " + stack + " 384=" + packed);
            test.assertTrue(((KeyCounter) field(rig.bridge, "itemRequests")).get(key) == 0
                    && rig.barrel.isEmpty() && packed.stream().mapToInt(Integer::intValue).sum() == 384,
                    "lost or duplicated raw diamonds");
            test.assertTrue(BASELINE || packed.equals(List.of(384)), "split 384 into " + packed);
            if (!BASELINE) receive384(test, rig, stack);
            test.succeed();
        });
    }

    private static void redstone(GameTestHelper test, boolean partial, int demand) {
        redstone(test, partial, demand, false);
    }

    private static void redstone(GameTestHelper test, boolean partial, int demand, boolean limited) {
        ItemStack item = demand == 384 ? rawDiamond() : demand == 1600 ? new ItemStack(Items.COBBLESTONE) : IRON;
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
                List.of(new BigItemStack(item.copy(), demand)));
        LogisticallyLinkedBehaviour.keepAlive(bridge.behaviour);
        var rig = new Rig(bridge, packager, null);
        var key = AEItemKey.of(item);
        var action = appeng.api.networking.security.IActionSource.empty();
        // An external handler advertises its entire stock but commits only one stack per call.
        var capped = new MEStorage() {
            long available;

            @Override public net.minecraft.network.chat.Component getDescription() {
                return net.minecraft.network.chat.Component.literal("Stack-limited storage");
            }

            @Override public void getAvailableStacks(KeyCounter stacks) {
                if (available > 0) stacks.add(key, available);
            }

            @Override public long extract(appeng.api.stacks.AEKey wanted, long amount, Actionable mode,
                                          appeng.api.networking.security.IActionSource who) {
                if (!wanted.equals(key)) return 0;
                long taken = Math.min(available, amount);
                if (mode == Actionable.MODULATE) {
                    taken = Math.min(64, taken);
                    available -= taken;
                }
                return taken;
            }
        };
        test.runAtTickTime(42, () -> {
            test.assertTrue(bridge.getMainNode().isActive(), "no powered ME connection");
            if (limited) {
                capped.available = 23;
                bridge.getMainNode().getGrid().getStorageService().addGlobalStorageProvider(mounts -> mounts.mount(capped));
                return;
            }
            var storage = bridge.getMainNode().getGrid().getStorageService().getInventory();
            test.assertTrue(storage.insert(key, 23, Actionable.MODULATE, action) == 23, "could not fill ME drive");
        });
        test.runAtTickTime(56, () -> {
            test.assertTrue(requester.getAccurateSummary().getCountOf(item) == 23, "requester cannot see ME items");
            requester.triggerRequest();
            System.out.println("STOCK-BRIDGE redstone partial=" + partial + " demand=" + demand + " first=" + rig.parcels(item));
            test.assertTrue(rig.parcels(item).equals(partial ? List.of(23) : List.of()), "wrong first pulse");
            test.assertTrue(rig.pending() == 0, "REDSTONE entered RESTOCK");
        });
        test.runAtTickTime(81, () -> {
            if (limited) {
                capped.available += demand - 23;
                bridge.getMainNode().getGrid().getStorageService().invalidateCache();
                return;
            }
            var storage = bridge.getMainNode().getGrid().getStorageService().getInventory();
            test.assertTrue(storage.insert(key, demand - 23, Actionable.MODULATE, action) == demand - 23, "could not refill ME drive");
        });
        test.runAtTickTime(115, () -> {
            test.assertTrue(rig.parcels(item).equals(partial ? List.of(23) : List.of()), "delivery without pulse");
            requester.triggerRequest();
            System.out.println("STOCK-BRIDGE redstone partial=" + partial + " demand=" + demand + " limited=" + limited + " second=" + rig.parcels(item));
            List<Integer> expected = demand == 384 ? List.of(384) : demand == 1600
                    ? partial ? List.of(23, 576, 576, 425) : List.of(576, 576, 448)
                    : partial ? List.of(23, 41) : demand == 640 ? List.of(576, 64) : List.of(64);
            if (limited && (BASELINE || Boolean.getBoolean("stockbridge.beforePullFix"))) {
                expected = new java.util.ArrayList<>();
                if (partial) expected.add(23);
                int left = demand - (partial ? 23 : 0);
                while (left > 0) {
                    expected.add(Math.min(left, 64));
                    left -= 64;
                }
            }
            test.assertTrue(rig.parcels(item).equals(expected), "wrong second pulse");
            if (demand == 384) receive384(test, rig, item);
            test.assertTrue(capped.available == 0, "capped stock left behind");
            test.assertTrue(rig.pending() == 0, "duplicate pipeline");
            var storage = bridge.getMainNode().getGrid().getStorageService().getInventory();
            test.assertTrue(storage.extract(key, 1, Actionable.SIMULATE, action) == 0, "stock left in ME");
            for (int i = 0; i < bridge.getInv().extractW.getSlots(); i++)
                test.assertTrue(bridge.getInv().extractW.getStackInSlot(i).isEmpty(), "stock left on bridge");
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

    @GameTest(template = "hopper_counter", batch = "stock_bridge_craft_first", timeoutTicks = 320)
    public static void craftBeforePartialRemoteStock(GameTestHelper test) {
        if (Boolean.getBoolean("stockbridge.beforePullFix") || !net.neoforged.fml.ModList.get().isLoaded("create_cir_addition")) {
            test.succeed();
            return;
        }
        var rig = setup(test, 23);
        var level = test.getLevel();
        var p = rig.bridge.getBlockPos().below();
        level.setBlockAndUpdate(p.below(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:creative_energy_cell")).defaultBlockState());
        level.setBlockAndUpdate(p, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:drive")).defaultBlockState());
        var drive = (appeng.blockentity.storage.DriveBlockEntity) level.getBlockEntity(p);
        drive.getInternalInventory().setItemDirect(0, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:item_storage_cell_1k"))));
        test.runAtTickTime(55, () -> {
            var server = level.getServer();
            var commands = server.getCommands().getDispatcher();
            var source = server.createCommandSourceStack();
            String toggle = "cir stockBridgePreferCrafting";
            for (String suffix : List.of("", " false")) {
                test.assertTrue(commands.parse(toggle + suffix, source.withPermission(1)).getReader().canRead(),
                        "permission level 1 could access crafting preference");
            }
            var node = rig.bridge.getMainNode().getNode();
            test.assertTrue(node != null && node.isActive(), "bridge offline");
            var crafting = node.getGrid().getCraftingService();
            var storage = node.getGrid().getStorageService();
            var action = appeng.api.networking.security.IActionSource.empty();
            var requester = new ICraftingSimulationRequester() {
                @Override public appeng.api.networking.security.IActionSource getActionSource() { return action; }
                @Override public appeng.api.networking.IGridNode getGridNode() { return node; }
            };
            var iron = AEItemKey.of(IRON);
            var raw = AEItemKey.of(Items.RAW_IRON);
            var remote = AERemoteItemKey.of(IRON);
            var virtual = VirtualPattern.of(iron);
            var recipe = PatternDetailsHelper.decodePattern(PatternDetailsHelper.encodeProcessingPattern(
                    List.of(new GenericStack(raw, 1)), List.of(new GenericStack(iron, 1))), level);
            var block = AEItemKey.of(Items.IRON_BLOCK);
            var compact = PatternDetailsHelper.decodePattern(PatternDetailsHelper.encodeProcessingPattern(
                    List.of(new GenericStack(iron, 9)), List.of(new GenericStack(block, 1))), level);
            var provider = new ICraftingProvider() {
                @Override public List<IPatternDetails> getAvailablePatterns() { return List.of(recipe, compact); }
                @Override public boolean isBusy() { return false; }
                @Override public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs) {
                    throw new AssertionError("simulation submitted a pattern");
                }
            };
            test.assertTrue(storage.getInventory().insert(raw, 64, Actionable.MODULATE, action) == 64, "missing raw iron");
            test.assertTrue(storage.getInventory().insert(iron, 18, Actionable.MODULATE, action) == 18, "missing ME ingots");
            storage.invalidateCache();
            test.assertTrue(storage.getCachedInventory().get(remote) == 23, "bridge did not expose 23 remote iron");
            crafting.addGlobalCraftingProvider(provider);
            var patterns = crafting.getCraftingFor(iron);
            test.assertTrue(patterns.size() == 2 && patterns.iterator().next() == virtual, "expected bridge priority first");

            record Order(AEItemKey output, int count, int crafted, int shipped, String change, CalculationStrategy strategy) {
                Order(AEItemKey output, int count, int crafted, int shipped, String change) {
                    this(output, count, crafted, shipped, change, CalculationStrategy.REPORT_MISSING_ITEMS);
                }
            }
            var orders = BASELINE ? List.of(new Order(iron, 64, 41, 23, ""), new Order(iron, 23, 0, 23, "")) : List.of(
                    new Order(iron, 64, 64, 0, ""),          // default on
                    new Order(iron, 16, 0, 16, ""),          // surplus
                    new Order(iron, 23, 0, 23, ""),          // exact match
                    new Order(iron, 80, 64, 16, ""),         // material shortage
                    new Order(iron, 100, 64, 23, "", CalculationStrategy.CRAFT_LESS),
                    new Order(block, 4, 0, 18, ""),          // 36 minus 18 already in ME
                    new Order(block, 8, 54, 0, ""),          // 72 minus 18 already in ME
                    new Order(iron, 64, 41, 23, " false"),   // original priority
                    new Order(iron, 64, 64, 0, " true"),
                    new Order(iron, 23, 0, 23, ""));         // only the virtual pattern remains
            class Plans {
                int next;
                void start() {
                    var order = orders.get(next);
                    try {
                        test.assertTrue(commands.execute(toggle + order.change(), source.withPermission(2)) == 1,
                                "permission level 2 could not query or change crafting preference");
                        if (!order.change().isEmpty()) {
                            var config = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("create_cir_addition.toml");
                            test.assertTrue(java.nio.file.Files.readAllLines(config).contains(
                                    "stockBridgePreferCrafting =" + order.change()), "toggle not persisted");
                        }
                    } catch (java.io.IOException | com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                        throw new AssertionError(e);
                    }
                    if (next == orders.size() - 1) crafting.removeGlobalCraftingProvider(provider);
                    var future = crafting.beginCraftingCalculation(level, requester, order.output(), order.count(),
                            order.strategy());
                    awaitPlan(future, order);
                }
                void awaitPlan(java.util.concurrent.Future<ICraftingPlan> future, Order order) {
                    if (!future.isDone()) {
                        test.runAfterDelay(1, () -> awaitPlan(future, order));
                        return;
                    }
                    ICraftingPlan plan;
                    try {
                        plan = future.get();
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                    var crafted = plan.patternTimes().getOrDefault(recipe, 0L);
                    var shipped = plan.patternTimes().getOrDefault(virtual, 0L);
                    System.out.println("STOCK-BRIDGE craft-first " + order + " got " + crafted + "/" + shipped);
                    long expected = order.output().equals(block) ? order.count() : order.crafted() + order.shipped();
                    test.assertTrue(!plan.simulation() && plan.finalOutput().amount() == expected
                            && plan.usedItems().get(iron) == (order.output().equals(block) ? 18 : 0)
                            && crafted == order.crafted() && shipped == order.shipped()
                            && plan.usedItems().get(raw) == crafted && plan.usedItems().get(remote) == shipped,
                            "wrong plan for " + order + " got " + crafted + "/" + shipped);
                    if (++next < orders.size()) {
                        start();
                    } else {
                        test.assertTrue(rig.pending() == 0 && rig.barrel.getItem(0).getCount() == 23
                                && storage.getCachedInventory().get(raw) == 64 && storage.getCachedInventory().get(iron) == 18,
                                "planning modified real inventories");
                        test.succeed();
                    }
                }
            }
            new Plans().start();
        });
    }

    @GameTest(template = "hopper_counter", batch = "stock_bridge_routes", timeoutTicks = 110)
    public static void nearbyOrNative(GameTestHelper test) {
        if (BASELINE || !net.neoforged.fml.ModList.get().isLoaded("create_cir_addition")) { test.succeed(); return; }
        Rig rig = setup(test, 64);
        var level = test.getLevel();
        var local = rig.packager.getBlockPos().above();
        var stock = (PackagerLinkBlockEntity) level.getBlockEntity(local);
        // Count attempts rather than requiring extra loaded chunks for a second live grid.
        class Probe extends AEStockBridgeBlockEntity {
            int calls;
            Probe() { super(rig.bridge.getType(), local.east(80), rig.bridge.getBlockState()); }
            @Override public Pair<PackagerBlockEntity, PackagingRequest> processRequest(ItemStack stack, int count,
                    String address, int index, MutableBoolean last, int id, PackageOrderWithCrafts context) {
                calls++;
                return null;
            }
        }
        var probe = new Probe();
        probe.setLevel(level);
        var req = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:redstone_requester"));
        test.runAtTickTime(43, () -> {
            var server = level.getServer();
            var dispatcher = server.getCommands().getDispatcher();
            var source = server.createCommandSourceStack();
            String toggle = "cir stockBridgePreferNearby";
            try {
                test.assertTrue(dispatcher.execute(toggle, source) == 1, "missing /cir query");
                test.assertTrue(dispatcher.parse(toggle + " true", source.withPermission(3))
                        .getReader().canRead(), "permission level 3 could change routing");
                var network = java.util.UUID.randomUUID();
                probe.behaviour.freqId = network;
                stock.behaviour.freqId = network;
                LogisticallyLinkedBehaviour.keepAlive(probe.behaviour);
                LogisticallyLinkedBehaviour.keepAlive(stock.behaviour);
                int[][] offsets = {{0,0},{0,0},{1,0},{0,-1},{-1,0},{0,1},{1,1},{0,2},{0,0},{0,0}};
                for (int i = 0; i < offsets.length; i++) {
                    if (i == 0 || i == 9) {
                        test.assertTrue(dispatcher.execute(toggle + " false", source) == 1, "could not disable");
                    } else if (i == 1) {
                        test.assertTrue(dispatcher.execute(toggle + " true", source) == 1, "could not enable");
                    }
                    stock.behaviour.redstonePower = i == 8 ? 5 : 0;
                    var requester = (RedstoneRequesterBlockEntity) ((net.minecraft.world.level.block.EntityBlock) req)
                            .newBlockEntity(local.offset(offsets[i][0] * 16, 0, offsets[i][1] * 16), req.defaultBlockState());
                    requester.setLevel(level);
                    requester.behaviour.freqId = network;
                    probe.calls = 0;
                    rig.packager.heldBox = ItemStack.EMPTY;
                    rig.packager.queuedExitingPackages.clear();
                    requester.broadcastPackageRequest(LogisticallyLinkedBehaviour.RequestType.RESTOCK,
                            PackageOrderWithCrafts.simple(List.of(new BigItemStack(IRON.copy(), 1))), null, "AE");
                    int expected = i >= 1 && i <= 5 ? 0 : 1;
                    test.assertTrue(probe.calls == expected && rig.barrel.getItem(0).getCount() == 63 - i,
                            "wrong ME fallback at case " + i + ", probes " + probe.calls);
                }
                test.succeed();
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
                throw new AssertionError(ex);
            } finally {
                server.getCommands().performPrefixedCommand(source, toggle + " false");
            }
        });
    }

    @GameTest(template = "hopper_counter", batch = "stock_bridge_idle", timeoutTicks = 160)
    public static void sleepAndWake(GameTestHelper test) {
        if (BASELINE || !net.neoforged.fml.ModList.get().isLoaded("create_cir_addition")) { test.succeed(); return; }
        var rig = setup(test, 0);
        var vault = rig.packager.getBlockPos().west();
        test.getLevel().setBlockAndUpdate(vault, BuiltInRegistries.BLOCK
                .get(ResourceLocation.parse("create:item_vault")).defaultBlockState());
        var input = rig.bridge.getInv();
        test.assertTrue(input.isInsertEmpty() && input.isInsertEmpty(), "nonempty input");
        input.insertItem(0, IRON.copy(), true);
        test.assertTrue(input.isInsertEmpty(), "simulation woke input");
        input.insertItem(0, IRON.copy(), false);
        test.assertTrue(!input.isInsertEmpty(), "insert failed to wake");
        input.insertW.extractItem(0, 1, false);
        test.assertTrue(input.isInsertEmpty(), "drain did not return to idle");
        var summary = new InventorySummary[1];
        test.runAtTickTime(23, () -> {
            var target = rig.packager.targetInventory.getInventory();
            test.assertTrue(target instanceof VersionedInventoryWrapper, "vault did not expose a versioned inventory");
            ((VersionedInventoryWrapper) target).setStackInSlot(0, IRON.copyWithCount(9));
        });
        test.runAtTickTime(66, () -> {
            summary[0] = (InventorySummary) field(rig.bridge, "items");
            test.assertTrue(summary[0].getCountOf(IRON) == 9, "versioned inventory not visible");
        });
        test.runAtTickTime(90, () -> {
            test.assertTrue(field(rig.bridge, "items") == summary[0], "rebuilt idle summary");
            ((VersionedInventoryWrapper) rig.packager.targetInventory.getInventory()).setStackInSlot(0, IRON.copyWithCount(18));
        });
        test.runAtTickTime(112, () -> {
            test.assertTrue(((InventorySummary) field(rig.bridge, "items")).getCountOf(IRON) == 18, "missed refill");
            rig.push(8);
        });
        test.runAtTickTime(146, () -> {
            test.assertTrue(rig.pending() == 0 && rig.parcels().equals(List.of(8)), "missed request after sleep");
            test.succeed();
        });
    }

    @GameTest(template = "hopper_counter", batch = "create_transport")
    public static void funnelSlotPriority(GameTestHelper test) {
        class Slots extends ItemStackHandler {
            int reads;
            Slots() { super(256); }
            @Override public ItemStack getStackInSlot(int slot) {
                reads++;
                return super.getStackInSlot(slot);
            }
        }
        var slots = new Slots();
        var inv = new VersionedInventoryWrapper(slots);
        inv.setStackInSlot(200, IRON.copyWithCount(12));
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:andesite_funnel"));
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var funnel = (FunnelBlockEntity) level.getBlockEntity(pos);
        var extractor = new InvManipulationBehaviour(funnel, (world, p, state) -> null);
        try {
            var target = InvManipulationBehaviour.class.getSuperclass().getDeclaredField("targetCapability");
            target.setAccessible(true);
            target.set(extractor, inv);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        slots.reads = 0;
        test.assertTrue(extractor.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT), "first extraction");
        int first = slots.reads;
        slots.reads = 0;
        test.assertTrue(extractor.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT), "second extraction");
        System.out.println("CIR funnel reads first=" + first + " repeat=" + slots.reads);
        boolean optimized = !BASELINE && net.neoforged.fml.ModList.get().isLoaded("create_cir_addition");
        test.assertTrue(!optimized || first >= 201 && slots.reads == 1, "rescanned empty slots");
        var secondPos = pos.east();
        level.setBlockAndUpdate(secondPos, block.defaultBlockState());
        var second = (FunnelBlockEntity) level.getBlockEntity(secondPos);
        var other = new InvManipulationBehaviour(second, (world, p, state) -> null);
        try {
            var target = InvManipulationBehaviour.class.getSuperclass().getDeclaredField("targetCapability");
            target.setAccessible(true);
            target.set(other, inv);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        slots.reads = 0;
        other.simulate();
        test.assertTrue(other.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT)
                && (!optimized || slots.reads == 1), "second funnel did not reuse the prefix");
        second.markVirtual();
        slots.reads = 0;
        other.simulate();
        test.assertTrue(other.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT)
                && slots.reads >= 201, "virtual funnel reused fixed inventory hints");
        inv.setStackInSlot(2, new ItemStack(Items.GOLD_INGOT, 2));
        test.assertTrue(extractor.extract(ExtractionCountMode.UPTO, 1, it -> it.is(Items.IRON_INGOT))
                .is(Items.IRON_INGOT), "filter changed");
        test.assertTrue(extractor.extract(ExtractionCountMode.UPTO, 1).is(Items.GOLD_INGOT), "earlier slot skipped");
        inv.setStackInSlot(2, ItemStack.EMPTY);
        inv.setStackInSlot(202, IRON.copyWithCount(10));
        test.assertTrue(extractor.extract(ExtractionCountMode.EXACTLY, 20).isEmpty()
                && slots.getStackInSlot(200).getCount() == 9, "strict request partially drained");
        test.assertTrue(extractor.extract(ExtractionCountMode.EXACTLY, 19).getCount() == 19
                && slots.getStackInSlot(202).isEmpty(), "strict request did not cross slots");
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "create_transport")
    public static void beltWakeAndReverse(GameTestHelper test) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:belt"));
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var belt = (BeltBlockEntity) ((EntityBlock) block).newBlockEntity(pos, block.defaultBlockState());
        belt.setLevel(test.getLevel());
        belt.beltLength = 8;
        var transport = new BeltInventory(belt);
        belt.setSpeed(32);
        transport.tick();
        var item = new TransportedItemStack(IRON.copyWithCount(5));
        item.beltPosition = 3.5f;
        transport.addItem(item);
        transport.tick();
        float moved = item.beltPosition;
        test.assertTrue(moved != 3.5f && transport.getTransportedItems().size() == 1, "first insertion lost");
        belt.setSpeed(-32);
        transport.tick();
        test.assertTrue(Math.abs(item.beltPosition - 3.5f) < .001f && item.stack.getCount() == 5,
                "reverse failed or changed count");
        test.succeed();
    }

    private static InvManipulationBehaviour attach(GameTestHelper test, BlockPos vault, Direction side, boolean output) {
        var level = test.getLevel();
        var funnel = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:andesite_funnel")).defaultBlockState()
                .setValue(BlockStateProperties.FACING, side).setValue(FunnelBlock.EXTRACTING, output);
        var pos = vault.relative(side);
        level.setBlockAndUpdate(pos, funnel);
        var inv = ((FunnelBlockEntity) level.getBlockEntity(pos)).getBehaviour(InvManipulationBehaviour.TYPE);
        inv.findNewCapability();
        return inv;
    }

    @GameTest(template = "hopper_counter", batch = "create_transport")
    public static void simultaneousVaultIO(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(2, 2, 2));
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:item_vault")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var vault = (ItemVaultBlockEntity) level.getBlockEntity(pos);
        var a = attach(test, pos, Direction.EAST, true);
        var source = (VersionedInventoryWrapper) a.getInventory();
        int last = source.getSlots() - 1;
        source.setStackInSlot(last, IRON.copyWithCount(64));
        test.assertTrue(a.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT), "first output");
        var b = attach(test, pos, Direction.WEST, true);
        var c = attach(test, pos, Direction.NORTH, false);
        var d = attach(test, pos, Direction.SOUTH, false);
        test.assertTrue(b.getInventory() == source && c.getInventory() == source && d.getInventory() == source,
                "four funnels did not bind to one vault");
        test.assertTrue(b.extract(ExtractionCountMode.UPTO, 2).getCount() == 2, "new output missed source");
        test.assertTrue(c.insert(new ItemStack(Items.GOLD_INGOT, 4)).isEmpty()
                && d.insert(new ItemStack(Items.COPPER_INGOT, 6)).isEmpty(), "parallel inputs");
        test.assertTrue(a.extract(ExtractionCountMode.EXACTLY, 4).is(Items.GOLD_INGOT)
                && b.extract(ExtractionCountMode.EXACTLY, 6).is(Items.COPPER_INGOT), "input ordering");
        test.assertTrue(a.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT), "resume output");
        // This write deliberately bypasses VersionedInventoryWrapper.
        vault.getInventoryOfBlock().setStackInSlot(0, new ItemStack(Items.DIAMOND));
        test.assertTrue(b.extract(ExtractionCountMode.UPTO, 1).is(Items.DIAMOND), "missed raw slot write");
        level.setBlockAndUpdate(pos.west(), Blocks.AIR.defaultBlockState());
        test.assertTrue(a.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT), "surviving output stalled");
        var replacement = attach(test, pos, Direction.WEST, true);
        for (int i = 0; i < 20; i++) {
            test.assertTrue(c.insert(new ItemStack(Items.GOLD_INGOT)).isEmpty(), "insert failed");
            test.assertTrue(replacement.extract(ExtractionCountMode.UPTO, 1).is(Items.GOLD_INGOT), "stale slot");
            test.assertTrue(d.insert(new ItemStack(Items.COPPER_INGOT)).isEmpty(), "second input failed");
            test.assertTrue(a.extract(ExtractionCountMode.UPTO, 1).is(Items.COPPER_INGOT), "second output stale");
        }
        test.assertTrue(source.getStackInSlot(last).getCount() == 59, "iron lost in alternating IO");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        a.onNeighborChanged(pos);
        a.tick();
        test.assertTrue(a.extract(ExtractionCountMode.UPTO, 1).isEmpty(), "removed vault still supplied items");
        level.setBlockAndUpdate(pos, state);
        var rebound = attach(test, pos, Direction.EAST, true);
        var fresh = (VersionedInventoryWrapper) rebound.getInventory();
        test.assertTrue(fresh != source, "old inventory after rebuild");
        fresh.setStackInSlot(0, new ItemStack(Items.REDSTONE, 9));
        test.assertTrue(rebound.extract(ExtractionCountMode.EXACTLY, 9).is(Items.REDSTONE)
                && rebound.extract(ExtractionCountMode.UPTO, 1).isEmpty(), "stale output after rebuild");
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "create_transport")
    public static void mountedFunnelNative(GameTestHelper test) {
        class Slots extends ItemStackHandler {
            int reads;
            Slots() { super(64); }
            @Override public ItemStack getStackInSlot(int slot) {
                reads++;
                return super.getStackInSlot(slot);
            }
        }
        var slots = new Slots();
        slots.setStackInSlot(49, IRON.copyWithCount(3));
        var vehicle = new MountedContraption();
        vehicle.getStorage().initialize();
        vehicle.getStorage().attachExternal(new VersionedInventoryWrapper(slots));
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:andesite_funnel")).defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN).setValue(FunnelBlock.EXTRACTING, true);
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var info = new StructureBlockInfo(BlockPos.ZERO, state, new CompoundTag());
        var context = new MovementContext(level, info, vehicle);
        context.position = Vec3.atCenterOf(pos);
        for (int i = 0; i < 2; i++) {
            slots.reads = 0;
            FunnelMovementBehaviour.andesite().visitNewPosition(context, pos);
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
            test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1
                    && slots.reads >= 50, "mounted funnel did not use native extraction");
            drops.getFirst().discard();
        }
        test.assertTrue(slots.getStackInSlot(49).getCount() == 1, "mounted inventory count");
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "vault_resize", timeoutTicks = 205)
    public static void splitAndRebuildVault(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(2, 2, 1));
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:item_vault")).defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(pos, state);
        level.setBlockAndUpdate(pos.south(), state);
        var vault = (ItemVaultBlockEntity) level.getBlockEntity(pos);
        int unit = vault.getInventoryOfBlock().getSlots();
        // Manual extractions keep the actor deterministic while the real vault and funnel tick.
        var io = attach(test, pos, Direction.EAST, false);
        test.runAtTickTime(16, () -> {
            io.findNewCapability();
            var pair = (VersionedInventoryWrapper) io.getInventory();
            test.assertTrue(pair.getSlots() == unit * 2, "two vault blocks did not join");
            pair.setStackInSlot(unit + 1, IRON.copyWithCount(5));
            test.assertTrue(io.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT), "second member hidden");
            vault.getInventoryOfBlock().setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
            test.assertTrue(io.extract(ExtractionCountMode.UPTO, 1).is(Items.GOLD_INGOT), "controller update missed");
            test.assertTrue(io.extract(ExtractionCountMode.UPTO, 1).is(Items.IRON_INGOT), "second member stalled");
            level.setBlockAndUpdate(pos.south(), Blocks.AIR.defaultBlockState());
            vault.getInventoryOfBlock().setStackInSlot(0, new ItemStack(Items.DIAMOND));
            test.assertTrue(io.extract(ExtractionCountMode.UPTO, 1).is(Items.DIAMOND), "stale prefix after split");
        });
        test.runAtTickTime(88, () -> {
            test.assertTrue(io.getInventory().getSlots() == unit && io.extract(ExtractionCountMode.UPTO, 1).isEmpty(),
                    "still exposed a disconnected member after rebind");
            level.setBlockAndUpdate(pos.south(), state);
        });
        test.runAtTickTime(163, () -> {
            var rebuilt = (VersionedInventoryWrapper) io.getInventory();
            test.assertTrue(rebuilt.getSlots() == 2 * unit, "reassembled vault not visible");
            rebuilt.setStackInSlot(unit, IRON.copyWithCount(3));
            test.assertTrue(io.extract(ExtractionCountMode.EXACTLY, 3).getCount() == 3
                    && io.extract(ExtractionCountMode.UPTO, 1).isEmpty(), "wrong post-rebuild quantity");
            test.succeed();
        });
    }
}
