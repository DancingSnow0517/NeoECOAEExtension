package cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution;

import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.cycle.CycleExecutionDisposition;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.cycle.CyclePlanningStatus;
import appeng.api.crafting.IPatternDetails;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.PlanIdentity;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Pure, shared classification of whether a submitted task vector needs solved cycle ordering. */
public enum ECOExecutionRequirement {
    NONE,
    ORDERED,
    DYNAMIC,
    BLOCKED;

    public static ECOExecutionRequirement classify(List<ComponentPlanningResult> components,
            Map<IPatternDetails, Long> plannedTasks) {
        if (components.stream().noneMatch(component -> component.type() == ComponentPlanningResult.Type.CYCLIC)) {
            return NONE;
        }

        // Classification only needs positive membership. Unidentified patterns match by instance.
        var planned = new HashSet<PlanIdentity.PatternIdentity>();
        Set<IPatternDetails> byInstance = Collections.newSetFromMap(new IdentityHashMap<>());
        plannedTasks.forEach((pattern, count) -> {
            if (count == null || count <= 0L) {
                return;
            }
            var identity = safePatternIdentity(pattern);
            if (identity == null) {
                byInstance.add(pattern);
            } else {
                planned.add(identity);
            }
        });
        boolean ordered = false;
        boolean dynamic = false;
        for (ComponentPlanningResult component : components) {
            if (component.type() != ComponentPlanningResult.Type.CYCLIC) continue;
            boolean plannedMember = component.executionPatterns().stream().anyMatch(pattern -> {
                var identity = safePatternIdentity(pattern);
                return identity == null ? byInstance.contains(pattern) : planned.contains(identity);
            });
            switch (component.cycleDisposition()) {
                case BLOCKED -> { return BLOCKED; }
                case NOT_REQUIRED, STOCK_SATISFIED -> {
                    if (plannedMember) return BLOCKED;
                }
                case ORDERED_EXECUTION -> {
                    if (!plannedMember || component.cycleStatus() != CyclePlanningStatus.SOLVED
                            || component.cycleResult() == null || !component.cycleResult().status().solved()) {
                        return BLOCKED;
                    }
                    ordered = true;
                }
                case DYNAMIC_EXECUTION -> {
                    if (!plannedMember || component.cycleStatus() != CyclePlanningStatus.SOLVED
                            || component.cycleResult() == null || !component.cycleResult().status().solved()
                            || !component.cycleResult().hasExactExecutionCounts()) {
                        return BLOCKED;
                    }
                    dynamic = true;
                }
            }
        }
        return dynamic ? DYNAMIC : ordered ? ORDERED : NONE;
    }

    public static boolean componentIsOrdered(ComponentPlanningResult component) {
        return component != null && component.type() == ComponentPlanningResult.Type.CYCLIC
            && component.cycleDisposition() == CycleExecutionDisposition.ORDERED_EXECUTION;
    }

    public static boolean componentIsDynamic(ComponentPlanningResult component) {
        return component != null && component.type() == ComponentPlanningResult.Type.CYCLIC
            && component.cycleDisposition() == CycleExecutionDisposition.DYNAMIC_EXECUTION;
    }

    public static boolean componentIsExecutableCycle(ComponentPlanningResult component) {
        return componentIsOrdered(component) || componentIsDynamic(component);
    }

    private static PlanIdentity.PatternIdentity safePatternIdentity(IPatternDetails pattern) {
        if (pattern == null) return null;
        try {
            PlanIdentity.PatternIdentity identity = PlanIdentity.patternIdentityFor(pattern);
            return identity != null && identity.kind() != null && identity.value() != null ? identity : null;
        } catch (RuntimeException rejected) {
            return null;
        }
    }
}
