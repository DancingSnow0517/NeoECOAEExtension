package cn.dancingsnow.neoecoae.multiblock;

import java.util.Map;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Result of a bounded deterministic {@link StructureMatcher} evaluation.
 */
public record MatchResult<T>(
    Status status,
    @Nullable StructureOrientation orientation,
    int repeats,
    Map<BlockPos, StructureSlot<T>> worldSlots,
    @Nullable BlockPos diagnosticPos
) {
    public enum Status {
        FORMED,
        INCOMPLETE_UNLOADED,
        INVALID_STRUCTURE,
        OWNERSHIP_CONFLICT
    }

    public static <T> MatchResult<T> formed(
        StructureOrientation orientation,
        int repeats,
        Map<BlockPos, StructureSlot<T>> worldSlots
    ) {
        return new MatchResult<>(Status.FORMED, orientation, repeats, Map.copyOf(worldSlots), null);
    }

    public static <T> MatchResult<T> unloaded(BlockPos unloadedPos) {
        return new MatchResult<>(Status.INCOMPLETE_UNLOADED, null, 0, Map.of(), unloadedPos.immutable());
    }

    public static <T> MatchResult<T> conflict(BlockPos conflictPos) {
        return new MatchResult<>(Status.OWNERSHIP_CONFLICT, null, 0, Map.of(), conflictPos.immutable());
    }

    public static <T> MatchResult<T> invalid(@Nullable BlockPos mismatchPos) {
        return new MatchResult<>(
            Status.INVALID_STRUCTURE,
            null,
            0,
            Map.of(),
            mismatchPos == null ? null : mismatchPos.immutable()
        );
    }
}
