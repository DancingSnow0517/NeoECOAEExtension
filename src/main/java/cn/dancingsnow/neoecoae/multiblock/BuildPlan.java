package cn.dancingsnow.neoecoae.multiblock;

import java.util.List;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Immutable auto-build preview and execution plan computed directly from a {@link StructureSpec}.
 */
public record BuildPlan<T>(
    StructureOrientation orientation,
    int targetRepeats,
    List<PlannedSlot<T>> allSlots,
    List<PlannedSlot<T>> placeQueue,
    List<BlockPos> conflicts,
    List<BlockPos> unloadedPositions,
    int reusedCount
) {
    public record PlannedSlot<T>(
        BlockPos worldPos,
        BlockPos localPos,
        SlotRole role,
        SlotPredicate<T> rule,
        T targetState,
        @Nullable T replacedState
    ) {
        public boolean isReplacement() {
            return replacedState != null;
        }
    }

    public BuildPlan {
        allSlots = List.copyOf(allSlots);
        placeQueue = List.copyOf(placeQueue);
        conflicts = List.copyOf(conflicts);
        unloadedPositions = List.copyOf(unloadedPositions);
    }

    public boolean canBuild() {
        return conflicts.isEmpty() && unloadedPositions.isEmpty();
    }

    public boolean isAlreadyComplete() {
        return canBuild() && placeQueue.isEmpty();
    }
}
