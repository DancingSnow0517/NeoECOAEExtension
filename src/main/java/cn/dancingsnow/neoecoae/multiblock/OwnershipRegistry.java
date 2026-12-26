package cn.dancingsnow.neoecoae.multiblock;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Per-level atomic ownership index mapping every claimed multiblock member position to its owning controller.
 * Guarantees strict adjacent isolation: two multiblocks placed zero blocks apart can never steal shared casings.
 */
public final class OwnershipRegistry {
    private final Map<BlockPos, BlockPos> memberToController = new HashMap<>();
    private final Map<BlockPos, Set<BlockPos>> controllerToMembers = new HashMap<>();

    public @Nullable BlockPos ownerOf(BlockPos pos) {
        return memberToController.get(pos);
    }

    public boolean isOwnedByOther(BlockPos pos, BlockPos controllerPos) {
        BlockPos owner = memberToController.get(pos);
        return owner != null && !owner.equals(controllerPos);
    }

    public Set<BlockPos> membersOf(BlockPos controllerPos) {
        Set<BlockPos> members = controllerToMembers.get(controllerPos);
        return members == null ? Set.of() : Collections.unmodifiableSet(members);
    }

    /**
     * Atomically replaces {@code controllerPos}'s claimed member set.
     *
     * @return {@code true} if every position was free or already owned by {@code controllerPos};
     *         {@code false} if any position is owned by another controller (leaving existing claims untouched).
     */
    public boolean tryClaim(BlockPos controllerPos, Set<BlockPos> newMembers) {
        BlockPos controller = controllerPos.immutable();
        for (BlockPos pos : newMembers) {
            if (isOwnedByOther(pos, controller)) {
                return false;
            }
        }
        release(controller);
        Set<BlockPos> immutableSet = new HashSet<>(newMembers.size());
        for (BlockPos pos : newMembers) {
            BlockPos immutable = pos.immutable();
            immutableSet.add(immutable);
            memberToController.put(immutable, controller);
        }
        controllerToMembers.put(controller, immutableSet);
        return true;
    }

    /** Releases all positions currently claimed by {@code controllerPos} and returns the released set. */
    public Set<BlockPos> release(BlockPos controllerPos) {
        Set<BlockPos> previous = controllerToMembers.remove(controllerPos);
        if (previous == null || previous.isEmpty()) {
            return Set.of();
        }
        for (BlockPos pos : previous) {
            memberToController.remove(pos, controllerPos);
        }
        return Collections.unmodifiableSet(previous);
    }

    public void clear() {
        memberToController.clear();
        controllerToMembers.clear();
    }

    public int claimedBlockCount() {
        return memberToController.size();
    }
}
