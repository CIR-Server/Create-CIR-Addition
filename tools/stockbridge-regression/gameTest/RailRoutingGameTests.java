package stockbridge_test;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.rail.RailQueries;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.minecart.TrainCargoManager;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.box.PackageStyles;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.display.GlobalTrainDisplayData.TrainDeparturePrediction;
import com.simibubi.create.content.trains.display.GlobalTrainDisplayData;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.graph.EdgePointStorage;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.schedule.destination.DeliverPackagesInstruction;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.schedule.destination.FetchPackagesInstruction;
import com.simibubi.create.content.trains.signal.SignalEdgeGroup;
import com.simibubi.create.content.trains.station.GlobalPackagePort;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;

@GameTestHolder("stockbridge_test")
@PrefixGameTestTemplate(false)
public final class RailRoutingGameTests {
    private static TrackNodeLocation location(Level level, int lane, int index) {
        return new TrackNodeLocation(index * 64 - 1024, 70, lane * 8).in(level);
    }

    private static void link(TrackGraph graph, TrackNode a, TrackNode b, GlobalStation station) {
        var east = new TrackEdge(a, b, null, TrackMaterial.ANDESITE);
        var west = new TrackEdge(b, a, null, TrackMaterial.ANDESITE);
        graph.putConnection(a, b, east);
        graph.putConnection(b, a, west);
        if (station != null) {
            east.getEdgeData().addPoint(graph, station);
            west.getEdgeData().addPoint(graph, station);
        }
    }

    private static TrackGraph railway(Level level) {
        var graph = new TrackGraph();
        var points = new EdgePointStorage();
        var nodes = new TrackNode[4][33];
        for (int lane = 0; lane < 4; lane++) {
            for (int i = 0; i <= 32; i++) {
                var node = new TrackNode(location(level, lane, i), lane * 33 + i, new Vec3(0, 1, 0));
                graph.addNode(node);
                nodes[lane][i] = node;
            }
            for (int i = 0; i < 32; i++) {
                var a = nodes[lane][i];
                var b = nodes[lane][i + 1];
                var station = EdgePointType.STATION.create();
                station.setId(new UUID(lane + 1, i + 1));
                station.name = "Hub " + i;
                station.blockEntityPos = BlockPos.containing(a.getLocation().getLocation()).east(32);
                station.blockEntityDimension = level.dimension();
                // First eight hubs face west. All four platforms of each hub have the same name.
                station.setLocation(i < 8 ? Couple.create(b.getLocation(), a.getLocation())
                        : Couple.create(a.getLocation(), b.getLocation()), 32);
                points.put(EdgePointType.STATION, station);
                link(graph, a, b, station);
            }
        }
        for (int i : new int[]{10, 14, 18, 22, 26}) {
            for (int lane = 0; lane < 3; lane++) {
                link(graph, nodes[lane][i], nodes[lane + 1][i + 1], null);
                link(graph, nodes[lane + 1][i], nodes[lane][i + 1], null);
            }
        }
        // Load through Create's real graph reader. Calling graph.addPoint on a test graph
        // would queue a global track sync and mark the world's railway save data dirty.
        var dimensions = new DimensionPalette();
        var tag = graph.write(level.registryAccess(), dimensions);
        tag.put("Points", points.write(level.registryAccess(), dimensions));
        return TrackGraph.read(tag, level.registryAccess(), dimensions);
    }

    private static Train train(Level level, TrackGraph graph, int lane, int index) {
        var a = graph.locateNode(location(level, lane, index));
        var b = graph.locateNode(location(level, lane, index + 1));
        var edge = graph.getConnectionsFrom(a).get(b);
        var bogey = (AbstractBogeyBlock<?>) BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("create", "small_bogey"));
        var carriage = new Carriage(new CarriageBogey(bogey, false, null,
                new TravellingPoint(a, b, edge, 8, false),
                new TravellingPoint(a, b, edge, 6, false)), null, 0);
        carriage.presentConductors = Couple.create(true, false);
        var train = new Train(UUID.randomUUID(), null, graph, List.of(carriage), List.of(), false, 0);
        train.runtime.paused = false;
        return train;
    }

    private static DiscoveredPath compare(GameTestHelper test, String label, Supplier<DiscoveredPath> route) {
        CirConfig.RAILWAY_OPTIMIZATIONS.set(false);
        var base = route.get();
        CirConfig.RAILWAY_OPTIMIZATIONS.set(true);
        var patched = route.get();
        test.assertTrue((base == null) == (patched == null), label + ": reachability changed");
        if (base == null) return null;
        test.assertTrue(base.destination == patched.destination && base.distance == patched.distance
                        && base.cost == patched.cost && base.path.size() == patched.path.size(),
                label + ": platform, signed distance, cost or junction count changed");
        for (int i = 0; i < base.path.size(); i++) {
            var expected = base.path.get(i);
            var actual = patched.path.get(i);
            test.assertTrue(expected.getFirst() == actual.getFirst() && expected.getSecond() == actual.getSecond(),
                    label + ": different junction at " + i);
        }
        return patched;
    }

    private static DiscoveredPath schedule(GameTestHelper test, Train train, String name) {
        var instruction = new DestinationInstruction();
        instruction.getData().putString("Text", name);
        return compare(test, name, () -> instruction.start(train.runtime, test.getLevel()));
    }

    private static void departures(GameTestHelper test, Train train) {
        var displays = GlobalTrainDisplayData.statusByDestination;
        String prefix = "CIR-Test-" + UUID.randomUUID() + "-";
        try {
            for (int i = 0; i < 128; i++) {
                String stop = prefix + i;
                displays.put(stop, List.of(new TrainDeparturePrediction(train, 400 - i, Component.empty(), stop)));
            }
            CirConfig.RAILWAY_OPTIMIZATIONS.set(false);
            var baseline = GlobalTrainDisplayData.prepare(prefix + "*", 12);
            CirConfig.RAILWAY_OPTIMIZATIONS.set(true);
            var actual = GlobalTrainDisplayData.prepare(prefix + "*", 12);
            test.assertTrue(baseline.size() == 12 && baseline.equals(actual), "Departure order changed");
            test.assertTrue(GlobalTrainDisplayData.prepare(prefix + 9, 12).size() == 1, "Stale display filter");
        } finally {
            for (int i = 0; i < 128; i++) displays.remove(prefix + i);
        }
    }

    // Interleave the two paths and use the same live graph. Timings are diagnostic, never a pass condition.
    private static void measureRoutes(GameTestHelper test, List<Train> trains) {
        var instruction = new DestinationInstruction();
        instruction.getData().putString("Text", "Hub 31");
        long[][] samples = new long[2][9];
        for (int round = -5; round < samples[0].length; round++) {
            for (int order = 0; order < 2; order++) {
                int mode = order ^ (round & 1);
                CirConfig.RAILWAY_OPTIMIZATIONS.set(mode == 1);
                long start = System.nanoTime();
                for (var train : trains) {
                    var path = instruction.start(train.runtime, test.getLevel());
                    if (path == null || !path.destination.name.equals("Hub 31")) throw new AssertionError("Route lost");
                }
                if (round >= 0) samples[mode][round] = System.nanoTime() - start;
            }
        }
        for (var row : samples) Arrays.sort(row);
        CreateCIRAddition.LOGGER.info("Routing 16 trains on 4 tracks / 128 stations, median ns/batch: off {}, on {}",
                samples[0][4], samples[1][4]);
    }

    private static void packagesAndSignal(GameTestHelper test, Train train) {
        var fetch = new FetchPackagesInstruction();
        fetch.getData().putString("Text", "CIR *");
        for (int lane = 1; lane <= 4; lane++) {
            var station = train.graph.getPoint(EdgePointType.STATION, new UUID(lane, 32));
            var port = new GlobalPackagePort();
            port.address = "Other";
            for (int slot = 0; slot < port.offlineBuffer.getSlots(); slot++) {
                var box = PackageStyles.getDefaultBox().copy();
                PackageItem.addAddress(box, "CIR " + slot);
                port.offlineBuffer.setStackInSlot(slot, box);
            }
            station.connectedPorts.put(station.blockEntityPos, port);
        }
        var path = compare(test, "72 packages", () -> fetch.start(train.runtime, test.getLevel()));
        test.assertTrue(path != null && path.path.size() >= 2, "Missing package route across junctions");
        var cargo = new ItemStackHandler(24);
        var carriage = train.carriages.getFirst();
        var previous = carriage.storage;
        for (int slot = 0; slot < cargo.getSlots(); slot++) {
            var parcel = PackageStyles.getDefaultBox().copy();
            PackageItem.addAddress(parcel, "Other");
            cargo.setStackInSlot(slot, parcel);
        }
        carriage.storage = new TrainCargoManager() {
            private final CombinedInvWrapper items = new CombinedInvWrapper(cargo);
            @Override public CombinedInvWrapper getAllItems() { return items; }
        };
        try {
            var deliver = new DeliverPackagesInstruction();
            var destination = compare(test, "Delivery", () -> deliver.start(train.runtime, test.getLevel()));
            test.assertTrue(destination != null && destination.destination == path.destination,
                    "Delivery chose a different equivalent platform");
        } finally {
            carriage.storage = previous;
        }
        var saved = List.copyOf(path.path);
        // Force a red light on the selected edge at the second fork, after pathfinding.
        var fork = saved.get(1);
        var signal = EdgePointType.SIGNAL.create();
        signal.setId(UUID.randomUUID());
        signal.setLocation(Couple.create(fork.getFirst().getLocation(), fork.getSecond().getLocation()), 2);
        signal.blockEntities.getFirst().put(BlockPos.ZERO, true);
        var group = new SignalEdgeGroup(UUID.randomUUID());
        signal.setGroup(true, group.id);
        train.graph.getConnection(fork).getEdgeData().addPoint(train.graph, signal);
        test.assertTrue(Create.RAILWAYS.signalEdgeGroups.putIfAbsent(group.id, group) == null, "Duplicate group");
        try {
            double distance = -1;
            for (boolean enabled : new boolean[]{false, true}) {
                CirConfig.RAILWAY_OPTIMIZATIONS.set(enabled);
                train.navigation.startNavigation(path);
                train.fuelTicks = 10;
                train.speed = Math.sqrt(2 * train.acceleration() * path.distance);
                train.navigation.tick(test.getLevel());
                var waiting = train.navigation.waitingForSignal;
                test.assertTrue(waiting != null && signal.getId().equals(waiting.getFirst()),
                        "Signal scout chose a different branch");
                test.assertTrue(path.path.equals(saved), "Scout consumed the real train path");
                if (enabled) test.assertTrue(train.navigation.distanceToSignal == distance, "Red light moved");
                distance = train.navigation.distanceToSignal;
            }
        } finally {
            Create.RAILWAYS.signalEdgeGroups.remove(group.id, group);
        }
    }

    @GameTest(template = "hopper_counter", batch = "rail_routing")
    public static void parallelPlatformsAndDirections(GameTestHelper test) {
        var config = CirConfig.RAILWAY_OPTIMIZATIONS;
        boolean old = config.get();
        test.assertTrue(config.getDefault(), "Rail routing must default to enabled");
        var graph = railway(test.getLevel());
        test.assertTrue(graph.getPoints(EdgePointType.STATION).size() == 128, "Missing stations");
        var trains = new ArrayList<Train>();
        try {
            // Expose all 16 trains to Navigation.search's real edge congestion penalties,
            // synchronously, without spawning entities or registering a graph in the world.
            for (int lane = 0; lane < 4; lane++) {
                for (int i = 8; i <= 20; i += 4) {
                    var t = train(test.getLevel(), graph, lane, i);
                    test.assertTrue(Create.RAILWAYS.trains.putIfAbsent(t.id, t) == null, "Duplicate train id");
                    trains.add(t);
                }
            }
            for (var t : trains) {
                var route = schedule(test, t, "Hub 31");
                test.assertTrue(route != null && route.distance > 0 && !route.path.isEmpty()
                        && route.destination.name.equals("Hub 31"), "No route through junctions");
            }
            var t = trains.getFirst();
            departures(test, t);
            measureRoutes(test, trains);
            var platform = graph.getPoint(EdgePointType.STATION, new UUID(1, 9));
            var direct = schedule(test, t, "Hub 8");
            test.assertTrue(direct != null && direct.destination == platform, "Dropped reachable duplicate name");
            platform.name = "CIR 新站";
            test.assertTrue(schedule(test, t, "Hub 8") == null, "Stale name after rename");
            var renamed = schedule(test, t, "CIR *");
            test.assertTrue(renamed != null && renamed.destination == platform, "Renamed wildcard target missing");
            test.assertTrue(schedule(test, t, "Does not exist") == null, "Unknown destination matched");
            test.assertTrue(compare(test, "Empty", () -> t.navigation.findPathTo(new ArrayList<>(),
                    Double.MAX_VALUE)) == null, "Unexpected empty-list route");
            var repeated = new ArrayList<GlobalStation>();
            for (int i = 0; i < 64; i++) {
                repeated.add(graph.getPoint(EdgePointType.STATION, new UUID(1 + i % 4, 32)));
            }
            var candidates = List.copyOf(repeated);
            test.assertTrue(RailQueries.unique(repeated).equals(candidates.subList(0, 4)),
                    "Duplicate removal merged different platforms or changed their order");
            test.assertTrue(compare(test, "Repeated targets", () -> t.navigation.findPathTo(repeated,
                    Double.MAX_VALUE)) != null && repeated.equals(candidates), "Changed caller's station list");
            test.assertTrue(schedule(test, t, "Hub 7") == null, "Single-ended train reversed");
            t.doubleEnded = true;
            test.assertTrue(schedule(test, t, "Hub 7") == null, "Missing reverse conductor ignored");
            t.carriages.getFirst().presentConductors = Couple.create(true, true);
            var reverse = schedule(test, t, "Hub 7");
            test.assertTrue(reverse != null && reverse.distance < 0, "Reverse platform unreachable");
            var both = schedule(test, t, "Hub *");
            test.assertTrue(both != null, "Bidirectional wildcard failed");
            t.carriages.getFirst().presentConductors = Couple.create(false, true);
            test.assertTrue(schedule(test, t, "Hub 31") == null, "Missing forward conductor ignored");
            t.carriages.getFirst().presentConductors = Couple.create(false, false);
            t.doubleEnded = false;
            t.runtime.paused = true;
            var west = graph.getPoint(EdgePointType.STATION, new UUID(1, 8));
            var manual = compare(test, "Manual", () -> t.navigation.findPathTo(west, -1));
            test.assertTrue(manual != null && manual.distance < 0, "Manual reverse lost with paused schedule");
            packagesAndSignal(test, trains.get(4));
        } finally {
            for (var t : trains) Create.RAILWAYS.trains.remove(t.id, t);
            config.set(old);
        }
        test.succeed();
    }
}
