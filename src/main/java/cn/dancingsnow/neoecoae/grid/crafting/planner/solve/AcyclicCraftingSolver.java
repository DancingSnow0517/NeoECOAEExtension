package cn.dancingsnow.neoecoae.grid.crafting.planner.solve;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.stacks.AEItemKey;
import appeng.api.crafting.IPatternDetails;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningBudget;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningStageLogger;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledInput;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.PlanningStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialSource;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialDemand;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.AcyclicRoutePlan;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.PatternSemantics;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.ECOPlanTrace;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.PlanTraceEdge;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.PlanTraceNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.PlannerDiagnostic;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.ActiveRouteSelector;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.CandidateResolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.JointRouteOptimizer;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.JointOutputDemandQueue;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof.RouteQuantityProof;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;

public final class AcyclicCraftingSolver {
    public record Outcome(PlanningStatus status, SolveState state, ECOPlanTrace trace,
            Map<AEKey, Integer> cyclicRouteChoices, @Nullable SolveState missingRoutePreview) {
        public Outcome(PlanningStatus status, SolveState state, ECOPlanTrace trace) {
            this(status, state, trace, Map.of());
        }
        public Outcome(PlanningStatus status, SolveState state, ECOPlanTrace trace,
                Map<AEKey, Integer> cyclicRouteChoices) {
            this(status, state, trace, cyclicRouteChoices, null);
        }
    }
    private final CandidateResolver candidates = new CandidateResolver();
    private static final int MAX_LITE_EXPANSIONS_PER_KEY = 2;

    /**
     * Fixed-route traversal using the shared joint-output queue and exact material ledger. A material may be
     * expanded once more for late demand; cyclic materials are expanded only once and need captured stock
     * to close their feedback. Unchanged returns are working stock, not output credits or alternate routes.
     */
    public Outcome solveLite(CompiledNetwork network,
            cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.CondensationGraph condensation,
            PlannerInventorySnapshot inventory, long amount, ECOCancellation cancellation) throws InterruptedException {
        SolveState state = new SolveState(inventory);
        ECOPlanTrace trace = new ECOPlanTrace();
        if (amount <= 0L) return new Outcome(PlanningStatus.AMOUNT_OVERFLOW, state, trace);
        PlannerAmount goalAmount = PlannerAmount.of(amount);
        state.demand.put(network.goal(), goalAmount);
        state.provenance.register(MaterialDemand.goal(network.goal(), goalAmount));
        state.bytes = PlannerAmount.of(network.keys().size()).multiply(8L);

        Map<IPatternDetails, List<CompiledInput>> inputsByPattern = new java.util.IdentityHashMap<>();
        Map<AEKey, CompiledPattern> selected = new LinkedHashMap<>();
        for (var entry : network.producers().entrySet()) {
            cancellation.checkpoint();
            var patterns = entry.getValue();
            if (!patterns.isEmpty()) {
                selected.put(entry.getKey(), patterns.get(0));
                inputsByPattern.put(patterns.get(0).details(), patterns.get(0).inputs());
            }
        }
        Set<AEKey> looping = new LinkedHashSet<>();
        for (var cycle : condensation.cycles()) {
            looping.addAll(cycle.members());
        }
        List<AEKey> order = selectedRoute(network, Map.of(), Set.of(), Set.of(), Set.of(network.goal()), cancellation);
        if (order == null) order = List.copyOf(network.keys());
        JointOutputDemandQueue pending = new JointOutputDemandQueue(order, selected, Set.of(), Set.of());
        Map<AEKey, Integer> expansions = new HashMap<>();
        pending.add(network.goal());
        var tools = new SpecialPatternResolver(network, state, Map.of(), cancellation);
        while (!pending.isEmpty()) {
            cancellation.checkpoint();
            AEKey key = pending.poll(cancellation);
            CompiledPattern pattern = selected.get(key);
            PlannerAmount requested = state.provenance.pendingAmount(key);
            if (requested.isZero()) continue;
            state.bytes = state.bytes.add(PlannerAmount.stackBytes(requested, key.getAmountPerByte()));
            consumeLiteStock(state, key, inputsByPattern);
            consumeLiteCredit(state, key);
            requested = state.provenance.pendingAmount(key);
            // Wait for late byproducts before requesting the remaining amount from emitters.
            if (requested.isZero() || pattern == null || network.emittable().contains(key)) {
                continue;
            }
            if (!pattern.fastSupported()) {
                state.unsupported.add(key);
                continue;
            }
            int limit = looping.contains(key) ? 1 : MAX_LITE_EXPANSIONS_PER_KEY;
            int expanded = expansions.getOrDefault(key, 0);
            if (expanded >= limit) continue;
            expansions.put(key, expanded + 1);
            state.selected.put(key, pattern);
            PlannerAmount times = requested.ceilDiv(pattern.outputPerPattern());
            state.patternTimes.merge(pattern.details(), times, PlannerAmount::add);
            state.bytes = state.bytes.add(times);
            state.provenance.allocatePending(key, key, new MaterialSource.PatternOutput(pattern.details(), true), requested);
            creditPatternOutputs(state, pattern, key, requested, SolveWorkspace.outputAmounts(pattern, times));
            if (pattern.specialAnalysis().special()) tools.resolve(pattern, times);
            Map<AEKey, PlannerAmount> simultaneous = null;
            for (int slot = 0; slot < pattern.inputs().size(); slot++) {
                cancellation.checkpoint();
                CompiledInput input = pattern.inputs().get(slot);
                if (pattern.specialAnalysis().excludesFromCycleGraph(input)) continue;
                if (input.reusable()) {
                    if (simultaneous == null) simultaneous = new HashMap<>();
                    if (requireWorkingStock(state, pattern, slot, input, simultaneous)) pending.add(input.key());
                    continue;
                }
                PlannerAmount required = input.amountPerPattern().multiply(times);
                state.provenance.register(MaterialDemand.input(pattern.details(), slot, input.key(), required));
                state.demand.merge(input.key(), required, PlannerAmount::add);
                pending.add(input.key());
            }
        }
        // Settle each key once after crediting all fixed-route outputs.
        for (AEKey key : state.demand.keySet()) {
            cancellation.checkpoint();
            consumeLiteStock(state, key, inputsByPattern);
            consumeLiteCredit(state, key);
            PlannerAmount remaining = state.provenance.pendingAmount(key);
            // Special tool acquisition also registers its leaf demand. This is the final unpaid
            // balance, not a new deficit.
            if (remaining.signum() > 0 && emitIfAvailable(network, state, key, remaining)) {
                remaining = PlannerAmount.ZERO;
            }
            state.missing.set(key, remaining);
        }
        addTrace(network, state, goalAmount, trace);
        if (!state.unsupported.isEmpty()) return new Outcome(PlanningStatus.PARTIAL_UNSUPPORTED, state, trace);
        if (addExecutionRepresentabilityDiagnostics(state, trace)) {
            return new Outcome(PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE, state, trace);
        }
        if (state.executionProvenance().hasPatternCycle(state.patternTimes.keySet(), cancellation)) {
            trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.CYCLE_DISABLED,
                "Lite byproduct allocations require a startup cycle; enable cycle planning"));
            return new Outcome(PlanningStatus.CYCLE_UNRESOLVED, state, trace);
        }
        trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.FAST_DAG,
            "Lite crafting: one fixed producer per material, joint-output credit, at most one supplemental expansion"));
        return new Outcome(state.missing.isEmpty() ? PlanningStatus.SUCCESS : PlanningStatus.MISSING_ITEMS, state, trace);
    }

    private static boolean emitIfAvailable(CompiledNetwork network, SolveState state, AEKey key, PlannerAmount amount) {
        if (!network.emittable().contains(key)) {
            return false;
        }
        addCounter(state.emitted, key, amount);
        state.provenance.allocatePending(key, key, MaterialSource.Emitted.INSTANCE, amount);
        return true;
    }

    private static void consumeLiteCredit(SolveState state, AEKey key) {
        PlannerAmount credited = state.provenance.pendingAmount(key).min(state.craftedAmount(key));
        if (credited.signum() > 0) state.consumeCrafted(key, credited);
    }

    /** Only captured stock can be shared without assigning another physical producer dependency. */
    private static boolean requireWorkingStock(SolveState state, CompiledPattern pattern, int slot,
            CompiledInput input, Map<AEKey, PlannerAmount> simultaneous) {
        AEKey key = input.key();
        PlannerAmount needed = simultaneous.merge(key, input.amountPerPattern(), PlannerAmount::add);
        PlannerAmount shared = state.stockedWorkingInputs.getOrDefault(key, PlannerAmount.ZERO);
        var dedicated = state.pendingWorkingInputs.getOrDefault(pattern.details(), Map.of());
        PlannerAmount additional = needed.subtract(shared).subtract(dedicated.getOrDefault(key, PlannerAmount.ZERO));
        if (additional.signum() <= 0) return false;

        MaterialDemand demand = MaterialDemand.input(pattern.details(), slot, key, additional);
        state.provenance.register(demand);
        state.demand.merge(key, additional, PlannerAmount::add);
        state.demandProducers.put(key, pattern.details());
        state.parents.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(pattern.producedKey());
        PlannerAmount stocked = consumeStoredForInput(state, key, additional, false, demand, pattern.details(), input.source());
        if (stocked.signum() > 0) state.stockedWorkingInputs.merge(key, stocked, PlannerAmount::add);
        PlannerAmount remaining = additional.subtract(stocked);
        if (remaining.isZero()) return false;
        state.pendingWorkingInputs.computeIfAbsent(pattern.details(), ignored -> new HashMap<>())
            .merge(key, remaining, PlannerAmount::add);
        return true;
    }


    /** Reserve exact demands first; an ID override belongs to its processing input, never to the final goal. */
    private static void consumeLiteStock(SolveState state, AEKey key,
            Map<IPatternDetails, List<CompiledInput>> inputsByPattern) {
        List<MaterialDemand> pending = state.provenance.pendingDemands(key);
        for (boolean fuzzy : new boolean[] {false, true}) {
            for (MaterialDemand demand : pending) {
                if (demand.kind() != MaterialDemand.Kind.INPUT) continue;
                CompiledInput input = inputsByPattern.get(demand.consumer()).get(demand.inputSlot());
                if (input.ignoresComponents() != fuzzy) continue;
                consumeStoredForInput(state, key, state.provenance.remaining(demand), fuzzy,
                    demand, demand.consumer(), input.source());
            }
        }
    }

    public Outcome solve(CompiledNetwork network, AcyclicRoutePlan route, KeyCounter inventory, long amount,
            ECOCancellation cancellation) throws InterruptedException {
        return solve(network, route, inventory, amount, Map.of(), cancellation);
    }

    public Outcome solve(CompiledNetwork network, AcyclicRoutePlan route, KeyCounter inventory, long amount,
            Map<AEKey, Integer> initialChoices, ECOCancellation cancellation) throws InterruptedException {
        return solve(network, route, inventory, amount, initialChoices, Set.of(), cancellation);
    }

    /**
     * Patterns owned by a cyclic component are selected to preserve route identity, but their arithmetic is
     * deferred wholesale to that component. This prevents one self-growing transition from being planned once
     * for an acyclic byproduct and a second time for its feedback member.
     */
    public Outcome solve(CompiledNetwork network, AcyclicRoutePlan route, KeyCounter inventory, long amount,
            Map<AEKey, Integer> initialChoices, Set<IPatternDetails> deferredPatterns,
            ECOCancellation cancellation) throws InterruptedException {
        return solve(network, route, inventory, amount, initialChoices, deferredPatterns,
            false, cancellation);
    }

    public Outcome solve(CompiledNetwork network, AcyclicRoutePlan route, KeyCounter inventory, long amount,
            Map<AEKey, Integer> initialChoices, Set<IPatternDetails> deferredPatterns,
            boolean ignorePatternSubstitutions, ECOCancellation cancellation) throws InterruptedException {
        return solve(network, route, PlannerInventorySnapshot.of(inventory), amount, initialChoices,
            deferredPatterns, ignorePatternSubstitutions, cancellation);
    }

    public Outcome solve(CompiledNetwork network, AcyclicRoutePlan route, PlannerInventorySnapshot inventory,
            long amount, Map<AEKey, Integer> initialChoices, Set<IPatternDetails> deferredPatterns,
            boolean ignorePatternSubstitutions, ECOCancellation cancellation) throws InterruptedException {
        return solve(network, inventory, amount, initialChoices, deferredPatterns, ignorePatternSubstitutions, cancellation);
    }

    public Outcome solve(CompiledNetwork network, PlannerInventorySnapshot inventory, long amount,
            Map<AEKey, Integer> initialChoices, Set<IPatternDetails> deferredPatterns,
            boolean ignorePatternSubstitutions, ECOCancellation cancellation) throws InterruptedException {
        return solveGoals(network, inventory, Map.of(network.goal(), PlannerAmount.of(amount)), true,
            initialChoices, deferredPatterns, ignorePatternSubstitutions, cancellation);
    }

    /** Boundary goals share one inventory and output-credit ledger; none is a player's newly crafted goal. */
    public Outcome solveDemands(CompiledNetwork network, PlannerInventorySnapshot inventory, Map<AEKey, Long> demands,
            Map<AEKey, Integer> initialChoices, Set<IPatternDetails> deferredPatterns,
            boolean ignorePatternSubstitutions, ECOCancellation cancellation) throws InterruptedException {
        Map<AEKey, PlannerAmount> goals = new LinkedHashMap<>();
        demands.forEach((key, amount) -> { if (amount > 0) goals.put(key, PlannerAmount.of(amount)); });
        return solveExactDemands(network, inventory, goals, initialChoices, deferredPatterns,
            ignorePatternSubstitutions, cancellation);
    }

    public Outcome solveExactDemands(CompiledNetwork network, PlannerInventorySnapshot inventory,
            Map<AEKey, PlannerAmount> demands, Map<AEKey, Integer> initialChoices,
            Set<IPatternDetails> deferredPatterns, boolean ignorePatternSubstitutions,
            ECOCancellation cancellation) throws InterruptedException {
        return solveGoals(network, inventory, demands, false, initialChoices, deferredPatterns,
            ignorePatternSubstitutions, cancellation);
    }

    public static AcyclicRoutePlan ordinaryRoute(CompiledNetwork network, ECOCancellation cancellation)
            throws InterruptedException {
        if (!network.emittable().isEmpty() || network.multiplePaths() || network.fastProducersOf(network.goal()).isEmpty()) return null;
        for (var entry : network.producers().entrySet()) {
            cancellation.checkpoint();
            if (entry.getValue().isEmpty()) continue;
            if (entry.getValue().size() != 1) return null;
            var pattern = entry.getValue().get(0);
            if (pattern.outputs().size() != 1 || !JointRouteOptimizer.ordinaryConsumables(pattern)
                    || !entry.getKey().equals(pattern.outputs().get(0).what())) return null;
        }
        var order = selectedRoute(network, Map.of(), Set.of(), Set.of(), Set.of(network.goal()), cancellation);
        return order == null || order.size() != network.keys().size() ? null : new AcyclicRoutePlan(List.copyOf(order));
    }

    Outcome solveOrdinary(CompiledNetwork network, AcyclicRoutePlan route, PlannerInventorySnapshot inventory,
            long amount, ECOCancellation cancellation) throws InterruptedException {
        return solveGoals(network, inventory, Map.of(network.goal(), PlannerAmount.of(amount)), true,
            Map.of(), Set.of(), false, cancellation, null, route);
    }

    private Outcome solveGoals(CompiledNetwork network, PlannerInventorySnapshot inventory,
            Map<AEKey, PlannerAmount> goals, boolean additionalGoal, Map<AEKey, Integer> initialChoices,
            Set<IPatternDetails> deferredPatterns, boolean ignorePatternSubstitutions,
            ECOCancellation cancellation) throws InterruptedException {
        AcyclicSolveMetrics metrics = ECOPlanningStageLogger.isEnabled() ? new AcyclicSolveMetrics() : null;
        try {
            Outcome outcome = solveGoals(network, inventory, goals, additionalGoal, initialChoices,
                deferredPatterns, ignorePatternSubstitutions, cancellation, metrics, null);
            if (metrics != null) metrics.status = outcome.status().name();
            return outcome;
        } finally {
            if (metrics != null) metrics.finish();
        }
    }

    private Outcome solveGoals(CompiledNetwork network, PlannerInventorySnapshot inventory,
            Map<AEKey, PlannerAmount> goals, boolean additionalGoal, Map<AEKey, Integer> initialChoices,
            Set<IPatternDetails> deferredPatterns, boolean ignorePatternSubstitutions,
            ECOCancellation cancellation, AcyclicSolveMetrics metrics, AcyclicRoutePlan prepared) throws InterruptedException {
        PlannerAmount amount = goals.getOrDefault(network.goal(), PlannerAmount.ZERO);
        ECOPlanTrace trace = new ECOPlanTrace();
        if (goals.values().stream().anyMatch(value -> value.signum() <= 0)) {
            trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.AMOUNT_OVERFLOW, "Goal amount must be positive"));
            return new Outcome(PlanningStatus.AMOUNT_OVERFLOW, new SolveState(inventory), trace);
        }
        Map<AEKey, Integer> choices = new HashMap<>(initialChoices);
        SolveWorkspace workspace = new SolveWorkspace(inventory, choices);
        int retryBudget = Math.max(1, network.reachablePatternCount() + 1);
        SolveState state = null;
        SolveState missingRoute = null;
        cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingDependencyGraph universe = null;
        ActiveRouteSelector.RetryCheck retryCheck = null;
        for (int attempt = 0; attempt < retryBudget; attempt++) {
            cancellation.checkpoint();
            if (metrics != null) metrics.attempts++;
            if (attempt > 0) {
                // The caller classified the initial route. A numeric retry can add feedback through
                // secondary outputs even when its ordinary input edges still look like a DAG.
                if (universe == null) {
                    long started = metrics == null ? 0L : System.nanoTime();
                    try {
                        if (metrics != null) metrics.universeBuilds++;
                        universe = new cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingGraphBuilder()
                            .build(network, cancellation);
                    } finally {
                        if (metrics != null) metrics.universeNanos += System.nanoTime() - started;
                    }
                }
                if (retryCheck == null) {
                    retryCheck = new ActiveRouteSelector.RetryCheck(universe, deferredPatterns, metrics, cancellation);
                }
                if (retryCheck.requiresCycle(choices, cancellation)) {
                    return cyclicRouteOutcome(network, inventory, choices, trace, missingRoute);
                }
            }
            List<AEKey> currentRoute = attempt == 0 && prepared != null ? prepared.keys() : selectedRoute(
                network, choices, deferredPatterns, Set.of(), goals.keySet(), cancellation);
            state = currentRoute == null
                ? solveStockBackedRoute(
                        network, workspace, goals, additionalGoal, deferredPatterns,
                        inventory.copyStoredKeys(), ignorePatternSubstitutions, cancellation, metrics
                )
                : runOnce(network, new AcyclicRoutePlan(currentRoute),
                    workspace, goals, additionalGoal,
                    deferredPatterns, Set.of(), ignorePatternSubstitutions, cancellation, metrics);
            if (state == null) {
                return cyclicRouteOutcome(network, inventory, choices, trace, missingRoute);
            }
            if (attempt == 0 && currentRoute != null && deferredPatterns.isEmpty() && !ignorePatternSubstitutions
                    && network.multiplePaths() && !state.missing.isEmpty()
                    && candidates.advanceAfterFailure(network, state, new HashMap<>(choices))) {
                // This snapshot may exclude cycle seeds. ComponentPlanner checks the full inventory
                // before ruling out other routes. The single-firing limit belongs inside the retry.
                var supply = additionalGoal && network.fastProducersOf(network.goal()).size() <= 1
                        ? RouteQuantityProof.prepareBounded(network, inventory, cancellation)
                        : null;
                if (supply == null || hasDirectSplit(network, state)
                        || supply.insufficientOutput(amount.longValueExact(), currentRoute, cancellation) == null) {
                    workspace.tryOrderedProducers = true;
                    try {
                        var ordered = runOnce(
                                network, orderedRoute(network, currentRoute), workspace,
                                goals, additionalGoal, deferredPatterns, Set.of(), false,
                                cancellation, metrics
                        );
                        // A truncated split is not a complete shortage report. Let the normal
                        // producer retry use the original ledger unless the split actually closed.
                        if (!workspace.orderedRetryLimited
                                || ordered.missing.isEmpty() && ordered.unsupported.isEmpty()) {
                            state = ordered;
                        }
                    } finally {
                        workspace.tryOrderedProducers = false;
                    }
                    if (workspace.orderedRetryLimited) {
                        trace.addDiagnostic(new PlannerDiagnostic(
                                PlannerDiagnostic.Code.ROUTE_SEARCH_BUDGET_EXHAUSTED,
                                "Single-firing retry limited; priority search incomplete"
                        ));
                    }
                }
            }
            if (state.missing.isEmpty() && state.unsupported.isEmpty()) {
                var completed = completeIfAcyclic(network, state, amount, trace, cancellation);
                return completed != null
                        ? completed
                        : cyclicRouteOutcome(network, inventory, choices, trace, missingRoute);
            }
            // The material trial must rebuild its reachable components and seed reservations on a
            // producer change. Return the failed ledger to ComponentPlanner for that retry.
            if (state.orderedProducerShortage || (network.materialRoute() && additionalGoal)
                    || !candidates.advanceAfterFailure(network, state, choices)) {
                // A later unsupported alternative must not erase a completely calculated material list.
                if (!state.unsupported.isEmpty() && missingRoute != null) state = missingRoute;
                addTrace(network, state, amount, trace);
                if (!state.unsupported.isEmpty()) {
                    trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.NATIVE_FALLBACK,
                        "No batch-safe candidate remains for " + state.unsupported));
                    return new Outcome(PlanningStatus.PARTIAL_UNSUPPORTED, state, trace);
                }
                if (workspace.orderedRetryLimited && !additionalGoal) {
                    // An external cycle demand has no whole-order fallback here. Retain its preview
                    // without promoting an unfinished mixed-producer search to a boundary deficit.
                    return new Outcome(PlanningStatus.PARTIAL_UNSUPPORTED, state, trace, Map.of(), state);
                }
                if (addExecutionRepresentabilityDiagnostics(state, trace)) {
                    return new Outcome(PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE, state, trace);
                }
                trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.MISSING, "Required inputs are unavailable"));
                return new Outcome(PlanningStatus.MISSING_ITEMS, state, trace);
            }
            if (state.unsupported.isEmpty()) missingRoute = state;
            workspace.enableExpansionCache();
            if (metrics != null) metrics.candidateSwitches++;
            boolean findCheckpoint = workspace.needsCheckpointTarget();
            AEKey checkpointTarget = null;
            boolean checkpointRetryPossible = false;
            for (var rejected : state.selected.entrySet()) {
                if (findCheckpoint) {
                    if (checkpointTarget == null && selectedPattern(network, rejected.getKey(), choices) != rejected.getValue()) {
                        checkpointTarget = rejected.getKey();
                    }
                    if (choices.getOrDefault(rejected.getKey(), 0) + 1 < network.fastProducersOf(rejected.getKey()).size()) {
                        checkpointRetryPossible = true;
                    }
                }
                trace.addNode(new PlanTraceNode(PlanTraceNode.Kind.PATTERN, rejected.getKey(),
                    rejected.getValue().details(), 0, 0, 0, 0,
                    traceLong(state.patternTimes.getOrDefault(rejected.getValue().details(), PlannerAmount.ZERO)),
                    PlanTraceNode.Selection.REJECTED, state.unsupported.isEmpty()
                        ? "DOWNSTREAM_MISSING_ROLLBACK" : "DOWNSTREAM_UNSUPPORTED_ROLLBACK"));
            }
            if (checkpointTarget != null) workspace.prepareCheckpoint(checkpointTarget, checkpointRetryPossible);
            trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.CANDIDATE_REJECTED,
                "Candidate failed downstream; rolled back attempt " + (attempt + 1)));
        }
        trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.NATIVE_FALLBACK, "Candidate retry budget exhausted"));
        return new Outcome(PlanningStatus.PARTIAL_UNSUPPORTED, state, trace, Map.of(), missingRoute);
    }

    /** Even a proven shortage can have a useful partial allocation across stock-only recipes. */
    private static boolean hasDirectSplit(CompiledNetwork network, SolveState state) {
        for (var missing : state.missing) {
            for (var parent : state.parents.getOrDefault(missing.getKey(), Set.of())) {
                var producers = network.fastProducersOf(parent);
                if (producers.size() > 1 && producers.stream().allMatch(pattern ->
                        JointRouteOptimizer.ordinaryConsumables(pattern) && pattern.inputs().stream()
                                .allMatch(input -> network.producersOf(input.key()).isEmpty()))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Reserve single-source demands first. A selectable producer can then use the remaining
     * stock without starving a sibling. Joint outputs need their original dependency ranks. */
    private static AcyclicRoutePlan orderedRoute(CompiledNetwork network, List<AEKey> route) {
        if (network.materialRoute()) {
            return new AcyclicRoutePlan(route);
        }
        for (var key : route) {
            for (var pattern : network.fastProducersOf(key)) {
                if (pattern.outputs().size() != 1 || !JointRouteOptimizer.ordinaryConsumables(pattern)) {
                    return new AcyclicRoutePlan(route);
                }
            }
        }
        var ordered = new ArrayList<>(route);
        ordered.sort((left, right) -> compareDemand(network, left, right));
        return new AcyclicRoutePlan(ordered);
    }

    static int compareDemand(CompiledNetwork network, AEKey left, AEKey right) {
        var first = network.fastProducersOf(left);
        var second = network.fastProducersOf(right);
        if (first.size() <= 1 || second.size() <= 1) {
            return Boolean.compare(first.size() > 1, second.size() > 1);
        }
        return Integer.compare(second.get(0).priority(), first.get(0).priority());
    }

    private static Outcome cyclicRouteOutcome(CompiledNetwork network, PlannerInventorySnapshot inventory,
            Map<AEKey, Integer> choices, ECOPlanTrace trace, @Nullable SolveState missingRoutePreview) {
        SolveState state = new SolveState(inventory);
        state.unsupported.add(network.goal());
        trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.CANDIDATE_DEFERRED_CYCLE,
            "Selected alternate producer route requires cycle component planning"));
        return new Outcome(PlanningStatus.PARTIAL_UNSUPPORTED, state, trace, choices, missingRoutePreview);
    }

    /** Try the selected producers without changing priorities or publishing a speculative shortage. */
    @Nullable Outcome tryStockBacked(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            ActiveRouteSelector.Selection selection,
            boolean ignorePatternSubstitutions,
            ECOCancellation cancellation
    ) throws InterruptedException {
        // Only cut inside cyclic components. Ordinary partial stock is consumed in the same pass
        // as its producer, so a long chain of partially stocked inputs does not force repeated walks.
        var leaves = new LinkedHashSet<AEKey>();
        for (var cycle : selection.cyclicComponents()) {
            for (var key : cycle.members()) {
                cancellation.checkpoint();
                if (inventory.storedAmount(key).signum() > 0) {
                    leaves.add(key);
                }
            }
        }
        var target = PlannerAmount.of(amount);
        var state = solveStockBackedRoute(
                network, new SolveWorkspace(inventory, selection.choices()),
                Map.of(network.goal(), target), true, Set.of(), leaves,
                ignorePatternSubstitutions, cancellation, null
        );
        if (state == null || !state.unsupported.isEmpty() || !state.missing.isEmpty()) {
            return null;
        }
        return completeIfAcyclic(network, state, target, new ECOPlanTrace(), cancellation);
    }

    private static @Nullable Outcome completeIfAcyclic(
            CompiledNetwork network,
            SolveState state,
            PlannerAmount amount,
            ECOPlanTrace trace,
            ECOCancellation cancellation
    ) throws InterruptedException {
        // Joint credit proves quantities, not startup. Check actual supplier-to-consumer allocations.
        if (state.executionProvenance().hasPatternCycle(state.patternTimes.keySet(), cancellation)) {
            return null;
        }
        addTrace(network, state, amount, trace);
        if (addExecutionRepresentabilityDiagnostics(state, trace)) {
            return new Outcome(PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE, state, trace);
        }
        trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.FAST_DAG, "Acyclic aggregated solve"));
        return new Outcome(PlanningStatus.SUCCESS, state, trace);
    }

    /**
     * A reversible recipe need not execute its reverse when stock already covers that input.
     * Try stocked keys as leaves, then reopen any leaf whose aggregated demand exceeds supply.
     * Each retry uses fresh inventory and removes at least one leaf; a remaining cycle still falls back.
     */
    private static @Nullable SolveState solveStockBackedRoute(
            CompiledNetwork network,
            SolveWorkspace workspace,
            Map<AEKey, PlannerAmount> goals,
            boolean additionalGoal,
            Set<IPatternDetails> deferredPatterns,
            Set<AEKey> stockLeaves,
            boolean ignorePatternSubstitutions,
            ECOCancellation cancellation,
            @Nullable AcyclicSolveMetrics metrics
    ) throws InterruptedException {
        if (additionalGoal) {
            stockLeaves.remove(network.goal());
        }
        while (!stockLeaves.isEmpty()) {
            cancellation.checkpoint();
            List<AEKey> route = selectedRoute(network, workspace.candidateChoice(), deferredPatterns,
                stockLeaves, goals.keySet(), cancellation);
            if (route == null) {
                return null;
            }
            SolveState state = runOnce(network, new AcyclicRoutePlan(route),
                workspace, goals, additionalGoal, deferredPatterns, stockLeaves,
                ignorePatternSubstitutions, cancellation, metrics);
            if (!stockLeaves.removeAll(state.unsupported)) {
                return state;
            }
            workspace.enableExpansionCache();
        }
        return null;
    }

    /**
     * Candidate fallback can change a pattern's inputs after the caller built its structural route. Recompute
     * the goal-first topological order for the current choices so a newly introduced dependency is never
     * visited before the consumer that creates its demand. Keys owned by cycle components remain outside this
     * pass and are left untouched for the cycle transaction.
     *
     * @return the selected route, or {@code null} when the selected acyclic subset now contains a cycle
     */
    private static List<AEKey> selectedRoute(CompiledNetwork network,
            Map<AEKey, Integer> choices, Set<IPatternDetails> deferredPatterns,
            Set<AEKey> stockLeaves, Set<AEKey> goals, ECOCancellation cancellation) throws InterruptedException {
        Set<AEKey> allowed = network.keys();
        if (!allowed.contains(network.goal())) return List.of();

        Map<AEKey, Set<AEKey>> outgoing = new LinkedHashMap<>();
        Map<AEKey, Integer> indegree = new LinkedHashMap<>();
        ArrayDeque<AEKey> discover = new ArrayDeque<>();
        Set<AEKey> reachable = new LinkedHashSet<>();
        for (AEKey goal : goals) {
            discover.add(goal);
            reachable.add(goal);
            indegree.put(goal, 0);
        }

        while (!discover.isEmpty()) {
            cancellation.checkpoint();
            AEKey key = discover.removeFirst();
            if (stockLeaves.contains(key)) continue;
            CompiledPattern selected = selectedPattern(network, key, choices);
            if (selected == null || deferredPatterns.contains(selected.details())) continue;
            Set<AEKey> dependencies = outgoing.computeIfAbsent(key, ignored -> new LinkedHashSet<>());
            for (CompiledInput input : selected.inputs()) {
                if (selected.specialAnalysis().excludesFromCycleGraph(input)) continue;
                AEKey dependency = input.key();
                if (!allowed.contains(dependency) || !dependencies.add(dependency)) continue;
                indegree.merge(dependency, 1, Integer::sum);
                if (reachable.add(dependency)) {
                    indegree.putIfAbsent(dependency, 0);
                    discover.addLast(dependency);
                }
            }
        }

        ArrayDeque<AEKey> ready = new ArrayDeque<>();
        for (AEKey key : reachable) if (indegree.getOrDefault(key, 0) == 0) ready.addLast(key);
        List<AEKey> ordered = new ArrayList<>(reachable.size());
        while (!ready.isEmpty()) {
            cancellation.checkpoint();
            AEKey key = ready.removeFirst();
            ordered.add(key);
            for (AEKey dependency : outgoing.getOrDefault(key, Set.of())) {
                int remaining = indegree.merge(dependency, -1, Integer::sum);
                if (remaining == 0) ready.addLast(dependency);
            }
        }
        return ordered.size() == reachable.size() ? ordered : null;
    }

    private static CompiledPattern selectedPattern(CompiledNetwork network, AEKey key,
            Map<AEKey, Integer> choices) {
        List<CompiledPattern> candidates = network.fastProducersOf(key);
        if (candidates.isEmpty()) return null;
        int choice = choices.getOrDefault(key, 0);
        if (choice < 0) choice = 0;
        if (choice >= candidates.size()) choice = candidates.size() - 1;
        return candidates.get(choice);
    }

    private static SolveState runOnce(CompiledNetwork network, AcyclicRoutePlan route, SolveWorkspace workspace,
            Map<AEKey, PlannerAmount> goals, boolean additionalGoal,
            Set<IPatternDetails> deferredPatterns, Set<AEKey> stockLeaves,
            boolean ignorePatternSubstitutions,
            ECOCancellation cancellation, AcyclicSolveMetrics metrics)
            throws InterruptedException {
        long started = metrics == null ? 0L : System.nanoTime();
        try {
            return expandDemands(network, route, workspace, goals, additionalGoal, deferredPatterns,
                stockLeaves, ignorePatternSubstitutions, cancellation, metrics);
        } finally {
            if (metrics != null) metrics.runOnceNanos += System.nanoTime() - started;
        }
    }

    private static SolveState expandDemands(CompiledNetwork network, AcyclicRoutePlan route, SolveWorkspace workspace,
            Map<AEKey, PlannerAmount> goals, boolean additionalGoal, Set<IPatternDetails> deferredPatterns,
            Set<AEKey> stockLeaves, boolean ignorePatternSubstitutions,
            ECOCancellation cancellation, AcyclicSolveMetrics metrics) throws InterruptedException {
        AEKey checkpointBefore = workspace.takeCheckpointTarget();
        boolean retryPossible = workspace.checkpointRetryPossible();
        Map<AEKey, CompiledPattern> selected = new LinkedHashMap<>();
        for (AEKey key : route.keys()) {
            CompiledPattern pattern = selectedPattern(network, key, workspace.candidateChoice());
            if (pattern != null) {
                selected.put(key, pattern);
                if (checkpointBefore != null && workspace.candidateChoice().getOrDefault(key, 0) + 1
                        < network.fastProducersOf(key).size()) retryPossible = true;
            }
        }
        // Preserve AE2's primary-output activation and full-output credit contracts. Unlike the
        // original input-order traversal, postpone a joint-output demand while another requested
        // primary branch can supply it. No additional producer views or speculative firings exist.
        JointOutputDemandQueue pending = new JointOutputDemandQueue(route.keys(), selected,
            deferredPatterns, stockLeaves, network.materialRoute());
        goals.keySet().forEach(pending::add);
        SolveWorkspace.RetryCheckpoint saved = workspace.checkpoint;
        boolean restored = false;
        if (saved != null) {
            long started = metrics == null ? 0L : System.nanoTime();
            try {
                // This is an induction over the actual processing order, not a comparison of merged amounts.
                // Identical completed steps see identical stock, credits, pending UUIDs and supplier order.
                // The new queue also checks potential byproducts, including sources unused by the old plan.
                // Special inputs can resolve producers outside the ordinary demand queue. Reuse the existing
                // selected ledger to check those decisions as well as the queue's order and joint-output proof.
                restored = stockLeaves.isEmpty();
                if (restored) for (var entry : saved.state.selected.entrySet()) {
                    cancellation.checkpoint();
                    if (selectedPattern(network, entry.getKey(), workspace.candidateChoice()) != entry.getValue()) {
                        restored = false;
                        break;
                    }
                }
                if (restored) restored = pending.restorePrefix(saved.polled, saved.expanded, saved.selected,
                    selected, cancellation);
            } finally {
                if (metrics != null) metrics.prefixCheckNanos += System.nanoTime() - started;
            }
            if (!restored) {
                workspace.checkpoint = null;
                pending.reset(goals.keySet());
                if (metrics != null) metrics.incrementalFallbacks++;
            }
        }
        SolveState state;
        Set<AEKey> unsettled;
        if (restored) {
            long started = metrics == null ? 0L : System.nanoTime();
            state = saved.state.copy();
            state.bytes = state.bytes.add(PlannerAmount.of((long) route.keys().size() - saved.routeSize).multiply(8L));
            unsettled = new LinkedHashSet<>(saved.unsettled);
            if (metrics != null) {
                metrics.incrementalRestores++;
                metrics.restoreNanos += System.nanoTime() - started;
                metrics.retainedMaterialVisits += saved.materialVisits;
                metrics.retainedPatternExpansions += saved.expanded.cardinality();
                metrics.retainedInputExpansions += saved.inputExpansions;
            }
        } else {
            if (metrics != null) metrics.runOnceCalls++;
            state = new SolveState(workspace.inventory());
            if (additionalGoal) state.stored.set(network.goal(), PlannerAmount.ZERO);
            for (var goal : goals.entrySet()) {
                state.demand.put(goal.getKey(), goal.getValue());
                state.provenance.register(MaterialDemand.goal(goal.getKey(), goal.getValue()));
            }
            state.bytes = PlannerAmount.of(route.keys().size()).multiply(8L);
            unsettled = new LinkedHashSet<>();
        }
        SpecialPatternResolver specialResolver =
                new SpecialPatternResolver(
                        network, state, workspace.candidateChoice(), cancellation);
        Map<AEKey, Integer> liteExpansions = ignorePatternSubstitutions ? new HashMap<>() : null;
        Set<AEKey> limited = new LinkedHashSet<>();
        Set<AEKey> orderedShortages = workspace.tryOrderedProducers ? new LinkedHashSet<>() : Set.of();
        if (restored) specialResolver.restoreReservations(saved.reusableStock);
        List<AEKey> prefix = !network.materialRoute() && checkpointBefore != null && stockLeaves.isEmpty() && retryPossible
                && route.keys().size() > SolveWorkspace.MIN_CHECKPOINT_EXPANSIONS ? new ArrayList<>() : null;
        if (metrics != null && checkpointBefore != null) {
            metrics.checkpointDecision = !stockLeaves.isEmpty() ? "STOCK_LEAVES" : !retryPossible ? "NO_RETRY"
                : prefix == null ? "SHORT_ROUTE" : "NO_BOUNDARY";
        }
        java.util.BitSet expanded = prefix == null ? null : new java.util.BitSet();
        long prefixVisits = 0;
        long prefixInputs = 0;
        while (!pending.isEmpty()) {
            cancellation.checkpoint();
            AEKey key = pending.poll(cancellation);
            if (prefix != null) {
                CompiledPattern next = selected.get(key);
                boolean deferred = next != null && deferredPatterns.contains(next.details());
                // A compiled substitution slot already chooses one concrete demand. Component consumption,
                // remainders and special-input work are retained in state plus the resolver's reservations.
                boolean resumable = next == null || (next.fastSupported() && next.semantics().supported()
                    && (next.semantics().matchingMode() == PatternSemantics.MatchingMode.EXACT
                        || next.semantics().matchingMode() == PatternSemantics.MatchingMode.SUBSTITUTION)
                    && next.semantics().executionRestriction() == PatternSemantics.ExecutionRestriction.NONE);
                // Every snapshot is between complete material steps, after nested special resolution unwinds.
                boolean boundary = key.equals(checkpointBefore) || deferred || !resumable;
                if (boundary || prefix.size() == SolveWorkspace.MAX_CHECKPOINT_STEPS) {
                    // Do not copy a stock ledger far larger than the input work this prefix can save.
                    long stockKeys = (long) workspace.inventory().amounts().size() + workspace.inventory().unboundedKeys().size();
                    int expansions = expanded.cardinality();
                    if (metrics != null) {
                        if (boundary && next != null) {
                            StringBuilder details = new StringBuilder("key=").append(key)
                                .append(" pattern=").append(next.id())
                                .append(" patternClass=").append(next.details().getClass().getName())
                                .append(" deferred=").append(deferred).append(" resumable=").append(resumable)
                                .append(" prefixExpansions=").append(expansions)
                                .append(" prefixInputs=").append(prefixInputs).append(" stockKeys=").append(stockKeys)
                                .append(" complete=").append(next.semantics().completeForStaticPlanning())
                                .append(" matching=").append(next.semantics().matchingMode())
                                .append(" restriction=").append(next.semantics().executionRestriction())
                                .append(" reason=").append(next.semantics().unsupportedReason())
                                .append(" returned=").append(next.semantics().returnedOutputs())
                                .append(" feedback=").append(next.semantics().feedbackEdges());
                            for (int slot = 0; slot < next.inputs().size(); slot++) {
                                CompiledInput input = next.inputs().get(slot);
                                if (input.ignoresComponents()) details.append(" componentInput[").append(slot)
                                    .append("]=").append(input.key());
                                if (input.remainderKey() != null) details.append(" remainderInput[").append(slot)
                                    .append("]=").append(input.key()).append("->").append(input.remainderKey());
                            }
                            for (var requirement : next.specialAnalysis().requirements()) {
                                details.append(" specialInput=").append(requirement.type()).append(':')
                                    .append(requirement.input().key());
                            }
                            ECOPlanningStageLogger.statistics("checkpoint_boundary", System.nanoTime(), details.toString());
                        }
                        metrics.checkpointBoundary = deferred ? "DEFERRED" : !resumable ? "SPECIAL"
                            : boundary ? "CANDIDATE" : "STEP_LIMIT";
                        metrics.checkpointPrefixSteps = prefix.size();
                        metrics.checkpointPrefixExpansions = expansions;
                        metrics.checkpointPrefixInputs = prefixInputs;
                        metrics.checkpointDecision = !boundary ? "STEP_LIMIT"
                            : expansions < SolveWorkspace.MIN_CHECKPOINT_EXPANSIONS ? "SHORT_PREFIX" : "STOCK_COST";
                    }
                    if (boundary && expansions >= SolveWorkspace.MIN_CHECKPOINT_EXPANSIONS
                            && stockKeys <= prefixInputs * 16L) {
                        long started = metrics == null ? 0L : System.nanoTime();
                        workspace.checkpoint = new SolveWorkspace.RetryCheckpoint(state, prefix, expanded, selected,
                            unsettled, route.keys().size(), prefixVisits, prefixInputs, specialResolver);
                        if (metrics != null) {
                            metrics.checkpointDecision = "COPIED";
                            metrics.checkpointCopies++;
                            metrics.checkpointNanos += System.nanoTime() - started;
                        }
                    }
                    prefix = null;
                }
            }
            if (prefix != null) prefix.add(key);
            PlannerAmount requested = state.provenance.pendingAmount(key);
            if (requested.signum() <= 0) continue;
            if (metrics != null) metrics.materialVisits++;
            if (prefix != null) prefixVisits++;
            state.bytes = state.bytes.add(PlannerAmount.stackBytes(requested, key.getAmountPerByte()));
            boolean ignoreComponents = false;
            IPatternDetails.IInput matchingInput = null;
            IPatternDetails demandProducer = state.demandProducers.get(key);
            if (demandProducer != null) {
                for (CompiledPattern candidate : network.producersOf(demandProducer.getOutputs().length == 0
                        ? key : cn.dancingsnow.neoecoae.platform.JdkCompat.first(demandProducer.getOutputs()).what())) {
                    if (candidate.details() != demandProducer) continue;
                    for (CompiledInput input : candidate.inputs()) {
                        if (input.key().equals(key) && input.ignoresComponents()) {
                            ignoreComponents = true;
                            matchingInput = input.source();
                            break;
                        }
                    }
                    break;
                }
            }
            PlannerAmount stored = consumeStoredForInput(state, key, requested, ignoreComponents,
                null, demandProducer, matchingInput);
            if (stored.signum() > 0) {
                requested = requested.subtract(stored);
            }
            PlannerAmount crafted = requested.min(state.craftedAmount(key));
            if (crafted.signum() > 0) {
                state.consumeCrafted(key, crafted);
                requested = requested.subtract(crafted);
            }
            if (requested.isZero()) continue;
            if (emitIfAvailable(network, state, key, requested)) {
                continue;
            }
            List<CompiledPattern> fast = network.fastProducersOf(key);
            if (stockLeaves.contains(key)) {
                // Reopen this dependency in a fresh pass instead of producing along an omitted edge.
                unsettled.add(key);
                continue;
            }
            if (fast.isEmpty()) {
                unsettled.add(key);
                continue;
            }
            int choice = workspace.candidateChoice().getOrDefault(key, 0);
            if (choice >= fast.size()) choice = fast.size() - 1;
            if (workspace.tryOrderedProducers && choice == 0 && fast.size() > 1
                    && specialResolver.resolveOrdered(key, requested)) {
                if (!state.provenance.pendingAmount(key).isZero()) {
                    orderedShortages.add(key);
                    unsettled.add(key);
                }
                continue;
            }
            CompiledPattern pattern = fast.get(choice);
            state.selected.put(key, pattern);
            if (deferredPatterns.contains(pattern.details())) {
                state.deferredSuppliers.put(key, pattern.details());
                // The untouched demand becomes a required output of the owning cycle component.
                state.provenance.allocatePending(key, key,
                    new MaterialSource.PatternOutput(pattern.details(), true), requested);
                continue;
            }
            if (liteExpansions != null) {
                int count = liteExpansions.getOrDefault(key, 0);
                if (count >= MAX_LITE_EXPANSIONS_PER_KEY) {
                    limited.add(key);
                    unsettled.add(key);
                    continue;
                }
                liteExpansions.put(key, count + 1);
            }
            state.provenance.allocatePending(key, key, new MaterialSource.PatternOutput(pattern.details(), true), requested);
            PlannerAmount times = requested.ceilDiv(pattern.outputPerPattern());
            if (metrics != null) metrics.patternExpansions++;
            if (prefix != null) {
                expanded.set(prefix.size() - 1);
            }
            PlannerAmount oldTimes = state.patternTimes.getOrDefault(pattern.details(), PlannerAmount.ZERO);
            state.patternTimes.put(pattern.details(), oldTimes.add(times));
            state.bytes = state.bytes.add(times);
            SolveWorkspace.Expansion expansion = workspace.cachedExpansion(pattern, times, metrics);
            Map<AEKey, PlannerAmount> produced = expansion == null
                ? SolveWorkspace.outputAmounts(pattern, times) : expansion.outputs();
            if (network.materialRoute() && produced.size() > 1) {
                produced = new LinkedHashMap<>(produced);
                produced.keySet().removeIf(output -> !pending.canCredit(pattern, output, selected));
            }
            creditPatternOutputs(state, pattern, key, requested, produced);
            specialResolver.resolve(pattern, times);
            Map<AEKey, PlannerAmount> simultaneous = null;
            for (int slot = 0; slot < pattern.inputs().size(); slot++) {
                CompiledInput input = pattern.inputs().get(slot);
                if (pattern.specialAnalysis().excludesFromCycleGraph(input)) continue;
                if (metrics != null) metrics.inputExpansions++;
                if (prefix != null) prefixInputs++;
                if (ignorePatternSubstitutions && input.reusable()) {
                    if (simultaneous == null) simultaneous = new HashMap<>();
                    if (requireWorkingStock(state, pattern, slot, input, simultaneous)) pending.add(input.key());
                    continue;
                }
                // Legacy semantic adapters may still express reusable stock without the special analyzer.
                PlannerAmount required = expansion == null
                    ? SolveWorkspace.inputAmount(input, times) : expansion.inputAmount(slot);
                MaterialDemand inputDemand = MaterialDemand.input(pattern.details(), slot, input.key(), required);
                state.provenance.register(inputDemand);
                if (input.ignoresComponents() && input.key() instanceof AEItemKey) {
                    PlannerAmount available = consumeStoredForInput(state, input.key(), required, true,
                        inputDemand, pattern.details(), input.source());
                    required = required.subtract(available);
                }
                PlannerAmount old = state.demand.getOrDefault(input.key(), PlannerAmount.ZERO);
                state.demand.put(input.key(), old.add(required));
                state.demandProducers.put(input.key(), pattern.details());
                state.parents.computeIfAbsent(input.key(), ignored -> new java.util.LinkedHashSet<>()).add(key);
                pending.add(input.key());
            }
            if (prefix != null && prefixInputs > SolveWorkspace.MAX_CHECKPOINT_INPUTS) {
                if (metrics != null) {
                    metrics.checkpointBoundary = "INPUT_LIMIT";
                    metrics.checkpointDecision = "INPUT_LIMIT";
                    metrics.checkpointPrefixSteps = prefix.size();
                    metrics.checkpointPrefixExpansions = expanded.cardinality();
                    metrics.checkpointPrefixInputs = prefixInputs;
                }
                prefix = null;
            }
        }
        // A leaf encountered before its source is not a material deficit yet. Allocate its credit
        // through the existing demand ledger so scheduling sees the exact physical supplier.
        for (AEKey key : unsettled) {
            cancellation.checkpoint();
            PlannerAmount requested = state.provenance.pendingAmount(key);
            PlannerAmount credited = requested.min(state.craftedAmount(key));
            if (credited.signum() > 0) state.consumeCrafted(key, credited);
            requested = requested.subtract(credited);
            if (requested.isZero()) continue;
            if (orderedShortages.contains(key)) {
                state.orderedProducerShortage = true;
                addCounter(state.missing, key, requested);
            } else if (!limited.contains(key) && (stockLeaves.contains(key) || !network.producersOf(key).isEmpty())) {
                state.unsupported.add(key);
            }
            else addCounter(state.missing, key, requested);
        }
        if (!state.orderedProducers.isEmpty()) {
            Set<AEKey> orderedKeys = new LinkedHashSet<>(state.demand.keySet());
            orderedKeys.removeAll(route.keys());
            state.bytes = state.bytes.add(PlannerAmount.of(orderedKeys.size()).multiply(8L));
        }
        workspace.orderedRetryLimited |= specialResolver.orderedRetryLimited();
        return state;
    }

    public static void creditPatternOutputs(SolveState state, CompiledPattern pattern, AEKey key,
            PlannerAmount requested, Map<AEKey, PlannerAmount> produced) {
        for (var output : produced.entrySet()) {
            PlannerAmount available = output.getValue();
            if (output.getKey().equals(key)) available = available.subtract(requested);
            if (available.signum() > 0) state.creditCrafted(output.getKey(), pattern.details(), available);
        }
    }

    private static PlannerAmount consumeStoredForInput(SolveState state, AEKey key, PlannerAmount requested,
            boolean ignoreComponents, MaterialDemand demand, IPatternDetails consumer,
            IPatternDetails.IInput matchingInput) {
        if (requested.signum() <= 0) return PlannerAmount.ZERO;
        if (!ignoreComponents || !(key instanceof AEItemKey wanted)) {
            PlannerAmount exact = state.stored.available(key, requested);
            if (exact.signum() > 0) {
                state.stored.remove(key, exact);
                addCounter(state.used, key, exact);
                if (demand == null) state.provenance.allocatePending(key, key, MaterialSource.Stock.INSTANCE, exact);
                else state.provenance.allocate(demand, key, MaterialSource.Stock.INSTANCE, exact);
            }
            return exact;
        }
        PlannerAmount remaining = requested;
        PlannerAmount consumed = PlannerAmount.ZERO;
        for (AEKey storedKey : state.stored.keysSnapshot()) {
            if (remaining.isZero()) break;
            if (!(storedKey instanceof AEItemKey candidate) || candidate.getItem() != wanted.getItem()) continue;
            if (!cn.dancingsnow.neoecoae.grid.crafting.pattern.ECOProcessingComponentMatching
                    .isValid(consumer, matchingInput, key, storedKey, null)) continue;
            PlannerAmount take = state.stored.available(storedKey, remaining);
            if (take.signum() <= 0) continue;
            state.stored.remove(storedKey, take);
            addCounter(state.used, storedKey, take);
            if (demand == null) state.provenance.allocatePending(key, storedKey, MaterialSource.Stock.INSTANCE, take);
            else state.provenance.allocate(demand, storedKey, MaterialSource.Stock.INSTANCE, take);
            consumed = consumed.add(take);
            remaining = remaining.subtract(take);
        }
        return consumed;
    }

    private static void addCounter(PlannerCounter counter, AEKey key, PlannerAmount amount) {
        counter.add(key, amount);
    }

    private static void addTrace(CompiledNetwork network, SolveState state, PlannerAmount goal, ECOPlanTrace trace) {
        trace.addNode(new PlanTraceNode(PlanTraceNode.Kind.GOAL, network.goal(), null, traceLong(goal), 0, traceLong(goal),
            traceLong(state.missing.get(network.goal())), 0, PlanTraceNode.Selection.NOT_APPLICABLE, null)
            .withExact(goal.toBigInteger(), PlannerAmount.ZERO.toBigInteger(), goal.toBigInteger(),
                state.missing.get(network.goal()).toBigInteger(), PlannerAmount.ZERO.toBigInteger()));
        addMaterialTrace(state.demand, state.usedAmounts(), state.missingAmounts(), trace);
        for (var selected : state.selected.entrySet()) {
            for (CompiledPattern pattern : state.selectedProducers(selected.getKey())) {
                var times = state.patternTimes.getOrDefault(pattern.details(), PlannerAmount.ZERO);
                trace.addNode(new PlanTraceNode(PlanTraceNode.Kind.PATTERN, selected.getKey(), pattern.details(), 0, 0, 0,
                    0, traceLong(times), PlanTraceNode.Selection.SELECTED, null)
                    .withExact(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, times.toBigInteger()));
                for (CompiledInput input : pattern.inputs()) {
                    var exact = input.amountPerPattern().multiply(times);
                    trace.addEdge(new PlanTraceEdge(selected.getKey(), input.key(), traceLong(exact), exact.toBigInteger(),
                        pattern.details(), input.amountPerPattern()));
                }
            }
        }
        for (var entry : network.producers().entrySet()) {
            for (CompiledPattern pattern : entry.getValue()) if (!pattern.fastSupported()) {
                trace.addNode(new PlanTraceNode(PlanTraceNode.Kind.PATTERN, entry.getKey(), pattern.details(), 0, 0, 0,
                    0, 0, PlanTraceNode.Selection.UNSUPPORTED, pattern.unsupportedReason()));
                trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.UNSUPPORTED_INPUT,
                    pattern.unsupportedReason()));
            }
        }
    }

    /** The same material arithmetic also describes external DAGs that cannot be committed for execution. */
    public static void addMaterialTrace(Map<AEKey, PlannerAmount> demands, Map<AEKey, PlannerAmount> inventory,
            Map<AEKey, PlannerAmount> deficits, ECOPlanTrace trace) {
        for (var demand : demands.entrySet()) {
            PlannerAmount used = inventory.getOrDefault(demand.getKey(), PlannerAmount.ZERO);
            PlannerAmount missing = deficits.getOrDefault(demand.getKey(), PlannerAmount.ZERO);
            PlannerAmount requested = demand.getValue();
            PlannerAmount toCraft = requested.subtract(used).subtract(missing).max(PlannerAmount.ZERO);
            trace.addNode(new PlanTraceNode(PlanTraceNode.Kind.MATERIAL, demand.getKey(), null, traceLong(requested),
                traceLong(used), traceLong(toCraft), traceLong(missing), 0,
                PlanTraceNode.Selection.NOT_APPLICABLE, null)
                .withExact(requested.toBigInteger(), used.toBigInteger(), toCraft.toBigInteger(),
                    missing.toBigInteger(), java.math.BigInteger.ZERO));
        }
    }

    private static boolean addExecutionRepresentabilityDiagnostics(SolveState state, ECOPlanTrace trace) {
        List<SolveState.ExecutionAmountIssue> issues = state.executionAmountIssues();
        if (issues.isEmpty()) return false;
        var counts = new LinkedHashMap<String, Integer>();
        for (var issue : issues) counts.merge(issue.stage(), 1, Integer::sum);
        var first = issues.get(0);
        trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.EXECUTION_AMOUNT_UNREPRESENTABLE,
            "AE2 long range exceeded in " + issues.size() + " fields " + counts
                + "; first " + first.stage() + " amount=" + first.amount()
                + (first.key() == null ? "" : " key=" + first.key())
                + (first.producer() == null ? "" : " producer=" + first.producer())));
        return true;
    }

    private static long traceLong(PlannerAmount amount) {
        return amount.fitsLong() ? amount.longValueExact() : 0L;
    }
}
