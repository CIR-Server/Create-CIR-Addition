package com.cirserver.createciraddition.quantum;

import com.cirserver.createciraddition.CreateCIRAddition;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Each dimension has a registry bound to the same independent world identity. */
public class QuantumBridgeData extends SavedData {

    private static final String DATA_NAME = "create_cir_addition_quantum_bridges";

    private UUID worldId;
    /** 已登记的桥中心坐标 */
    private final Set<BlockPos> bridges = new LinkedHashSet<>();

    public static QuantumBridgeData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
            new SavedData.Factory<>(QuantumBridgeData::new, QuantumBridgeData::load),
            DATA_NAME
        );
    }

    /** Return true only if this dimension had an intact registry for the same world.
     * Only startup binds the table. Reads, scans and toggling enforcement never reset it. */
    public static boolean bind(ServerLevel level, UUID worldId) {
        Objects.requireNonNull(worldId, "worldId");
        QuantumBridgeData data = get(level);
        if (worldId.equals(data.worldId)) return true;
        data.bridges.clear();
        data.worldId = worldId;
        data.setDirty();
        return false;
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    /** 统计某点在水平半径内的已登记桥数量 */
    public int countWithin(BlockPos center, int radius) {
        long r2 = (long) radius * radius;
        int n = 0;
        for (BlockPos p : bridges) {
            long dx = (long) p.getX() - center.getX();
            long dz = (long) p.getZ() - center.getZ();
            if (dx * dx + dz * dz <= r2) {
                n++;
            }
        }
        return n;
    }

    public int size() {
        return bridges.size();
    }

    /** A registered center survives unload and AE2 cluster recalculation. */
    public boolean contains(BlockPos center) {
        return bridges.contains(center.immutable());
    }

    // ------------------------------------------------------------------
    // 修改
    // ------------------------------------------------------------------

    /** 登记一座桥（去重） */
    public void add(BlockPos center) {
        if (bridges.add(center.immutable())) {
            setDirty();
        }
    }

    /** 注销一座桥 */
    public void remove(BlockPos center) {
        if (bridges.remove(center.immutable())) {
            setDirty();
        }
    }

    /** 清理已经不存在了的记录。 */
    public int purgeStale(ServerLevel level) {
        int removed = 0;
        Iterator<BlockPos> it = bridges.iterator();
        while (it.hasNext()) {
            BlockPos p = it.next();
            if (QuantumGuard.confirmedGone(level, p)) {
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            setDirty();
        }
        return removed;
    }

    /** 只读副本，调试用 */
    public List<BlockPos> snapshot() {
        return new ArrayList<>(bridges);
    }

    // ------------------------------------------------------------------
    // 序列化
    // ------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (worldId != null) tag.putUUID("WorldId", worldId);
        ListTag list = new ListTag();
        for (BlockPos p : bridges) {
            CompoundTag one = new CompoundTag();
            one.putInt("x", p.getX());
            one.putInt("y", p.getY());
            one.putInt("z", p.getZ());
            list.add(one);
        }
        tag.put("Bridges", list);
        return tag;
    }

    public static QuantumBridgeData load(CompoundTag tag, HolderLookup.Provider registries) {
        QuantumBridgeData data = new QuantumBridgeData();
        // A missing/corrupt table must force a new registration pass even if the
        // surrounding save still has a valid world identifier and an active limiter.
        if (!(tag.get("Bridges") instanceof ListTag list)) return data;
        for (Tag entry : list) {
            if (!(entry instanceof CompoundTag one) || !one.contains("x", Tag.TAG_INT)
                    || !one.contains("y", Tag.TAG_INT) || !one.contains("z", Tag.TAG_INT)) {
                CreateCIRAddition.LOGGER.warn("Invalid quantum ring registry. Registration is required.");
                return new QuantumBridgeData();
            }
            data.bridges.add(new BlockPos(one.getInt("x"), one.getInt("y"), one.getInt("z")));
        }
        if (tag.hasUUID("WorldId")) data.worldId = tag.getUUID("WorldId");
        return data;
    }
}
