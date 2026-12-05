package com.cirserver.createciraddition.command;

import com.cirserver.createciraddition.i18n.CirLanguage;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * {@code /cir language} — switch the language used for chat text produced by this mod.
 *
 * <p>{@code auto} follows the client's own language, including its region subtags; unsupported
 * languages fall back to English. The selection is stored per player.
 */
public final class LanguageCommand {
    private LanguageCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("cir").then(literal("language")
                .executes(ctx -> menu(ctx.getSource()))
                .then(argument("locale", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(CirLanguage.options(), builder))
                        .executes(ctx -> select(ctx.getSource(), StringArgumentType.getString(ctx, "locale"))))));
    }

    private static int menu(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        CirLanguage language = CirLanguage.forSource(source);
        if (player == null) {
            source.sendSuccess(() -> language.text("language.console", language.name()), false);
            return 1;
        }

        MutableComponent line = CirLanguage.followsClient(player)
                ? language.text("language.menu.following", language.name())
                : language.text("language.menu.selected", language.name());

        MutableComponent result = Component.literal("")
                .append(line.withStyle(ChatFormatting.GREEN))
                .append(Component.literal("  "));

        result.append(optionLine(language, "/cir language auto", language.string("language.auto"), CirLanguage.followsClient(player)));
        for (CirLanguage option : CirLanguage.supported()) {
            boolean active = !CirLanguage.followsClient(player) && option.code().equals(language.code());
            result.append(Component.literal("  "))
                    .append(optionLine(language, "/cir language " + option.code(), option.name(), active));
        }

        source.sendSuccess(() -> result, false);
        return 1;
    }

    private static MutableComponent optionLine(CirLanguage language, String command, String label, boolean active) {
        MutableComponent part = Component.literal("[" + label + "]");
        part.setStyle(part.getStyle()
                .withColor(active ? ChatFormatting.AQUA : ChatFormatting.GRAY)
                .withBold(active)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command))));
        return part;
    }

    private static int select(CommandSourceStack source, String code) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(CirLanguage.forSource(source).text("language.unsupported", code));
            return 0;
        }

        if (CirLanguage.AUTO.equalsIgnoreCase(code)) {
            CirLanguage.setPreference(player, null);
            return menu(source);
        }

        CirLanguage selected = CirLanguage.byCode(code);
        if (selected == null) {
            source.sendFailure(CirLanguage.forPlayer(player).text("language.unsupported", code));
            return 0;
        }
        CirLanguage.setPreference(player, selected);
        return menu(source);
    }
}
