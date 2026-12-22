package com.cirserver.createciraddition.mixin.rail;

import com.cirserver.createciraddition.rail.RailQueries;
import com.cirserver.createciraddition.rail.SignalPathCursor;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.station.GlobalStation;
import java.util.ArrayList;
import java.util.List;
import net.createmod.catnip.data.Couple;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Navigation.class, remap = false)
public abstract class NavigationMixin {
    @Shadow public Train train;
    @Shadow public GlobalStation destination;
    @Shadow List<Couple<TrackNode>> currentPath;

    @Unique private static final boolean[] cir$none = {};
    @Unique private static final boolean[] cir$front = {true};
    @Unique private static final boolean[] cir$back = {false};

    // Mirror the final eligibility test in findPathTo. A paused/manual train may drive either way.
    @ModifyExpressionValue(method = "findPathTo(Ljava/util/ArrayList;D)Lcom/simibubi/create/content/trains/graph/DiscoveredPath;",
        at = @At(value = "FIELD", target = "Lnet/createmod/catnip/data/Iterate;trueAndFalse:[Z"))
    private boolean[] cir$drivable(boolean[] directions, ArrayList<GlobalStation> goals, double maxCost) {
        if (!RailQueries.enabled()) return directions;
        if (goals.isEmpty()) return cir$none;
        if (train.runtime.paused) return directions;
        boolean front = train.hasForwardConductor();
        boolean back = train.doubleEnded && train.hasBackwardConductor();
        if (front && back) return directions;
        return front ? cir$front : back ? cir$back : cir$none;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lcom/simibubi/create/content/trains/entity/Navigation;controlSignalScout()Lcom/simibubi/create/content/trains/entity/TravellingPoint$ITrackSelector;"))
    private TravellingPoint.ITrackSelector cir$readOnlyScout(Navigation nav, Operation<TravellingPoint.ITrackSelector> original) {
        if (destination != null && nav.getClass() == Navigation.class && RailQueries.enabled()) {
            return new SignalPathCursor(currentPath);
        }
        return original.call(nav);
    }
}
