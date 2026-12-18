package com.cirserver.createciraddition.diagnostics;

import com.cirserver.createciraddition.i18n.CirLanguage;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** A bounded, opt-in profile. World ticks just check the active session outside a sample. */
public final class CreateProfiler {
    private static final int MAX_SITES_PER_GROUP = 4096;
    private static final int REPORT_SITES_PER_GROUP = 5;
    private static volatile Session active;

    private CreateProfiler() {}

    public enum Group {
        KINETICS("kinetics"),
        MACHINES("machines"),
        CONTRAPTIONS("contraptions"),
        SABLE_STRUCTURES("sable_structures"),
        SABLE_SOLVER("sable_solver");

        private final String key;

        Group(String key) {
            this.key = "cir.profile.group." + key;
        }
    }

    static int start(CommandSourceStack source, int ticks) {
        MinecraftServer server = source.getServer();
        if (active != null && active.server == server) {
            source.sendFailure(CirLanguage.chat(source, "cir.profile.busy"));
            return 0;
        }
        active = new Session(source, ticks);
        source.sendSuccess(() -> CirLanguage.chat(source, "cir.profile.started", ticks)
                .withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    public static Session current(Level level) {
        Session session = active;
        return session != null && level instanceof ServerLevel serverLevel
                && serverLevel.getServer() == session.server && session.server.isSameThread()
                && session.server.getTickCount() != session.startedAt ? session : null;
    }

    static void endTick(MinecraftServer server) {
        Session session = active;
        if (session != null && session.server == server && server.getTickCount() != session.startedAt
                && ++session.completed >= session.ticks) {
            active = null;
            session.report();
        }
    }

    static void stop(MinecraftServer server) {
        if (active != null && active.server == server) {
            active = null;
        }
    }

    public static final class Session {
        private final CommandSourceStack source;
        private final MinecraftServer server;
        private final int startedAt;
        private final int ticks;
        private final Map<Group, Timings> timings = new EnumMap<>(Group.class);
        private int completed;

        private Session(CommandSourceStack source, int ticks) {
            this.source = source;
            this.server = source.getServer();
            this.startedAt = server.getTickCount();
            this.ticks = ticks;
        }

        public void record(Group group, Level level, Object id, String label, BlockPos position, long nanos) {
            Timings totals = timings.computeIfAbsent(group, ignored -> new Timings());
            totals.totalNanos += nanos;
            totals.calls++;
            Site site = new Site(level.dimension().location(), id);
            Sample sample = totals.sites.get(site);
            if (sample == null) {
                if (totals.sites.size() >= MAX_SITES_PER_GROUP) {
                    totals.unlistedCalls++;
                    return;
                }
                sample = new Sample();
                totals.sites.put(site, sample);
            }
            sample.label = label;
            sample.position = position == null ? null : position.immutable();
            sample.totalNanos += nanos;
            sample.maxNanos = Math.max(sample.maxNanos, nanos);
            sample.calls++;
        }

        private void report() {
            CirLanguage language = CirLanguage.forSource(source);
            source.sendSuccess(() -> language.text("cir.profile.done", completed).withStyle(ChatFormatting.GOLD), false);
            if (timings.isEmpty()) {
                source.sendSuccess(() -> language.text("cir.profile.empty"), false);
                return;
            }
            timings.forEach((group, totals) -> {
                source.sendSuccess(() -> language.text("cir.profile.total", language.text(group.key),
                        totals.calls, milliseconds(totals.totalNanos, completed)).withStyle(ChatFormatting.YELLOW), false);
                totals.sites.entrySet().stream()
                        .sorted(Comparator.<Map.Entry<Site, Sample>>comparingLong(row -> row.getValue().totalNanos)
                                .reversed().thenComparing(row -> row.getKey().dimension.toString())
                                .thenComparing(row -> row.getKey().id.toString()))
                        .limit(REPORT_SITES_PER_GROUP).forEach(row -> {
                            Sample sample = row.getValue();
                            String origin = row.getKey().dimension.toString();
                            if (sample.position != null) {
                                origin += " [" + sample.position.toShortString() + "]";
                            }
                            String location = origin;
                            source.sendSuccess(() -> language.text("cir.profile.site", sample.label, location, sample.calls,
                                    milliseconds(sample.totalNanos, completed), milliseconds(sample.maxNanos, 1)), false);
                        });
                if (totals.unlistedCalls > 0) {
                    source.sendSuccess(() -> language.text("cir.profile.unlisted", totals.unlistedCalls), false);
                }
            });
        }
    }

    private static String milliseconds(long nanos, int ticks) {
        return String.format(Locale.ROOT, "%.3f", nanos / (1_000_000.0 * ticks));
    }

    private record Site(ResourceLocation dimension, Object id) {}

    private static final class Timings {
        private final Map<Site, Sample> sites = new HashMap<>();
        private long totalNanos;
        private long calls;
        private long unlistedCalls;
    }

    private static final class Sample {
        private String label;
        private BlockPos position;
        private long totalNanos;
        private long maxNanos;
        private long calls;
    }
}
