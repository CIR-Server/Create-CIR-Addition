package com.cirserver.createciraddition.quantum;

import com.cirserver.createciraddition.home.HomeData;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Per-save state. Never infer permission to enforce from a global config or a spawn point. */
final class QuantumProtocol extends SavedData {
    static final int INTERVAL = 10 * 60 * 20;
    static final int DURATION = 12 * INTERVAL;
    private static final String NAME = "create_cir_addition_quantum_protocol";

    UUID worldId;
    final Set<String> dimensions = new HashSet<>();
    QuantumLimiterSwitch.Phase phase = QuantumLimiterSwitch.Phase.OFF;
    boolean needsMigration;
    int remaining;
    BlockPos announcedHome;
    int announcedRadius;

    static QuantumProtocol get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(QuantumProtocol::new, QuantumProtocol::load), NAME);
    }

    void transition(QuantumLimiterSwitch.Phase next) {
        phase = next;
        remaining = 0;
        announcedHome = null;
        needsMigration = false;
        setDirty();
    }

    void warn(HomeData home, int radius) {
        transition(QuantumLimiterSwitch.Phase.WARNING);
        announcedHome = home.getHome();
        announcedRadius = radius;
        remaining = DURATION;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (worldId != null) tag.putUUID("WorldId", worldId);
        ListTag ids = new ListTag();
        dimensions.forEach(id -> ids.add(StringTag.valueOf(id)));
        tag.put("Dimensions", ids);
        tag.putString("Phase", phase.name());
        tag.putBoolean("NeedsMigration", needsMigration);
        tag.putInt("RemainingTicks", remaining);
        if (announcedHome != null) tag.putLong("AnnouncedHome", announcedHome.asLong());
        tag.putInt("AnnouncedRadius", announcedRadius);
        return tag;
    }

    static QuantumProtocol load(CompoundTag tag, HolderLookup.Provider registries) {
        QuantumProtocol state = new QuantumProtocol();
        if (tag.hasUUID("WorldId")) state.worldId = tag.getUUID("WorldId");
        for (Tag id : tag.getList("Dimensions", Tag.TAG_STRING)) state.dimensions.add(id.getAsString());
        state.needsMigration = tag.getBoolean("NeedsMigration");
        try {
            state.phase = QuantumLimiterSwitch.Phase.valueOf(tag.getString("Phase"));
        } catch (IllegalArgumentException unknown) {
            state.needsMigration = true;
        }
        if (state.phase == QuantumLimiterSwitch.Phase.WARNING) {
            int ticks = tag.getInt("RemainingTicks");
            if (!tag.contains("RemainingTicks", Tag.TAG_INT) || ticks < 0 || ticks > DURATION
                    || !tag.contains("AnnouncedHome", Tag.TAG_LONG)) {
                state.transition(QuantumLimiterSwitch.Phase.REGISTERING);
            } else {
                state.remaining = ticks;
                state.announcedHome = BlockPos.of(tag.getLong("AnnouncedHome"));
                state.announcedRadius = tag.getInt("AnnouncedRadius");
            }
        }
        return state;
    }
}
