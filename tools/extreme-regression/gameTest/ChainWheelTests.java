package cir_extreme_tests;

import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorPackage;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorRoutingTable;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Tick native Create conveyors synchronously. Only the drive speed and peer capacity are controlled. */
@GameTestHolder("neoforge_carpet_test")
@PrefixGameTestTemplate(false)
public class ChainWheelTests {
    private static final BlockPos EAST = new BlockPos(5, 0, 0);
    private static final BlockPos WEST = new BlockPos(-5, 0, 0);
    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", id)).defaultBlockState();
    }

    private static final class Wheel extends ChainConveyorBlockEntity {
        int probes;
        float rpm = 16;
        boolean open = true;
        Wheel(ChainConveyorBlockEntity original) {
            super(original.getType(),original.getBlockPos(),original.getBlockState());
        }
        @Override public float getSpeed() { return rpm; }
        @Override public boolean canAcceptMorePackagesFromOtherConveyor() {
            probes++;
            return open && super.canAcceptMorePackagesFromOtherConveyor();
        }
    }
    private static final class Routes extends ChainConveyorRoutingTable {
        int queries;
        @Override public BlockPos getExitFor(ItemStack stack) {
            queries++;
            return super.getExitFor(stack);
        }
    }
    private static Wheel wheel(ServerLevel level, BlockPos pos, BlockPos offset) {
        level.setBlockAndUpdate(pos,block("chain_conveyor"));
        var wheel = new Wheel((ChainConveyorBlockEntity) level.getBlockEntity(pos));
        level.setBlockEntity(wheel);
        wheel.connections.add(offset);
        wheel.prepareStats();
        return wheel;
    }
    private static ChainConveyorPackage box(float position) {
        var stack = PackageItem.containing(List.of(new ItemStack(Items.DIAMOND)));
        PackageItem.addAddress(stack, "CIR-test");
        return new ChainConveyorPackage(position,stack);
    }

    @GameTest(template = "hopper_counter", batch = "cir_chain")
    public static void wheelRouting(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos start = test.absolutePos(BlockPos.ZERO).above(18);
        Wheel wheel = wheel(level,start,EAST);
        Wheel end = wheel(level,start.offset(EAST),WEST);
        float tangent = wheel.connectionStats.get(EAST).tangentAngle();
        var parcel = box(tangent - 1);
        wheel.addLoopingPackage(parcel);
        wheel.tick();
        test.assertTrue(wheel.getLoopingPackages().contains(parcel) && end.probes == 0,
                "unrouted package probed another wheel or left the loop");
        var routes = new Routes();
        wheel.routingTable = routes;
        routes.receivePortInfo("wrong", EAST);
        parcel.chainPosition = tangent - 16;
        for (int t = 0; t < 4; t++) wheel.tick();
        test.assertTrue(routes.queries == 0 && end.probes == 0, "looked up exit before crossing");
        parcel.chainPosition = tangent - 1;
        wheel.tick();
        test.assertTrue(routes.queries == 1 && wheel.getLoopingPackages().contains(parcel), "wrong address departed");
        routes.receivePortInfo("CIR-*", EAST);
        end.open = false;
        parcel.chainPosition = tangent - 1;
        wheel.tick();
        test.assertTrue(routes.queries == 1 && wheel.getLoopingPackages().contains(parcel), "full peer accepted a parcel");
        end.open = true;
        parcel.chainPosition = tangent - 1;
        wheel.tick();
        test.assertTrue(routes.queries == 2 && end.probes == 3 && wheel.getLoopingPackages().isEmpty()
                && wheel.getTravellingPackages().get(EAST).contains(parcel), "route did not resume after capacity returned");
        for (int t = 0; t < 5; t++) wheel.tick();
        test.assertTrue(routes.queries == 2 && end.probes == 3 && parcel.chainPosition > 0, "routing in flight");
        parcel.chainPosition = wheel.connectionStats.get(EAST).chainLength() - .01f;
        wheel.tick();
        test.assertTrue(end.getLoopingPackages().contains(parcel) && wheel.getTravellingPackages().get(EAST).isEmpty(),
                "not handed off exactly once");
        end.getLoopingPackages().clear();
        wheel.addTravellingPackage(box(1), EAST);
        wheel.rpm = -16;
        wheel.tick();
        test.assertTrue(wheel.getTravellingPackages().get(EAST).isEmpty()
                && end.getTravellingPackages().get(WEST).size() == 1, "reversal lost or duplicated a parcel");
        end.getTravellingPackages().get(WEST).clear();
        level.removeBlock(start,false);
        level.removeBlock(start.offset(EAST),false);
        test.succeed();
    }

    @GameTest(template = "hopper_counter", batch = "cir_chain")
    public static void directFrogport(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos start = test.absolutePos(BlockPos.ZERO).above(24);
        Wheel wheel = wheel(level,start,EAST);
        Wheel end = wheel(level,start.offset(EAST),WEST);
        BlockPos port = new BlockPos(2,-1,0);
        level.setBlockAndUpdate(start.offset(port),block("package_frogport"));
        var frog = (FrogportBlockEntity) level.getBlockEntity(start.offset(port));
        wheel.travelPorts.put(port,new ChainConveyorBlockEntity.ConnectedPort(1, EAST, "CIR-test"));
        wheel.addTravellingPackage(box(.99f),EAST);
        wheel.tick();
        test.assertTrue(frog.isAnimationInProgress() && wheel.getTravellingPackages().get(EAST).isEmpty()
                && end.getLoopingPackages().isEmpty(), "in-line delivery was skipped");
        level.removeBlock(start.offset(port),false);
        level.removeBlock(start,false);
        level.removeBlock(start.offset(EAST),false);
        test.succeed();
    }
}
