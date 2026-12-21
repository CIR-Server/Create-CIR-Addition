package stockbridge_test;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.cells.BasicCellInventory;
import appeng.me.storage.DriveWatcher;
import cn.dancingsnow.neoecoae.grid.storage.listing.NetworkInventoryCache;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.Consumer;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public class BasicCellListingGameTests {
    @GameTest(template = "hopper_counter")
    public static void basicCellListingFollowsLiveContents(GameTestHelper test) {
        if (!Boolean.getBoolean("stockbridge.baseline") && !Boolean.getBoolean("stockbridge.beforePullFix")
                && ModList.get().isLoaded("create_cir_addition") && ModList.get().isLoaded("neoecoae")) {
            new Eco().run(test);
        }
        test.succeed();
    }

    // Keep every NeoEcoAE reference out of the outer test class so the
    // existing stock bridge suite can still launch without the optional mod.
    private static final class Eco implements NetworkInventoryCache.Mounts {
        private final NetworkInventoryCache cache = new NetworkInventoryCache();
        private final KeyCounter published = new KeyCounter();
        private final Object2LongOpenHashMap<AEKey> amounts = new Object2LongOpenHashMap<>();
        private DriveWatcher mounted;
        private long generation;
        private int listings;
        private long notified = Long.MIN_VALUE;

        @Override public long neoecoae$mountGeneration() {
            return generation;
        }

        @Override public boolean neoecoae$withMounts(Consumer<List<MEStorage>> visitor) {
            visitor.accept(List.of(mounted));
            return true;
        }

        private long version() {
            return ((StorageListingVersion) mounted).neoecoae$listingVersion();
        }

        private void check(GameTestHelper test, AEKey key, long expected) {
            boolean ok = cache.refresh(this, published, amounts, (k, count) -> {}, (inventory, out) -> {
                listings++;
                inventory.getAvailableStacks(out);
            });
            test.assertTrue(ok && published.get(key) == expected && amounts.getLong(key) == expected,
                    "Stale listing for " + key + ", expected " + expected + ", got " + published.get(key));
        }

        private void run(GameTestHelper test) {
            var disk = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:item_storage_cell_1k")));
            var cell = BasicCellInventory.createInventory(disk, () -> notified = version());
            mounted = new DriveWatcher(cell, () -> {});
            var iron = AEItemKey.of(Items.IRON_INGOT);
            var gold = AEItemKey.of(Items.GOLD_INGOT);
            var source = IActionSource.empty();

            long before = version();
            test.assertTrue(before != Long.MIN_VALUE, "Unfiltered drive did not expose a version");
            for (int i = 0; i < 20; i++) check(test, iron, 0);
            mounted.insert(iron, 64, Actionable.SIMULATE, source);
            check(test, iron, 0);
            test.assertTrue(listings == 1 && version() == before, "Idle or simulated writes enumerated the cell");

            mounted.insert(iron, 64, Actionable.MODULATE, source);
            test.assertTrue(notified != before && notified == version(), "Host notified before invalidation");
            check(test, iron, 64);
            mounted.extract(iron, 16, Actionable.SIMULATE, source);
            check(test, iron, 64);
            mounted.extract(iron, 16, Actionable.MODULATE, source);
            check(test, iron, 48);
            cell.persist();
            check(test, iron, 48);
            test.assertTrue(listings == 3, "Unexpected rescan after simulation or persistence");
            var saved = disk.copy();

            // Same total amount and type count, but keys changed since the last refresh.
            mounted.extract(iron, 48, Actionable.MODULATE, source);
            mounted.insert(gold, 48, Actionable.MODULATE, source);
            check(test, iron, 0);
            check(test, gold, 48);
            mounted.extract(gold, 48, Actionable.MODULATE, source);
            check(test, gold, 0);

            mounted = new DriveWatcher(BasicCellInventory.createInventory(saved, null), () -> {});
            generation++;
            check(test, iron, 48);
            check(test, gold, 0);
            test.assertTrue(listings == 6, "Cell replacement or emptiness misreported");
        }
    }
}
