package com.cirserver.createciraddition.sleep;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.compat.SableAnchorGuard;
import com.cirserver.createciraddition.network.MachineSleepPayload;
import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltSlope;
import com.simibubi.create.content.kinetics.gearbox.GearboxBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.SimpleKineticBlockEntity;
import com.simibubi.create.content.kinetics.transmission.ClutchBlockEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-thread only. Capture the live graph before Create removes its source links.
 * A zero speed by itself is never sufficient evidence. Nothing is serialized.
 */
@EventBusSubscriber(modid = CreateCIRAddition.MOD_ID)
public final class MachineSleep {
    public static final int QUIET_TICKS = 1200;
    public static final int MAX_MEMBERS = 256;
    private static final int MAX_BLOCK_ENTITIES = 512;
    private static final LinkedHashSet<MachineSleep> pending = new LinkedHashSet<>();
    private static final Set<MachineSleep> active = new HashSet<>();

    public interface Chunk {
        MachineSleep cir$machine();
        void cir$machine(MachineSleep machine);
        Object cir$ticker(BlockPos position);
        boolean cir$quietEdge(int now);
    }
    public interface Member {
        MachineSleep cir$owner();
        void cir$owner(MachineSleep owner);
        boolean cir$hidden();
        void cir$hidden(boolean hide);
    }
    public interface BeltBuffer { boolean cir$empty(); }

    // ItemStackHandler reports committed writes only. Simulation must not reset the clock.
    public static final class MillSlots extends ItemStackHandler {
        private final MillstoneBlockEntity mill;
        public MillSlots(int slots, MillstoneBlockEntity mill) {
            super(slots);
            this.mill = mill;
        }
        @Override protected void onContentsChanged(int slot) { activity(mill); }
        @Override protected void onLoad() { activity(mill); }
    }

    private final ServerLevel level;
    private final LevelChunk chunk;
    private final ClutchBlockEntity clutch;
    private final KineticBlockEntity driver;
    private final KineticNetwork upstream;
    private final KineticBlockEntity[] snapshot;
    private final ArrayList<KineticBlockEntity> downstream = new ArrayList<>();
    private int started;
    private MachineTickers parked;
    private MachineSleepPayload message;

    private MachineSleep(ServerLevel level, LevelChunk chunk, ClutchBlockEntity clutch, KineticNetwork network) {
        this.level = level;
        this.chunk = chunk;
        this.clutch = clutch;
        driver = network.sources.keySet().iterator().next();
        upstream = network;
        snapshot = network.members.keySet().toArray(KineticBlockEntity[]::new);
    }

    // No flood fill, graph reconstruction, neighbor loading or periodic machine discovery.
    public static MachineSleep beforeCut(ServerLevel level, BlockPos pos) {
        if (!level.getServer().isSameThread()) return null;
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (!(chunk instanceof Chunk owner) || owner.cir$machine() != null
                || !(chunk.getBlockEntities().get(pos) instanceof ClutchBlockEntity clutch)
                || !clutch.getBlockState().getValue(BlockStateProperties.POWERED)
                || !clutch.hasNetwork() || !clutch.hasSource() || clutch.getSpeed() == 0 || clutch.isVirtual()) return null;
        // A fast clock must not repeatedly copy even a bounded network.
        if (!owner.cir$quietEdge(level.getServer().getTickCount())) return null;
        var net = clutch.getOrCreateNetwork();
        if (net == null || net.sources.size() != 1 || net.members.size() < 3
                || net.members.size() > MAX_MEMBERS || net.getSize() != net.members.size()
                || !net.members.containsKey(clutch) || chunk.getBlockEntities().size() > MAX_BLOCK_ENTITIES) return null;
        var gate = new MachineSleep(level, chunk, clutch, net);
        if (!gate.singleDriver()) return null;
        boolean output = false;
        for (var member : gate.snapshot) {
            var at = member.getBlockPos();
            if (!gate.fixed(member) || member.getSpeed() == 0 || !member.hasNetwork()
                    || !member.network.equals(net.id) || member.isOverStressed() || member.sequenceContext != null
                    || (member != gate.driver && (!member.hasSource() || member.isSource()))) return null;
            if (pos.equals(member.source)) {
                if (at.distManhattan(pos) != 1) return null;
                output = true;
            }
        }
        return output ? gate : null;
    }

    private boolean singleDriver() {
        if (!(driver instanceof GeneratingKineticBlockEntity) || !driver.isSource() || driver.hasSource()
                || !upstream.members.containsKey(driver) || upstream.sources.size() != 1
                || !upstream.sources.containsKey(driver) || upstream.getSize() != upstream.members.size()) return false;
        // Excludes bearings (including stopped windmills), powered shafts and remote transfer blocks.
        return switch (id(driver)) {
            case "creative_motor", "water_wheel" -> true;
            case "large_water_wheel" -> {
                int x = driver.getBlockPos().getX() & 15, z = driver.getBlockPos().getZ() & 15;
                yield x >= 2 && x <= 13 && z >= 2 && z <= 13;
            }
            default -> false;
        };
    }

    private static String id(KineticBlockEntity be) {
        var key = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock());
        return key.getNamespace().equals("create") ? key.getPath() : "";
    }

    private boolean fixed(KineticBlockEntity be) {
        var pos = be.getBlockPos();
        // A connection on a boundary might face an unloaded chunk.
        if (be.getLevel() != level || be.isRemoved() || be.isChunkUnloaded() || be.isVirtual()
                || chunk.getPos().toLong() != ChunkPos.asLong(pos) || chunk.getBlockEntities().get(pos) != be
                || (pos.getX() & 15) == 0 || (pos.getX() & 15) == 15
                || (pos.getZ() & 15) == 0 || (pos.getZ() & 15) == 15) return false;
        return be == driver || be == clutch || canPark(be, chunk);
    }

    public static boolean canPark(KineticBlockEntity be, LevelChunk chunk) {
        return switch (id(be)) {
            case "shaft", "cogwheel", "large_cogwheel" -> be.getClass() == BracketedKineticBlockEntity.class;
            case "gearbox" -> be.getClass() == GearboxBlockEntity.class;
            case "andesite_encased_shaft", "brass_encased_shaft" -> be.getClass() == KineticBlockEntity.class;
            case "andesite_encased_cogwheel", "brass_encased_cogwheel", "andesite_encased_large_cogwheel",
                    "brass_encased_large_cogwheel" -> be.getClass() == SimpleKineticBlockEntity.class;
            case "millstone" -> be instanceof MillstoneBlockEntity mill && be.getClass() == MillstoneBlockEntity.class
                    && (chunk.getLevel().isClientSide || mill.inputInv instanceof MillSlots && mill.outputInv instanceof MillSlots);
            case "belt" -> be instanceof BeltBlockEntity belt && be.getClass() == BeltBlockEntity.class
                    && belt.getBlockState().getValue(BeltBlock.SLOPE) == BeltSlope.HORIZONTAL
                    && belt.beltLength > 0 && belt.getController() != null && chunk.getPos().toLong() == ChunkPos.asLong(belt.getController());
            default -> false;
        };
    }

    public void afterCut() {
        if (!singleDriver() || !upstream.members.containsKey(clutch)
                || ((Chunk) chunk).cir$machine() != null || !clutch.getBlockState().getValue(BlockStateProperties.POWERED)) return;
        for (var be : snapshot) {
            if (upstream.members.containsKey(be)) continue;
            if (be.hasNetwork() || be.hasSource() || be.getTheoreticalSpeed() != 0) return;
            downstream.add(be);
        }
        if (downstream.isEmpty() || downstream.size() + upstream.members.size() != snapshot.length) return;
        ((Chunk) chunk).cir$machine(this);
        for (var be : snapshot) ((Member) be).cir$owner(this);
        restart();
    }

    public static void activity(KineticBlockEntity be) {
        var machine = ((Member) be).cir$owner();
        if (machine != null) machine.restart();
    }

    private void restart() {
        int now = level.getServer().getTickCount();
        if (started == now && parked == null && pending.contains(this)) return;
        wake(true);
        pending.remove(this);
        started = now;
        pending.add(this);
    }

    private boolean intact() {
        if (!singleDriver() || !clutch.hasSource() || clutch.getSpeed() == 0
                || !clutch.getBlockState().getValue(BlockStateProperties.POWERED)
                || !level.hasNeighborSignal(clutch.getBlockPos())
                || level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z) != chunk
                || upstream.members.size() + downstream.size() != snapshot.length
                || chunk.getBlockEntities().size() > MAX_BLOCK_ENTITIES
                || !SableAnchorGuard.confirmedTerrain(level, chunk.getPos())) return false;
        // Also reject unconnected generators, second networks and stationary contraption controllers.
        for (var be : chunk.getBlockEntities().values()) {
            if (be instanceof KineticBlockEntity && (!(be instanceof Member part) || part.cir$owner() != this)) return false;
        }
        for (var be : snapshot) {
            if (!fixed(be) || ((Member) be).cir$owner() != this || be.needsSpeedUpdate()
                    || be.networkDirty || be.preventSpeedUpdate > 0 || be.getFlickerScore() != 0
                    || be.sequenceContext != null || be.isOverStressed()) return false;
            if (upstream.members.containsKey(be)) {
                if (be.getSpeed() == 0 || !be.hasNetwork() || !be.network.equals(upstream.id)) return false;
            } else if (be.getTheoreticalSpeed() != 0 || be.hasNetwork() || be.hasSource() || be.isSource()) return false;
            if (be instanceof BeltBlockEntity belt) {
                if (belt.passengers != null && !belt.passengers.isEmpty()) return false;
                if (!(chunk.getBlockEntities().get(belt.getController()) instanceof BeltBlockEntity controller)
                        || !controller.isController() || ((Member) controller).cir$owner() != this
                        || !(controller.getInventory() instanceof BeltBuffer buffer) || !buffer.cir$empty()) return false;
            }
        }
        return true;
    }

    private void trySleep() {
        for (ServerPlayer player : level.players()) {
            if (!player.isRemoved() && chunk.getPos().equals(player.chunkPosition())) {
                restart();
                return;
            }
        }
        if (!intact()) { invalidate(); return; }
        var positions = new ArrayList<BlockPos>(downstream.size());
        for (var part : downstream) positions.add(part.getBlockPos());
        parked = MachineTickers.park(chunk, positions);
        if (parked == null) { invalidate(); return; }
        active.add(this);
        message = new MachineSleepPayload(level.dimension().location(), chunk.getPos().toLong(), positions);
        PacketDistributor.sendToPlayersTrackingChunk(level, chunk.getPos(), message);
    }

    private void wake(boolean broadcast) {
        if (parked == null) return;
        parked.restore();
        active.remove(this);
        parked = null;
        message = null;
        if (broadcast) PacketDistributor.sendToPlayersTrackingChunk(level, chunk.getPos(),
                new MachineSleepPayload(level.dimension().location(), chunk.getPos().toLong(), java.util.List.of()));
    }

    public void invalidate() { discard(true); }

    private void discard(boolean broadcast) {
        pending.remove(this);
        var owner = (Chunk) chunk;
        if (owner.cir$machine() == this) owner.cir$machine(null);
        for (var be : snapshot) {
            var part = (Member) be;
            if (part.cir$owner() == this) part.cir$owner(null);
        }
        wake(broadcast);
    }

    public static boolean asleep(LevelChunk chunk) {
        return chunk instanceof Chunk owner && owner.cir$machine() != null && owner.cir$machine().parked != null;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (pending.isEmpty()) return;
        var gate = pending.getFirst();
        if (event.getServer().getTickCount() - gate.started < QUIET_TICKS) return;
        pending.removeFirst();
        gate.trySleep();
    }

    private static void entering(ServerPlayer player, int x, int z) {
        if (active.isEmpty()) return;
        var chunk = player.serverLevel().getChunkSource().getChunkNow(x, z);
        if (chunk instanceof Chunk owner && owner.cir$machine() != null) owner.cir$machine().restart();
    }

    @SubscribeEvent
    public static void entered(EntityEvent.EnteringSection event) {
        if (!active.isEmpty() && event.didChunkChange() && event.getEntity() instanceof ServerPlayer player) {
            long pos = event.getPackedNewPos();
            entering(player, SectionPos.x(pos), SectionPos.z(pos));
        }
    }

    @SubscribeEvent
    public static void joined(EntityJoinLevelEvent event) {
        if (!active.isEmpty() && event.getEntity() instanceof ServerPlayer player)
            entering(player, player.chunkPosition().x, player.chunkPosition().z);
    }

    @SubscribeEvent
    public static void sent(ChunkWatchEvent.Sent event) {
        if (active.isEmpty() || !(event.getChunk() instanceof Chunk owner)) return;
        var gate = owner.cir$machine();
        if (gate != null && gate.message != null) PacketDistributor.sendToPlayer(event.getPlayer(), gate.message);
    }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) {
        if (event.getChunk() instanceof Chunk owner && owner.cir$machine() != null) owner.cir$machine().discard(false);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        while (!pending.isEmpty()) pending.getFirst().discard(false);
        while (!active.isEmpty()) active.iterator().next().discard(false);
    }
}
