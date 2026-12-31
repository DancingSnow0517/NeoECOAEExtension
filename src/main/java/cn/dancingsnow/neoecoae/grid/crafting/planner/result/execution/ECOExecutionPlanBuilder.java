package cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution;

import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult;
import appeng.api.crafting.IPatternDetails;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.PatternRun;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.RepeatLayout;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.PlanIdentity;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.ExecutionProvenance;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/** The only boundary that interprets planner components as an executable contract. */
public final class ECOExecutionPlanBuilder {
    private ECOExecutionPlanBuilder() { }

    public static ECOExecutionPlan build(PlanIdentity.Signature signature, ExecutionMode mode,
            List<ComponentPlanningResult> components, List<Integer> executionOrder,
            Map<IPatternDetails, Long> patternTimes) {
        return build(signature, mode, components, executionOrder, patternTimes, null);
    }

    public static ECOExecutionPlan build(PlanIdentity.Signature signature, ExecutionMode mode,
            List<ComponentPlanningResult> components, List<Integer> executionOrder,
            Map<IPatternDetails, Long> patternTimes, @Nullable ExecutionProvenance provenance) {
        Map<IPatternDetails, PlannerAmount> exact = new LinkedHashMap<>();
        patternTimes.forEach((pattern, count) -> exact.put(pattern, PlannerAmount.of(count)));
        Map<appeng.api.stacks.AEKey, PlannerAmount> used = new LinkedHashMap<>();
        signature.usedItems().forEach((key, count) -> used.put(key, PlannerAmount.of(count)));
        return buildExact(signature, mode, components, executionOrder, exact, used, provenance);
    }

    public static ECOExecutionPlan buildExact(PlanIdentity.Signature signature, ExecutionMode mode,
            List<ComponentPlanningResult> components, List<Integer> executionOrder,
            Map<IPatternDetails, PlannerAmount> patternTimes, Map<appeng.api.stacks.AEKey, PlannerAmount> used,
            @Nullable ExecutionProvenance provenance) {
        var cyclesById = validatedCyclesById(used, components);
        var schedule = ECOExecutionSchedule.fromExact(components, executionOrder, patternTimes, provenance);

        Map<PlanIdentity.PatternIdentity, PlannedTask> selectedByIdentity = new LinkedHashMap<>();
        for (var entry : patternTimes.entrySet()) {
            if (entry.getValue() == null || entry.getValue().signum() <= 0) continue;
            var identity = requireIdentity(entry.getKey());
            PlannedTask existing = selectedByIdentity.get(identity);
            if (existing == null) selectedByIdentity.put(identity,
                new PlannedTask(identity, entry.getKey(), entry.getValue()));
            else existing.add(entry.getValue());
        }
        List<PlannedTask> selected = new ArrayList<>(selectedByIdentity.values());
        selected.sort(Comparator.comparing(task -> stableIdentity(task.identity())));

        var taskIdsByPhase = new ArrayList<List<Integer>>(schedule.phases().size());
        int assigned = 0;
        for (int phaseIndex = 0; phaseIndex < schedule.phases().size(); phaseIndex++) {
            var patterns = schedule.phases().get(phaseIndex).patternSet();
            taskIdsByPhase.add(new ArrayList<>(patterns.size()));
            for (var pattern : patterns) {
                var identity = requireIdentity(pattern);
                var task = selectedByIdentity.get(identity);
                if (task == null) {
                    throw new IllegalStateException("A positive task has no phase owner");
                }
                if (task.phaseIndex >= 0) {
                    throw new IllegalStateException("A physical pattern is owned by multiple phases: " + identity);
                }
                task.phaseIndex = phaseIndex;
                assigned++;
            }
        }
        if (assigned != selected.size()) {
            throw new IllegalStateException("Execution phases do not cover the complete positive task vector");
        }

        // Assign IDs in stable identity order so each phase receives its IDs already sorted.
        var tasks = new ArrayList<ECOExecutionPlan.TaskSpec>(selected.size());
        for (var task : selected) {
            var phase = schedule.phases().get(task.phaseIndex);
            var component = cyclesById.get(phase.componentId());
            boolean ordered = phase.type() == ECOExecutionSchedule.Type.CYCLE
                && component != null && component.cycleResult() != null
                && !component.cycleResult().executionPlan().isEmpty();
            var kind = phase.type() == ECOExecutionSchedule.Type.DAG ? ECOExecutionPlan.TaskKind.DAG
                : phase.type() == ECOExecutionSchedule.Type.DYNAMIC_CYCLE
                    ? ECOExecutionPlan.TaskKind.CYCLE_DYNAMIC
                    : ordered ? ECOExecutionPlan.TaskKind.CYCLE_ORDERED : ECOExecutionPlan.TaskKind.CYCLE_REMAINDER;
            task.id = tasks.size();
            taskIdsByPhase.get(task.phaseIndex).add(task.id);
            var slots = provenance == null ? null : provenance.fixedInputs().get(task.pattern());
            // An identity may merge physical aliases. A partial allocation cannot cover the merged task.
            if (slots == null || !slots.isEmpty() && !slots.get(0).plannerTotalCrafts().equals(task.count())) {
                slots = defaultAllocations(task.pattern(), task.count());
            }
            tasks.add(new ECOExecutionPlan.TaskSpec(
                    task.id, task.identity(), task.pattern(),
                    ECOExecutionPlan.PatternRuntimeInfo.from(task.pattern()), task.count(), task.phaseIndex, kind,
                    slots
            ));
        }

        var phases = new ArrayList<ECOExecutionPlan.PhaseSpec>(schedule.phases().size());
        var dependencies = schedule.dependencies();
        int nextEdge = 0;
        for (int phaseIndex = 0; phaseIndex < schedule.phases().size(); phaseIndex++) {
            var schedulePhase = schedule.phases().get(phaseIndex);
            var taskIds = List.copyOf(taskIdsByPhase.get(phaseIndex));
            List<ECOExecutionPlan.ExecutionStep> steps = List.of();
            Map<Integer, PlannerAmount> dynamicFirings = Map.of();
            var component = cyclesById.get(schedulePhase.componentId());
            var cycle = component == null || schedulePhase.type() == ECOExecutionSchedule.Type.DAG
                    ? null : component.cycleResult();
            if (schedulePhase.type() == ECOExecutionSchedule.Type.CYCLE && cycle != null) {
                steps = new ArrayList<>();
                for (PatternRun run : ECOOrderedCycleBatching.normalize(cycle.executionPlan())) {
                    if (run.plannerCount().signum() <= 0) continue;
                    var task = selectedByIdentity.get(requireIdentity(run.details()));
                    if (task == null || task.phaseIndex != phaseIndex) {
                        throw new IllegalStateException("Compact cycle trace references a task outside its phase");
                    }
                    steps.add(new ECOExecutionPlan.ExecutionStep(
                            task.id, run.plannerCount(), run.repeatWidth(), run.plannerRepetitions()
                    ));
                }
                validateCycleCounts(component, steps, tasks, selectedByIdentity);
            } else if (schedulePhase.type() == ECOExecutionSchedule.Type.DYNAMIC_CYCLE && cycle != null) {
                dynamicFirings = new LinkedHashMap<>();
                for (var firing : cycle.exactPatternTimes().entrySet()) {
                    if (firing.getValue() == null || firing.getValue().signum() <= 0) continue;
                    var task = selectedByIdentity.get(requireIdentity(firing.getKey()));
                    if (task == null || task.phaseIndex != phaseIndex) {
                        throw new IllegalStateException("Dynamic firing vector references a task outside its phase");
                    }
                    dynamicFirings.merge(task.id, firing.getValue(), PlannerAmount::add);
                }
                validateDynamicCycleCounts(component, dynamicFirings, tasks);
            }
            List<Integer> predecessors = new ArrayList<>();
            while (nextEdge < dependencies.size() && dependencies.get(nextEdge).consumerPhase() == phaseIndex) {
                predecessors.add(dependencies.get(nextEdge++).producerPhase());
            }
            phases.add(new ECOExecutionPlan.PhaseSpec(
                    dynamicFirings, cycle == null ? Map.of() : cycle.exactRequiredSeed(),
                    phaseIndex, schedulePhase.componentId(), schedulePhase.type(),
                    taskIds, steps, List.copyOf(predecessors)
            ));
        }
        return new ECOExecutionPlan(signature, mode, tasks, phases, schedule);
    }

    private static List<PlannedInputAllocation> defaultAllocations(IPatternDetails pattern, PlannerAmount crafts) {
        List<PlannedInputAllocation> result = new ArrayList<>();
        var inputs = pattern.getInputs();
        if (inputs == null) return result;
        for (int slot = 0; slot < inputs.length; slot++) {
            var possible = inputs[slot].getPossibleInputs();
            if (possible == null || possible.length == 0 || possible[0] == null || possible[0].what() == null) continue;
            result.add(new PlannedInputAllocation(slot, List.of(new PlannedInputAllocation.Run(
                possible[0].what(), PlannerAmount.of(possible[0].amount())
                    .multiply(Math.max(1L, inputs[slot].getMultiplier())), crafts))));
        }
        return result;
    }

    private static void validateCycleCounts(ComponentPlanningResult component,
            List<ECOExecutionPlan.ExecutionStep> steps, List<ECOExecutionPlan.TaskSpec> tasks,
            Map<PlanIdentity.PatternIdentity, PlannedTask> selectedByIdentity) {
        Map<PlanIdentity.PatternIdentity, PlannerAmount> signature = PlanIdentity.exactTaskSignature(
            component.cycleResult().exactPatternTimes());
        if (signature == null) throw new IllegalStateException("Cycle firing vector has no stable identity");
        Map<PlanIdentity.PatternIdentity, PlannerAmount> expected = new HashMap<>();
        signature.forEach((identity, count) -> {
            if (count != null && count.signum() > 0) expected.put(identity, count);
        });
        Map<PlanIdentity.PatternIdentity, PlannerAmount> actual = new HashMap<>();
        PlannerAmount[] repeats = RepeatLayout.plannerMultipliers(steps);
        for (int i = 0; i < steps.size(); i++) {
            var step = steps.get(i);
            actual.merge(tasks.get(step.taskId()).identity(),
                step.plannerCount().multiply(repeats[i]), PlannerAmount::add);
        }
        if (!actual.equals(expected)) {
            throw new IllegalStateException("Compact cycle trace does not equal the solved firing vector");
        }
        for (var entry : actual.entrySet()) {
            var task = selectedByIdentity.get(entry.getKey());
            if (entry.getValue().compareTo(task.count()) > 0) {
                throw new IllegalStateException("Cycle trace consumes more than the aggregate AE2 task count");
            }
        }
    }

    private static Map<Integer, ComponentPlanningResult> validatedCyclesById(
            Map<appeng.api.stacks.AEKey, PlannerAmount> used,
            List<ComponentPlanningResult> components
    ) {
        var cyclesById = new HashMap<Integer, ComponentPlanningResult>();
        Map<appeng.api.stacks.AEKey, PlannerAmount> reservations = new HashMap<>();
        for (ComponentPlanningResult component : components) {
            if (component.type() != ComponentPlanningResult.Type.CYCLIC) continue;
            cyclesById.put(component.componentId(), component);
            switch (component.cycleDisposition()) {
                case NOT_REQUIRED -> {
                    if ((component.cycleResult() != null && component.cycleResult().hasPositiveFirings())
                            || !component.plannerStockReservations().isEmpty()) {
                        throw componentFailure(component,
                            "NOT_REQUIRED component has positive firings or stock reservations");
                    }
                }
                case STOCK_SATISFIED -> validateStockSatisfied(used, component);
                case ORDERED_EXECUTION -> validateOrdered(component);
                case DYNAMIC_EXECUTION -> validateDynamic(component);
                case BLOCKED -> throw componentFailure(component,
                    "Planner marked cyclic component BLOCKED: " + component.diagnostic());
            }
            for (var reservation : component.plannerStockReservations().entrySet()) {
                PlannerAmount planned = reservation.getValue();
                PlannerAmount finalUsed = used.getOrDefault(reservation.getKey(), PlannerAmount.ZERO);
                if (planned.signum() <= 0 || finalUsed.compareTo(planned) < 0) {
                    throw componentFailure(component, "Stock reservation is absent from final usedItems: key="
                        + reservation.getKey() + " stockReserved=" + planned + " finalUsedItems=" + finalUsed);
                }
                reservations.merge(reservation.getKey(), planned, PlannerAmount::add);
            }
        }
        reservations.forEach((key, projected) -> {
            PlannerAmount finalUsed = used.getOrDefault(key, PlannerAmount.ZERO);
            if (projected.compareTo(finalUsed) > 0) {
                throw new IllegalStateException("Cycle stock reservation projections exceed final usedItems: key="
                    + key + " projected=" + projected + " finalUsedItems=" + finalUsed);
            }
        });
        return cyclesById;
    }

    private static void validateStockSatisfied(Map<appeng.api.stacks.AEKey, PlannerAmount> used,
            ComponentPlanningResult component) {
        if (component.plannerRequiredOutputs().isEmpty()) {
            throw componentFailure(component, "STOCK_SATISFIED component has no positive demand");
        }
        if (component.cycleResult() == null || !component.cycleResult().status().solved()
                || component.cycleResult().hasPositiveFirings()) {
            throw componentFailure(component, "STOCK_SATISFIED requires a solved zero-firing cycle result");
        }
        for (var requirement : component.plannerRequiredOutputs().entrySet()) {
            PlannerAmount required = requirement.getValue();
            PlannerAmount stockReserved = component.plannerStockReservations().getOrDefault(requirement.getKey(), PlannerAmount.ZERO);
            PlannerAmount finalUsed = used.getOrDefault(requirement.getKey(), PlannerAmount.ZERO);
            if (required.signum() <= 0 || stockReserved.compareTo(required) < 0 || finalUsed.compareTo(stockReserved) < 0) {
                throw componentFailure(component, "STOCK_SATISFIED accounting mismatch: key="
                    + requirement.getKey() + " required=" + required + " stockReserved=" + stockReserved
                    + " finalUsedItems=" + finalUsed);
            }
        }
    }

    private static void validateOrdered(ComponentPlanningResult component) {
        if (component.cycleResult() == null || !component.cycleResult().status().solved()
                || !component.cycleResult().hasPositiveFirings() || component.cycleResult().executionPlan().isEmpty()) {
            throw componentFailure(component,
                "ORDERED_EXECUTION requires solved positive firings and compact execution metadata");
        }
    }

    private static void validateDynamic(ComponentPlanningResult component) {
        if (component.cycleResult() == null || !component.cycleResult().status().solved()
                || !component.cycleResult().hasExactExecutionCounts()
                || !component.cycleResult().hasPositiveFirings()) {
            throw componentFailure(component,
                "DYNAMIC_EXECUTION requires solved positive exact firing metadata");
        }
    }

    private static void validateDynamicCycleCounts(ComponentPlanningResult component,
            Map<Integer, PlannerAmount> firings, List<ECOExecutionPlan.TaskSpec> tasks) {
        Map<PlanIdentity.PatternIdentity, PlannerAmount> signature = PlanIdentity.exactTaskSignature(
            component.cycleResult().exactPatternTimes());
        if (signature == null) throw new IllegalStateException("Dynamic cycle firing vector has no stable identity");
        Map<PlanIdentity.PatternIdentity, PlannerAmount> actual = new HashMap<>();
        firings.forEach((taskId, count) -> actual.merge(tasks.get(taskId).identity(), count, PlannerAmount::add));
        Map<PlanIdentity.PatternIdentity, PlannerAmount> expected = new HashMap<>();
        signature.forEach((identity, count) -> {
            if (count.signum() > 0) expected.put(identity, count);
        });
        if (!actual.equals(expected)) {
            throw new IllegalStateException("Dynamic cycle firing vector changed at the execution boundary");
        }
        firings.forEach((taskId, count) -> {
            if (count.compareTo(tasks.get(taskId).plannerTotalCount()) > 0) {
                throw new IllegalStateException("Dynamic cycle firing count exceeds aggregate AE2 task count");
            }
        });
    }

    private static IllegalStateException componentFailure(ComponentPlanningResult component, String detail) {
        return new IllegalStateException("cycleComponent=" + component.componentId() + " disposition="
            + component.cycleDisposition() + " requiredOutputs=" + component.plannerRequiredOutputs().size()
            + " stockReservations=" + component.plannerStockReservations().size() + " detail=" + detail);
    }

    private static PlanIdentity.PatternIdentity requireIdentity(IPatternDetails pattern) {
        var identity = PlanIdentity.patternIdentityFor(pattern);
        if (identity == null) throw new IllegalStateException("Execution pattern has no identity");
        return identity;
    }

    private static String stableIdentity(PlanIdentity.PatternIdentity identity) {
        return identity.kind().name() + ':' + identity.value();
    }

    private static final class PlannedTask {
        private final PlanIdentity.PatternIdentity identity;
        private final IPatternDetails pattern;
        private PlannerAmount count;
        private int phaseIndex = -1;
        private int id;
        private PlannedTask(PlanIdentity.PatternIdentity identity, IPatternDetails pattern, PlannerAmount count) {
            this.identity = identity; this.pattern = pattern; this.count = count;
        }
        PlanIdentity.PatternIdentity identity() { return identity; }
        IPatternDetails pattern() { return pattern; }
        PlannerAmount count() { return count; }
        void add(PlannerAmount amount) { count = count.add(amount); }
    }
}
