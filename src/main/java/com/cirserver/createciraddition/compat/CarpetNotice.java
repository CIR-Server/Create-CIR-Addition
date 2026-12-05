package com.cirserver.createciraddition.compat;

import com.cirserver.createciraddition.i18n.CirLanguage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Tells arriving players that NeoForge Carpet is available, once per login.
 *
 * <p>Only fires on the logical server (the event carries a {@link ServerPlayer}) and only when
 * Carpet is actually installed, so the notice never appears on a Carpet-less setup.
 */
public final class CarpetNotice {
    private CarpetNotice() {
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!CirLanguage.carpetInstalled()) {
            return;
        }
        for (String line : CirLanguage.forPlayer(player).string("cir.carpet.detected").split("\n", -1)) {
            if (!line.isBlank()) {
                player.sendSystemMessage(Component.literal(line));
            }
        }
    }
}
