package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.SpecialPatternAnalysis;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningBudget;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.component.CycleComponent;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.ECOPlanTrace;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.PlanTraceNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.PlannerDiagnostic;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.PlanningStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.cycle.CycleDiagnostic;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.cycle.CycleExecutionDisposition;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.cycle.CycleExternalDemandStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.cycle.CyclePlanningStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.PlannedInputAllocation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.ExecutionProvenance;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialDemand;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialSource;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.AcyclicCraftingSolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.ComponentPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.SolveState;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.BoundedCycleSolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleCircuitSummary;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveRequest;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleStateEquation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.PatternRun;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof.ECOPlanMaterialValidator;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof.MaterialBalanceProof;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.ExternalDemandPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import com.y271727uy.computatio.api.dispensatio.Dispensatio;
import com.y271727uy.computatio.api.dispensatio.Limits;
import com.y271727uy.computatio.api.dispensatio.Plan;
import com.y271727uy.computatio.api.dispensatio.Solver;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** Bounded joint firing optimization followed by physical, demand-attributed DAG replay. */
public final class JointRouteOptimizer {
    // Dispensatio only checks work between steps. Bound model size even with a planning deadline.
    private static final int MAX_RECOVERY_PATTERNS = 128;
    private static final int MAX_ALLOCATION_SLOTS = 1024;
    // A wide first solution may be unusable by AE2. Leave room for the solver's improvement phase.
    private static final Limits FIRST_PLAN_LIMITS = new Limits(250_000, 250_000);
    private static final Limits RECOVERY_LIMITS = new Limits(100_000, 0);

    private PlannerAmount minimumFirings = PlannerAmount.ZERO;
    private boolean budgetExhausted;
    /** Reason, work and time of the last exhausted search; empty when the last search finished. */
    private String exhaustion = "";
    private Map<AEKey, PlannerAmount> prefixRequired = Map.of();
    private Map<IPatternDetails, PlannerAmount> prefixExecuted = Map.of();

    public boolean budgetExhausted() {
        return budgetExhausted;
    }

    public String exhaustion() {
        return exhaustion;
    }

    /** Proven firing lower bound for eligible replacements, or zero when the search was inconclusive. */
    public PlannerAmount minimumFirings() {
        return minimumFirings;
    }

    /** First joint solve for a fixed DAG, or recovery after rejection of a cyclic route. */
    public @Nullable ComponentPlanner.Outcome firstPlan(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            boolean allowOrdered,
            ComponentPlanner.CandidateListener accept,
            ECOPlanningBudget budget
    ) throws InterruptedException {
        if (!network.materialAlternatives().isEmpty() || network.materialRoute()
                || !network.emittable().isEmpty() || network.reachablePatternCount() > MAX_ALLOCATION_SLOTS
                || inventory.isUnbounded(network.goal()) || amount <= 0) {
            return null;
        }

        var check = budget.slice(FIRST_PLAN_LIMITS.maxEffort(), 200_000_000L);
        try {
            var patterns = new Reference2ObjectLinkedOpenHashMap<IPatternDetails, CompiledPattern>(
                    network.reachablePatternCount()
            );
            for (var producers : network.producers().values()) {
                for (var pattern : producers) {
                    check.checkpoint();
                    if (pattern.priority() != producers.get(0).priority() || !ordinaryConsumables(pattern)) {
                        return null;
                    }
                    var existing = patterns.putIfAbsent(pattern.details(), pattern);
                    if (existing == null && !MaterialBalanceProof.fixedPhysicalContract(pattern)) {
                        return null;
                    }
                }
            }

            var solver = allocator(patterns.values(), inventory, network.goal(), amount, FIRST_PLAN_LIMITS, check);
            if (solver == null) {
                return null;
            }

            BigInteger last = null;
            boolean searching;
            do {
                check.checkpoint();
                searching = solver.step();
                check.checkpoint();
                if (!solver.hasPlan()) {
                    continue;
                }
                var cost = solver.cost();
                // plan() materializes a fresh schedule. The solver only publishes strictly lower costs.
                if (last != null && cost.compareTo(last) >= 0) {
                    continue;
                }
                last = cost;
                var candidate = scheduledProposal(network, inventory, amount, solver.plan(), allowOrdered, check);
                if (candidate != null && accept.accept(candidate)) {
                    if (!allowOrdered) {
                        minimumFirings = PlannerAmount.of(solver.lowerBound());
                    }
                    return candidate;
                }
            } while (searching);
        } catch (ECOPlanningBudget.Exhausted exhausted) {
            // A local timeout is inconclusive. Propagate cancellation or exhaustion of the parent.
            budget.checkpoint();
        }
        return null;
    }

    public @Nullable ComponentPlanner.Outcome optimize(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            @Nullable ComponentPlanner.Outcome preferred,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var incumbent = preferred != null && preferred.completeCandidate() ? preferred : null;
        var result = optimize(network, inventory, amount, incumbent, false, cancellation);
        return result == null ? preferred : result;
    }

    /** Only pass a plan already accepted by the target backend. A rejected preview is not an incumbent. */
    public @Nullable ComponentPlanner.Outcome optimize(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            @Nullable ComponentPlanner.Outcome incumbent,
            boolean allowOrdered,
            ECOCancellation cancellation
    ) throws InterruptedException {
        minimumFirings = PlannerAmount.ZERO;
        budgetExhausted = false;
        exhaustion = "";
        boolean recovery = incumbent == null;
        if (amount <= 0 || (!recovery && !cancellation.improveCompletedPlans())) {
            return incumbent;
        }

        long work = recovery ? 1_000_000 : 50_000;
        long nanos = recovery ? 3_000_000_000L : 100_000_000L;
        ECOCancellation bounded = cancellation instanceof ECOPlanningBudget budget
                ? budget.slice(work, nanos)
                : new ECOPlanningBudget(cancellation, work, nanos, System::nanoTime);
        try {
            if (recovery && allowOrdered) {
                // A startup subgraph may find a candidate but cannot prove a minimum for the full network.
                var startup = bootstrapNetwork(network, inventory, Set.of(network.goal()), bounded);
                if (!startup.producersOf(network.goal()).isEmpty()) {
                    var first = propose(startup, inventory, amount, null, true, false, bounded);
                    if (first != null) {
                        return first;
                    }
                }
            }

            var proposal = propose(
                    network, inventory, amount,
                    incumbent == null ? null : incumbent.state(),
                    allowOrdered, recovery, bounded
            );
            if (proposal == null || (incumbent != null && !improves(network, incumbent.state(), proposal.state()))) {
                return incumbent;
            }
            return proposal;
        } catch (ECOPlanningBudget.Exhausted exhausted) {
            budgetExhausted = true;
            exhaustion = exhausted.getMessage();
            return incumbent;
        }
    }

    private ComponentPlanner.Outcome propose(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            @Nullable SolveState incumbent,
            boolean allowOrdered,
            boolean tryAllocation,
            ECOCancellation cancellation
    ) throws InterruptedException {
        Set<AEKey> demanded = new LinkedHashSet<>();
        var pending = new ArrayDeque<AEKey>();
        pending.add(network.goal());
        ReferenceSet<IPatternDetails> demandedPatterns = new ReferenceOpenHashSet<>();

        while (!pending.isEmpty()) {
            cancellation.checkpoint();
            AEKey key = pending.removeFirst();
            if (!demanded.add(key)) {
                continue;
            }

            var producers = network.producersOf(key);
            // A valid plan already establishes which tiers are sufficient. Do not let a cheap
            // lower tier hide an improvement among peers. Recovery keeps every producer.
            int minimumPriority = Integer.MIN_VALUE;
            if (incumbent != null && producers.size() > 1) {
                for (int index = producers.size() - 1; index >= 0; index--) {
                    var producer = producers.get(index);
                    if (incumbent.patternTimes.containsKey(producer.details())) {
                        minimumPriority = producer.priority();
                        break;
                    }
                }
            }
            for (var pattern : producers) {
                if (pattern.priority() < minimumPriority) {
                    continue;
                }
                if (safe(pattern, allowOrdered) && demandedPatterns.add(pattern.details())) {
                    pattern.inputs().forEach(input -> pending.addLast(input.key()));
                }
            }
        }

        List<CompiledPattern> candidates = new ArrayList<>();
        var advertised = new IdentityHashMap<IPatternDetails, Set<AEKey>>();
        ReferenceSet<IPatternDetails> seen = new ReferenceOpenHashSet<>();
        boolean competition = false;
        int producerViews = 0;

        for (var entry : network.producers().entrySet()) {
            cancellation.checkpoint();
            var producers = entry.getValue();
            producerViews += producers.size();
            competition |= producers.size() > 1;

            for (CompiledPattern pattern : producers) {
                cancellation.checkpoint();
                if (!demandedPatterns.contains(pattern.details())) {
                    continue;
                }
                // Every advertised view can justify a firing, even if another view supplied the recipe.
                advertised.computeIfAbsent(pattern.details(), ignored -> new HashSet<>(2)).add(entry.getKey());
                if (safe(pattern, allowOrdered) && seen.add(pattern.details())) {
                    candidates.add(pattern);
                    competition |= pattern.outputs().stream().map(output -> output.what()).distinct().count() > 1;
                }
            }
        }

        if (!competition || candidates.isEmpty()) {
            return null;
        }

        boolean canBound = incumbent != null && !allowOrdered && network.materialAlternatives().isEmpty()
                && !network.emittable().contains(network.goal()) && !inventory.isUnbounded(network.goal())
                && inventory.amountOf(network.goal()).isZero();
        if (canBound && producerViews == network.producersOf(network.goal()).size()) {
            var direct = tryDirectMinimum(network, inventory, amount, incumbent, cancellation);
            if (direct != null || minimumFirings.equals(cost(incumbent))) {
                return direct;
            }
        }

        // Presence closure removes seed-free and unavailable branches without asserting numeric feasibility.
        Set<AEKey> available = new LinkedHashSet<>(network.emittable());
        available.remove(network.goal());
        for (var entry : inventory.amounts().entrySet()) {
            cancellation.checkpoint();
            if (entry.getValue().signum() > 0 && !entry.getKey().equals(network.goal())) {
                available.add(entry.getKey());
            }
        }

        for (AEKey key : inventory.unboundedKeys()) {
            if (!key.equals(network.goal())) {
                available.add(key);
            }
        }

        Set<CompiledPattern> reachable = new LinkedHashSet<>();
        boolean changed;
        do {
            changed = false;

            for (CompiledPattern pattern : candidates) {
                cancellation.checkpoint();
                if (reachable.contains(pattern)
                        || pattern.inputs().stream().anyMatch(input -> !available.contains(input.key()))) {
                    continue;
                }

                reachable.add(pattern);
                pattern.outputs().forEach(output -> available.add(output.what()));
                changed = true;
            }
        } while (changed);
        candidates.removeIf(pattern -> !reachable.contains(pattern));
        if (!available.contains(network.goal())) {
            return null;
        }

        var columns = selectColumns(candidates, advertised, cancellation);
        Map<AEKey, Integer> keys = new LinkedHashMap<>();
        keys.put(network.goal(), 0);
        List<Map<Integer, PlannerAmount>> net = new ArrayList<>(columns.size());

        for (var recipe : columns.values()) {
            cancellation.checkpoint();
            Map<Integer, PlannerAmount> column = new LinkedHashMap<>();
            recipe.inputs().forEach((key, units) -> column.put(
                    keys.computeIfAbsent(key, ignored -> keys.size()), units
            ));
            recipe.outputs().forEach((key, units) -> column.merge(
                    keys.computeIfAbsent(key, ignored -> keys.size()), units.negate(), PlannerAmount::add
            ));
            column.values().removeIf(PlannerAmount::isZero);
            net.add(column);
        }

        inventory.requireValidStock();
        boolean[] imports = new boolean[keys.size()];
        PlannerAmount[] initial = new PlannerAmount[keys.size()];
        PlannerAmount[] target = new PlannerAmount[keys.size()];
        Arrays.fill(target, PlannerAmount.ZERO);
        target[0] = PlannerAmount.of(amount);

        for (var key : keys.entrySet()) {
            boolean goal = key.getKey().equals(network.goal());
            imports[key.getValue()] = !goal
                    && (network.emittable().contains(key.getKey()) || inventory.isUnbounded(key.getKey()));
            initial[key.getValue()] = goal ? PlannerAmount.ZERO : inventory.storedAmount(key.getKey());
        }

        // Reserve the rest of this phase for concrete replay even if quantity optimization exhausts its slice.
        boolean firstFeasible = incumbent == null;
        ECOCancellation quantities = new ECOPlanningBudget(
                cancellation,
                firstFeasible ? 700_000 : 30_000,
                firstFeasible ? 2_000_000_000L : 60_000_000L,
                System::nanoTime
        );
        var solution = CycleStateEquation.solveSparseAmounts(
                net,
                imports,
                initial,
                target,
                firstFeasible,
                quantities
        );
        if (solution.status() == CycleStateEquation.Status.INFEASIBLE) {
            return null;
        }

        // Equal-cost alternatives keep AE's producer order and need no second material ledger.
        if (incumbent != null) {
            if (solution.counts() == null) {
                return null;
            }
            PlannerAmount total = Arrays.stream(solution.counts()).reduce(PlannerAmount.ZERO, PlannerAmount::add);
            // A filtered, capped or merely feasible model cannot rule out an unvisited producer route.
            if (canBound && solution.status() == CycleStateEquation.Status.OPTIMAL
                    && columns.size() == producerViews
                    && (!minimumFirings.isZero() || fixedRecipes(columns.values(), cancellation))) {
                minimumFirings = minimumFirings.max(total);
            }
            if (total.compareTo(cost(incumbent)) >= 0) {
                return null;
            }
        }

        if (solution.counts() != null) {
            var dag = dagProposal(network, inventory, amount, columns, solution.counts(),
                    solution.status().name(), cancellation);
            if (dag != null && firstFeasible) {
                return recoverPriorities(
                        network, inventory, amount, dag, columns, net, imports, initial, target, cancellation
                );
            }
            if (dag != null) {
                return dag;
            }
        }
        if (solution.counts() != null && allowOrdered) {
            Set<Map<Integer, PlannerAmount>> attempted = new LinkedHashSet<>();
            Map<Integer, PlannerAmount> lowerBounds = new LinkedHashMap<>();

            while (true) {
                prefixRequired = Map.of();
                prefixExecuted = Map.of();
                var ordered = orderedProposal(
                        network,
                        inventory,
                        amount,
                        columns,
                        solution.counts(),
                        null,
                        cancellation
                );
                if (ordered != null) {
                    return ordered;
                }

                if (prefixRequired.isEmpty()) {
                    break;
                }

                var cycle = new CycleComponent(
                        0,
                        List.of(network.goal()),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of()
                );
                ReferenceSet<IPatternDetails> allowedStartup = new ReferenceOpenHashSet<>();
                var bootstrap = bootstrapNetwork(network, inventory, prefixRequired.keySet(), cancellation);
                bootstrap.producers().values()
                        .forEach(views -> views.forEach(pattern -> allowedStartup.add(pattern.details())));
                Map<Integer, PlannerAmount> repaired = new LinkedHashMap<>();

                for (var column : columns.values()) {
                    var details = column.pattern().details();
                    if (allowedStartup.contains(details)) {
                        repaired.put(column.index(), prefixExecuted.getOrDefault(details, PlannerAmount.ZERO));
                    }
                }

                var external = new ExternalDemandPlanner(new AcyclicCraftingSolver()).solveExactDemands(
                        bootstrap,
                        cycle,
                        prefixRequired,
                        inventory,
                        new SolveState(inventory),
                        Map.of(),
                        Set.of(),
                        false,
                        cancellation
                );
                if (!external.solved()) {
                    break;
                }

                for (SolveState supply : external.states()) {
                    for (var firing : supply.patternTimes.entrySet()) {
                        var column = columns.get(firing.getKey());
                        if (column == null) {
                            return null;
                        }
                        repaired.merge(column.index(), firing.getValue(), PlannerAmount::add);
                    }
                }

                repaired.forEach((index, count) -> lowerBounds.merge(index, count, PlannerAmount::max));
                if (lowerBounds.isEmpty() || !attempted.add(Map.copyOf(lowerBounds))) {
                    break;
                }

                // This restricted model is a recovery heuristic, not an original-graph infeasibility proof.
                solution = CycleStateEquation.solveSparseAmounts(
                        net,
                        imports,
                        initial,
                        target,
                        lowerBounds,
                        firstFeasible,
                        quantities
                );
                if (solution.counts() == null) {
                    break;
                }
            }
        }

        // Try allocation once on the full recovery graph. Imports and unlimited stock have no finite equivalent.
        if (!tryAllocation || columns.size() > MAX_RECOVERY_PATTERNS || keys.size() > MAX_ALLOCATION_SLOTS) {
            return null;
        }
        for (boolean imported : imports) {
            if (imported) {
                return null;
            }
        }
        var patterns = columns.values().stream().map(Column::pattern).toList();
        var solver = allocator(patterns, inventory, network.goal(), amount, RECOVERY_LIMITS, cancellation);
        if (solver == null) {
            return null;
        }
        do {
            cancellation.checkpoint();
        } while (solver.step() && !solver.hasPlan());
        if (!solver.hasPlan()) {
            return null;
        }
        var counts = firingCounts(solver.plan(), columns, cancellation);
        if (Arrays.equals(counts, solution.counts())) {
            return null;
        }
        var dag = dagProposal(network, inventory, amount, columns, counts, "DISPENSATIO", cancellation);
        if (dag != null) {
            return recoverPriorities(
                    network, inventory, amount, dag, columns, net, imports, initial, target, cancellation
            );
        }
        return allowOrdered ? orderedProposal(network, inventory, amount, columns, counts, null, cancellation) : null;
    }

    private record Tier(AEKey key, int priority) {}

    /**
     * Shared stock can make a greedy split impossible. Maximize the useful output at or above
     * each priority, preserving earlier floors. Minimizing lower-tier firings alone misses the
     * last preferred units when the fallback produces a batch larger than the remaining demand.
     */
    private static ComponentPlanner.Outcome recoverPriorities(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            ComponentPlanner.Outcome best,
            Map<IPatternDetails, Column> columns,
            List<Map<Integer, PlannerAmount>> net,
            boolean[] imports,
            PlannerAmount[] initial,
            PlannerAmount[] target,
            ECOCancellation cancellation
    ) throws InterruptedException {
        if (!network.multiplePaths() || columns.size() > MAX_RECOVERY_PATTERNS) {
            return best;
        }
        var tiers = new LinkedHashSet<Tier>();
        for (var column : columns.values()) {
            var pattern = column.pattern();
            var key = pattern.producedKey();
            var producers = network.fastProducersOf(key);
            if (producers.size() > 1 && pattern.priority() > producers.get(producers.size() - 1).priority()
                    && producers.stream().allMatch(p -> p.outputs().size() == 1 && ordinaryConsumables(p))) {
                tiers.add(new Tier(key, pattern.priority()));
            }
        }
        if (tiers.isEmpty()) {
            return best;
        }

        var budget = cancellation instanceof ECOPlanningBudget parent
                ? parent.slice(200_000L, 200_000_000L)
                : new ECOPlanningBudget(cancellation, 200_000L, 200_000_000L, System::nanoTime);
        int row = target.length;
        int size = row + tiers.size();
        var available = Arrays.copyOf(initial, size);
        var required = Arrays.copyOf(target, size);
        var unlimited = Arrays.copyOf(imports, size);
        Arrays.fill(available, row, size, PlannerAmount.ZERO);
        Arrays.fill(required, row, size, PlannerAmount.ZERO);
        try {
            for (var tier : tiers.stream().sorted(Comparator.comparingInt(Tier::priority).reversed()).toList()) {
                budget.checkpoint();
                var state = best.state();
                var key = tier.key();
                var upper = state.demand.getOrDefault(key, PlannerAmount.ZERO)
                        .subtract(state.used.get(key))
                        .subtract(state.emitted.get(key));
                if (upper.signum() <= 0) {
                    continue;
                }

                var lower = PlannerAmount.ZERO;
                for (var column : columns.values()) {
                    var pattern = column.pattern();
                    if (!pattern.producedKey().equals(key) || pattern.priority() < tier.priority()) {
                        continue;
                    }
                    net.get(column.index()).put(row, pattern.outputPerPattern().negate());
                    var count = state.patternTimes.getOrDefault(pattern.details(), PlannerAmount.ZERO);
                    lower = lower.add(count.multiply(pattern.outputPerPattern()));
                }
                lower = lower.min(upper);
                while (lower.compareTo(upper) < 0) {
                    budget.checkpoint();
                    var floor = lower.add(upper).add(PlannerAmount.ONE).shiftRight(1);
                    required[row] = floor;
                    var trial = CycleStateEquation.solveSparseAmounts(
                            net, unlimited, available, required, true, budget
                    );
                    if (trial.status() == CycleStateEquation.Status.INFEASIBLE) {
                        upper = floor.subtract(PlannerAmount.ONE);
                        continue;
                    }
                    if (trial.counts() == null) {
                        best.trace().addDiagnostic(new PlannerDiagnostic(
                                PlannerDiagnostic.Code.ROUTE_OPTIMIZATION_BUDGET,
                                "Priority search inconclusive; retaining the verified allocation"
                        ));
                        return best;
                    }
                    var verified = dagProposal(
                            network, inventory, amount, columns, trial.counts(), "PRIORITY", budget
                    );
                    if (verified == null || (best.status() == PlanningStatus.SUCCESS
                            && verified.status() != PlanningStatus.SUCCESS)) {
                        break;
                    }
                    best = verified;
                    lower = floor;
                }
                required[row++] = lower;
            }
        } catch (ECOPlanningBudget.Exhausted exhausted) {
            cancellation.checkpoint();
            best.trace().addDiagnostic(new PlannerDiagnostic(
                    PlannerDiagnostic.Code.ROUTE_OPTIMIZATION_BUDGET,
                    "Priority search stopped with a verified split: " + exhausted.getMessage()
            ));
        }
        return best;
    }

    private static @Nullable Solver<AEKey, CompiledPattern> allocator(
            Iterable<CompiledPattern> patterns,
            PlannerInventorySnapshot inventory,
            AEKey goal,
            long amount,
            Limits limits,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var problem = Dispensatio.<AEKey, CompiledPattern>problem().demand(goal, amount);
        var stocked = new HashSet<AEKey>();
        stocked.add(goal); // The order requests new production, not withdrawal of existing product.
        int slots = 0;
        for (var pattern : patterns) {
            cancellation.checkpoint();
            var outputs = pattern.grossOutputs();
            slots += pattern.inputs().size() + outputs.size();
            if (slots > MAX_ALLOCATION_SLOTS) {
                return null;
            }

            var process = problem.process(pattern, 1);
            for (var input : pattern.inputs()) {
                var key = input.key();
                if (stocked.add(key)) {
                    var stock = inventory.amountOf(key);
                    if (inventory.isUnbounded(key) || stock.bitLength() > 128) {
                        return null;
                    }
                    if (stock.signum() > 0) {
                        problem.stock(key, stock.toBigInteger());
                    }
                }
                process.input(input.amountPerPattern().toBigInteger(), List.of(key));
            }
            for (var output : outputs) {
                process.output(output.what(), output.amount());
            }
            process.add();
        }
        cancellation.checkpoint();
        return problem.build().solver(limits);
    }

    private static PlannerAmount[] firingCounts(
            Plan<AEKey, CompiledPattern> plan,
            Map<IPatternDetails, Column> columns,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var counts = CycleCircuitSummary.zeroes(columns.size());
        for (var round : plan.rounds()) {
            for (var step : round.steps()) {
                cancellation.checkpoint();
                int index = columns.get(step.process().details()).index();
                counts[index] = counts[index].add(PlannerAmount.of(round.times().multiply(step.times())));
            }
        }
        return counts;
    }

    /** Build replay columns only for scheduled processes, preserving their first-use order. */
    private @Nullable ComponentPlanner.Outcome scheduledProposal(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            Plan<AEKey, CompiledPattern> plan,
            boolean allowOrdered,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var selected = new Reference2ObjectLinkedOpenHashMap<IPatternDetails, Column>();
        for (var round : plan.rounds()) {
            for (var step : round.steps()) {
                cancellation.checkpoint();
                var pattern = step.process();
                selected.computeIfAbsent(pattern.details(),
                        ignored -> new Column(selected.size(), pattern, new HashSet<>(2)));
            }
        }

        // A byproduct may cover a demand without being allowed to activate its producer.
        for (var entry : network.producers().entrySet()) {
            cancellation.checkpoint();
            for (var pattern : entry.getValue()) {
                var column = selected.get(pattern.details());
                if (column != null) {
                    column.advertised().add(entry.getKey());
                }
            }
        }

        var counts = firingCounts(plan, selected, cancellation);
        var inputs = new IdentityHashMap<IPatternDetails, List<PlannedInputAllocation>>();
        for (var round : plan.rounds()) {
            for (var step : round.steps()) {
                cancellation.checkpoint();
                var pattern = step.process();
                var total = counts[selected.get(pattern.details()).index()];
                var slots = fixedSlots(step, total);
                if (slots == null) {
                    return null;
                }
                inputs.putIfAbsent(pattern.details(), slots);
            }
        }

        var result = dagProposal(network, inventory, amount, selected, counts, "DISPENSATIO", cancellation);
        if (result == null && allowOrdered) {
            result = orderedProposal(network, inventory, amount, selected, counts, plan, cancellation);
        }
        if (result != null) {
            result.state().provenance.bindFixedInputs(inputs);
        }
        return result;
    }

    /** Step.used is the total for one step, while a task run stores the amount per firing. */
    private static @Nullable List<PlannedInputAllocation> fixedSlots(
            Plan.Step<AEKey, CompiledPattern> step, PlannerAmount total
    ) {
        var inputs = step.process().inputs();
        if (step.used().size() != inputs.size()) {
            return null;
        }
        var slots = new ArrayList<PlannedInputAllocation>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            var used = step.used().get(i);
            if (used.size() != 1) {
                return null;
            }
            var part = used.entrySet().iterator().next();
            var input = inputs.get(i);
            var unit = input.amountPerPattern();
            if (!input.key().equals(part.getKey())
                    || !unit.toBigInteger().multiply(step.times()).equals(part.getValue())) {
                return null;
            }
            var run = new PlannedInputAllocation.Run(part.getKey(), unit, total);
            slots.add(new PlannedInputAllocation(i, List.of(run)));
        }
        return List.copyOf(slots);
    }

    private static @Nullable ComponentPlanner.Outcome dagProposal(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            Map<IPatternDetails, Column> columns,
            PlannerAmount[] counts,
            String source,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var state = replay(network, inventory, amount, columns, counts, cancellation);
        if (state == null
                || ECOPlanMaterialValidator.firstDeficit(state, network.goal(), amount, network, false) != null) {
            return null;
        }

        var provenance = state.executionProvenance();
        provenance.requireComplete();
        if (provenance.hasPatternCycle(state.patternTimes.keySet(), cancellation)
                || !activatedFiringsCovered(provenance, state.patternTimes, columns, cancellation)) {
            return null;
        }

        var trace = new ECOPlanTrace();
        trace.addDiagnostic(new PlannerDiagnostic(
                PlannerDiagnostic.Code.JOINT_ROUTE_OPTIMIZED,
                "Joint exact-pattern plan verified; firings=" + cost(state)
                        + " selected=" + state.patternTimes.size() + " quantityStatus=" + source
        ));
        for (var task : state.patternTimes.entrySet()) {
            var pattern = columns.get(task.getKey()).pattern();
            trace.addNode(new PlanTraceNode(
                    PlanTraceNode.Kind.PATTERN, pattern.producedKey(), task.getKey(),
                    0, 0, 0, 0, task.getValue().longValueSaturated(), PlanTraceNode.Selection.SELECTED, "JOINT_ROUTE",
                    BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, task.getValue().toBigInteger()
            ));
        }

        // ECOExecutionSchedule splits an attributed DAG into one phase per task, in replay order.
        var tasks = Collections.unmodifiableSet(new LinkedHashSet<>(state.patternTimes.keySet()));
        var component = new ComponentPlanningResult(
                Map.of(), Map.of(), 0, ComponentPlanningResult.Type.ACYCLIC, ComponentPlanningResult.Status.PLANNED,
                tasks, tasks, null, null, Map.of(), "JOINT_ROUTE", null, CycleExecutionDisposition.NOT_REQUIRED
        );
        return new ComponentPlanner.Outcome(
                executionStatus(state), state, trace, List.of(), List.of(component), List.of(0)
        );
    }

    /** A candidate-only startup DAG: earliest supply cannot depend on the same loop's later returns. */
    private static CompiledNetwork bootstrapNetwork(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            Set<AEKey> goals,
            ECOCancellation cancellation
    ) throws InterruptedException {
        Map<AEKey, Integer> ranks = new LinkedHashMap<>();
        network.emittable().forEach(key -> ranks.put(key, 0));
        for (var entry : inventory.amounts().entrySet()) {
            cancellation.checkpoint();
            if (entry.getValue().signum() > 0) {
                ranks.put(entry.getKey(), 0);
            }
        }
        inventory.unboundedKeys().forEach(key -> ranks.put(key, 0));
        boolean changed;
        do {
            changed = false;

            for (var views : network.producers().values()) {
                for (var pattern : views) {
                    cancellation.checkpoint();
                    if (!safe(pattern, true)) {
                        continue;
                    }
                    int rank = 1;
                    for (var input : pattern.inputs()) {
                        var parent = ranks.get(input.key());
                        if (parent == null) {
                            rank = 0;
                            break;
                        }
                        rank = Math.max(rank, parent + 1);
                    }
                    if (rank == 0) {
                        continue;
                    }

                    for (var output : pattern.outputs()) {
                        if (!ranks.containsKey(output.what()) || ranks.get(output.what()) > rank) {
                            ranks.put(output.what(), rank);
                            changed = true;
                        }
                    }
                }
            }
        } while (changed);
        Map<AEKey, List<CompiledPattern>> producers = new LinkedHashMap<>();
        var pending = new ArrayDeque<>(goals);
        Set<AEKey> visited = new LinkedHashSet<>();

        while (!pending.isEmpty()) {
            cancellation.checkpoint();
            AEKey key = pending.removeFirst();
            if (!visited.add(key)) {
                continue;
            }

            List<CompiledPattern> views = network.producersOf(key).stream()
                    .filter(
                            pattern -> safe(pattern, true)
                                    && pattern.inputs().stream().allMatch(input ->
                                            ranks.getOrDefault(input.key(), Integer.MAX_VALUE)
                                                    < ranks.getOrDefault(key, 0)
                                    )
                    ).toList();
            producers.put(key, views);

            for (var pattern : views) {
                pattern.inputs().forEach(input -> pending.addLast(input.key()));
            }
        }

        // Restrict physical candidates without discarding their real advertised output views.
        // The ordered verifier must see the same AE activation contract as the original graph.
        ReferenceSet<IPatternDetails> retained = new ReferenceOpenHashSet<>();
        producers.values().forEach(views -> views.forEach(pattern -> retained.add(pattern.details())));
        network.producers().forEach((key, views) -> {
            var advertised = views.stream().filter(pattern -> retained.contains(pattern.details())).toList();
            if (!advertised.isEmpty()) {
                producers.put(key, advertised);
            }
        });
        return new CompiledNetwork(
                goals.iterator().next(),
                producers,
                network.emittable(),
                producers.values().stream().mapToInt(List::size).sum(),
                producers.values().stream().flatMap(List::stream).mapToInt(pattern -> pattern.inputs().size()).sum()
        );
    }

    /** Selected-support feedback uses a verified flat execution trace; failed replay remains unknown. */
    private ComponentPlanner.Outcome orderedProposal(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            Map<IPatternDetails, Column> columns,
            PlannerAmount[] counts,
            @Nullable Plan<AEKey, CompiledPattern> plan,
            ECOCancellation cancellation
    ) throws InterruptedException {
        List<CompiledPattern> selected = new ArrayList<>();
        Map<IPatternDetails, PlannerAmount> firings = new LinkedHashMap<>();
        Set<AEKey> keys = new LinkedHashSet<>();
        keys.add(network.goal());
        Map<AEKey, PlannerAmount> demand = new LinkedHashMap<>();
        demand.put(network.goal(), PlannerAmount.of(amount));

        for (var column : columns.values()) {
            cancellation.checkpoint();
            int i = column.index();
            if (counts[i].isZero()) {
                continue;
            }

            if (counts[i].signum() < 0) {
                return null;
            }

            var pattern = column.pattern();
            selected.add(pattern);
            firings.put(pattern.details(), counts[i]);

            for (var input : column.inputs().entrySet()) {
                // Unlimited imports are already supported by DAG replay; this verifier requires finite marking.
                if (inventory.isUnbounded(input.getKey()) || network.emittable().contains(input.getKey())) {
                    return null;
                }

                keys.add(input.getKey());
                demand.merge(input.getKey(), input.getValue().multiply(counts[i]), PlannerAmount::add);
            }

            keys.addAll(column.outputs().keySet());
        }

        // CompiledNetwork contains queried views, so an unused output need not be indexed.
        // Consumed hidden coproduct feedback still needs the existing per-slot component path.
        // An unchanged input remainder is working stock, not an advertised product that activates firings.
        for (var pattern : selected) {
            var advertised = columns.get(pattern.details()).advertised();
            if (pattern.outputs().stream().map(output -> output.what()).anyMatch(
                    key -> demand.getOrDefault(key, PlannerAmount.ZERO).signum() > 0 && !advertised.contains(key)
            )) {
                return null;
            }
        }

        if (selected.isEmpty() || !orderedActivationsCovered(
                network.goal(), selected, columns, firings, demand, Map.of(), cancellation
        )) {
            return null;
        }

        Map<AEKey, PlannerAmount> initial = new LinkedHashMap<>();

        for (AEKey key : keys) {
            initial.put(key, inventory.amountOf(key));
        }

        CycleSolveResult witness;
        if (plan != null && selected.size() > 1) {
            witness = BoundedCycleSolver.verifySchedule(plan, network.goal(), amount, firings, keys, cancellation);
        } else {
            var required = PlannerAmount.of(amount).add(inventory.amountOf(network.goal()));
            var component = new CycleComponent(0, List.copyOf(keys), selected, List.of(), List.of(), List.of());
            var request = new CycleSolveRequest(
                    component, Map.of(network.goal(), required), initial, Set.of(), List.of(),
                    new CycleSolveRequest.PlannerOptions(), Map.of()
            );
            witness = new BoundedCycleSolver().verifyFirings(request, firings, cancellation);
        }
        if (witness == null) {
            return null;
        }

        if (witness.status() == CycleSolveStatus.INSUFFICIENT_EXTERNAL_INPUT) {
            prefixRequired = witness.exactSeedShortfall();
            prefixExecuted = verifiedPrefixFirings(witness.executionPlan(), columns, initial, cancellation);
            return null;
        }

        if (witness.status() != CycleSolveStatus.SUCCESS || witness.executionPlan().isEmpty()) {
            return null;
        }

        if (!orderedActivationsCovered(
                network.goal(), selected, columns, firings, demand, witness.exactRequiredSeed(), cancellation
        )) {
            return null;
        }

        SolveState state = new SolveState(inventory);
        state.patternTimes.putAll(firings);
        state.demand.putAll(demand);

        for (var seed : witness.exactRequiredSeed().entrySet()) {
            if (seed.getValue().compareTo(inventory.amountOf(seed.getKey())) > 0) {
                return null;
            }

            state.used.add(seed.getKey(), seed.getValue());
            if (seed.getValue().signum() > 0) {
                var boundary = MaterialDemand.boundary(0, seed.getKey(), seed.getValue());
                state.provenance.register(boundary);
                state.provenance.allocate(boundary, seed.getKey(), MaterialSource.Stock.INSTANCE, boundary.amount());
            }
        }

        var goal = MaterialDemand.goal(network.goal(), PlannerAmount.of(amount));
        state.provenance.register(goal);
        state.provenance.allocate(goal, goal.key(), new MaterialSource.CycleOutput(0), goal.amount());
        state.recalculateBytes(demand);
        if (ECOPlanMaterialValidator.firstDeficit(state, network.goal(), amount, network, false) != null) {
            return null;
        }

        state.executionProvenance().requireComplete();
        var result = new ComponentPlanningResult(
                Map.of(network.goal(), PlannerAmount.of(amount)),
                state.usedAmounts(),
                0,
                ComponentPlanningResult.Type.CYCLIC,
                ComponentPlanningResult.Status.PLANNED,
                firings.keySet(),
                firings.keySet(),
                CyclePlanningStatus.SOLVED,
                CycleExternalDemandStatus.SOLVED,
                Map.of(),
                "JOINT_ORDERED",
                witness,
                CycleExecutionDisposition.ORDERED_EXECUTION
        );
        ECOPlanTrace trace = new ECOPlanTrace();
        trace.addDiagnostic(
                new PlannerDiagnostic(
                        PlannerDiagnostic.Code.JOINT_ROUTE_OPTIMIZED,
                        "Joint firing vector verified with ordered prefix; firings=" + cost(state) + " steps="
                                + witness.executionPlan().size()
                )
        );
        Map<AEKey, PlannerAmount> netOutputs = new LinkedHashMap<>();
        Map<AEKey, PlannerAmount> totalOutputs = new LinkedHashMap<>();

        for (var pattern : selected) {
            var column = columns.get(pattern.details());
            var net = new LinkedHashMap<>(column.outputs());
            column.inputs().forEach((key, used) -> net.merge(key, used.negate(), PlannerAmount::add));
            net.forEach((key, output) -> {
                netOutputs.merge(key, output, PlannerAmount::add);
                totalOutputs.merge(key, output.multiply(firings.get(pattern.details())), PlannerAmount::add);
            });
        }

        Map<AEKey, Long> displayedStock = new LinkedHashMap<>();
        initial.forEach((key, quantity) -> displayedStock.put(key, quantity.longValueSaturated()));
        var diagnostic = new CycleDiagnostic(
                List.copyOf(keys),
                List.copyOf(firings.keySet()),
                netOutputs,
                totalOutputs,
                displayedStock,
                witness.executionCountKnowledge(),
                witness.status()
        );

        return new ComponentPlanner.Outcome(
                executionStatus(state),
                state,
                trace,
                List.of(diagnostic),
                List.of(result),
                List.of(0)
        );
    }

    private static Map<IPatternDetails, PlannerAmount> verifiedPrefixFirings(
            List<PatternRun> runs,
            Map<IPatternDetails, Column> columns,
            Map<AEKey, PlannerAmount> initial,
            ECOCancellation cancellation
    ) throws InterruptedException {
        Map<AEKey, PlannerAmount> stock = new LinkedHashMap<>(initial);
        Map<IPatternDetails, PlannerAmount> executed = new LinkedHashMap<>();

        for (var run : runs) {
            cancellation.checkpoint();
            if (run.repetitions() != 1) {
                break;
            }

            var column = columns.get(run.details());
            var in = column.inputs();
            var out = column.outputs();
            PlannerAmount count = run.plannerCount();

            for (var input : in.entrySet()) {
                PlannerAmount available = stock.getOrDefault(input.getKey(), PlannerAmount.ZERO);
                if (available.compareTo(input.getValue()) < 0) {
                    count = PlannerAmount.ZERO;
                    break;
                }

                PlannerAmount net = input.getValue().subtract(out.getOrDefault(input.getKey(), PlannerAmount.ZERO));
                if (net.signum() > 0) {
                    count = count.min(available.subtract(input.getValue()).divide(net).add(1));
                }
            }

            if (count.signum() > 0) {
                for (var input : in.entrySet()) {
                    stock.merge(input.getKey(), input.getValue().multiply(count).multiply(-1), PlannerAmount::add);
                }

                for (var output : out.entrySet()) {
                    stock.merge(output.getKey(), output.getValue().multiply(count), PlannerAmount::add);
                }

                executed.merge(run.details(), count, PlannerAmount::add);
            }

            if (count.compareTo(run.plannerCount()) < 0) {
                break;
            }
        }

        return executed;
    }

    private static boolean orderedActivationsCovered(
            AEKey goal,
            List<CompiledPattern> selected,
            Map<IPatternDetails, Column> columns,
            Map<IPatternDetails, PlannerAmount> firings,
            Map<AEKey, PlannerAmount> demand,
            Map<AEKey, PlannerAmount> stockCredits,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var remaining = new LinkedHashMap<>(demand);
        stockCredits.forEach((key, held) -> remaining.computeIfPresent(
                key, (ignored, needed) -> needed.subtract(held).max(PlannerAmount.ZERO)
        ));
        Set<AEKey> useful = new LinkedHashSet<>();
        useful.add(goal);
        ReferenceSet<IPatternDetails> activated = new ReferenceOpenHashSet<>();
        boolean progress;
        do {
            progress = false;

            for (CompiledPattern pattern : selected) {
                cancellation.checkpoint();
                if (activated.contains(pattern.details())) {
                    continue;
                }

                var column = columns.get(pattern.details());
                boolean justified = column.advertised().stream().anyMatch(
                        key -> useful.contains(key) && remaining.getOrDefault(key, PlannerAmount.ZERO).signum() > 0
                );
                if (justified) {
                    activated.add(pattern.details());
                    useful.addAll(column.inputs().keySet());
                    progress = true;
                }
            }
        } while (progress);
        if (activated.size() != selected.size()) {
            return false;
        }

        for (CompiledPattern pattern : selected) {
            cancellation.checkpoint();
            var column = columns.get(pattern.details());
            AEKey activationKey = null;
            PlannerAmount allocation = null;

            for (AEKey key : useful) {
                if (!column.advertised().contains(key)) {
                    continue;
                }

                PlannerAmount output = column.outputs().getOrDefault(key, PlannerAmount.ZERO);
                if (output.signum() <= 0) {
                    continue;
                }

                PlannerAmount needed = output.multiply(firings.get(pattern.details()).subtract(PlannerAmount.ONE))
                        .add(1);
                if (remaining.getOrDefault(key, PlannerAmount.ZERO).compareTo(needed) >= 0
                        && (allocation == null || needed.compareTo(allocation) < 0)) {
                    activationKey = key;
                    allocation = needed;
                }
            }

            if (activationKey == null) {
                return false;
            }

            remaining.put(activationKey, remaining.get(activationKey).subtract(allocation));
        }

        // Consumed-output advertised support was checked by orderedProposal. Hidden coproduct feedback
        // stays on the existing component path, whose input-slot attribution is more expressive.
        return true;
    }

    /** With only direct producers, a replacement using a lower tier must preserve the top tier's output. */
    private @Nullable ComponentPlanner.Outcome tryDirectMinimum(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            SolveState incumbent,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var producers = network.producersOf(network.goal());
        var fastest = producers.get(0);
        var supplied = PlannerAmount.ZERO;
        var largest = PlannerAmount.ZERO;
        for (var pattern : producers) {
            cancellation.checkpoint();
            if (!ordinaryConsumables(pattern) || pattern.outputs().size() != 1
                    || pattern.inputs().stream().anyMatch(input -> input.key().equals(network.goal()))
                    || !MaterialBalanceProof.fixedPhysicalContract(pattern)) {
                return null;
            }
            var units = pattern.outputPerPattern();
            largest = largest.max(units);
            if (pattern.priority() == fastest.priority()) {
                if (units.compareTo(fastest.outputPerPattern()) > 0) {
                    fastest = pattern;
                }
                var count = incumbent.patternTimes.getOrDefault(pattern.details(), PlannerAmount.ZERO);
                supplied = supplied.add(count.multiply(units));
            }
        }

        // Grant the largest top-tier batch every time, then the largest batch from any tier.
        var requested = PlannerAmount.of(amount);
        var topYield = fastest.outputPerPattern();
        var required = requested.min(supplied).ceilDiv(topYield);
        var remaining = requested.subtract(required.multiply(topYield)).max(PlannerAmount.ZERO);
        minimumFirings = required.add(remaining.ceilDiv(largest));
        if (!remaining.isZero() || minimumFirings.compareTo(cost(incumbent)) >= 0) {
            return null;
        }

        // A single top-tier recipe could attain the bound. Replay it before building the balance model.
        var direct = new Column(0, fastest, Set.of(network.goal()));
        var columns = new Reference2ObjectLinkedOpenHashMap<IPatternDetails, Column>(1);
        columns.put(fastest.details(), direct);
        return dagProposal(network, inventory, amount, columns, new PlannerAmount[] { required },
                "DIRECT_MINIMUM", cancellation);
    }

    private static boolean fixedRecipes(Iterable<Column> columns, ECOCancellation cancellation)
            throws InterruptedException {
        for (var column : columns) {
            cancellation.checkpoint();
            if (!MaterialBalanceProof.fixedPhysicalContract(column.pattern())) {
                return false;
            }
        }
        return true;
    }

    public static boolean ordinaryConsumables(CompiledPattern pattern) {
        return safe(pattern, false);
    }

    private static boolean safe(CompiledPattern pattern, boolean allowOrdered) {
        return pattern.fastSupported()
                && (pattern.unsupportedReason() == null || pattern.unsupportedReason().isEmpty())
                && pattern.semantics().completeForStaticPlanning()
                && (allowOrdered
                        ? unchangedReturns(pattern)
                        : !pattern.specialAnalysis().special() && pattern.semantics().returnedOutputs().isEmpty())
                && (allowOrdered || pattern.semantics().feedbackEdges().isEmpty())
                && pattern.inputs().stream().allMatch(
                        input -> input.fastSupported()
                                && !input.ignoresComponents()
                                && (input.remainderKey() == null || allowOrdered && input.reusable())
                                && input.amountPerPattern().signum() > 0
                )
                && !pattern.outputs().isEmpty()
                && pattern.outputs().stream()
                        .allMatch(output -> output != null && output.what() != null && output.amount() > 0);
    }

    /** Only exact, unchanged working tools enter joint replay; durability and container conversions stay separate. */
    private static boolean unchangedReturns(CompiledPattern pattern) {
        if (pattern.specialAnalysis().requirements().stream()
                .anyMatch(requirement -> requirement.type() != SpecialPatternAnalysis.Type.REUSABLE)) {
            return false;
        }

        Map<AEKey, PlannerAmount> expected = new LinkedHashMap<>();

        for (var input : pattern.inputs()) {
            if (input.remainderKey() == null) {
                continue;
            }

            if (!input.reusable()) {
                return false;
            }

            expected.merge(input.remainderKey(), input.remainderAmountPerPattern(), PlannerAmount::add);
        }

        Map<AEKey, PlannerAmount> returned = new LinkedHashMap<>();

        for (var output : pattern.semantics().returnedOutputs()) {
            if (output == null || output.what() == null || output.amount() <= 0) {
                return false;
            }

            returned.merge(output.what(), PlannerAmount.of(output.amount()), PlannerAmount::add);
        }

        return expected.equals(returned) && (returned.isEmpty() || pattern.semantics().cycleSafeForStaticPlanning());
    }

    /** A column belongs to one physical recipe in this solve, in its original producer order. */
    private record Column(
            int index,
            CompiledPattern pattern,
            Set<AEKey> advertised,
            Map<AEKey, PlannerAmount> inputs,
            Map<AEKey, PlannerAmount> outputs
    ) {
        Column(int index, CompiledPattern pattern, Set<AEKey> advertised) {
            this(index, pattern, advertised, sumInputs(pattern), sumOutputs(pattern));
        }

        boolean ready(CompiledNetwork network, SolveState state, PlannerAmount count) {
            for (var input : inputs.entrySet()) {
                var key = input.getKey();
                if (state.stored.isUnbounded(key) || !key.equals(network.goal()) && network.emittable().contains(key)) {
                    continue;
                }
                var available = state.stored.get(key).add(state.craftedAmount(key));
                if (available.compareTo(input.getValue().multiply(count)) < 0) {
                    return false;
                }
            }
            return true;
        }

        /** Called only for recipes with identical gross outputs, including returns. */
        boolean dominates(Column other) {
            if (pattern.priority() < other.pattern.priority() || !advertised.containsAll(other.advertised)) {
                return false;
            }
            for (var input : inputs.entrySet()) {
                if (input.getValue().compareTo(other.inputs.getOrDefault(input.getKey(), PlannerAmount.ZERO)) > 0) {
                    return false;
                }
            }
            return true;
        }
    }

    private static Map<IPatternDetails, Column> selectColumns(
            List<CompiledPattern> candidates,
            Map<IPatternDetails, Set<AEKey>> advertised,
            ECOCancellation cancellation
    ) throws InterruptedException {
        // Only compare equal products. The buckets must not change solver column order or merge aliases.
        var columns = new Reference2ObjectLinkedOpenHashMap<IPatternDetails, Column>(candidates.size());
        var byOutput = new HashMap<Map<AEKey, PlannerAmount>, List<Column>>();
        for (var pattern : candidates) {
            cancellation.checkpoint();
            var column = new Column(columns.size(), pattern, advertised.get(pattern.details()));
            var peers = byOutput.computeIfAbsent(column.outputs(), ignored -> new ArrayList<>(1));
            boolean dominated = false;
            for (var peer : peers) {
                cancellation.checkpoint();
                if (peer.dominates(column)) {
                    dominated = true;
                    break;
                }
            }
            if (!dominated) {
                columns.put(pattern.details(), column);
                peers.add(column);
            }
        }
        return columns;
    }

    /** AE2 may credit every output, but only an advertised producer view may activate physical firings. */
    private static boolean activatedFiringsCovered(
            ExecutionProvenance provenance,
            Map<IPatternDetails, PlannerAmount> firings,
            Map<IPatternDetails, Column> columns,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var allocated = new IdentityHashMap<IPatternDetails, Map<AEKey, PlannerAmount>>(firings.size());
        for (var allocation : provenance.allocations()) {
            cancellation.checkpoint();
            if (allocation.source() instanceof MaterialSource.PatternOutput source) {
                allocated.computeIfAbsent(source.pattern(), ignored -> new HashMap<>())
                        .merge(allocation.material(), allocation.amount(), PlannerAmount::add);
            }
        }

        for (var task : firings.entrySet()) {
            cancellation.checkpoint();
            var column = columns.get(task.getKey());
            var supplied = allocated.getOrDefault(task.getKey(), Map.of());
            var activations = PlannerAmount.ZERO;
            for (var key : column.advertised()) {
                var units = supplied.getOrDefault(key, PlannerAmount.ZERO);
                var perFiring = column.outputs().getOrDefault(key, PlannerAmount.ZERO);
                if (units.signum() > 0 && perFiring.signum() > 0) {
                    activations = activations.max(units.ceilDiv(perFiring));
                }
            }
            if (task.getValue().compareTo(activations) > 0) {
                return false;
            }
        }
        return true;
    }

    private static Map<AEKey, PlannerAmount> sumInputs(CompiledPattern pattern) {
        Map<AEKey, PlannerAmount> result = new LinkedHashMap<>();
        pattern.inputs().forEach(input -> result.merge(input.key(), input.amountPerPattern(), PlannerAmount::add));
        return result;
    }

    private static Map<AEKey, PlannerAmount> sumOutputs(CompiledPattern pattern) {
        Map<AEKey, PlannerAmount> result = new LinkedHashMap<>();
        for (var output : pattern.grossOutputs()) {
            result.merge(output.what(), PlannerAmount.of(output.amount()), PlannerAmount::add);
        }
        return result;
    }

    private static SolveState replay(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            Map<IPatternDetails, Column> columns,
            PlannerAmount[] counts,
            ECOCancellation cancellation
    ) throws InterruptedException {
        SolveState state = new SolveState(inventory);
        state.stored.set(network.goal(), PlannerAmount.ZERO);
        var pending = new ArrayDeque<Column>();
        for (var column : columns.values()) {
            var count = counts[column.index()];
            if (count.isZero()) {
                continue;
            }
            // Working stock needs ordered replay to establish how many physical copies are required.
            if (count.signum() < 0 || !column.pattern().semantics().returnedOutputs().isEmpty()) {
                return null;
            }
            pending.addLast(column);
        }

        // Scheduled inputs are already in first-use order. Only a bare balance vector normally needs retries.
        int blocked = 0;
        while (!pending.isEmpty()) {
            cancellation.checkpoint();
            var column = pending.removeFirst();
            var times = counts[column.index()];
            if (!column.ready(network, state, times)) {
                if (++blocked > pending.size()) {
                    return null;
                }
                pending.addLast(column);
                continue;
            }

            blocked = 0;
            var pattern = column.pattern();
            for (int slot = 0; slot < pattern.inputs().size(); slot++) {
                var input = pattern.inputs().get(slot);
                var key = input.key();
                var needed = input.amountPerPattern().multiply(times);
                var demand = MaterialDemand.input(pattern.details(), slot, key, needed);
                state.provenance.register(demand);
                state.demand.merge(key, demand.amount(), PlannerAmount::add);
                var stored = state.stored.available(key, demand.amount());
                if (stored.signum() > 0) {
                    state.stored.remove(key, stored);
                    state.used.add(key, stored);
                    state.provenance.allocate(demand, key, MaterialSource.Stock.INSTANCE, stored);
                }

                var crafted = state.craftedAmount(key).min(state.provenance.remaining(demand));
                if (crafted.signum() > 0) {
                    state.consumeCrafted(demand, key, crafted);
                }
                var emitted = state.provenance.remaining(demand);
                if (emitted.signum() > 0) {
                    if (key.equals(network.goal()) || !network.emittable().contains(key)) {
                        return null;
                    }
                    state.emitted.add(key, emitted);
                    state.provenance.allocate(demand, key, MaterialSource.Emitted.INSTANCE, emitted);
                }
            }
            column.outputs().forEach((key, units) ->
                    state.creditCrafted(key, pattern.details(), units.multiply(times))
            );
            state.patternTimes.put(pattern.details(), times);
        }

        MaterialDemand goal = MaterialDemand.goal(network.goal(), PlannerAmount.of(amount));
        if (state.craftedAmount(goal.key()).compareTo(goal.amount()) < 0) {
            return null;
        }

        state.provenance.register(goal);
        state.consumeCrafted(goal, goal.key(), goal.amount());
        state.demand.merge(goal.key(), goal.amount(), PlannerAmount::add);
        state.recalculateBytes(state.demand);
        return state;
    }

    public static PlannerAmount cost(SolveState state) {
        return state.totalFirings();
    }

    public static boolean improves(CompiledNetwork network, SolveState current, SolveState candidate) {
        return cost(candidate).compareTo(cost(current)) < 0
                && network.preservesPriorities(
                        pattern -> current.patternTimes.getOrDefault(pattern, PlannerAmount.ZERO),
                        candidate.patternTimes
                );
    }

    private static PlanningStatus executionStatus(SolveState state) {
        return state.executionAmountIssues().isEmpty()
                ? PlanningStatus.SUCCESS
                : PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE;
    }
}
