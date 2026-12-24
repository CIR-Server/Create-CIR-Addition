package com.cirserver.createciraddition;

import com.cirserver.createciraddition.compat.CompatibilityPatches;
import com.cirserver.createciraddition.compat.StockBridgeCraftingSupport;
import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.config.ModuleManager;
import com.cirserver.createciraddition.i18n.CirLanguage;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;

/** Effective server features, shared by the startup log and the per-player login notice. */
record ServerCreateStatus(boolean enabled, boolean machines, boolean links, boolean rail,
                          boolean bridge, boolean crafting, boolean nearby, boolean sleep) {
    static ServerCreateStatus current() {
        String create = version("create");
        boolean enabled = create != null && ModuleManager.isEnabled("create");
        boolean machines = "6.0.10".equals(create);
        boolean stock = CompatibilityPatches.enableStockBridge(version("createstockbridge"),
                create != null, ModList.get().isLoaded("ae2"));
        boolean optimizeStock = enabled && CirConfig.STOCK_BRIDGE_OPTIMIZATION.get();
        // ClutchCutMixin uses the restart-latched value, independently of the Create module switch.
        return new ServerCreateStatus(enabled, machines,
                create != null && CirConfig.isRedstoneLinkOptimizationEnabled(),
                machines && enabled && CirConfig.RAILWAY_OPTIMIZATIONS.get(),
                stock && optimizeStock,
                optimizeStock && CirConfig.STOCK_BRIDGE_PREFER_CRAFTING.get() && StockBridgeCraftingSupport.available(),
                stock && machines && CirConfig.STOCK_BRIDGE_PREFER_NEARBY.get(),
                machines && CirConfig.extremeEnabled());
    }

    private static String version(String id) {
        return ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getVersion().toString()).orElse(null);
    }

    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.getClass().getName().equals("neoforge_carpet.player.CarpetPlayer")) return;
        var server = player.getServer();
        if (server == null || !(server.isSingleplayerOwner(player.getGameProfile()) || player.hasPermissions(2))
                || !CirConfig.SPEC.isLoaded()) return;

        CirLanguage language = CirLanguage.forPlayer(player);
        var status = current();
        player.sendSystemMessage(status.summary(language));
        if (status.sleep()) {
            player.sendSystemMessage(language.text("cir.optimizations.warning").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    MutableComponent summary(CirLanguage lang) {
        // Keep the status list server-only. Sleep is the one setting shown even when off.
        var active = new ArrayList<String>(8);
        if (machines) active.add(lang.string("cir.optimizations.idle"));
        if (enabled && CirConfig.MOUNTED_STORAGE_SYNC_COOLDOWN.get() > 8)
            active.add(lang.string("cir.optimizations.storage"));
        if (machines && enabled) active.add(lang.string("cir.optimizations.logistics"));
        if (links) active.add(lang.string("cir.optimizations.links"));
        if (rail) active.add(lang.string("cir.optimizations.rail"));
        if (bridge) active.add(lang.string("cir.optimizations.bridge"));
        if (crafting) active.add(lang.string("cir.optimizations.crafting"));
        if (nearby) active.add(lang.string("cir.optimizations.nearby"));

        // Two complete entries per row fit the default chat width in all three languages.
        var message = lang.text("cir.optimizations.header");
        for (int i = 0; i < active.size(); i++) {
            message.append(separator(i)).append(active.get(i) + " true");
        }
        return message.append(separator(active.size()))
                .append(lang.text("cir.optimizations.sleep").append(" " + sleep)
                        .withStyle(sleep ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
    }

    private static String separator(int index) {
        return index % 2 == 0 ? "\n" : "  |  ";
    }
}
