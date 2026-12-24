package stockbridge_test;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.i18n.CirLanguage;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class NoticeGameTests {
    private static final class Capture extends ServerPlayer {
        final List<Component> chat = new ArrayList<>();
        int permission;
        Capture(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "CIRNoticeCheck"), ClientInformation.createDefault());
        }
        @Override protected int getPermissionLevel() { return permission; }
        @Override public void sendSystemMessage(Component message) { chat.add(message); }
    }

    @GameTest(template = "hopper_counter", batch = "notice", timeoutTicks = 100)
    public static void checkLogin(GameTestHelper test) throws Exception {
        var player = new Capture(test.getLevel());
        var event = new PlayerEvent.PlayerLoggedInEvent(player);
        var listener = Class.forName("com.cirserver.createciraddition.ServerCreateStatus")
                .getDeclaredMethod("onLogin", PlayerEvent.PlayerLoggedInEvent.class);
        listener.setAccessible(true);
        boolean sleeping = Boolean.getBoolean("cir.test.sleep");
        test.assertTrue(CirConfig.extremeEnabled() == sleeping, "Unexpected initial sleep flag");
        player.permission = 1;
        listener.invoke(null, event);
        test.assertTrue(player.chat.isEmpty(), "Non-op received login notice");
        // Unsaved changes must not change active machine sleep or the warning.
        var value = CirConfig.EXTREME_OPTIMIZER.get();
        CirConfig.EXTREME_OPTIMIZER.set(!sleeping);
        try {
            for (String code : List.of("zh_cn", "zh_tw", "en_us")) {
                var language = CirLanguage.byCode(code);
                CirLanguage.setPreference(player, language);
                player.chat.clear();
                player.permission = 2;
                listener.invoke(null, event);
                test.assertTrue(player.chat.size() == (sleeping ? 2 : 1), "Incorrect number of notices " + code);
                Component line = player.chat.getFirst();
                var suffix = line.getSiblings().getLast();
                String text = line.getString();
                System.out.println("[CIR NOTICE TEST] " + code + " " + text);
                test.assertTrue(!text.contains("cir.") && text.startsWith("[CIR]") &&
                        text.contains(language.string("cir.optimizations.idle") + " true") &&
                        text.contains(language.string("cir.optimizations.rail") + " true") &&
                        !text.contains(language.string("cir.optimizations.nearby")) &&
                        !text.contains("liteCobble") && !text.contains("hideIdle"), "Invalid list " + code);
                String[] rows = text.split("\n", -1);
                test.assertTrue(rows[0].equals(language.string("cir.optimizations.header")), "Title " + code);
                for (int row = 1; row < rows.length; row++) {
                    String[] entries = rows[row].split("  \\|  ", -1);
                    test.assertTrue(entries.length <= 2 && (entries.length == 2 || row == rows.length - 1),
                            "Invalid grouping " + code + " " + rows[row]);
                    for (String entry : entries) {
                        test.assertTrue(entry.matches("\\S.*\\S (true|false)"), "Invalid spacing " + code + " " + entry);
                    }
                }
                test.assertTrue(text.endsWith(language.string("cir.optimizations.sleep") + " " + sleeping), "Restart latch " + code);
                test.assertTrue(TextColor.fromLegacyFormat(sleeping ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
                        .equals(suffix.getStyle().getColor()), "Status color " + code);
                if (sleeping) {
                    Component warning = player.chat.getLast();
                    System.out.println("[CIR NOTICE TEST] " + code + " " + warning.getString());
                    test.assertTrue(warning.getString().equals(language.string("cir.optimizations.warning"))
                            && TextColor.fromLegacyFormat(ChatFormatting.LIGHT_PURPLE).equals(warning.getStyle().getColor()), "Warning " + code);
                }
            }
        } finally {
            CirConfig.EXTREME_OPTIMIZER.set(value);
        }
        test.succeed();
    }
}
