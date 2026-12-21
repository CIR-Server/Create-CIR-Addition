package com.cirserver.createciraddition.network;

import com.cirserver.createciraddition.sleep.MachineSleep;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

/** A complete replacement for one watched chunk. An empty list removes the old group. */
public record MachineSleepPayload(ResourceLocation dimension, long chunk, List<BlockPos> positions)
        implements CustomPacketPayload {
    public static final Type<MachineSleepPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("create_cir_addition", "idle_machine"));
    public MachineSleepPayload {
        positions = List.copyOf(positions);
        if (positions.size() > MachineSleep.MAX_MEMBERS) throw new IllegalArgumentException("machine too large");
        for (var position : positions) {
            if (ChunkPos.asLong(position) != chunk) throw new IllegalArgumentException("machine spans chunks");
        }
    }
    public static final StreamCodec<FriendlyByteBuf, MachineSleepPayload> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeResourceLocation(value.dimension);
                buf.writeLong(value.chunk);
                buf.writeVarInt(value.positions.size());
                for (var pos : value.positions) buf.writeBlockPos(pos);
            }, buf -> {
                var dimension = buf.readResourceLocation();
                long chunk = buf.readLong();
                int count = buf.readVarInt();
                if (count < 0 || count > MachineSleep.MAX_MEMBERS) throw new IllegalArgumentException("invalid group");
                var positions = new ArrayList<BlockPos>(count);
                for (int i = 0; i < count; i++) positions.add(buf.readBlockPos());
                return new MachineSleepPayload(dimension, chunk, positions);
            });

    @Override public Type<MachineSleepPayload> type() { return TYPE; }
}
