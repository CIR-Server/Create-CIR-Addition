package com.cirserver.createciraddition.client;

import com.cirserver.createciraddition.client.MachineSoundBatch.Layer;
import java.util.Properties;

/** Standalone Java 21 checks. Run against the client JAR and its compile classpath. */
public final class MachineSoundRegression {
    public static void main(String[] args) {
        Properties config = new Properties();
        check(!IdleMachines.Option.IDLE.configured(config), "idle default");
        check(IdleMachines.Option.COBBLE.configured(config), "cobble default");
        check(IdleMachines.Option.BOILER.configured(config), "boiler default");
        config.setProperty("liteBoiler", "false");
        check(!IdleMachines.Option.BOILER.configured(config), "retain disabled boiler");
        check(IdleMachines.Option.COBBLE.configured(config), "missing key gets default");
        config.setProperty("liteCobble", " false ");
        config.setProperty("hideIdle", "true");
        check(!IdleMachines.Option.COBBLE.configured(config) && IdleMachines.Option.IDLE.configured(config),
                "explicit values");

        MachineSoundBatch b = new MachineSoundBatch();
        b.add(Layer.ROTOR_HIT, -2, 0, 0, .25f, 1, 13, 4);
        check(b.size() == 1 && b.get(0).gainAdjustedVolume() == .25f, "singleton");
        for (int i = 1; i < 64; i++) {
            double x = i % 5 - 2;
            check(b.add(Layer.ROTOR_HIT, x, 0, 0, .25f, 1, i, x*x), "cluster accepted");
            if (i == 3) check(b.get(0).gainAdjustedVolume() == .25f, "four hits retain original volume");
        }
        check(b.size() == 1 && b.get(0).gainAdjustedVolume() == .25f, "64 rotor hits remain at Create volume");
        check(b.get(0).x == 0 && b.get(0).seed == 2, "closest real source and seed");
        b.add(Layer.ROTOR_HIT, 6, 0, 0, .25f, 1, 5, 36);
        check(b.size() == 2, "group cannot creep away from first position");
        b.add(Layer.FIXED_HIT, 0, 0, 0, .25f, 1, 4, 0);
        b.add(Layer.BREAK, 0, 0, 0, 1, .8f, 6, 0);
        check(b.size() == 4, "separate categories and break sound");
        for (int i = 0; i < 168; i++) {
            b.add(Layer.FIXED_HIT, i%4, 0, 0, .25f, 1, i, i%4);
            b.add(Layer.BREAK, i%4+1, 0, 0, 1, .8f, 0, i%4+1);
        }
        check(b.size() == 4 && b.get(2).gainAdjustedVolume() == .25f && b.get(3).gainAdjustedVolume() == 1
                && b.get(2).pitch == 1 && b.get(3).pitch == .8f, "dense drill mix and pitch");
        b.clear();
        for (int i = 0; i < 32; i++) {
            double x = i % 4;
            b.add(Layer.HISS, x, 0, 0, 1.5f, 1.18f - i * .007f, i, (x-1)*(x-1));
            b.add(Layer.STEAM, x+.5, .5, .5, .09375f, .8f, i, (x-1)*(x-1)+.5);
        }
        check(b.size() == 2, "32 puffs preserve both layers");
        check(b.get(0).gainAdjustedVolume() == 1.5f && b.get(0).pitch == 1.18f - .007f, "hiss reach and pitch");
        check(b.get(1).gainAdjustedVolume() == .28125f, "steam gain");
        b.add(Layer.STEAM, 1, 0, 0, .0625f, .8f, 32, 1);
        check(b.size() == 3, "different source volume");
        b.clear();
        b.add(Layer.BREAK, 0, 0, 0, .9f, .8f, 0, 0);
        b.add(Layer.BREAK, 1, 0, 0, .9f, .8f, 0, 1);
        check(b.get(0).gainAdjustedVolume() == .9f, "original stone break volume");
        b.clear();
        for (int i = 0; i < 64; i++)
            check(b.add(Layer.FIXED_HIT, i * 7, 1, 0, .25f, 1, 0, 1), "independent positions");
        check(!b.add(Layer.FIXED_HIT, -20, 1, 0, .25f, 1, 0, 1), "pass through overflow");
        check(b.add(Layer.FIXED_HIT, 0, 1, 0, .25f, 1, 0, 1), "full batch accepts duplicate");
        b.clear();
        b.add(Layer.FIXED_HIT, 0, 1, 0, .25f, 1, 0, 1);
        check(b.size() == 1 && b.get(0).gainAdjustedVolume() == .25f, "no cross-tick gain");
        System.out.println("OK: defaults, overrides, grouping, gain, placement, reach, overflow and tick reset");
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
