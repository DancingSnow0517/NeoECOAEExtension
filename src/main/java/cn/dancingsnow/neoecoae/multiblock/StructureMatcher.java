package cn.dancingsnow.neoecoae.multiblock;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/**
 * Deterministic, bounded O(V) structure matcher replacing AE2 {@code MBCalculator}.
 *
 * <p>Never performs BFS flood-fills across neighbors and never reads unloaded chunks: every candidate slot is
 * checked against {@link WorldView#isLoaded(BlockPos)} before reading its block state. Variable-length structures
 * are scanned from {@code minRepeats} upward so a closed shorter structure never touches distant unloaded chunks.
 */
public final class StructureMatcher {
    private StructureMatcher() {
    }

    public static <T> MatchResult<T> match(
        StructureSpec<T> spec,
        WorldView<T> world,
        OwnershipRegistry ownership,
        BlockPos controllerPos,
        Direction front
    ) {
        return match(spec, world, ownership, controllerPos, front, spec.minRepeats(), spec.maxRepeats());
    }

    public static <T> MatchResult<T> match(
        StructureSpec<T> spec,
        WorldView<T> world,
        OwnershipRegistry ownership,
        BlockPos controllerPos,
        Direction front,
        int minRepeats,
        int maxRepeats
    ) {
        int clampedMin = Math.max(spec.minRepeats(), minRepeats);
        int clampedMax = Math.min(spec.maxRepeats(), maxRepeats);
        if (clampedMin > clampedMax) {
            return MatchResult.invalid(controllerPos);
        }

        BlockPos origin = controllerPos.immutable();
        if (!world.isLoaded(origin)) {
            return MatchResult.unloaded(origin);
        }

        boolean[] mirrorModes = spec.mirrorable() ? new boolean[] {false, true} : new boolean[] {false};
        @Nullable BlockPos firstUnloaded = null;
        @Nullable BlockPos firstConflict = null;
        @Nullable BlockPos firstMismatch = null;

        for (boolean mirrored : mirrorModes) {
            StructureOrientation orientation = StructureOrientation.of(front, mirrored);
            for (int repeats = clampedMin; repeats <= clampedMax; repeats++) {
                CandidateOutcome<T> outcome = evaluateCandidate(spec, world, ownership, origin, orientation, repeats);
                switch (outcome.status) {
                    case FORMED -> {
                        return MatchResult.formed(orientation, repeats, outcome.worldSlots);
                    }
                    case INCOMPLETE_UNLOADED -> {
                        if (firstUnloaded == null) {
                            firstUnloaded = outcome.diagnosticPos;
                        }
                    }
                    case OWNERSHIP_CONFLICT -> {
                        if (firstConflict == null) {
                            firstConflict = outcome.diagnosticPos;
                        }
                    }
                    case INVALID_STRUCTURE -> {
                        if (firstMismatch == null) {
                            firstMismatch = outcome.diagnosticPos;
                        }
                    }
                }
            }
        }

        if (firstUnloaded != null) {
            return MatchResult.unloaded(firstUnloaded);
        }
        if (firstConflict != null) {
            return MatchResult.conflict(firstConflict);
        }
        return MatchResult.invalid(firstMismatch);
    }

    private static <T> CandidateOutcome<T> evaluateCandidate(
        StructureSpec<T> spec,
        WorldView<T> world,
        OwnershipRegistry ownership,
        BlockPos origin,
        StructureOrientation orientation,
        int repeats
    ) {
        List<StructureSlot<T>> localSlots = spec.resolveSlots(repeats);
        Map<BlockPos, StructureSlot<T>> worldSlots = new LinkedHashMap<>(localSlots.size());

        // Pass 1: Verify all candidate positions are loaded before reading any block state.
        for (StructureSlot<T> slot : localSlots) {
            BlockPos worldPos = orientation.localToWorld(origin, slot.localPos());
            if (!world.isLoaded(worldPos)) {
                return new CandidateOutcome<>(MatchResult.Status.INCOMPLETE_UNLOADED, Map.of(), worldPos);
            }
            worldSlots.put(worldPos, slot);
        }

        // Pass 2: Enforce strict ownership isolation and exact slot predicate matching.
        for (Map.Entry<BlockPos, StructureSlot<T>> entry : worldSlots.entrySet()) {
            BlockPos worldPos = entry.getKey();
            StructureSlot<T> slot = entry.getValue();
            if (ownership.isOwnedByOther(worldPos, origin)) {
                return new CandidateOutcome<>(MatchResult.Status.OWNERSHIP_CONFLICT, Map.of(), worldPos);
            }
            T state = world.get(worldPos);
            if (!slot.rule().matches(state, orientation)) {
                return new CandidateOutcome<>(MatchResult.Status.INVALID_STRUCTURE, Map.of(), worldPos);
            }
        }

        return new CandidateOutcome<>(MatchResult.Status.FORMED, worldSlots, null);
    }

    private record CandidateOutcome<T>(
        MatchResult.Status status,
        Map<BlockPos, StructureSlot<T>> worldSlots,
        @Nullable BlockPos diagnosticPos
    ) {
    }
}
