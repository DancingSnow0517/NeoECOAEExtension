package cn.dancingsnow.neoecoae.multiblock;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Bijective horizontal orientation and optional left-right mirror transform for controller-anchored structures.
 *
 * <p>Canonical local space assumes the controller is at {@code (0, 0, 0)} facing {@link Direction#NORTH}:
 * {@code -Z} is front, {@code +Z} is back, {@code +Y} is up, and {@code +X} is east (or west when mirrored).
 * Consequently {@code (NORTH, false)} is the identity transform.
 */
public record StructureOrientation(Direction front, boolean mirrored) {
    public StructureOrientation {
        Objects.requireNonNull(front, "front");
        if (front.getAxis().isVertical()) {
            throw new IllegalArgumentException("Multiblock front direction must be horizontal, got " + front);
        }
    }

    public static StructureOrientation of(Direction front, boolean mirrored) {
        return new StructureOrientation(front, mirrored);
    }

    public Direction back() {
        return front.getOpposite();
    }

    /** World direction corresponding to local {@code +X}. */
    public Direction rightAxis() {
        return mirrored ? front.getCounterClockWise() : front.getClockWise();
    }

    /** World direction corresponding to local {@code -X}. */
    public Direction leftAxis() {
        return rightAxis().getOpposite();
    }

    public BlockPos localToWorld(BlockPos controllerOrigin, BlockPos localPos) {
        Direction right = rightAxis();
        Direction back = back();
        int wx = controllerOrigin.getX() + right.getStepX() * localPos.getX() + back.getStepX() * localPos.getZ();
        int wy = controllerOrigin.getY() + localPos.getY();
        int wz = controllerOrigin.getZ() + right.getStepZ() * localPos.getX() + back.getStepZ() * localPos.getZ();
        return new BlockPos(wx, wy, wz);
    }

    public BlockPos worldToLocal(BlockPos controllerOrigin, BlockPos worldPos) {
        int dx = worldPos.getX() - controllerOrigin.getX();
        int dy = worldPos.getY() - controllerOrigin.getY();
        int dz = worldPos.getZ() - controllerOrigin.getZ();
        Direction right = rightAxis();
        Direction back = back();
        int lx = dx * right.getStepX() + dz * right.getStepZ();
        int lz = dx * back.getStepX() + dz * back.getStepZ();
        return new BlockPos(lx, dy, lz);
    }

    public Direction transformDirection(Direction localDirection) {
        return switch (localDirection) {
            case NORTH -> front;
            case SOUTH -> back();
            case EAST -> rightAxis();
            case WEST -> leftAxis();
            case UP, DOWN -> localDirection;
        };
    }

    public BlockState transformState(BlockState localState) {
        if (localState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction localFacing = localState.getValue(BlockStateProperties.HORIZONTAL_FACING);
            return localState.setValue(BlockStateProperties.HORIZONTAL_FACING, transformDirection(localFacing));
        }
        if (localState.hasProperty(BlockStateProperties.FACING)) {
            Direction localFacing = localState.getValue(BlockStateProperties.FACING);
            return localState.setValue(BlockStateProperties.FACING, transformDirection(localFacing));
        }
        return localState;
    }
}
