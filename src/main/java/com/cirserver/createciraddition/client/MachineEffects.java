package com.cirserver.createciraddition.client;

import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Cosmetic limits only. Flywheel workers read the volatile flags and frame counter, never the level. */
public final class MachineEffects {
    public static volatile boolean boiler;
    public static volatile boolean cobble;
    public static volatile int epoch;
    public static int generation = 1;
    private static final ArrayList<Drum> drums = new ArrayList<>();
    private static final class Drum {
        final ControlledContraptionEntity entity;
        int lastBurst = epoch - 1;
        Drum(ControlledContraptionEntity entity) { this.entity = entity; }
    }
    public interface DrillBank {
        boolean cir$drillBank();
        java.util.List<?> cir$fallback(java.util.List<?> source, net.minecraft.world.level.Level level);
    }

    public static boolean dense(Object contraption) {
        return contraption instanceof BearingContraption && contraption instanceof DrillBank bank && bank.cir$drillBank();
    }

    public static void track(ControlledContraptionEntity entity) {
        drums.add(new Drum(entity));
    }

    static void tick() {
        epoch++;
        if (boiler) MachineVisuals.sampleShaders();
        if (!cobble) {
            if (!drums.isEmpty()) clear();
            return;
        }
        for (int i = drums.size() - 1; i >= 0; i--) if (drums.get(i).entity.isRemoved()) drums.remove(i);
    }

    public static void clear() { drums.clear(); generation++; }

    /** Only shard particles inside a dense drill rotor. Never cancel level events, sounds or changes to blocks. */
    public static boolean skipShards(BlockPos pos, BlockState state) {
        if (drums.isEmpty() || !(state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE))) return false;
        double x = pos.getX() + .5, y = pos.getY() + .5, z = pos.getZ() + .5;
        for (int i = 0; i < drums.size(); i++) {
            Drum drum = drums.get(i);
            if (drum.entity.isRemoved() || !drum.entity.getBoundingBox().contains(x,y,z)) continue;
            if (drum.lastBurst == epoch) return true;
            drum.lastBurst = epoch;
            return false;
        }
        return false;
    }
    private MachineEffects() {}
}
