package com.cirserver.createciraddition.mixin.sleep;

import com.cirserver.createciraddition.client.MachineEffects;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.kinetics.base.BlockBreakingMovementBehaviour;
import com.simibubi.create.content.kinetics.drill.DrillBlock;
import com.simibubi.create.content.kinetics.drill.DrillMovementBehaviour;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = BearingContraption.class, remap = false)
abstract class DrillBankMixin implements MachineEffects.DrillBank {
    @Unique private volatile byte cir$drum;
    @Unique private boolean cir$mixedBreakers;
    @Unique private List<?> cir$source;
    @Unique private List<?> cir$remaining;
    @Unique private int cir$size;
    @Unique private int cir$children;
    @Unique private int cir$generation;

    @Override public boolean cir$drillBank() {
        if (cir$drum == 0) {
            var actors = ((BearingContraption)(Object)this).getActors();
            if (actors.isEmpty()) return false;
            int drills = 0;
            if (actors.size() >= 16) {
                for (var actor : actors) {
                    var state = actor.getLeft().state();
                    if (state.getBlock() instanceof DrillBlock) drills++;
                    else if (MovementBehaviour.REGISTRY.get(state) instanceof BlockBreakingMovementBehaviour)
                        cir$mixedBreakers = true;
                }
            }
            cir$drum = (byte)(drills >= 16 ? 1 : -1);
        }
        return cir$drum > 0;
    }

    @Override public boolean cir$onlyDrillBreakers() {
        return cir$drillBank() && !cir$mixedBreakers;
    }

    @Override public List<?> cir$fallback(List<?> source, Level level) {
        // Only called by the level renderer, never the Flywheel workers. Match Create's rebuild boundary.
        var bearing = (BearingContraption)(Object)this;
        int version = bearing.getOrCreateClientContraptionLazy().childrenVersion();
        if (source == cir$source && cir$size == source.size() && cir$children == version
                && cir$generation == MachineEffects.generation) return cir$remaining;
        if (source != bearing.getActors()) return source;
        var remaining = new ArrayList<>();
        for (var actor : bearing.getActors()) {
            var context = actor.getRight();
            // The first fallback pass may have to set the world. Let Create do that before caching.
            if (context != null && context.world == null) return source;
            if (context != null && context.world == level) {
                var behaviour = MovementBehaviour.REGISTRY.get(actor.getLeft().state());
                // Exactly this class returns immediately on Flywheel. Never suppress custom behaviour.
                if (behaviour != null && behaviour.getClass() == DrillMovementBehaviour.class) continue;
            }
            remaining.add(actor);
        }
        cir$generation = MachineEffects.generation;
        cir$children = version;
        cir$source = source;
        cir$size = source.size();
        cir$remaining = remaining;
        return remaining;
    }
}
