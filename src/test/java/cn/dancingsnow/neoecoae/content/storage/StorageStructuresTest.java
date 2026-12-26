package cn.dancingsnow.neoecoae.content.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import cn.dancingsnow.neoecoae.multiblock.BuildPlan;
import cn.dancingsnow.neoecoae.multiblock.BuildPlanner;
import cn.dancingsnow.neoecoae.multiblock.OwnershipRegistry;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.TransitionKind;
import cn.dancingsnow.neoecoae.multiblock.SlotPredicate;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import cn.dancingsnow.neoecoae.multiblock.WorldView;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/**
 * Pure headless verification of variable-length, mirrorable Storage Subsystem geometry,
 * tiered energy cell acceptance, incremental auto-build expansion, and disbanding.
 */
class StorageStructuresTest {
    private static StructureSpec<String> syntheticStorageSpec(int hostTier, int maxRepeats) {
        SlotPredicate<String> controller = exact("host_" + hostTier);
        SlotPredicate<String> casing = exact("casing");
        SlotPredicate<String> iface = exact("interface");
        SlotPredicate<String> drive = exact("drive");
        SlotPredicate<String> vent = exact("vent");
        SlotPredicate<String> energyCell = new SlotPredicate<>() {
            @Override
            public boolean matches(String state) {
                if (!state.startsWith("energy_")) {
                    return false;
                }
                int cellTier = Integer.parseInt(state.substring("energy_".length()));
                return cellTier <= hostTier;
            }

            @Override
            public String targetState() {
                return "energy_" + hostTier;
            }
        };

        var builder = StructureSpec.<String>builder("storage_l" + hostTier, MultiblockKind.STORAGE)
            .repeats(1, maxRepeats)
            .mirrorable(true)
            .controller(controller);

        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {
                    if (x == 0 && y == 0 && z == 0) {
                        continue;
                    }
                    if (x == 1 && y == 0 && z == 1) {
                        builder.slot(x, y, z, SlotRole.INTERFACE, iface);
                    } else {
                        builder.slot(x, y, z, SlotRole.CASING, casing);
                    }
                }
            }
        }
        for (int y = -1; y <= 1; y++) {
            builder.repeatable(-2, y, 0, Direction.WEST, SlotRole.DRIVE, drive);
        }
        builder.repeatable(-2, 1, 1, Direction.WEST, SlotRole.ENERGY_CELL, energyCell);
        builder.repeatable(-2, 0, 1, Direction.WEST, SlotRole.VENT, vent);
        builder.repeatable(-2, -1, 1, Direction.WEST, SlotRole.ENERGY_CELL, energyCell);
        for (int y = -1; y <= 1; y++) {
            for (int z = 0; z <= 1; z++) {
                builder.shifted(-2, y, z, Direction.WEST, 0, SlotRole.CASING, casing);
            }
        }
        return builder.build();
    }

    private static SlotPredicate<String> exact(String token) {
        return new SlotPredicate<>() {
            @Override
            public boolean matches(String state) {
                return token.equals(state);
            }

            @Override
            public String targetState() {
                return token;
            }
        };
    }

    @Test
    void matchesNormalAndMirroredVariableLengthAndTieredEnergyCells() {
        StructureSpec<String> l6Spec = syntheticStorageSpec(2, 11);
        BlockPos origin = new BlockPos(10, 64, 10);

        // Build mirrored 3-slice L6 storage using L4 (tier 1 <= 2) energy cells
        Map<BlockPos, String> world = new HashMap<>(
            l6Spec.resolveWorldStates(origin, StructureOrientation.of(Direction.EAST, true), 3)
        );
        world.replaceAll((pos, v) -> "energy_2".equals(v) ? "energy_1" : v);

        WorldView<String> view = mapView(world);
        OwnershipRegistry ownership = new OwnershipRegistry();
        MultiblockInstance<String> instance = new MultiblockInstance<>(l6Spec, origin);

        var formed = instance.recheck(view, ownership, Direction.EAST);
        assertEquals(TransitionKind.FORMED, formed.kind());
        assertTrue(instance.isFormed());
        assertTrue(instance.orientation().mirrored());
        assertEquals(3, instance.repeats());
        assertEquals(9, instance.positionsWithRole(SlotRole.DRIVE).size());
        assertEquals(6, instance.positionsWithRole(SlotRole.ENERGY_CELL).size());
        assertEquals(3, instance.positionsWithRole(SlotRole.VENT).size());
        assertEquals(22, instance.positionsWithRole(SlotRole.CASING).size()); // 16 head + 6 tail

        // Upgrading one energy cell to L9 (tier 3 > 2) must disband L6 host
        BlockPos oneCell = instance.positionsWithRole(SlotRole.ENERGY_CELL).getFirst();
        world.put(oneCell, "energy_3");
        var disbanded = instance.recheck(view, ownership, Direction.EAST);
        assertEquals(TransitionKind.DISBANDED, disbanded.kind());
        assertFalse(instance.isFormed());
        assertEquals(42, disbanded.removedMembers().size());
    }

    @Test
    void autoBuilderReusesExistingSlicesDuringIncrementalExpansion() {
        StructureSpec<String> spec = syntheticStorageSpec(3, 11);
        BlockPos origin = BlockPos.ZERO;
        StructureOrientation orientation = StructureOrientation.of(Direction.NORTH, false);

        Map<BlockPos, String> world = new HashMap<>(spec.resolveWorldStates(origin, orientation, 2));
        BuildPlan<String> plan = BuildPlanner.plan(
            spec,
            mapView(world),
            origin,
            orientation,
            4,
            2,
            "air"::equals
        );

        assertTrue(plan.canBuild());
        assertEquals(29, plan.reusedCount()); // 17 non-controller head slots + 2*6 existing slices reused
        // 2 new slices (6 fresh + 6 replacing old tail wall) + 6 new tail casings = 18 placements
        assertEquals(18, plan.placeQueue().size());
        long replacementCount = plan.placeQueue().stream().filter(BuildPlan.PlannedSlot::isReplacement).count();
        assertEquals(6, replacementCount);
    }

    @Test
    void shrinkingFormedStructureReportsConflictsInsteadOfOverwritingDrives() {
        StructureSpec<String> spec = syntheticStorageSpec(3, 11);
        BlockPos origin = BlockPos.ZERO;
        StructureOrientation orientation = StructureOrientation.of(Direction.NORTH, false);

        // Formed at max length (repeats = 11)
        Map<BlockPos, String> world = new HashMap<>(spec.resolveWorldStates(origin, orientation, 11));
        BuildPlan<String> shrinkPlan = BuildPlanner.plan(
            spec,
            mapView(world),
            origin,
            orientation,
            10,
            11,
            "air"::equals
        );

        assertFalse(shrinkPlan.canBuild());
        // The 6 existing blocks of slice 11 (3 drives + 2 energy cells + 1 vent) conflict with the shorter tail wall
        assertEquals(6, shrinkPlan.conflicts().size());
    }

    private static WorldView<String> mapView(Map<BlockPos, String> world) {
        return new WorldView<>() {
            @Override
            public boolean isLoaded(BlockPos pos) {
                return true;
            }

            @Override
            public String get(BlockPos pos) {
                return world.getOrDefault(pos, "air");
            }
        };
    }
}
