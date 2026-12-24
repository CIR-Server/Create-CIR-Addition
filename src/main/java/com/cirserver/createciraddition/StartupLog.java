package com.cirserver.createciraddition;

import static com.cirserver.createciraddition.CreateCIRAddition.LOGGER;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.config.ModuleManager;
import com.cirserver.createciraddition.quantum.QuantumLimiterSwitch;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Dedicated server only. Log switch names, never arbitrary TOML values. */
final class StartupLog {
    private static final String SEPARATOR = "-".repeat(64);
    private static final String BANNER = """
            ╔════ ═╦═ ╔═══╗    ╔═══╗ ╔══╕  ╔══╕  ═╦═ ══╦══ ═╦═ ╔═══╗ ║   ║
            ║      ║  ║   ║    ║   ║ ║   ╲ ║   ╲  ║    ║    ║  ║   ║ ║╲  ║
            ║      ║  ╠═╦═╝    ╠═══╣ ║   ║ ║   ║  ║    ║    ║  ║   ║ ║ ╲ ║
            ║      ║  ║  ╲     ║   ║ ║   ╱ ║   ╱  ║    ║    ║  ║   ║ ║  ╲║
            ╚════ ═╩═ ║   ╲    ║   ║ ╚══╛  ╚══╛  ═╩═   ║   ═╩═ ╚═══╝ ║   ║
            """;

    private StartupLog() {}

    static void onServerStarted(ServerStartedEvent event) {
        LOGGER.info(SEPARATOR);
        BANNER.lines().forEach(line -> LOGGER.info("{}", line));
        LOGGER.info(SEPARATOR);
        LOGGER.info("Create CIR Addition v{} | Dedicated server | Initialization complete", CreateCIRAddition.VERSION);
        if (!CirConfig.SPEC.isLoaded()) {
            LOGGER.warn("CIR configuration unavailable. Skipping the settings summary.");
            return;
        }
        List<String> enabled = enabledSettings(event.getServer().usesAuthentication());
        LOGGER.info("Enabled settings ({})", enabled.size());
        for (String key : enabled) LOGGER.info("  {} = true", key);
    }

    private static List<String> enabledSettings(boolean onlineMode) {
        List<String> enabled = new ArrayList<>();
        add(enabled, CirConfig.NETWORK_ENABLED, ModuleManager.isEnabled("network"));
        add(enabled, CirConfig.AUTH_RETRY_ENABLED, onlineMode && CirConfig.AUTH_RETRY_ENABLED.get());
        add(enabled, CirConfig.MSPT_WARN_ENABLED, CirConfig.MSPT_WARN_ENABLED.get());
        add(enabled, CirConfig.CLEANUP_ON_HIGH_MSPT, CirConfig.MSPT_WARN_ENABLED.get() && CirConfig.CLEANUP_ON_HIGH_MSPT.get());
        add(enabled, CirConfig.CLEANUP_IGNORE_NAMED, CirConfig.CLEANUP_IGNORE_NAMED.get());

        // Mirror CirMixinPlugin's optional targets without loading classes from optional mods.
        var mods = ModList.get();
        if (!mods.isLoaded("c2me") && !mods.isLoaded("moonrise")) {
            add(enabled, CirConfig.PREPARE_CHUNK_SECTIONS, CirConfig.PREPARE_CHUNK_SECTIONS.get());
            add(enabled, CirConfig.TERRAIN_BACKPRESSURE, CirConfig.TERRAIN_BACKPRESSURE.get());
            add(enabled, CirConfig.FAST_FLIGHT_TRACKING, CirConfig.FAST_FLIGHT_TRACKING.get());
        }
        var create = ServerCreateStatus.current();
        add(enabled, CirConfig.CREATE_ENABLED, create.enabled());
        add(enabled, CirConfig.REDSTONE_LINK_OPTIMIZATION, create.links());
        add(enabled, CirConfig.EXTREME_OPTIMIZER, create.sleep());
        add(enabled, CirConfig.RAILWAY_OPTIMIZATIONS, create.rail());
        if (mods.isLoaded("ae2")) {
            if (QuantumLimiterSwitch.enabled()) enabled.add("quantumLimiterEnabled");
            if (QuantumLimiterSwitch.registering()) enabled.add("quantumRingRegistration");
            add(enabled, CirConfig.REDSTONE_P2P_SAMPLE_ON_PLACEMENT, CirConfig.REDSTONE_P2P_SAMPLE_ON_PLACEMENT.get());
            add(enabled, CirConfig.SABLE_ANCHOR_GUARD, mods.isLoaded("sable") && CirConfig.SABLE_ANCHOR_GUARD.get());
            add(enabled, CirConfig.STOCK_BRIDGE_OPTIMIZATION, create.bridge() || create.crafting());
            add(enabled, CirConfig.STOCK_BRIDGE_PREFER_CRAFTING, create.crafting());
            add(enabled, CirConfig.STOCK_BRIDGE_PREFER_NEARBY, create.nearby());
        }
        return enabled;
    }

    private static void add(List<String> enabled, BooleanValue setting, boolean active) {
        if (active) enabled.add(String.join(".", setting.getPath()));
    }
}
