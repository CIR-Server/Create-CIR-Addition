package com.cirserver.createciraddition.compat;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import com.simibubi.create.content.logistics.box.PackageItem;
import net.minecraft.network.chat.Component;

/** One powered extraction, with no state shared between requests or pulses. */
public record StockBridgeParcel(MEStorage source, int stackSize) implements MEStorage {
    public static final boolean TRACE = Boolean.getBoolean("cir.traceStockBridge");

    @Override public Component getDescription() {
        return source.getDescription();
    }

    @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource who) {
        long pulled = source.extract(key, amount, mode, who);
        // AE2 already simulated availability and paid for at most 'amount'. A storage
        // bus may commit one stack even when the simulation covered the entire box.
        if (mode != Actionable.MODULATE || pulled != stackSize || pulled >= amount) return pulled;
        int calls = 1;
        while (calls < PackageItem.SLOTS && pulled < amount) {
            long part = Math.min(amount - pulled, stackSize);
            long received = source.extract(key, part, mode, who);
            pulled += received;
            calls++;
            if (received != part) break;
        }
        if (TRACE) {
            com.mojang.logging.LogUtils.getLogger().info(
                "[CIR] Stock Bridge {} requested {}, extracted {} in {} calls for this parcel",
                key, amount, pulled, calls);
        }
        return pulled;
    }
}
