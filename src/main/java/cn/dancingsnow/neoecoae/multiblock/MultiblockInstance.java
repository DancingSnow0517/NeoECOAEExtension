package cn.dancingsnow.neoecoae.multiblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/**
 * Pure deterministic lifecycle state machine for a single controller-owned multiblock instance.
 *
 * <p>Chunk unloads transition {@link MultiblockLifecycleState#FORMED} to {@link MultiblockLifecycleState#HIBERNATED}
 * with zero neighbor/world reads. Only genuine block breaks or invalid structure checks while all footprint chunks
 * are loaded disband the multiblock and release ownership.
 */
public final class MultiblockInstance<T> {
    public enum TransitionKind {
        UNCHANGED,
        FORMED,
        RESUMED,
        RECONFIGURED,
        HIBERNATED,
        DISBANDED
    }

    public record Transition(
        TransitionKind kind,
        Set<BlockPos> addedMembers,
        Set<BlockPos> removedMembers,
        @Nullable BlockPos diagnosticPos
    ) {
        public static Transition unchanged() {
            return new Transition(TransitionKind.UNCHANGED, Set.of(), Set.of(), null);
        }
    }

    private final StructureSpec<T> spec;
    private final BlockPos controllerPos;
    private MultiblockLifecycleState state = MultiblockLifecycleState.UNFORMED;
    private @Nullable StructureOrientation orientation;
    private int repeats;
    private Map<BlockPos, StructureSlot<T>> members = Map.of();
    private final Set<BlockPos> unloadedMembers = new HashSet<>();

    public MultiblockInstance(StructureSpec<T> spec, BlockPos controllerPos) {
        this.spec = Objects.requireNonNull(spec, "spec");
        this.controllerPos = Objects.requireNonNull(controllerPos, "controllerPos").immutable();
    }

    public StructureSpec<T> spec() {
        return spec;
    }

    public BlockPos controllerPos() {
        return controllerPos;
    }

    public MultiblockLifecycleState state() {
        return state;
    }

    public boolean isFormed() {
        return state == MultiblockLifecycleState.FORMED;
    }

    public boolean isHibernated() {
        return state == MultiblockLifecycleState.HIBERNATED;
    }

    public @Nullable StructureOrientation orientation() {
        return orientation;
    }

    public int repeats() {
        return repeats;
    }

    public Map<BlockPos, StructureSlot<T>> members() {
        return members;
    }

    public List<BlockPos> positionsWithRole(SlotRole role) {
        List<BlockPos> result = new ArrayList<>();
        for (Map.Entry<BlockPos, StructureSlot<T>> entry : members.entrySet()) {
            if (entry.getValue().role().equals(role)) {
                result.add(entry.getKey());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Re-evaluates structure formation using the current world view and ownership registry.
     * Respects chunk-unload boundaries: if any currently owned member is unloaded, transitions to
     * {@link MultiblockLifecycleState#HIBERNATED} without reading any unloaded chunk.
     */
    public Transition recheck(WorldView<T> world, OwnershipRegistry ownership, Direction front) {
        return recheck(world, ownership, front, spec.minRepeats(), spec.maxRepeats());
    }

    public Transition recheck(
        WorldView<T> world,
        OwnershipRegistry ownership,
        Direction front,
        int minRepeats,
        int maxRepeats
    ) {
        if (state != MultiblockLifecycleState.UNFORMED) {
            BlockPos unloaded = findUnloadedKnownMember(world);
            if (unloaded != null) {
                unloadedMembers.add(unloaded);
                if (state == MultiblockLifecycleState.FORMED) {
                    state = MultiblockLifecycleState.HIBERNATED;
                    return new Transition(TransitionKind.HIBERNATED, Set.of(), Set.of(), unloaded);
                }
                return Transition.unchanged();
            }
            unloadedMembers.clear();
        }

        MatchResult<T> match = StructureMatcher.match(spec, world, ownership, controllerPos, front, minRepeats, maxRepeats);
        return switch (match.status()) {
            case FORMED -> applyFormedMatch(match, ownership);
            case INCOMPLETE_UNLOADED -> {
                if (state == MultiblockLifecycleState.FORMED) {
                    state = MultiblockLifecycleState.HIBERNATED;
                    yield new Transition(TransitionKind.HIBERNATED, Set.of(), Set.of(), match.diagnosticPos());
                }
                yield Transition.unchanged();
            }
            case INVALID_STRUCTURE, OWNERSHIP_CONFLICT -> {
                if (state == MultiblockLifecycleState.UNFORMED) {
                    yield Transition.unchanged();
                }
                Set<BlockPos> released = disbandInternal(ownership);
                yield new Transition(TransitionKind.DISBANDED, Set.of(), released, match.diagnosticPos());
            }
        };
    }

    /**
     * Records a member chunk unload with zero world/block reads.
     */
    public Transition onMemberChunkUnloaded(BlockPos memberPos) {
        if (!members.containsKey(memberPos)) {
            return Transition.unchanged();
        }
        unloadedMembers.add(memberPos.immutable());
        if (state == MultiblockLifecycleState.FORMED) {
            state = MultiblockLifecycleState.HIBERNATED;
            return new Transition(TransitionKind.HIBERNATED, Set.of(), Set.of(), memberPos.immutable());
        }
        return Transition.unchanged();
    }

    /**
     * Records a member chunk reload and automatically attempts resume once all tracked unloaded members return.
     */
    public Transition onMemberChunkLoaded(
        BlockPos memberPos,
        WorldView<T> world,
        OwnershipRegistry ownership,
        Direction front
    ) {
        unloadedMembers.remove(memberPos);
        if (state == MultiblockLifecycleState.HIBERNATED && unloadedMembers.isEmpty()) {
            return recheck(world, ownership, front);
        }
        return Transition.unchanged();
    }

    /**
     * Handles genuine removal of the controller or any member block (never called for chunk unloads).
     */
    public Transition onMemberBroken(BlockPos brokenPos, OwnershipRegistry ownership) {
        if (state == MultiblockLifecycleState.UNFORMED) {
            return Transition.unchanged();
        }
        if (!brokenPos.equals(controllerPos) && !members.containsKey(brokenPos)) {
            return Transition.unchanged();
        }
        Set<BlockPos> released = disbandInternal(ownership);
        return new Transition(TransitionKind.DISBANDED, Set.of(), released, brokenPos.immutable());
    }

    /**
     * Forcefully releases ownership when the controller itself is unloaded or removed from the world.
     */
    public Set<BlockPos> releaseOnControllerUnload(OwnershipRegistry ownership) {
        return disbandInternal(ownership);
    }

    private Transition applyFormedMatch(MatchResult<T> match, OwnershipRegistry ownership) {
        StructureOrientation nextOrientation = Objects.requireNonNull(match.orientation());
        Map<BlockPos, StructureSlot<T>> nextMembers = match.worldSlots();
        Set<BlockPos> previousKeys = members.keySet();
        Set<BlockPos> nextKeys = nextMembers.keySet();

        boolean sameTopology = state != MultiblockLifecycleState.UNFORMED
            && nextOrientation.equals(orientation)
            && match.repeats() == repeats
            && previousKeys.equals(nextKeys);

        if (sameTopology) {
            if (state == MultiblockLifecycleState.HIBERNATED) {
                state = MultiblockLifecycleState.FORMED;
                unloadedMembers.clear();
                return new Transition(TransitionKind.RESUMED, Set.of(), Set.of(), null);
            }
            return Transition.unchanged();
        }

        if (!ownership.tryClaim(controllerPos, nextKeys)) {
            if (state != MultiblockLifecycleState.UNFORMED) {
                Set<BlockPos> released = disbandInternal(ownership);
                return new Transition(TransitionKind.DISBANDED, Set.of(), released, controllerPos);
            }
            return Transition.unchanged();
        }

        Set<BlockPos> added = new HashSet<>(nextKeys);
        added.removeAll(previousKeys);
        Set<BlockPos> removed = new HashSet<>(previousKeys);
        removed.removeAll(nextKeys);

        MultiblockLifecycleState prevState = state;
        orientation = nextOrientation;
        repeats = match.repeats();
        members = nextMembers;
        unloadedMembers.clear();
        state = MultiblockLifecycleState.FORMED;

        TransitionKind kind = prevState == MultiblockLifecycleState.UNFORMED
            ? TransitionKind.FORMED
            : TransitionKind.RECONFIGURED;
        return new Transition(kind, Collections.unmodifiableSet(added), Collections.unmodifiableSet(removed), null);
    }

    private Set<BlockPos> disbandInternal(OwnershipRegistry ownership) {
        Set<BlockPos> previous = Set.copyOf(members.keySet());
        ownership.release(controllerPos);
        members = Map.of();
        unloadedMembers.clear();
        orientation = null;
        repeats = 0;
        state = MultiblockLifecycleState.UNFORMED;
        return previous;
    }

    private @Nullable BlockPos findUnloadedKnownMember(WorldView<T> world) {
        for (BlockPos pos : members.keySet()) {
            if (!world.isLoaded(pos)) {
                return pos;
            }
        }
        return null;
    }
}
