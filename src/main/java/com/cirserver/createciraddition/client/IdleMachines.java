package com.cirserver.createciraddition.client;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.network.MachineSleepPayload;
import com.cirserver.createciraddition.sleep.IdleRenderState;
import com.cirserver.createciraddition.sleep.MachineSleep;
import com.cirserver.createciraddition.sleep.MachineTickers;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.mojang.brigadier.arguments.BoolArgumentType;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

@EventBusSubscriber(modid = CreateCIRAddition.MOD_ID, value = Dist.CLIENT)
public final class IdleMachines {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("create_cir_render.properties");
    private static final Long2ObjectLinkedOpenHashMap<Group> groups = new Long2ObjectLinkedOpenHashMap<>();
    private static final ArrayList<Group> initializing = new ArrayList<>();
    private static IdleRenderState session;
    private static ClientLevel current;
    private static boolean enabled;
    private static boolean notice;
    private static boolean compatible;
    private static long lastPlayerChunk = Long.MIN_VALUE;

    private static final class Group {
        final ChunkPos pos;
        final ArrayList<BlockEntity> members = new ArrayList<>();
        boolean hidden;
        int delay = 2;
        int nextMember;
        MachineTickers tickers;
        final ArrayList<BlockPos> positions = new ArrayList<>();
        Group(ChunkPos pos) { this.pos = pos; }

        private static boolean attached(LevelChunk chunk, BlockEntity block) {
            return chunk != null && !block.isRemoved() && block.getLevel() == chunk.getLevel()
                    && chunk.getBlockEntities().get(block.getBlockPos()) == block;
        }

        boolean stillLoaded(ClientLevel level) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            var block = members.get(nextMember);
            if (++nextMember == members.size()) nextMember = 0;
            return attached(chunk, block);
        }

        // A null level means the chunk or world is being discarded. Never enqueue those visuals.
        void apply(boolean hide, ClientLevel level) {
            if (hidden == hide) return;
            var chunk = level == null ? null : level.getChunkSource().getChunkNow(pos.x, pos.z);
            hidden = hide && chunk != null;
            for (var block : members) {
                var member = (MachineSleep.Member) block;
                if (!attached(chunk, block)) {
                    member.cir$hidden(false);
                    continue;
                }
                if (member.cir$hidden() == hidden) continue;
                member.cir$hidden(hidden);
                if (!IdleRenderer.change(block, hidden)) member.cir$hidden(false);
            }
        }

        boolean park(ClientLevel level) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) return false;
            for (var be : members) {
                if (!(be instanceof KineticBlockEntity part) || !attached(chunk, be) || part.isVirtual()
                        || part.getTheoreticalSpeed() != 0) return false;
            }
            tickers = MachineTickers.park(chunk, positions);
            return tickers != null;
        }

        void release(ClientLevel level) {
            if (tickers != null) tickers.restore();
            tickers = null;
            apply(false, level);
        }

        void update(ChunkPos player) {
            if (tickers == null) return;
            apply(enabled && IdleRenderer.available() && IdleRenderState.far(pos.x, pos.z, player.x, player.z), current);
        }
    }

    public static void accept(MachineSleepPayload message) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null || mc.player == null || !level.dimension().location().equals(message.dimension())) return;
        if (level != current) reset(level);
        var prior = groups.remove(message.chunk());
        if (prior != null) prior.release(level);
        if (message.positions().isEmpty()) return;
        var group = new Group(new ChunkPos(message.chunk()));
        var chunk = level.getChunkSource().getChunkNow(group.pos.x, group.pos.z);
        if (chunk == null) return;
        for (var pos : message.positions()) {
            var be = chunk.getBlockEntities().get(pos);
            if (!(be instanceof MachineSleep.Member) || !(be instanceof KineticBlockEntity part)
                    || be.isRemoved() || part.isVirtual() || !MachineSleep.canPark(part, chunk)) return;
            group.members.add(be);
            group.positions.add(pos);
        }
        groups.put(message.chunk(), group);
        // A freshly watched chunk needs its first SmartBlockEntity tick to initialize behaviors.
        initializing.add(group);
    }

    // A view-radius shrink or chunk-cache slot replacement can bypass ChunkEvent.Unload.
    // Check one group's next member per client tick, even when hideIdle is off.
    private static void checkOneGroup(ClientLevel level) {
        if (groups.isEmpty()) return;
        long key = groups.firstLongKey();
        Group group = groups.getAndMoveToLast(key);
        if (group.tickers != null && !group.stillLoaded(level)) {
            groups.remove(key);
            group.release(level);
        }
    }

    enum Option {
        IDLE("hideIdle", "cir.idle", false),
        BOILER("liteBoiler", "cir.boiler", true),
        COBBLE("liteCobble", "cir.cobble", true);
        final String command;
        final String key;
        final boolean defaultValue;

        Option(String command, String key, boolean defaultValue) {
            this.command = command;
            this.key = key;
            this.defaultValue = defaultValue;
        }

        boolean configured(java.util.Properties properties) {
            String value = properties.getProperty(command);
            return value == null ? defaultValue : Boolean.parseBoolean(value.trim());
        }

        boolean get() {
            return switch (this) {
                case IDLE -> enabled;
                case BOILER -> MachineEffects.boiler;
                case COBBLE -> MachineEffects.cobble;
            };
        }

        void set(boolean value) {
            switch (this) {
                case IDLE -> { enabled = value; refreshGroups(); }
                case BOILER -> MachineEffects.boiler = value;
                case COBBLE -> {
                    MachineEffects.cobble = value;
                    if (!value) MachineEffects.clear();
                }
            }
        }
    }

    @SubscribeEvent
    public static void command(RegisterClientCommandsEvent event) {
        var root = Commands.literal("cir");
        for (Option option : Option.values()) {
            root.then(Commands.literal(option.command)
                    .then(Commands.argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
                        boolean value = BoolArgumentType.getBool(ctx, "enabled");
                        boolean previous = option.get();
                        if (previous != value) {
                            if (value && !supported()) {
                                ctx.getSource().sendFailure(Component.translatable("cir.idle.unavailable"));
                                return 0;
                            }
                            option.set(value);
                            if (!IdleRenderer.refresh()) {
                                option.set(previous);
                                Minecraft.getInstance().levelRenderer.allChanged();
                                ctx.getSource().sendFailure(Component.translatable("cir.idle.unavailable"));
                                return 0;
                            }
                            StringBuilder text = new StringBuilder();
                            for (Option opt : Option.values())
                                text.append(opt.command).append('=').append(opt.get()).append('\n');
                            try { Files.writeString(FILE, text); }
                            catch (IOException e) {
                                ctx.getSource().sendFailure(Component.translatable("cir.idle.unsaved"));
                            }
                        }
                        ctx.getSource().sendSuccess(() -> Component.translatable(option.key + (value ? ".on" : ".off")), false);
                        return 1;
                    })));
        }
        event.getDispatcher().register(root);
    }

    private static boolean supported() {
        return net.neoforged.fml.ModList.get().getModContainerById("create")
                .map(c -> "6.0.10".equals(c.getModInfo().getVersion().toString())).orElse(false)
                && IdleRenderer.available();
    }

    private static void refreshGroups() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var pos = player.chunkPosition();
        for (var group : groups.values()) group.update(pos);
        lastPlayerChunk = pos.toLong();
    }

    @SubscribeEvent
    public static void login(ClientPlayerNetworkEvent.LoggingIn event) {
        if (session != null) return;
        session = new IdleRenderState();
        compatible = supported();
        notice = true;
        if (!compatible) return;
        var properties = new java.util.Properties();
        try {
            if (Files.isRegularFile(FILE)) {
                try (var reader = Files.newBufferedReader(FILE)) { properties.load(reader); }
            }
        } catch (IOException | IllegalArgumentException ex) {
            CreateCIRAddition.LOGGER.warn("Could not read {}", FILE, ex);
        }
        for (Option opt : Option.values()) opt.set(opt.configured(properties));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (current != mc.level) reset(mc.level);
        if (session == null || mc.player == null || mc.level == null) return;
        MachineSounds.flush(mc);
        MachineEffects.tick();
        checkOneGroup(mc.level);
        for (int i = initializing.size() - 1; i >= 0; i--) {
            var group = initializing.get(i);
            if (--group.delay > 0) continue;
            initializing.remove(i);
            long key = group.pos.toLong();
            if (groups.get(key) != group) continue;
            // Only hide a group after every ticker has actually been parked.
            if (group.park(mc.level)) group.update(mc.player.chunkPosition());
            else groups.remove(key);
        }
        if (notice) {
            notice = false;
            if (enabled) mc.player.displayClientMessage(Component.translatable("cir.idle.on"), false);
        }
        if (compatible && session.sample(Util.getMillis(), mc.isPaused() || !mc.isWindowActive() ? 0 : mc.getFps(), enabled))
            mc.player.displayClientMessage(Component.translatable("cir.idle.hint"), false);
        if (enabled && !groups.isEmpty() && mc.player.chunkPosition().toLong() != lastPlayerChunk) refreshGroups();
    }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) {
        if (event.getLevel() != current) return;
        Group group = groups.remove(event.getChunk().getPos().toLong());
        if (group != null) group.release(null);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        session = null;
        enabled = false;
        MachineEffects.boiler = MachineEffects.cobble = false;
        reset(null);
    }

    private static void reset(ClientLevel level) {
        MachineSounds.clear();
        current = level;
        for (Group group : groups.values()) group.release(null);
        initializing.clear();
        groups.clear();
        MachineEffects.clear();
        lastPlayerChunk = Long.MIN_VALUE;
    }
}
