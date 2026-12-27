package cn.dancingsnow.neoecoae.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.crafting.CraftingStructures;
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
final class CraftingStructureTest {

    @Test
    void matchesAllFacingsAndMirroredOrientations(MinecraftServer server) {
        StructureSpec<BlockState> spec = CraftingStructures.craftingSystem(NETiers.L4.get());
        BlockPos origin = new BlockPos(10, 64, 10);

        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (boolean mirrored : new boolean[] {false, true}) {
                StructureOrientation orientation = StructureOrientation.of(facing, mirrored);
                Map<BlockPos, BlockState> world = buildCanonical(spec, origin, orientation, 3);

                MatchResult<BlockState> result = StructureMatcher.match(
                    spec, mapView(world), new OwnershipRegistry(), origin, facing
                );
                assertEquals(
                    MatchResult.Status.FORMED,
                    result.status(),
                    "Expected match for facing=" + facing + " mirrored=" + mirrored
                );
                assertEquals(3, result.repeats());
                assertEquals(mirrored, result.orientation().mirrored());
                assertEquals(3, countRole(result, SlotRole.WORKER));
                assertEquals(6, countRole(result, SlotRole.PARALLEL_CORE));
                assertEquals(6, countRole(result, SlotRole.PATTERN_BUS));
                assertEquals(1, countRole(result, SlotRole.INTERFACE));
                assertEquals(1, countRole(result, SlotRole.INPUT_HATCH));
                assertEquals(1, countRole(result, SlotRole.OUTPUT_HATCH));
            }
        }
    }

    @Test
    void enforcesTierLimitsMonitorSubstitutionAndL9NetworkSwitch(MinecraftServer server) {
        StructureSpec<BlockState> l4Spec = CraftingStructures.craftingSystem(NETiers.L4.get());
        StructureSpec<BlockState> l9Spec = CraftingStructures.craftingSystem(NETiers.L9.get());
        BlockPos origin = BlockPos.ZERO;
        StructureOrientation north = StructureOrientation.of(Direction.NORTH, false);

        // L4 rejects L9 parallel core
        Map<BlockPos, BlockState> l4World = buildCanonical(l4Spec, origin, north, 2);
        BlockPos corePos = north.localToWorld(origin, new BlockPos(-2, 1, 0));
        l4World.put(
            corePos,
            CraftingContent.CRAFTING_PARALLEL_CORE_L9.get().defaultBlockState()
                .setValue(EcoCraftingParallelCoreBlock.FACING, Direction.NORTH)
        );
        assertEquals(
            MatchResult.Status.INVALID_STRUCTURE,
            StructureMatcher.match(l4Spec, mapView(l4World), new OwnershipRegistry(), origin, Direction.NORTH).status()
        );

        // L4 rejects network switch
        Map<BlockPos, BlockState> l4SwitchWorld = buildCanonical(l4Spec, origin, north, 2);
        BlockPos switchPos = north.localToWorld(origin, new BlockPos(1, 0, 0));
        l4SwitchWorld.put(switchPos, CraftingContent.CRAFTING_NETWORK_SWITCH.get().defaultBlockState());
        assertEquals(
            MatchResult.Status.INVALID_STRUCTURE,
            StructureMatcher.match(l4Spec, mapView(l4SwitchWorld), new OwnershipRegistry(), origin, Direction.NORTH).status()
        );

        // L9 accepts L4 parallel core + FX Monitor Core + High-Energy Network Switch
        Map<BlockPos, BlockState> l9World = buildCanonical(l9Spec, origin, north, 2);
        l9World.put(switchPos, CraftingContent.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH.get().defaultBlockState());
        l9World.put(
            corePos,
            CraftingContent.CRAFTING_PARALLEL_CORE_L4.get().defaultBlockState()
                .setValue(EcoCraftingParallelCoreBlock.FACING, Direction.NORTH)
        );
        BlockPos workerPos = north.localToWorld(origin, new BlockPos(-2, 0, 0));
        l9World.put(
            workerPos,
            CraftingContent.FX_MONITOR_CORE.get().defaultBlockState()
                .setValue(EcoCraftingWorkerBlock.FACING, Direction.NORTH)
        );
        MatchResult<BlockState> l9Result = StructureMatcher.match(
            l9Spec, mapView(l9World), new OwnershipRegistry(), origin, Direction.NORTH
        );
        assertEquals(MatchResult.Status.FORMED, l9Result.status());
        assertEquals(2, l9Result.repeats());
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
