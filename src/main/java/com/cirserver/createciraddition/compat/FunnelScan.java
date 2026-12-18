package com.cirserver.createciraddition.compat;

import com.simibubi.create.foundation.blockEntity.behaviour.inventory.VersionedInventoryWrapper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * A cursor for Create's own ItemHelper.extract, never a second extraction algorithm.
 * Only slots observed to be EMPTY may be skipped. A filtered or refused stack is
 * still a candidate on the next attempt. Nothing holds the inventory between calls.
 */
public final class FunnelScan {
    public interface Fixed {
        boolean cir$fixedFunnel();
    }

    public interface Owner {
        FunnelScan cir$scan(boolean create);
    }

    public interface Wrapped {
        IItemHandler cir$inventory();
    }

    public interface Vault {
        void cir$dirtyFunnelScan();
    }

    private long edits;
    private int version;
    private int first;

    public static VersionedInventoryWrapper source(IItemHandler inventory) {
        IItemHandler backing = inventory instanceof Wrapped wrapped ? wrapped.cir$inventory() : inventory;
        if (backing == null || backing.getClass() != VersionedInventoryWrapper.class
                || backing.getSlots() != inventory.getSlots()) return null;
        return (VersionedInventoryWrapper) backing;
    }

    // Also covers changes made directly to the vault's per-block ItemStackHandler.
    public void dirty() {
        edits++;
        first = 0;
    }

    public View begin(IItemHandler inventory, VersionedInventoryWrapper source) {
        if (version != source.getVersion() || first >= source.getSlots()) first = 0;
        return new View(inventory, source, first, edits);
    }

    public void finish(View view) {
        var source = view.source;
        version = source.getVersion();
        // No callback, or exactly one vault notification per own extraction.
        // A reentrant insert, a raw vault edit or a rebuilt handler invalidates the hint.
        long changes = edits - view.before;
        first = version == view.expected && (changes == 0 || changes == view.extracted)
                && (!(view.inventory instanceof Wrapped wrapped) || wrapped.cir$inventory() == source)
                ? view.emptyPrefix : 0;
    }

    public static final class View implements IItemHandler {
        private final IItemHandler inventory;
        private final VersionedInventoryWrapper source;
        private final int offset;
        private int emptyPrefix;
        private int expected;
        private final long before;
        private int extracted;

        private View(IItemHandler inventory, VersionedInventoryWrapper source, int offset, long before) {
            this.before = before;
            this.inventory = inventory;
            this.source = source;
            this.offset = emptyPrefix = offset;
            expected = source.getVersion();
        }

        @Override public int getSlots() { return inventory.getSlots() - offset; }

        @Override
        public ItemStack getStackInSlot(int slot) {
            int index = slot + offset;
            var stack = inventory.getStackInSlot(index);
            if (index == emptyPrefix && stack.isEmpty()) emptyPrefix++;
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack stack = inventory.extractItem(slot + offset, amount, simulate);
            if (!simulate && !stack.isEmpty()) {
                expected++;
                extracted++;
            }
            return stack;
        }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return inventory.insertItem(slot + offset, stack, simulate);
        }
        @Override public int getSlotLimit(int slot) { return inventory.getSlotLimit(slot + offset); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return inventory.isItemValid(slot + offset, stack); }
    }
}
