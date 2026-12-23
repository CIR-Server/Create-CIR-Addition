package com.cirserver.createciraddition.quantum;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.home.HomeData;
import com.cirserver.createciraddition.i18n.CirLanguage;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Operator controls for this world's AE2 ring registry and enforcement countdown. */
public final class QuantumCommand {
    private QuantumCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                LiteralArgumentBuilder<CommandSourceStack> quantum) {
        if (!QuantumGuard.isAe2Present()) return;
        // Keep Carpet's cirQuantumScan permission on both aliases, never on the controls.
        var canScan = quantum.getRequirement();
        dispatcher.register(Commands.literal("cir")
                .then(command(quantum, canScan))
                .then(command(Commands.literal("quantumRing"), canScan)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command(
            LiteralArgumentBuilder<CommandSourceStack> root, Predicate<CommandSourceStack> canScan) {
        Predicate<CommandSourceStack> admin = source -> source.hasPermission(4);
        return root.requires(admin.or(canScan))
                .then(Commands.literal("enable").requires(admin).executes(ctx -> enable(ctx.getSource())))
                .then(Commands.literal("initialized").requires(admin).executes(ctx -> initialize(ctx.getSource())))
                .then(Commands.literal("status").requires(admin).executes(ctx -> status(ctx.getSource())))
                .then(Commands.literal("cancel").requires(admin).executes(ctx -> cancel(ctx.getSource())))
                .then(Commands.literal("disable").requires(admin).executes(ctx -> disable(ctx.getSource())))
                .then(Commands.literal("scan").requires(canScan).executes(ctx -> scan(ctx.getSource())));
    }

    private static int enable(CommandSourceStack source) {
        if (!QuantumLimiterSwitch.start(source.getServer())) return unchanged(source);
        source.sendSuccess(() -> CirLanguage.chat(source, "cir.quantum.registering"), true);
        return 1;
    }

    private static int initialize(CommandSourceStack source) {
        var server = source.getServer();
        if (QuantumLimiterSwitch.phase() != QuantumLimiterSwitch.Phase.REGISTERING) return unchanged(source);
        if (!HomeData.get(server).isManuallySet()) {
            source.sendFailure(CirLanguage.chat(source, "cir.quantum.set_home"));
            return 0;
        }
        if (!QuantumLimiterSwitch.initialize(server)) return unchanged(source);
        // Players already receive the immediate broadcast. Confirm separately at the console.
        if (source.getPlayer() == null) return status(source);
        return 1;
    }

    private static int cancel(CommandSourceStack source) {
        if (!QuantumLimiterSwitch.cancel(source.getServer())) return unchanged(source);
        source.sendSuccess(() -> CirLanguage.chat(source, "cir.quantum.cancelled"), true);
        return 1;
    }

    private static int disable(CommandSourceStack source) {
        if (!QuantumLimiterSwitch.disable(source.getServer())) return unchanged(source);
        source.sendSuccess(() -> CirLanguage.chat(source, "cir.quantum.disabled"), true);
        return 1;
    }

    public static void notifyLegacy(ServerPlayer player) {
        player.sendSystemMessage(CirLanguage.chat(player, "cir.quantum.legacy").withStyle(ChatFormatting.YELLOW));
    }

    private static int unchanged(CommandSourceStack source) {
        var language = CirLanguage.forSource(source);
        source.sendFailure(language.text("cir.quantum.unchanged", phaseText(language)));
        return 0;
    }

    private static int status(CommandSourceStack source) {
        var language = CirLanguage.forSource(source);
        source.sendSuccess(() -> language.text("cir.quantum.status", phaseText(language)), false);
        return 1;
    }

    private static Component phaseText(CirLanguage language) {
        return switch (QuantumLimiterSwitch.phase()) {
            case OFF -> language.text(QuantumLimiterSwitch.needsMigration()
                    ? "cir.quantum.phase.migration" : "cir.quantum.phase.off");
            case REGISTERING -> language.text("cir.quantum.phase.registering");
            case WARNING -> QuantumLimiterSwitch.remainingMinutes() == 0
                    ? language.text("cir.quantum.phase.waiting")
                    : language.text("cir.quantum.phase.warning", QuantumLimiterSwitch.remainingMinutes());
            case ACTIVE -> language.text("cir.quantum.phase.active");
        };
    }

    private static int scan(CommandSourceStack source) {
        var level = source.getLevel();
        QuantumGuard.scanLoadedBridges(level);
        var report = QuantumGuard.buildScanReport(source.getServer(), level, CirLanguage.forSource(source));
        var player = source.getPlayer();
        if (player == null) source.sendSuccess(() -> report, false);
        else player.sendSystemMessage(report, true);
        return 1;
    }

    public static void broadcast(MinecraftServer server, int minutes) {
        var home = HomeData.get(server).getHome();
        if (home == null) return;
        int radius = CirConfig.HOME_RADIUS.get();
        for (var player : server.getPlayerList().getPlayers()) {
            var language = CirLanguage.forPlayer(player);
            var message = minutes > 0
                    ? language.text("cir.quantum.warning", home.getX(), home.getY(), home.getZ(), radius, minutes)
                    : language.text("cir.quantum.active", home.getX(), home.getY(), home.getZ(), radius);
            player.sendSystemMessage(message.withStyle(ChatFormatting.GOLD));
        }
    }
}
