package cn.dancingsnow.neoecoae.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class StructureOrientationTest {

    @Test
    void localWorldRoundTripAcrossAllEightOrientations() {
        BlockPos origin = new BlockPos(12, 64, -30);
        BlockPos[] samples = {
            BlockPos.ZERO,
            new BlockPos(1, 0, 0),
            new BlockPos(-3, -1, 2),
            new BlockPos(2, 5, -4)
        };

        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (boolean mirrored : new boolean[] {false, true}) {
                StructureOrientation orientation = StructureOrientation.of(front, mirrored);
                for (BlockPos local : samples) {
                    BlockPos world = orientation.localToWorld(origin, local);
                    assertEquals(local, orientation.worldToLocal(origin, world),
                        "Roundtrip failed for " + orientation + " at " + local);
                }
            }
        }
    }

    @Test
    void northUnmirroredIsIdentity() {
        StructureOrientation id = StructureOrientation.of(Direction.NORTH, false);
        BlockPos origin = new BlockPos(10, 20, 30);
        assertEquals(new BlockPos(11, 19, 32), id.localToWorld(origin, new BlockPos(1, -1, 2)));
        for (Direction dir : Direction.values()) {
            assertEquals(dir, id.transformDirection(dir));
        }
    }

    @Test
    void directionTransformIsHorizontalBijectionAndPreservesVertical() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (boolean mirrored : new boolean[] {false, true}) {
                StructureOrientation orientation = StructureOrientation.of(front, mirrored);
                Set<Direction> mapped = EnumSet.noneOf(Direction.class);
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    mapped.add(orientation.transformDirection(d));
                }
                assertEquals(4, mapped.size());
                assertEquals(Direction.UP, orientation.transformDirection(Direction.UP));
                assertEquals(Direction.DOWN, orientation.transformDirection(Direction.DOWN));
            }
        }
    }

    @Test
    void largeWorkstationFootprintMatchesControllerBasis() {
        BlockPos origin = new BlockPos(0, 70, 0);
        for (Direction front : Direction.Plane.HORIZONTAL) {
            StructureOrientation orientation = StructureOrientation.of(front, false);
            Direction back = front.getOpposite();
            Direction left = front.getCounterClockWise();
            Direction right = front.getClockWise();

            // Output hatch at (-1, -1, 1) -> below + back + counterClockWise
            assertEquals(origin.below().relative(back).relative(left),
                orientation.localToWorld(origin, new BlockPos(-1, -1, 1)));
            // Input hatch at (+1, -1, 1) -> below + back + clockWise
            assertEquals(origin.below().relative(back).relative(right),
                orientation.localToWorld(origin, new BlockPos(1, -1, 1)));
            // Interface at (0, -1, 1) -> below + back
            assertEquals(origin.below().relative(back),
                orientation.localToWorld(origin, new BlockPos(0, -1, 1)));
        }
    }

    @Test
    void rejectsVerticalFrontDirections() {
        assertThrows(IllegalArgumentException.class, () -> StructureOrientation.of(Direction.UP, false));
        assertThrows(IllegalArgumentException.class, () -> StructureOrientation.of(Direction.DOWN, true));
    }
}
