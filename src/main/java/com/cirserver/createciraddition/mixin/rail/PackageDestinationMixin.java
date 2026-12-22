package com.cirserver.createciraddition.mixin.rail;

import com.cirserver.createciraddition.rail.RailQueries;
import com.simibubi.create.content.trains.schedule.destination.DeliverPackagesInstruction;
import com.simibubi.create.content.trains.schedule.destination.FetchPackagesInstruction;
import com.simibubi.create.content.trains.station.GlobalStation;
import java.util.ArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = {FetchPackagesInstruction.class, DeliverPackagesInstruction.class}, remap = false)
public abstract class PackageDestinationMixin {
    @ModifyArg(method = "start", index = 0, at = @At(value = "INVOKE",
        target = "Lcom/simibubi/create/content/trains/entity/Navigation;findPathTo(Ljava/util/ArrayList;D)Lcom/simibubi/create/content/trains/graph/DiscoveredPath;"))
    private ArrayList<GlobalStation> cir$uniquePlatforms(ArrayList<GlobalStation> matches) {
        return RailQueries.enabled() ? RailQueries.unique(matches) : matches;
    }
}
