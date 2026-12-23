package com.cirserver.createciraddition.quantum;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.home.HomeData;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Registration and enforcement are mutually exclusive. An unknown world always starts off. */
@EventBusSubscriber(modid = "create_cir_addition")
public final class QuantumLimiterSwitch {
    public enum Phase { OFF, REGISTERING, WARNING, ACTIVE }

    private static QuantumProtocol state;
    private static MinecraftServer current;

    private QuantumLimiterSwitch() {}

    public static void init(MinecraftServer server) {
        reset();
        if (!QuantumGuard.isAe2Present()) return;
        HomeData home = HomeData.get(server);
        QuantumProtocol data = QuantumProtocol.get(server);
        boolean fresh = data.worldId == null;
        boolean migrate = data.needsMigration || (fresh && home.hasLegacyHome()
                && CirConfig.QUANTUM_LIMITER_ENABLED.get());
        if (fresh) {
            data.worldId = UUID.randomUUID();
            data.setDirty();
        }
        boolean mismatch = !fresh && !data.worldId.equals(home.quantumWorldId());
        for (ServerLevel level : server.getAllLevels()) {
            String dimension = level.dimension().location().toString();
            boolean matches = QuantumBridgeData.bind(level, data.worldId);
            if (data.dimensions.add(dimension)) data.setDirty();
            else if (!matches) mismatch = true;
        }
        if (mismatch) {
            CreateCIRAddition.LOGGER.warn("Quantum ring registry missing or from another world. Resetting registration.");
            data.worldId = UUID.randomUUID();
            for (ServerLevel level : server.getAllLevels()) QuantumBridgeData.bind(level, data.worldId);
        }
        if (fresh || mismatch || ((data.phase == Phase.WARNING || data.phase == Phase.ACTIVE)
                && !home.isManuallySet())) {
            migrate |= data.phase != Phase.OFF;
            data.transition(Phase.OFF);
            data.needsMigration = migrate;
        }
        home.bindQuantumWorld(data.worldId);
        state = data;
        current = server;
        if (registering() || enabled()) QuantumScan.begin(server);
    }

    public static Phase phase() { return state == null ? Phase.OFF : state.phase; }
    public static boolean needsMigration() { return state != null && state.needsMigration; }
    public static boolean enabled() { return phase() == Phase.ACTIVE; }
    public static boolean registering() { return phase() == Phase.REGISTERING || phase() == Phase.WARNING; }
    public static int remainingMinutes() {
        return phase() == Phase.WARNING ? Math.ceilDiv(state.remaining, 1200) : 0;
    }

    public static boolean start(MinecraftServer server) {
        if (current != server || phase() != Phase.OFF) return false;
        state.transition(Phase.REGISTERING);
        QuantumScan.begin(server);
        return true;
    }

    public static boolean initialize(MinecraftServer server) {
        if (current != server || phase() != Phase.REGISTERING) return false;
        HomeData home = HomeData.get(server);
        if (!home.isManuallySet()) return false;
        state.warn(home, CirConfig.HOME_RADIUS.get());
        QuantumCommand.broadcast(server, remainingMinutes());
        return true;
    }

    public static boolean cancel(MinecraftServer server) {
        if (current != server || phase() != Phase.WARNING) return false;
        state.transition(Phase.REGISTERING);
        return true;
    }

    public static boolean disable(MinecraftServer server) {
        if (current != server || (phase() == Phase.OFF && !needsMigration())) return false;
        state.transition(Phase.OFF);
        QuantumScan.reset();
        return true;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (needsMigration() && event.getEntity() instanceof ServerPlayer player
                && player.getServer() == current && player.hasPermissions(4)) {
            QuantumCommand.notifyLegacy(player);
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (registering()) QuantumScan.onChunkLoad(event);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (current != server || phase() == Phase.OFF || !server.tickRateManager().runsNormally()) return;
        QuantumScan.tick(server);
        if (phase() != Phase.WARNING) return;
        HomeData home = HomeData.get(server);
        if (!home.isManuallySet()) {
            cancel(server);
            return;
        }
        int radius = CirConfig.HOME_RADIUS.get();
        if (!state.announcedHome.equals(home.getHome()) || state.announcedRadius != radius) {
            state.warn(home, radius);
            QuantumCommand.broadcast(server, remainingMinutes());
            return;
        }
        if (state.remaining > 0) {
            state.remaining--;
            state.setDirty();
            if (state.remaining > 0 && state.remaining % QuantumProtocol.INTERVAL == 0)
                QuantumCommand.broadcast(server, remainingMinutes());
        }
        if (state.remaining == 0 && QuantumScan.ready()) {
            state.transition(Phase.ACTIVE);
            QuantumCommand.broadcast(server, 0);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        if (event.getServer() == current) reset();
    }

    private static void reset() {
        state = null;
        current = null;
        QuantumScan.reset();
    }
}
