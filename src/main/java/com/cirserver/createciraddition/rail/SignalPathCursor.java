package com.cirserver.createciraddition.rail;

import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import java.util.List;
import java.util.Map.Entry;
import net.createmod.catnip.data.Couple;
import net.createmod.catnip.data.Pair;

/** Only used by the synchronous signal scan inside Navigation.tick. Never takes ownership of the train path. */
public final class SignalPathCursor implements TravellingPoint.ITrackSelector {
    private final Couple<TrackNode>[] path;
    private int next;

    @SuppressWarnings("unchecked")
    public SignalPathCursor(List<Couple<TrackNode>> path) {
        // The train worker can overlap manual control on the server thread. Keep Create's
        // snapshot boundary, but never shift the remaining route at each visited junction.
        this.path = path.toArray(Couple[]::new);
    }

    @Override
    public Entry<TrackNode, TrackEdge> apply(TrackGraph graph, Pair<Boolean, List<Entry<TrackNode, TrackEdge>>> choice) {
        var options = choice.getSecond();
        if (next < path.length) {
            TrackEdge wanted = graph.getConnection(path[next]);
            for (var option : options) {
                if (option.getValue() == wanted) {
                    next++;
                    return option;
                }
            }
        }
        return options.getFirst();
    }
}
