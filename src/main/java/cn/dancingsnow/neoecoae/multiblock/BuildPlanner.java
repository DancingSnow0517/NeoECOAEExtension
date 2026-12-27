package cn.dancingsnow.neoecoae.multiblock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Pure deterministic auto-builder planner supporting fresh builds, in-place upgrades (e.g. smart cooling or
 * network switch), and incremental expansion from {@code currentRepeats} to {@code targetRepeats}.
 *
 * <p>Placement order places missing air/replaceable blocks first and old end-cap or upgrade replacements last
 * so unchanged formed regions stay intact as long as possible.
 */
public final class BuildPlanner {
    private BuildPlanner() {
    }

    public static <T> BuildPlan<T> plan(
        StructureSpec<T> spec,
        WorldView<T> world,
        BlockPos controllerPos,
        StructureOrientation orientation,
        int targetRepeats,
        @Nullable Integer currentRepeats,
        Predicate<T> isReplaceable
    ) {
        BlockPos origin = controllerPos.immutable();
        Map<BlockPos, StructureSlot<T>> previousByLocal = new HashMap<>();
        boolean isIncrementalExpansion = currentRepeats != null && targetRepeats > currentRepeats;
        if (isIncrementalExpansion) {
            for (StructureSlot<T> oldSlot : spec.resolveSlots(currentRepeats)) {
                previousByLocal.put(oldSlot.localPos(), oldSlot);
            }
        }

        List<BuildPlan.PlannedSlot<T>> allSlots = new ArrayList<>();
        List<BuildPlan.PlannedSlot<T>> freshPlacements = new ArrayList<>();
        List<BuildPlan.PlannedSlot<T>> replacements = new ArrayList<>();
        List<BlockPos> conflicts = new ArrayList<>();
        List<BlockPos> unloaded = new ArrayList<>();
        int reusedCount = 0;

        for (StructureSlot<T> slot : spec.resolveSlots(targetRepeats)) {
            if (slot.controller()) {
                continue;
            }
            BlockPos worldPos = orientation.localToWorld(origin, slot.localPos());
            T targetState = slot.rule().transformTarget(orientation);
            BuildPlan.PlannedSlot<T> base = new BuildPlan.PlannedSlot<>(
                worldPos,
                slot.localPos(),
                slot.role(),
                slot.rule(),
                targetState,
                null
            );
            allSlots.add(base);

            if (!world.isLoaded(worldPos)) {
                unloaded.add(worldPos);
                continue;
            }

            T existing = world.get(worldPos);
            if (slot.rule().matches(existing, orientation)) {
                reusedCount++;
                continue;
            }

            if (slot.rule().canUpgradeFrom(existing)) {
                replacements.add(new BuildPlan.PlannedSlot<>(
                    worldPos,
                    slot.localPos(),
                    slot.role(),
                    slot.rule(),
                    targetState,
                    existing
                ));
                continue;
            }

            StructureSlot<T> oldSlot = previousByLocal.get(slot.localPos());
            if (isIncrementalExpansion
                && oldSlot != null
                && oldSlot.role() == SlotRole.CASING
                && oldSlot.rule().matches(existing, orientation)) {
                replacements.add(new BuildPlan.PlannedSlot<>(
                    worldPos,
                    slot.localPos(),
                    slot.role(),
                    slot.rule(),
                    targetState,
                    existing
                ));
                continue;
            }

            if (isReplaceable.test(existing)) {
                freshPlacements.add(base);
                continue;
            }

            conflicts.add(worldPos);
        }

        List<BuildPlan.PlannedSlot<T>> queue = new ArrayList<>(freshPlacements.size() + replacements.size());
        queue.addAll(freshPlacements);
        queue.addAll(replacements);

        return new BuildPlan<>(orientation, targetRepeats, allSlots, queue, conflicts, unloaded, reusedCount);
    }
}
