package stockbridge_test;

import com.cirserver.createciraddition.home.HomeData;
import com.cirserver.createciraddition.i18n.CirLanguage;
import com.cirserver.createciraddition.quantum.QuantumBridgeData;
import com.cirserver.createciraddition.quantum.QuantumLimiterSwitch;
import com.cirserver.createciraddition.quantum.QuantumLimiterSwitch.Phase;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class QuantumProtocolGameTests {
    @GameTest(template = "hopper_counter", batch = "quantum_protocol", timeoutTicks = 150)
    public static void registrationBeforeEnforcement(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        var commands = server.getCommands().getDispatcher();
        var admin = server.createCommandSourceStack().withPermission(4);
        var home = HomeData.get(server);
        var table = QuantumBridgeData.get(level);
        var tick = new ServerTickEvent.Post(() -> true, server);
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        for (var code : List.of("zh_cn", "zh_tw", "en_us")) {
            var lang = CirLanguage.byCode(code);
            String warning = lang.text("cir.quantum.warning", 101, 67, -123, 256, 110).getString();
            test.assertTrue(warning.contains("-123") && warning.contains("256") && warning.contains("110")
                    && !warning.contains("%s"), "untranslated warning " + code);
        }
        for (String alias : List.of("quantum", "quantumRing")) {
            for (String sub : List.of("initialized", "enable", "cancel", "disable")) {
                test.assertTrue(commands.parse("cir " + alias + " " + sub, admin.withPermission(3))
                        .getReader().canRead(), "non-admin reached " + sub);
            }
        }
        test.assertTrue(QuantumLimiterSwitch.phase() == Phase.OFF, "new world enforced restrictions");
        if (Boolean.getBoolean("cir.verifyLegacyRing")) {
            test.assertTrue(QuantumLimiterSwitch.needsMigration(), "legacy administrator warning missing");
            test.assertTrue(commands.execute("cir quantumRing disable", admin) == 1, "could not dismiss legacy warning");
            QuantumLimiterSwitch.init(server);
            test.assertTrue(!QuantumLimiterSwitch.needsMigration(), "dismissal lost on restart");
        }
        test.assertTrue(commands.execute("cir quantumRing enable", admin) == 1, "could not start registration");
        if (!home.isManuallySet()) {
            test.assertTrue(commands.execute("cir quantumRing initialized", admin) == 0, "spawn accepted as explicit home");
        }
        test.assertTrue(commands.execute("cir setHome 101 67 -123", admin) == 1, "setHome failed");
        test.assertTrue(commands.execute("cir quantumRing initialized", admin) == 1, "countdown refused");
        test.assertTrue(QuantumLimiterSwitch.remainingMinutes() == 120, "wrong initial duration");
        for (int i = 0; i < 12000; i++) QuantumLimiterSwitch.onTick(tick);
        test.assertTrue(QuantumLimiterSwitch.remainingMinutes() == 110, "10-minute interval");
        QuantumLimiterSwitch.init(server);
        test.assertTrue(QuantumLimiterSwitch.remainingMinutes() == 110, "restart reset warning");
        test.assertTrue(commands.execute("cir setHome 102 67 -123", admin) == 1, "home change failed");
        QuantumLimiterSwitch.onTick(tick);
        test.assertTrue(QuantumLimiterSwitch.remainingMinutes() == 120, "new base inherited previous countdown");
        table.add(pos);
        test.assertTrue(commands.execute("cir quantum cancel", admin) == 1 && QuantumLimiterSwitch.registering()
                && table.contains(pos), "cancel lost registrations");
        test.assertTrue(commands.execute("cir quantumRing initialized", admin) == 1, "restart after cancel");
        for (int i = 1; i < 144000; i++) QuantumLimiterSwitch.onTick(tick);
        test.assertTrue(!QuantumLimiterSwitch.enabled() && QuantumLimiterSwitch.remainingMinutes() == 1,
                "enabled before the last tick");
        QuantumLimiterSwitch.onTick(tick);
        test.assertTrue(QuantumLimiterSwitch.enabled(), "not active at 144000 ticks");
        test.assertTrue(commands.execute("cir quantumRing cancel", admin) == 0, "cancel stopped active enforcement");
        test.assertTrue(commands.execute("cir quantumRing disable", admin) == 1 && table.contains(pos),
                "disable erased the registry");
        var savedHome = HomeData.load(home.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        var savedTable = table.save(new CompoundTag(), level.registryAccess());
        test.assertTrue(savedHome.isManuallySet() && savedHome.quantumWorldId().equals(savedTable.getUUID("WorldId"))
                && QuantumBridgeData.load(savedTable, level.registryAccess()).contains(pos), "save identity mismatch");
        QuantumLimiterSwitch.init(server);
        test.assertTrue(table.contains(pos), "same save lost registrations");
        QuantumBridgeData.bind(level, UUID.randomUUID());
        table.add(pos);
        QuantumLimiterSwitch.init(server);
        test.assertTrue(!table.contains(pos) && !QuantumLimiterSwitch.enabled()
                && !home.quantumWorldId().equals(savedHome.quantumWorldId()), "foreign registry was reused");
        test.succeed();
    }
}
