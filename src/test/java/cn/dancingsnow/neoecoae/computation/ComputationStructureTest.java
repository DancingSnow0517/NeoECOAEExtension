package cn.dancingsnow.neoecoae.computation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cn.dancingsnow.neoecoae.block.computation.EcoComputationCoolingControllerBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationThreadingCoreBlock;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.computation.ComputationStructures;
import cn.dancingsnow.neoecoae.multiblock.MatchResult;
import cn.dancingsnow.neoecoae.multiblock.OwnershipRegistry;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureMatcher;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import cn.dancingsnow.neoecoae.multiblock.WorldView;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class ComputationStructureTest {

    @Test
    void matchesAllFacingsAndMirroredOrientations(MinecraftServer server) {
        StructureSpec<BlockState> spec = ComputationStructures.computationSystem(NETiers.L4.get());
        BlockPos origin = new BlockPos(12, 64, -8);

        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (boolean mirrored : new boolean[] {false, true}) {
                StructureOrientation orientation = StructureOrientation.of(facing, mirrored);
                Map<BlockPos, BlockState> world = buildCanonical(spec, origin, orientation, 4);

                MatchResult<BlockState> result = StructureMatcher.match(
                    spec, mapView(world), new OwnershipRegistry(), origin, facing
                );
                assertEquals(
                    MatchResult.Status.FORMED,
                    result.status(),
                    "Expected match for facing=" + facing + " mirrored=" + mirrored
                );
                assertEquals(4, result.repeats());
                assertEquals(mirrored, result.orientation().mirrored());
                assertEquals(8, countRole(result, SlotRole.DRIVE));
                assertEquals(4, countRole(result, SlotRole.TRANSMITTER));
                assertEquals(4, countRole(result, SlotRole.THREADING_CORE));
                assertEquals(8, countRole(result, SlotRole.PARALLEL_CORE));
                assertEquals(1, countRole(result, SlotRole.COOLING_MODULE));
                assertEquals(1, countRole(result, SlotRole.INTERFACE));
            }
        }
    }

    @Test
    void enforcesTierLimitsAndL9SwitchPresets(MinecraftServer server) {
        StructureSpec<BlockState> l4Spec = ComputationStructures.computationSystem(NETiers.L4.get());
        StructureSpec<BlockState> l9Spec = ComputationStructures.computationSystem(NETiers.L9.get());
        BlockPos origin = BlockPos.ZERO;
        StructureOrientation north = StructureOrientation.of(Direction.NORTH, false);

        // L4 rejects L9 threading core
        Map<BlockPos, BlockState> l4World = buildCanonical(l4Spec, origin, north, 2);
        BlockPos threadPos = north.localToWorld(origin, new BlockPos(-2, 0, 1));
        l4World.put(
            threadPos,
            ComputationContent.COMPUTATION_THREADING_CORE_L9.get().defaultBlockState()
                .setValue(EcoComputationThreadingCoreBlock.FACING, Direction.SOUTH)
        );
        assertEquals(
            MatchResult.Status.INVALID_STRUCTURE,
            StructureMatcher.match(l4Spec, mapView(l4World), new OwnershipRegistry(), origin, Direction.NORTH).status()
        );

        // L4 rejects network switch
        Map<BlockPos, BlockState> l4SwitchWorld = buildCanonical(l4Spec, origin, north, 2);
        BlockPos switchPos = north.localToWorld(origin, new BlockPos(1, 0, 0));
        l4SwitchWorld.put(switchPos, ComputationContent.COMPUTATION_NETWORK_SWITCH.get().defaultBlockState());
        assertEquals(
            MatchResult.Status.INVALID_STRUCTURE,
            StructureMatcher.match(l4Spec, mapView(l4SwitchWorld), new OwnershipRegistry(), origin, Direction.NORTH).status()
        );

        // L9 accepts L4 threading core, L6 parallel core, L4 cooling controller, and High-Energy Switch
        Map<BlockPos, BlockState> l9World = buildCanonical(
            ComputationStructures.computationSystemL9WithHighEnergySwitch(), origin, north, 3
        );
        l9World.put(
            threadPos,
            ComputationContent.COMPUTATION_THREADING_CORE_L4.get().defaultBlockState()
                .setValue(EcoComputationThreadingCoreBlock.FACING, Direction.SOUTH)
        );
        BlockPos parallelPos = north.localToWorld(origin, new BlockPos(-2, 1, 1));
        l9World.put(
            parallelPos,
            ComputationContent.COMPUTATION_PARALLEL_CORE_L6.get().defaultBlockState()
                .setValue(EcoComputationParallelCoreBlock.FACING, Direction.SOUTH)
        );
        BlockPos coolerPos = north.localToWorld(origin, new BlockPos(-5, 0, 0));
        l9World.put(
            coolerPos,
            ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4.get().defaultBlockState()
                .setValue(EcoComputationCoolingControllerBlock.FACING, Direction.WEST)
        );

        MatchResult<BlockState> l9Result = StructureMatcher.match(
            l9Spec, mapView(l9World), new OwnershipRegistry(), origin, Direction.NORTH
        );
        assertEquals(MatchResult.Status.FORMED, l9Result.status());
        assertEquals(3, l9Result.repeats());

        // Normal switch preset also matches L9 spec
        Map<BlockPos, BlockState> normalSwWorld = buildCanonical(
            ComputationStructures.computationSystemL9WithNormalSwitch(), origin, north, 1
        );
        MatchResult<BlockState> normalSwResult = StructureMatcher.match(
            l9Spec, mapView(normalSwWorld), new OwnershipRegistry(), origin, Direction.NORTH
        );
        assertEquals(MatchResult.Status.FORMED, normalSwResult.status());
        assertEquals(1, normalSwResult.repeats());
    }

    @Test
    void rejectsMisorientedCoolingControllerAndThreadingCore(MinecraftServer server) {
        StructureSpec<BlockState> l9Spec = ComputationStructures.computationSystem(NETiers.L9.get());
        BlockPos origin = new BlockPos(4, 64, 4);
        StructureOrientation east = StructureOrientation.of(Direction.EAST, false);

        // Rotate cooling controller 90 deg off from expected outward direction (NORTH for EAST-facing non-mirrored)
        Map<BlockPos, BlockState> wrongCooler = buildCanonical(l9Spec, origin, east, 2);
        BlockPos coolerPos = east.localToWorld(origin, new BlockPos(-4, 0, 0));
        wrongCooler.put(
            coolerPos,
            ComputationContent.COMPUTATION_COOLING_CONTROLLER_L9.get().defaultBlockState()
                .setValue(EcoComputationCoolingControllerBlock.FACING, Direction.EAST)
        );
        assertEquals(
            MatchResult.Status.INVALID_STRUCTURE,
            StructureMatcher.match(l9Spec, mapView(wrongCooler), new OwnershipRegistry(), origin, Direction.EAST).status()
        );

        // Rotate threading core away from back (WEST for EAST-facing)
        Map<BlockPos, BlockState> wrongThread = buildCanonical(l9Spec, origin, east, 2);
        BlockPos threadPos = east.localToWorld(origin, new BlockPos(-2, 0, 1));
        wrongThread.put(
            threadPos,
            ComputationContent.COMPUTATION_THREADING_CORE_L9.get().defaultBlockState()
                .setValue(EcoComputationThreadingCoreBlock.FACING, Direction.NORTH)
        );
        assertEquals(
            MatchResult.Status.INVALID_STRUCTURE,
            StructureMatcher.match(l9Spec, mapView(wrongThread), new OwnershipRegistry(), origin, Direction.EAST).status()
        );
    }

    private static long countRole(MatchResult<BlockState> result, SlotRole role) {
        return result.worldSlots().values().stream().filter(slot -> slot.role().equals(role)).count();
    }

    private static Map<BlockPos, BlockState> buildCanonical(
        StructureSpec<BlockState> spec,
        BlockPos origin,
        StructureOrientation orientation,
        int repeats
    ) {
        return new HashMap<>(spec.resolveWorldStates(origin, orientation, repeats));
    }

    private static WorldView<BlockState> mapView(Map<BlockPos, BlockState> blocks) {
        return new WorldView<>() {
            @Override
            public boolean isLoaded(BlockPos pos) {
                return true;
            }

            @Override
            public BlockState get(BlockPos pos) {
                return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
            }
        };
    }
}
