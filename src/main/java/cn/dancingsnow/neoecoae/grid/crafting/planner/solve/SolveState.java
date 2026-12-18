package cn.dancingsnow.neoecoae.grid.crafting.planner.solve;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.PatternContractReader;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.ExecutionProvenance;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialDemand;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialProvenance;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialSource;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SolveState {
    public final PlannerCounter stored = new PlannerCounter();
    private final PlannerCounter crafted = new PlannerCounter();
    public final MaterialProvenance provenance;
    public final PlannerCounter used = new PlannerCounter();
    public final PlannerCounter emitted = new PlannerCounter();
    public final PlannerCounter missing = new PlannerCounter();
    public final Map<AEKey, PlannerAmount> demand = new LinkedHashMap<>();
    final Map<AEKey, PlannerAmount> stockedWorkingInputs = new HashMap<>();
    final Map<IPatternDetails, Map<AEKey, PlannerAmount>> pendingWorkingInputs = new HashMap<>();
    public final Map<IPatternDetails, PlannerAmount> patternTimes = new LinkedHashMap<>();
    final Map<AEKey, IPatternDetails> demandProducers = new HashMap<>();
    public final Map<AEKey, CompiledPattern> selected = new HashMap<>();
    final Map<AEKey, Set<CompiledPattern>> orderedProducers = new LinkedHashMap<>();
    boolean orderedProducerShortage;
    final Map<AEKey, IPatternDetails> deferredSuppliers = new LinkedHashMap<>();
    public final Map<AEKey, Set<AEKey>> parents = new HashMap<>();
    public final Set<AEKey> unsupported = new LinkedHashSet<>();
    public PlannerAmount bytes = PlannerAmount.ZERO;
    private PlannerAmount uncommittedPreviewBytes = PlannerAmount.ZERO;

    public SolveState(KeyCounter inventory) {
        this(new MaterialProvenance());

        for (var entry : inventory) {
            if (entry.getLongValue() > 0) {
                stored.add(entry.getKey(), entry.getLongValue());
            }
        }
    }

    public SolveState(PlannerInventorySnapshot inventory) {
        this(new MaterialProvenance());
        inventory.initialize(stored);
    }

    private SolveState(MaterialProvenance provenance) {
        this.provenance = provenance;
    }

    /** AE2-facing view. Callers must only use this after execution representability was checked. */
    public KeyCounter usedItems() {
        return used.toKeyCounterExact("used items");
    }

    /** AE2-facing view. Callers must only use this after execution representability was checked. */
    public KeyCounter emittedItems() {
        return emitted.toKeyCounterExact("emitted items");
    }

    /** AE2-facing view. Callers must only use this after execution representability was checked. */
    public KeyCounter missingItems() {
        return missing.toKeyCounterExact("missing items");
    }

    /** Exact planner view of the used inventory. */
    public Map<AEKey, PlannerAmount> usedAmounts() {
        return used.asMap();
    }

    /** Exact planner view of emitted material. */
    public Map<AEKey, PlannerAmount> emittedAmounts() {
        return emitted.asMap();
    }

    /** Exact planner view of missing material. */
    public Map<AEKey, PlannerAmount> missingAmounts() {
        return missing.asMap();
    }

    /** Exact planner view of pattern firing counts. */
    public Map<IPatternDetails, PlannerAmount> plannerPatternTimes() {
        return patternTimes;
    }

    public PlannerAmount totalFirings() {
        return patternTimes.values().stream().reduce(PlannerAmount.ZERO, PlannerAmount::add);
    }

    public void recalculateBytes(Map<AEKey, PlannerAmount> grossDemand) {
        PlannerAmount total = PlannerAmount.of(grossDemand.size()).multiply(8L).add(totalFirings());

        for (var entry : grossDemand.entrySet()) {
            total = total.add(PlannerAmount.stackBytes(entry.getValue(), entry.getKey().getAmountPerByte()));
        }

        bytes = total;
    }

    /** Exact planner view of material demand. */
    public Map<AEKey, PlannerAmount> plannerDemands() {
        return demand;
    }

    /** AE2-facing view retained for existing consumers. */
    public Map<IPatternDetails, Long> patternTimes() {
        return exactLongMap(patternTimes, "pattern times");
    }

    /** AE2-facing view retained for existing consumers. */
    public Map<AEKey, Long> demands() {
        return exactLongMap(demand, "demand");
    }

    /** AE2-facing view retained for existing consumers. */
    public long demandFor(AEKey key) {
        return demandAmountFor(key).longValueExact();
    }

    public PlannerAmount demandAmountFor(AEKey key) {
        return demand.getOrDefault(key, PlannerAmount.ZERO);
    }

    public boolean hasPlannedCrafting() {
        return !patternTimes.isEmpty();
    }

    Set<CompiledPattern> selectedProducers(AEKey key) {
        CompiledPattern primary = selected.get(key);
        var ordered = orderedProducers.get(key);
        if (ordered == null) {
            return primary == null ? Set.of() : Set.of(primary);
        }

        if (primary == null || ordered.contains(primary)) {
            return ordered;
        }

        Set<CompiledPattern> result = new LinkedHashSet<>(ordered);
        result.add(primary);
        return result;
    }

    /** AE2-facing storage size; exact only after representability has been established. */
    public long bytes() {
        return bytes.longValueExact();
    }

    /** Includes expanded missing-material branches without treating their tasks as executable. */
    public PlannerAmount plannerBytes() {
        return bytes.add(uncommittedPreviewBytes);
    }

    public ExecutionProvenance executionProvenance() {
        return provenance.freeze();
    }

    public void retainPreviewBytes(PlannerAmount amount) {
        uncommittedPreviewBytes = uncommittedPreviewBytes.add(amount);
    }

    public PlannerAmount craftedAmount(AEKey key) {
        return crafted.get(key);
    }

    public void creditCrafted(AEKey key, IPatternDetails pattern, PlannerAmount amount) {
        crafted.add(key, amount);
        provenance.credit(key, pattern, amount);
    }

    public void consumeCrafted(AEKey key, PlannerAmount amount) {
        provenance.consumePendingCredit(key, amount);
        crafted.remove(key, amount);
    }

    public void consumeCrafted(MaterialDemand demand, AEKey key, PlannerAmount amount) {
        provenance.consumeCredit(demand, key, amount);
        crafted.remove(key, amount);
    }

    private void reserveBoundary(int componentId, AEKey key, PlannerAmount amount) {
        if (amount.isZero()) {
            return;
        }

        MaterialDemand boundary = MaterialDemand.boundary(componentId, key, amount);
        provenance.register(boundary);
        provenance.allocate(boundary, key, MaterialSource.Stock.INSTANCE, amount);
    }

    /**
     * Finds quantities that need exact execution because they exceed AE2's long-valued plan or batch fields.
     */
    public List<ExecutionAmountIssue> executionAmountIssues() {
        List<ExecutionAmountIssue> issues = new ArrayList<>();
        collectExecutionIssues(issues, used, "used inventory");
        collectExecutionIssues(issues, emitted, "emitted items");
        collectExecutionIssues(issues, missing, "missing items");

        for (var entry : patternTimes.entrySet()) {
            IPatternDetails pattern = entry.getKey();
            PlannerAmount count = entry.getValue();
            if (!count.fitsLong()) {
                issues.add(new ExecutionAmountIssue(null, pattern, count, "pattern firing count"));
            } else if (count.compareTo(PlannerAmount.ONE) > 0) {
                var outputs = PatternContractReader.read(pattern).outputs();
                if (outputs.size() == 1) {
                    var output = outputs.getFirst();
                    addBatchOutputIssue(issues, pattern, output.what(), count.multiply(output.amount()));
                } else if (!outputs.isEmpty()) {
                    SolveWorkspace.outputAmounts(outputs, count)
                            .forEach(
                                    (key, amount) -> addBatchOutputIssue(
                                            issues,
                                            pattern,
                                            key,
                                            amount
                                    )
                            );
                }
            }
        }

        if (!bytes.fitsLong()) {
            issues.add(new ExecutionAmountIssue(null, null, bytes, "plan bytes"));
        }

        return issues;
    }

    public record ExecutionAmountIssue(AEKey key, IPatternDetails producer, PlannerAmount amount, String stage) {
    }

    private static void addBatchOutputIssue(
            List<ExecutionAmountIssue> issues,
            IPatternDetails pattern,
            AEKey key,
            PlannerAmount amount
    ) {
        if (!amount.fitsLong()) {
            issues.add(new ExecutionAmountIssue(key, pattern, amount, "pattern batch output"));
        }
    }

    /** Exposes a disabled cycle as a normal AE2 missing entry without inventing missing internal SCC members. */
    void markCycleMissing(Map<AEKey, Long> requiredOutputs) {
        markExactCycleMissing(plannerAmounts(requiredOutputs));
    }

    void markExactCycleMissing(Map<AEKey, PlannerAmount> requiredOutputs) {
        for (var entry : requiredOutputs.entrySet()) {
            PlannerAmount amount = entry.getValue();
            if (amount.signum() > 0) {
                missing.set(entry.getKey(), missing.get(entry.getKey()).max(amount));
            }
        }
    }

    /**
     * Records material deficits discovered while solving a cycle boundary. These are leaf inputs from the
     * external DAG, so they must be exposed through AE2's normal missing-items counter even though the cycle
     * transaction itself is not committed.
     */
    void markMissing(Map<AEKey, Long> deficits) {
        markExactMissing(plannerAmounts(deficits));
    }

    void markExactMissing(Map<AEKey, PlannerAmount> deficits) {
        for (var entry : deficits.entrySet()) {
            PlannerAmount amount = entry.getValue();
            if (amount.signum() > 0) {
                // External-demand entries are independent deficits; accumulate them when multiple cycle
                // boundaries require the same leaf material.
                missing.add(entry.getKey(), amount);
            }
        }
    }

    /** Records an exact planner-side deficit discovered after solving (for example by raw AE2 contract validation). */
    public void markMissing(AEKey key, PlannerAmount deficit) {
        if (key == null || deficit == null || deficit.signum() <= 0) {
            return;
        }

        missing.add(key, deficit);
    }

    /** Commits external DAG work and its cycle as one copy-and-replace transaction. */
    boolean applyCycleTransaction(
            int componentId,
            Map<AEKey, Long> requiredOutputs,
            CycleSolveResult cycle,
            Map<AEKey, Long> ownedCycleReservations,
            Map<AEKey, Long> plannedCycleInputs,
            Map<AEKey, Long> additionalCycleReservations,
            KeyCounter inventory,
            KeyCounter directExternalReservations,
            List<SolveState> externalStates
    ) {
        return applyExactCycleTransaction(
                componentId,
                plannerAmounts(requiredOutputs),
                cycle,
                plannerAmounts(ownedCycleReservations),
                plannerAmounts(plannedCycleInputs),
                plannerAmounts(additionalCycleReservations),
                PlannerInventorySnapshot.of(inventory, stored.unboundedKeys()),
                PlannerInventorySnapshot.of(directExternalReservations).amounts(),
                externalStates
        );
    }

    boolean applyExactCycleTransaction(
            int componentId,
            Map<AEKey, PlannerAmount> requiredOutputs,
            CycleSolveResult cycle,
            Map<AEKey, PlannerAmount> ownedCycleReservations,
            Map<AEKey, PlannerAmount> plannedCycleInputs,
            Map<AEKey, PlannerAmount> additionalCycleReservations,
            PlannerInventorySnapshot inventory,
            Map<AEKey, PlannerAmount> directExternalReservations,
            List<SolveState> externalStates
    ) {
        if (cycle == null || cycle.status() != CycleSolveStatus.SUCCESS || !cycle.exactSeedShortfall().isEmpty()) {
            return false;
        }

        SolveState candidate = copy();

        try {
            for (var entry : cycle.exactRequiredSeed().entrySet()) {
                if (entry.getValue().signum() < 0) {
                    return false;
                }

                PlannerAmount availableSeed = ownedCycleReservations.getOrDefault(entry.getKey(), PlannerAmount.ZERO)
                        .add(
                                plannedCycleInputs.getOrDefault(
                                        entry.getKey(),
                                        PlannerAmount.ZERO
                                )
                        );
                if (availableSeed.compareTo(entry.getValue()) < 0) {
                    return false;
                }
            }

            for (var entry : additionalCycleReservations.entrySet()) {
                if (entry.getValue().signum() < 0) {
                    return false;
                }

                candidate.used.add(entry.getKey(), entry.getValue());
                candidate.reserveBoundary(componentId, entry.getKey(), entry.getValue());
            }

            for (var entry : directExternalReservations.entrySet()) {
                candidate.used.add(entry.getKey(), entry.getValue());
                candidate.reserveBoundary(componentId, entry.getKey(), entry.getValue());
            }

            for (SolveState external : externalStates) {
                candidate.mergeExternal(external, componentId);
            }

            for (var entry : cycle.exactPatternTimes().entrySet()) {
                if (entry.getValue().signum() < 0) {
                    return false;
                }

                candidate.patternTimes.merge(entry.getKey(), entry.getValue(), PlannerAmount::add);
            }

            for (AEKey key : requiredOutputs.keySet()) {
                IPatternDetails deferred = candidate.deferredSuppliers.remove(key);
                if (deferred != null) {
                    candidate.provenance.resolveDeferred(
                            key,
                            deferred,
                            cycle.plannerTotalFirings().signum() > 0
                                    ? new MaterialSource.CycleOutput(componentId)
                                    : MaterialSource.Stock.INSTANCE
                    );
                }
            }

            if (cycle.plannerTotalFirings().signum() > 0) {
                for (var entry : requiredOutputs.entrySet()) {
                    PlannerAmount pending = candidate.provenance.pendingAmount(entry.getKey()).min(entry.getValue());
                    if (pending.signum() > 0) {
                        candidate.provenance.allocatePending(
                                entry.getKey(),
                                entry.getKey(),
                                new MaterialSource.CycleOutput(componentId),
                                pending
                        );
                    }
                }
            }

            for (var entry : candidate.used) {
                if (!candidate.stored.isUnbounded(entry.getKey())
                        && entry.getValue().compareTo(inventory.amountOf(entry.getKey())) > 0) {
                    return false;
                }
            }

            replaceWith(candidate);
            return true;
        } catch (ArithmeticException | IllegalArgumentException ignored) {
            return false;
        }
    }

    private static Map<AEKey, PlannerAmount> plannerAmounts(Map<AEKey, Long> values) {
        Map<AEKey, PlannerAmount> result = new LinkedHashMap<>();
        values.forEach((key, amount) -> result.put(key, PlannerAmount.of(amount)));
        return result;
    }

    public SolveState copy() {
        return copyWithProvenance(provenance.copy());
    }

    SolveState forkOrderedTrial() {
        return copyWithProvenance(provenance.forkTrial());
    }

    private SolveState copyWithProvenance(MaterialProvenance provenance) {
        SolveState copy = new SolveState(provenance);
        copy.stored.replaceFrom(stored);
        copy.crafted.replaceFrom(crafted);
        copy.used.replaceFrom(used);
        copy.emitted.replaceFrom(emitted);
        copy.missing.replaceFrom(missing);
        copy.demand.putAll(demand);
        copy.patternTimes.putAll(patternTimes);
        copy.demandProducers.putAll(demandProducers);
        copy.stockedWorkingInputs.putAll(stockedWorkingInputs);
        pendingWorkingInputs
                .forEach(
                        (pattern, amounts) -> copy.pendingWorkingInputs.put(
                                pattern,
                                new HashMap<>(amounts)
                        )
                );
        copy.selected.putAll(selected);
        orderedProducers.forEach((key, patterns) -> copy.orderedProducers.put(key, new LinkedHashSet<>(patterns)));
        copy.orderedProducerShortage = orderedProducerShortage;
        copy.deferredSuppliers.putAll(deferredSuppliers);
        parents.forEach((key, value) -> copy.parents.put(key, new LinkedHashSet<>(value)));
        copy.unsupported.addAll(unsupported);
        copy.bytes = bytes;
        copy.uncommittedPreviewBytes = uncommittedPreviewBytes;
        return copy;
    }

    private void mergeExternal(SolveState external, int componentId) {
        if (!external.missing.isEmpty() || !external.unsupported.isEmpty()) {
            throw new IllegalArgumentException();
        }

        for (var entry : external.used) {
            used.add(entry.getKey(), entry.getValue());
        }

        for (var entry : external.emitted) {
            emitted.add(entry.getKey(), entry.getValue());
        }

        external.demand.forEach((key, value) -> demand.merge(key, value, PlannerAmount::add));
        external.patternTimes.forEach((key, value) -> patternTimes.merge(key, value, PlannerAmount::add));
        demandProducers.putAll(external.demandProducers);
        selected.putAll(external.selected);
        deferredSuppliers.putAll(external.deferredSuppliers);
        external.parents
                .forEach(
                        (key, value) -> parents.computeIfAbsent(
                                key,
                                ignored -> new LinkedHashSet<>()
                        ).addAll(value)
                );
        // External surplus is not imported into crafted, so only its consumed-source attribution is mergeable.
        provenance.mergeSuppliersFrom(external.provenance.forCycleBoundary(componentId));
        bytes = bytes.add(external.bytes);
    }

    void replaceWith(SolveState source) {
        replacePlanningState(source);
        provenance.replaceWith(source.provenance);
    }

    void commitOrderedTrial(SolveState trial) {
        provenance.commitTrial(trial.provenance);
        replacePlanningState(trial);
    }

    private void replacePlanningState(SolveState source) {
        replaceCounter(stored, source.stored);
        replaceCounter(crafted, source.crafted);
        replaceCounter(used, source.used);
        replaceCounter(emitted, source.emitted);
        replaceCounter(missing, source.missing);
        demand.clear();
        demand.putAll(source.demand);
        patternTimes.clear();
        patternTimes.putAll(source.patternTimes);
        demandProducers.clear();
        demandProducers.putAll(source.demandProducers);
        selected.clear();
        selected.putAll(source.selected);
        parents.clear();
        orderedProducers.clear();
        orderedProducers.putAll(source.orderedProducers);
        orderedProducerShortage = source.orderedProducerShortage;
        deferredSuppliers.clear();
        deferredSuppliers.putAll(source.deferredSuppliers);
        source.parents.forEach((key, value) -> parents.put(key, new LinkedHashSet<>(value)));
        unsupported.clear();
        unsupported.addAll(source.unsupported);
        bytes = source.bytes;
        uncommittedPreviewBytes = source.uncommittedPreviewBytes;
    }

    private void collectExecutionIssues(List<ExecutionAmountIssue> issues, PlannerCounter counter, String stage) {
        for (var entry : counter) {
            if (!entry.getValue().fitsLong()) {
                issues.add(
                        new ExecutionAmountIssue(
                                entry.getKey(),
                                demandProducers.get(entry.getKey()),
                                entry.getValue(),
                                stage
                        )
                );
            }
        }
    }

    private static <K> Map<K, Long> exactLongMap(Map<K, PlannerAmount> source, String stage) {
        Map<K, Long> result = new LinkedHashMap<>();

        for (var entry : source.entrySet()) {
            if (!entry.getValue().fitsLong()) {
                throw new ArithmeticException(stage + " exceeds AE2 long range: " + entry.getValue());
            }

            result.put(entry.getKey(), entry.getValue().longValueExact());
        }

        return result;
    }

    private static void replaceCounter(PlannerCounter target, PlannerCounter source) {
        target.replaceFrom(source);
    }
}
