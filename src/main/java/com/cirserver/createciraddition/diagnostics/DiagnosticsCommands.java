package com.cirserver.createciraddition.diagnostics;

import com.cirserver.createciraddition.CreateCIRAddition;
import net.minecraft.commands.arguments.DimensionArgument;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

@EventBusSubscriber(modid = CreateCIRAddition.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class DiagnosticsCommands {
    private static final int DEFAULT_TICKS = 100;
    private static final int MAX_TICKS = 1200;

    private DiagnosticsCommands() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void register(RegisterCommandsEvent event) {
        // Add a child after other mods have registered their /profile command and permission.
        event.getDispatcher().register(literal("profile")
                .then(literal("create")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> CreateProfiler.start(context.getSource(), DEFAULT_TICKS))
                        .then(argument("ticks", integer(20, MAX_TICKS))
                                .executes(context -> CreateProfiler.start(context.getSource(),
                                        getInteger(context, "ticks"))))
                        .then(literal("chunkloads")
                                .executes(context -> ChunkLoadReport.show(context.getSource(), null))
                                .then(argument("dimension", DimensionArgument.dimension())
                                        .executes(context -> ChunkLoadReport.show(context.getSource(),
                                                DimensionArgument.getDimension(context, "dimension")))))));
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        CreateProfiler.endTick(event.getServer());
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        CreateProfiler.stop(event.getServer());
    }
}
