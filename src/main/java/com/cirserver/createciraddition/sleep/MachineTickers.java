package com.cirserver.createciraddition.sleep;

import com.cirserver.createciraddition.mixin.sleep.TickerAccess;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** An all-or-nothing replacement of local, already registered ticker delegates. */
public final class MachineTickers {
    // Preserve vanilla's position/removal checks. Never change the world's ticker list while iterating it.
    private record Parked(TickerAccess slot, TickingBlockEntity original) implements TickingBlockEntity {
        @Override public void tick() {}
        @Override public boolean isRemoved() { return original.isRemoved(); }
        @Override public BlockPos getPos() { return original.getPos(); }
        @Override public String getType() { return original.getType(); }
        void restore() {
            if (slot.cir$current() == this) slot.cir$bind(original);
        }
    }

    private final Parked[] slots;

    private MachineTickers(Parked[] entries) {
        this.slots = entries;
        for (Parked entry : entries) entry.slot().cir$bind(entry);
    }

    public static MachineTickers park(LevelChunk chunk, List<BlockPos> positions) {
        if (!(chunk instanceof MachineSleep.Chunk owner) || positions.isEmpty()) return null;
        var entries = new Parked[positions.size()];
        for (int i = 0; i < entries.length; i++) {
            var pos = positions.get(i);
            if (!(owner.cir$ticker(pos) instanceof TickerAccess slot)) return null;
            var current = slot.cir$current();
            if (current == null || current instanceof Parked || current.isRemoved() || !pos.equals(current.getPos()))
                return null;
            entries[i] = new Parked(slot, current);
        }
        return new MachineTickers(entries);
    }

    public void restore() {
        for (Parked idle : slots) idle.restore();
    }
}
