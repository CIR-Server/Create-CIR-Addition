package com.cirserver.createciraddition.diagnostics;

import com.cirserver.createciraddition.i18n.CirLanguage;
import com.cirserver.createciraddition.mixin.profile.ForcedTicketOwnerAccess;
import com.simibubi.create.Create;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.neoforged.fml.ModList;

/** Read-only snapshot of explicit vanilla, NeoForge and Sable world-chunk tickets. */
final class ChunkLoadReport {
    private static final ResourceLocation VANILLA = ResourceLocation.withDefaultNamespace("forceload");
    private static final ResourceLocation POWER_LOADER = ResourceLocation.fromNamespaceAndPath("create_power_loader", "chunk_load_manager");
    private static final ResourceLocation SABLE = ResourceLocation.fromNamespaceAndPath("sable", "physics");
    private static final int MAX_OWNERS = 8;
    private static final int MAX_HOTSPOTS = 5;
    private static final int MAX_OWNERS_PER_HOTSPOT = 3;

    private ChunkLoadReport() {}

    static int show(CommandSourceStack source, ServerLevel selected) {
        CirLanguage language = CirLanguage.forSource(source);
        Iterable<ServerLevel> levels = selected == null ? source.getServer().getAllLevels() : List.of(selected);
        boolean hasSable = ModList.get().isLoaded("sable");
        boolean displayed = false;
        boolean incomplete = false;
        send(source, language.text("cir.chunkloads.heading").withStyle(ChatFormatting.GOLD));

        for (ServerLevel level : levels) {
            Map<Owner, LongSet> tickets = new HashMap<>();
            var saved = level.getDataStorage().get(ForcedChunksSavedData.factory(), ForcedChunksSavedData.FILE_ID);
            if (saved != null) {
                add(tickets, new Owner(VANILLA, null), saved.getChunks());
                var blocks = saved.getBlockForcedChunks();
                var entities = saved.getEntityForcedChunks();
                addNeoForgeTickets(tickets, blocks.getChunks());
                addNeoForgeTickets(tickets, blocks.getTickingChunks());
                addNeoForgeTickets(tickets, entities.getChunks());
                addNeoForgeTickets(tickets, entities.getTickingChunks());
            }
            SableDiagnostics.Snapshot sable = hasSable ? SableDiagnostics.snapshot(level) : null;
            if (hasSable && sable == null) {
                incomplete = true;
            }
            if (sable != null) {
                sable.chunks().forEach((id, chunks) -> add(tickets, new Owner(SABLE, id), chunks));
            }
            if (!tickets.isEmpty() || selected != null) {
                displayed = true;
                showLevel(source, language, level, tickets, sable);
            }
        }

        if (!displayed) {
            send(source, language.text("cir.chunkloads.empty"));
        }
        if (incomplete) {
            send(source, language.text("cir.chunkloads.sable_unavailable").withStyle(ChatFormatting.YELLOW));
        }
        return 1;
    }

    private static void addNeoForgeTickets(Map<Owner, LongSet> tickets, Map<?, LongSet> source) {
        source.forEach((owner, chunks) -> {
            var key = (ForcedTicketOwnerAccess) owner;
            add(tickets, new Owner(key.cir$controllerId(), key.cir$ticketOwner()), chunks);
        });
    }

    private static void add(Map<Owner, LongSet> tickets, Owner owner, LongSet chunks) {
        if (!chunks.isEmpty()) {
            tickets.computeIfAbsent(owner, key -> new LongOpenHashSet()).addAll(chunks);
        }
    }

    private static void showLevel(CommandSourceStack source, CirLanguage language, ServerLevel level,
                                  Map<Owner, LongSet> tickets, SableDiagnostics.Snapshot sable) {
        var counts = new Long2IntOpenHashMap();
        tickets.values().forEach(chunks -> chunks.forEach((long chunk) -> counts.addTo(chunk, 1)));
        var hot = new ArrayList<Hotspot>();
        for (var entry : counts.long2IntEntrySet()) {
            if (entry.getIntValue() > 1) {
                hot.add(new Hotspot(entry.getLongKey(), entry.getIntValue()));
            }
        }
        hot.sort(Comparator.comparingInt(Hotspot::owners).reversed().thenComparingLong(Hotspot::chunk));
        send(source, language.text("cir.chunkloads.dimension", level.dimension().location().toString(),
                counts.size(), tickets.size(), hot.size()).withStyle(ChatFormatting.YELLOW));

        var ordered = new ArrayList<>(tickets.entrySet());
        ordered.sort(Comparator.<Map.Entry<Owner, LongSet>>comparingInt(entry -> entry.getValue().size())
                .reversed().thenComparing(entry -> entry.getKey().controller.toString())
                .thenComparing(entry -> String.valueOf(entry.getKey().key)));
        Map<Owner, Component> labels = new HashMap<>();
        ordered.stream().limit(MAX_OWNERS).forEach(entry ->
                send(source, language.text("cir.chunkloads.source", label(labels, entry.getKey(), language, level, sable),
                        entry.getValue().size())));
        if (ordered.size() > MAX_OWNERS) {
            send(source, language.text("cir.chunkloads.other_sources", ordered.size() - MAX_OWNERS));
        }

        hot.stream().limit(MAX_HOTSPOTS).forEach(entry -> {
            ChunkPos chunk = new ChunkPos(entry.chunk);
            var owners = Component.empty();
            int shown = 0;
            for (var owner : ordered) {
                if (owner.getValue().contains(entry.chunk)) {
                    if (shown > 0) {
                        owners.append(" · ");
                    }
                    owners.append(label(labels, owner.getKey(), language, level, sable));
                    if (++shown == MAX_OWNERS_PER_HOTSPOT) {
                        break;
                    }
                }
            }
            if (entry.owners > shown) {
                owners.append(" ").append(language.text("cir.chunkloads.more_here", entry.owners - shown));
            }
            send(source, language.text("cir.chunkloads.hotspot", chunk.x, chunk.z, entry.owners, owners)
                    .withStyle(ChatFormatting.AQUA));
        });
        if (hot.size() > MAX_HOTSPOTS) {
            send(source, language.text("cir.chunkloads.other_hotspots", hot.size() - MAX_HOTSPOTS));
        }
    }

    private static Component label(Map<Owner, Component> labels, Owner owner, CirLanguage language, ServerLevel level,
                                   SableDiagnostics.Snapshot sable) {
        return labels.computeIfAbsent(owner, value -> {
            if (value.controller.equals(VANILLA)) {
                return language.text("cir.chunkloads.vanilla");
            }
            if (value.controller.equals(SABLE) && value.key instanceof UUID id) {
                return describeSable(language, sable, id, language.text("cir.chunkloads.sable"));
            }
            if (value.key instanceof BlockPos pos) {
                if (value.controller.equals(POWER_LOADER) && sable != null) {
                    UUID ship = SableDiagnostics.structureAtPlot(level, pos);
                    if (ship != null) {
                        return describeSable(language, sable, ship, language.text("cir.chunkloads.powerloader_on_sable"));
                    }
                }
                return language.text("cir.chunkloads.block", value.controller.toString(), pos.toShortString());
            }
            if (value.controller.equals(POWER_LOADER) && value.key instanceof UUID id) {
                var train = Create.RAILWAYS.trains.get(id);
                if (train != null) {
                    return language.text("cir.chunkloads.train", train.name, id.toString());
                }
                if (level.getEntity(id) instanceof com.simibubi.create.content.contraptions.AbstractContraptionEntity entity) {
                    return language.text("cir.chunkloads.contraption",
                            entity.blockPosition().toShortString(), id.toString());
                }
            }
            return language.text("cir.chunkloads.identifier", value.controller.toString(), String.valueOf(value.key));
        });
    }

    private static Component describeSable(CirLanguage language, SableDiagnostics.Snapshot sable, UUID id,
                                           Component kind) {
        var structure = sable == null ? null : sable.structures().get(id);
        if (structure == null) {
            return language.text("cir.chunkloads.named", kind, id.toString());
        }
        String name = structure.name().isBlank() ? id.toString() : structure.name() + " (" + id + ")";
        return language.text("cir.chunkloads.structure", kind, name, structure.position().toShortString());
    }

    private static void send(CommandSourceStack source, Component message) {
        source.sendSuccess(() -> message, false);
    }

    private record Owner(ResourceLocation controller, Object key) {}

    private record Hotspot(long chunk, int owners) {}
}
