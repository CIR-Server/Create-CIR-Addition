package com.cirserver.createciraddition.rail;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.config.ModuleManager;
import com.simibubi.create.content.trains.station.GlobalStation;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** No graph or world references survive a query, including on Create Threaded Trains. */
public final class RailQueries {
    private static final ThreadLocal<Matcher> LAST = new ThreadLocal<>();

    private RailQueries() {}

    public static boolean enabled() {
        return ModuleManager.isEnabled("create") && CirConfig.SPEC.isLoaded()
            && CirConfig.RAILWAY_OPTIMIZATIONS.get();
    }

    public static boolean matches(String name, String regex) {
        Matcher matcher = LAST.get();
        if (matcher == null || !matcher.pattern().pattern().equals(regex)) {
            matcher = Pattern.compile(regex).matcher("");
            LAST.set(matcher);
        }
        try {
            return matcher.reset(name).matches();
        } finally {
            matcher.reset("");
        }
    }

    // One station may match many packages. Different platforms can have the same name.
    public static ArrayList<GlobalStation> unique(ArrayList<GlobalStation> matches) {
        if (matches.size() < 2) return matches;
        IdentityHashMap<GlobalStation, Boolean> seen = new IdentityHashMap<>();
        ArrayList<GlobalStation> result = null;
        for (int i = 0; i < matches.size(); i++) {
            GlobalStation station = matches.get(i);
            if (seen.put(station, Boolean.TRUE) != null) {
                if (result == null) result = new ArrayList<>(matches.subList(0, i));
            } else if (result != null) {
                result.add(station);
            }
        }
        return result == null ? matches : result;
    }
}
