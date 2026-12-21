package com.cirserver.createciraddition.client;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.network.MachineSleepPayload;
import com.cirserver.createciraddition.sleep.IdleRenderState;
import com.cirserver.createciraddition.sleep.MachineSleep;
import com.cirserver.createciraddition.sleep.MachineTickers;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.mojang.brigadier.arguments.BoolArgumentType;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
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
    private static final Long2ObjectOpenHashMap<Group> groups = new Long2ObjectOpenHashMap<>();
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
        MachineTickers tickers;
        final ArrayList<BlockPos> positions = new ArrayList<>();
        Group(ChunkPos pos) { this.pos = pos; }

        void apply(boolean hide) {
            if (hidden == hide) return;
            hidden = hide;
            for (var block : members) {
                if (block.isRemoved()) continue;
                var member = (MachineSleep.Member) block;
                member.cir$hidden(hide);
                if (!IdleRenderer.change(block, hide)) member.cir$hidden(false);
            }
        }

        void park(ClientLevel level) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) return;
            for (var be : members) {
                if (!(be instanceof KineticBlockEntity part) || part.isRemoved() || part.isVirtual()
                        || part.getTheoreticalSpeed() != 0 || chunk.getBlockEntities().get(be.getBlockPos()) != be)
                    return;
            }
            tickers = MachineTickers.park(chunk, positions);
        }

        void release() {
            if (tickers != null) tickers.restore();
            apply(false);
        }

        void update(ChunkPos player) {
            apply(enabled && IdleRenderer.available() && IdleRenderState.far(pos.x, pos.z, player.x, player.z));
        }
    }

    public static void accept(MachineSleepPayload message) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null || mc.player == null || !level.dimension().location().equals(message.dimension())) return;
        if (level != current) reset(level);
        var prior = groups.remove(message.chunk());
        if (prior != null) prior.release();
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
        group.update(mc.player.chunkPosition());
    }

    private enum Option {
        IDLE("hideIdle","cir.idle"), BOILER("liteBoiler","cir.boiler"), COBBLE("liteCobble","cir.cobble");
        final String command;
        final String key;
        Option(String command, String key) { this.command = command; this.key = key; }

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
        try {
            if (Files.isRegularFile(FILE)) {
                var properties = new java.util.Properties();
                try (var reader = Files.newBufferedReader(FILE)) { properties.load(reader); }
                if (compatible) {
                    for (Option opt : Option.values()) opt.set(Boolean.parseBoolean(properties.getProperty(opt.command)));
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            CreateCIRAddition.LOGGER.warn("Could not read {}", FILE, ex);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (current != mc.level) reset(mc.level);
        if (session == null || mc.player == null || mc.level == null) return;
        MachineEffects.tick();
        for (int i = initializing.size() - 1; i >= 0; i--) {
            var group = initializing.get(i);
            if (--group.delay > 0) continue;
            if (groups.get(group.pos.toLong()) == group) group.park(mc.level);
            initializing.remove(i);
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
        if (group != null && group.tickers != null) group.tickers.restore();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        session = null;
        enabled = false;
        MachineEffects.boiler = MachineEffects.cobble = false;
        reset(null);
    }

    private static void reset(ClientLevel level) {
        current = level;
        for (Group group : groups.values()) if (group.tickers != null) group.tickers.restore();
        initializing.clear();
        groups.clear();
        MachineEffects.clear();
        lastPlayerChunk = Long.MIN_VALUE;
    }
}
