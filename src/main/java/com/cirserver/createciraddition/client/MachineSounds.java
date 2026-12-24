package com.cirserver.createciraddition.client;

import com.cirserver.createciraddition.client.MachineSoundBatch.Layer;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.kinetics.drill.DrillBlock;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Only the client game thread queues or plays sounds. No interception of the global sound engine. */
public final class MachineSounds {
    private static final MachineSoundBatch batch = new MachineSoundBatch();
    private static final LongOpenHashSet hits = new LongOpenHashSet();
    private static ClientLevel world;
    private static BlockPos breaking;
    private static boolean playing;

    private MachineSounds() {}

    private static boolean queue(Level level, Layer layer, double x, double y, double z,
                                 float volume, float pitch, long seed) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || playing || level != mc.level || mc.player == null || mc.isPaused()) return false;
        if (world != mc.level) {
            clear();
            world = mc.level;
        }
        double distanceSq = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z);
        return batch.add(layer, x, y, z, volume, pitch, seed, distanceSq);
    }

    public static boolean hiss(Level level, double x, double y, double z, SoundEvent sound, SoundSource source,
                               float volume, float pitch, boolean delayed) {
        return MachineEffects.boiler && !delayed && sound == SoundEvents.CANDLE_EXTINGUISH
                && source == SoundSource.BLOCKS && queue(level, Layer.HISS, x, y, z, volume, pitch, 0);
    }

    public static boolean steam(AllSoundEvents.SoundEntry entry, Level level, Vec3i pos,
                                float volume, float pitch, boolean delayed) {
        // Create's SoundPool reuses a MutableBlockPos.
        return MachineEffects.boiler && !delayed && entry == AllSoundEvents.STEAM
                && queue(level, Layer.STEAM, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, volume, pitch, 0);
    }

    public static boolean hit(ClientLevel level, double x, double y, double z, Holder<SoundEvent> sound,
                              SoundSource category, float volume, float pitch, long seed) {
        if (!MachineEffects.cobble || volume != .25f || pitch != 1f || sound.value() != SoundEvents.STONE_HIT
                || hits.size() >= 4096) return false;
        BlockPos pos = BlockPos.containing(x, y, z);
        if (x != pos.getX() + .5 || y != pos.getY() + .5 || z != pos.getZ() + .5) return false;

        Layer layer;
        if (category == SoundSource.NEUTRAL && MachineEffects.nearDrills(level, x, y, z)) {
            layer = Layer.ROTOR_HIT;
        } else if (category == SoundSource.BLOCKS && level.hasChunkAt(pos)) {
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof DrillBlock)) return false;
            pos = pos.relative(state.getValue(DrillBlock.FACING));
            layer = Layer.FIXED_HIT;
        } else return false;

        if (!queue(level, layer, x, y, z, volume, pitch, seed)) return false;
        hits.add(pos.asLong());
        return true;
    }

    /** Event 2001 has no source. Only match a network event at a drill's target in the same tick. */
    public static boolean beginBreak(ClientLevel level, BlockPos pos, int data) {
        if (!MachineEffects.cobble || world != level || breaking != null || !hits.remove(pos.asLong())) return false;
        var state = Block.stateById(data);
        if (!state.is(Blocks.COBBLESTONE) && !state.is(Blocks.STONE)) return false;
        breaking = pos;
        return true;
    }

    public static void endBreak() { breaking = null; }

    public static boolean stoneBreak(ClientLevel level, BlockPos pos, SoundEvent sound, SoundSource category,
                                     float volume, float pitch, boolean delayed) {
        return breaking == pos && !delayed && sound == SoundEvents.STONE_BREAK && category == SoundSource.BLOCKS
                && queue(level, Layer.BREAK, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, volume, pitch, 0);
    }

    static void flush(Minecraft mc) {
        if (world == null) return;
        if (mc.level != world || mc.player == null || mc.isPaused()) {
            clear();
            return;
        }
        playing = true;
        try {
            for (int i = 0; i < batch.size(); i++) {
                var group = batch.get(i);
                float volume = group.gainAdjustedVolume();
                switch (group.layer) {
                    case STEAM -> AllSoundEvents.STEAM.playAt(world, group.x, group.y, group.z, volume, group.pitch, false);
                    case HISS, BREAK -> world.playLocalSound(group.x, group.y, group.z,
                            group.layer == Layer.HISS ? SoundEvents.CANDLE_EXTINGUISH : SoundEvents.STONE_BREAK,
                            SoundSource.BLOCKS, volume, group.pitch, false);
                    case ROTOR_HIT, FIXED_HIT -> world.playSeededSound(mc.player, group.x, group.y, group.z,
                            SoundEvents.STONE_HIT,
                            group.layer == Layer.ROTOR_HIT ? SoundSource.NEUTRAL : SoundSource.BLOCKS,
                            volume, group.pitch, group.seed);
                }
            }
        } finally {
            playing = false;
            clear();
        }
    }

    static void clear() {
        hits.clear();
        batch.clear();
        world = null;
        breaking = null;
    }
}
