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
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialDemand;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialSource;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.AcyclicCraftingSolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.ComponentPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.SolveState;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.BoundedCycleSolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveRequest;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleStateEquation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.PatternRun;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof.ECOPlanMaterialValidator;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof.MaterialBalanceProof;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.ExternalDemandPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import com.y271727uy.computatio.api.dispensatio.Dispensatio;
import com.y271727uy.computatio.api.dispensatio.Limits;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** Bounded joint firing optimization followed by physical, demand-attributed DAG replay. */
public final class JointRouteOptimizer {
    // A Dispensatio step is indivisible. Keep this recovery pass small even on a very large network.
    private static final int MAX_RECOVERY_PATTERNS = 128;
    private static final int MAX_RECOVERY_SLOTS = 1024;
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
                for (var producer : producers.reversed()) {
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
        ReferenceSet<IPatternDetails> seen = new ReferenceOpenHashSet<>();
        boolean competition = false;
        int producerViews = 0;

        for (var producers : network.producers().values()) {
            cancellation.checkpoint();
            producerViews += producers.size();
            competition |= producers.size() > 1;

            for (CompiledPattern pattern : producers) {
                cancellation.checkpoint();
                if (demandedPatterns.contains(pattern.details())
                        && safe(pattern, allowOrdered)
                        && seen.add(pattern.details())) {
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
        inventory.visitAmounts(
                cancellation,
                (key, quantity) -> {
                    if (quantity.signum() > 0 && !key.equals(network.goal())) {
                        available.add(key);
                    }
                }
        );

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

        // Dominance preserves all exact products and never increases consumption, at the same firing cost.
        List<CompiledPattern> patterns = new ArrayList<>();

        for (CompiledPattern candidate : candidates) {
            cancellation.checkpoint();
            boolean dominated = false;

            for (CompiledPattern other : patterns) {
                cancellation.checkpoint();
                if (dominates(network, other, candidate)) {
                    dominated = true;
                    break;
                }
            }

            if (!dominated) {
                patterns.add(candidate);
            }
        }

        Map<AEKey, Integer> keys = new LinkedHashMap<>();
        keys.put(network.goal(), 0);

        for (CompiledPattern pattern : patterns) {
            pattern.inputs().forEach(input -> keys.computeIfAbsent(input.key(), ignored -> keys.size()));
            pattern.grossOutputs().forEach(output -> keys.computeIfAbsent(output.what(), ignored -> keys.size()));
        }

        List<Map<Integer, PlannerAmount>> net = new ArrayList<>();

        for (CompiledPattern pattern : patterns) {
            cancellation.checkpoint();
            Map<Integer, PlannerAmount> column = new LinkedHashMap<>();

            for (var input : inputs(pattern).entrySet()) {
                column.merge(keys.get(input.getKey()), input.getValue(), PlannerAmount::add);
            }

            for (var output : outputs(pattern).entrySet()) {
                column.merge(keys.get(output.getKey()), output.getValue().negate(), PlannerAmount::add);
            }

            column.values().removeIf(value -> value.signum() == 0);
            net.add(column);
        }

        SolveState stock = new SolveState(inventory);
        boolean[] imports = new boolean[keys.size()];
        PlannerAmount[] initial = new PlannerAmount[keys.size()];
        PlannerAmount[] target = new PlannerAmount[keys.size()];
        Arrays.fill(target, PlannerAmount.ZERO);
        target[0] = PlannerAmount.of(amount);

        for (var key : keys.entrySet()) {
            boolean goal = key.getKey().equals(network.goal());
            imports[key.getValue()] = !goal
                    && (network.emittable().contains(key.getKey()) || inventory.isUnbounded(key.getKey()));
            initial[key.getValue()] = goal ? PlannerAmount.ZERO : stock.stored.get(key.getKey());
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
                    && patterns.size() == producerViews
                    && (!minimumFirings.isZero() || fixedRecipes(patterns, cancellation))) {
                minimumFirings = minimumFirings.max(total);
            }
            if (total.compareTo(cost(incumbent)) >= 0) {
                return null;
            }
        }

        if (solution.counts() != null) {
            var dag = dagProposal(network, inventory, amount, patterns, solution.counts(),
                    solution.status().name(), cancellation);
            if (dag != null && firstFeasible) {
                return recoverPriorities(
                        network, inventory, amount, dag, patterns, net, imports, initial, target, cancellation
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
                        patterns,
                        solution.counts(),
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

                for (int i = 0; i < patterns.size(); i++) {
                    if (allowedStartup.contains(patterns.get(i).details())) {
                        repaired.put(i, prefixExecuted.getOrDefault(patterns.get(i).details(), PlannerAmount.ZERO));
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
                        int index = -1;

                        for (int i = 0; i < patterns.size(); i++) {
                            if (patterns.get(i).details() == firing.getKey()) {
                                index = i;
                                break;
                            }
                        }

                        if (index < 0) {
                            return null;
                        }

                        repaired.merge(index, firing.getValue(), PlannerAmount::add);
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
        if (!tryAllocation || patterns.size() > MAX_RECOVERY_PATTERNS || keys.size() > MAX_RECOVERY_SLOTS) {
            return null;
        }
        for (boolean imported : imports) {
            if (imported) {
                return null;
            }
        }
        var counts = allocate(patterns, keys, initial, network.goal(), amount, cancellation);
        if (counts == null || Arrays.equals(counts, solution.counts())) {
            return null;
        }
        var dag = dagProposal(network, inventory, amount, patterns, counts, "DISPENSATIO", cancellation);
        if (dag != null) {
            return recoverPriorities(
                    network, inventory, amount, dag, patterns, net, imports, initial, target, cancellation
            );
        }
        return allowOrdered ? orderedProposal(network, inventory, amount, patterns, counts, cancellation) : null;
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
            List<CompiledPattern> patterns,
            List<Map<Integer, PlannerAmount>> net,
            boolean[] imports,
            PlannerAmount[] initial,
            PlannerAmount[] target,
            ECOCancellation cancellation
    ) throws InterruptedException {
        if (!network.multiplePaths() || patterns.size() > MAX_RECOVERY_PATTERNS) {
            return best;
        }
        var tiers = new LinkedHashSet<Tier>();
        for (var pattern : patterns) {
            var key = pattern.producedKey();
            var producers = network.fastProducersOf(key);
            if (producers.size() > 1 && pattern.priority() > producers.getLast().priority()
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
                for (int i = 0; i < patterns.size(); i++) {
                    var pattern = patterns.get(i);
                    if (!pattern.producedKey().equals(key) || pattern.priority() < tier.priority()) {
                        continue;
                    }
                    net.get(i).put(row, pattern.outputPerPattern().negate());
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
                            network, inventory, amount, patterns, trial.counts(), "PRIORITY", budget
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

    private static @Nullable PlannerAmount[] allocate(
            List<CompiledPattern> patterns,
            Map<AEKey, Integer> keys,
            PlannerAmount[] initial,
            AEKey goal,
            long amount,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var problem = Dispensatio.<AEKey, Integer>problem().demand(goal, amount);
        for (var entry : keys.entrySet()) {
            cancellation.checkpoint();
            PlannerAmount stock = initial[entry.getValue()];
            if (stock.bitLength() > 128) {
                return null;
            }
            if (stock.signum() > 0) {
                problem.stock(entry.getKey(), stock.toBigInteger());
            }
        }

        int slots = 0;
        for (int index = 0; index < patterns.size(); index++) {
            cancellation.checkpoint();
            var pattern = patterns.get(index);
            var outputs = pattern.grossOutputs();
            slots += pattern.inputs().size() + outputs.size();
            if (slots > MAX_RECOVERY_SLOTS) {
                return null;
            }
            var process = problem.process(index, 1);
            for (var input : pattern.inputs()) {
                process.input(input.amountPerPattern().toBigInteger(), List.of(input.key()));
            }
            for (var output : outputs) {
                process.output(output.what(), output.amount());
            }
            process.add();
        }

        cancellation.checkpoint();
        var solver = problem.build().solver(RECOVERY_LIMITS);
        do {
            cancellation.checkpoint();
        } while (solver.step() && !solver.hasPlan());
        cancellation.checkpoint();
        if (!solver.hasPlan()) {
            return null;
        }

        // A schedule is only a source of counts. ECO must reconstruct its own activation, provenance
        // and seed witness; repeated rounds can be far larger than a long.
        PlannerAmount[] counts = new PlannerAmount[patterns.size()];
        Arrays.fill(counts, PlannerAmount.ZERO);
        for (var round : solver.plan().rounds()) {
            for (var step : round.steps()) {
                cancellation.checkpoint();
                int index = step.process();
                counts[index] = counts[index].add(PlannerAmount.of(round.times().multiply(step.times())));
            }
        }
        return counts;
    }

    private static @Nullable ComponentPlanner.Outcome dagProposal(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            List<CompiledPattern> patterns,
            PlannerAmount[] counts,
            String source,
            ECOCancellation cancellation
    ) throws InterruptedException {
        // Working stock needs ordered replay to establish how many physical copies are required.
        for (int i = 0; i < patterns.size(); i++) {
            if (counts[i].signum() > 0 && !patterns.get(i).semantics().returnedOutputs().isEmpty()) {
                return null;
            }
        }
        SolveState state = replay(network, inventory, amount, patterns, counts, cancellation);
        if (state == null
                || ECOPlanMaterialValidator.firstDeficit(
                        state,
                        network.goal(),
                        amount,
                        network
                ) != null) {
            return null;
        }

        state.executionProvenance().requireComplete();
        if (state.executionProvenance().hasPatternCycle(state.patternTimes.keySet(), cancellation)) {
            return null;
        }

        if (!activatedFiringsCovered(network, state, patterns, cancellation)) {
            return null;
        }

        ECOPlanTrace trace = new ECOPlanTrace();
        trace.addDiagnostic(
                new PlannerDiagnostic(
                        PlannerDiagnostic.Code.JOINT_ROUTE_OPTIMIZED,
                        "Joint exact-pattern plan verified; firings=" + cost(state)
                                + " retained=" + patterns.size() + " quantityStatus=" + source
                )
        );
        List<ComponentPlanningResult> components = new ArrayList<>();
        List<Integer> order = new ArrayList<>();

        for (var task : state.patternTimes.entrySet()) {
            CompiledPattern pattern = patterns.stream().filter(p -> p.details() == task.getKey()).findFirst()
                    .orElseThrow();
            int id = components.size();
            order.add(id);
            components.add(
                    new ComponentPlanningResult(
                            id,
                            ComponentPlanningResult.Type.ACYCLIC,
                            ComponentPlanningResult.Status.PLANNED,
                            Map.of(),
                            Set.of(task.getKey()),
                            Set.of(task.getKey()),
                            null,
                            null,
                            Map.of(),
                            "JOINT_ROUTE",
                            null,
                            CycleExecutionDisposition.NOT_REQUIRED,
                            Map.of()
                    )
            );
            trace.addNode(
                    new PlanTraceNode(
                            PlanTraceNode.Kind.PATTERN,
                            pattern.producedKey(),
                            task.getKey(),
                            0,
                            0,
                            0,
                            0,
                            task.getValue().longValueSaturated(),
                            PlanTraceNode.Selection.SELECTED,
                            "JOINT_ROUTE"
                    ).withExact(
                            BigInteger.ZERO,
                            BigInteger.ZERO,
                            BigInteger.ZERO,
                            BigInteger.ZERO,
                            task.getValue().toBigInteger()
                    )
            );
        }

        return new ComponentPlanner.Outcome(
                executionStatus(state),
                state,
                trace,
                List.of(),
                components,
                order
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
        inventory.visitAmounts(
                cancellation,
                (key, quantity) -> {
                    if (quantity.signum() > 0) {
                        ranks.put(key, 0);
                    }
                }
        );
        inventory.unboundedKeys().forEach(key -> ranks.put(key, 0));
        boolean changed;
        do {
            changed = false;

            for (var views : network.producers().values()) {
                for (var pattern : views) {
                    cancellation.checkpoint();
                    if (!safe(pattern, true)
                            || inputs(pattern).keySet().stream().anyMatch(key -> !ranks.containsKey(key))) {
                        continue;
                    }

                    int rank = inputs(pattern).keySet().stream().mapToInt(ranks::get).max().orElse(0) + 1;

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
                                    && inputs(pattern).keySet().stream().allMatch(
                                            input -> ranks.containsKey(input)
                                                    && ranks.get(input) < ranks.getOrDefault(key, 0)
                                    )
                    ).toList();
            producers.put(key, views);

            for (var pattern : views) {
                pending.addAll(inputs(pattern).keySet());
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
            List<CompiledPattern> patterns,
            PlannerAmount[] counts,
            ECOCancellation cancellation
    ) throws InterruptedException {
        List<CompiledPattern> selected = new ArrayList<>();
        Map<IPatternDetails, PlannerAmount> firings = new LinkedHashMap<>();
        Set<AEKey> keys = new LinkedHashSet<>();
        keys.add(network.goal());
        Map<AEKey, PlannerAmount> demand = new LinkedHashMap<>();
        demand.put(network.goal(), PlannerAmount.of(amount));

        for (int i = 0; i < patterns.size(); i++) {
            cancellation.checkpoint();
            if (counts[i].isZero()) {
                continue;
            }

            if (counts[i].signum() < 0) {
                return null;
            }

            CompiledPattern pattern = patterns.get(i);
            selected.add(pattern);
            firings.put(pattern.details(), counts[i]);

            for (var input : inputs(pattern).entrySet()) {
                // Unlimited imports are already supported by DAG replay; this verifier requires finite marking.
                if (inventory.isUnbounded(input.getKey()) || network.emittable().contains(input.getKey())) {
                    return null;
                }

                keys.add(input.getKey());
                demand.merge(input.getKey(), input.getValue().multiply(counts[i]), PlannerAmount::add);
            }

            outputs(pattern).keySet().forEach(keys::add);
        }

        // CompiledNetwork contains queried views, so an unused output need not be indexed.
        // Consumed hidden coproduct feedback still needs the existing per-slot component path.
        // An unchanged input remainder is working stock, not an advertised product that activates firings.
        for (var pattern : selected) {
            if (pattern.outputs().stream().map(output -> output.what()).anyMatch(
                    key -> demand.getOrDefault(key, PlannerAmount.ZERO).signum() > 0
                            && network.producersOf(key).stream().noneMatch(view -> view.details() == pattern.details())
            )) {
                return null;
            }
        }

        if (selected.isEmpty()
                || !orderedActivationsCovered(
                        network,
                        selected,
                        firings,
                        amount,
                        Map.of(),
                        cancellation
                )) {
            return null;
        }

        Map<AEKey, PlannerAmount> initial = new LinkedHashMap<>();

        for (AEKey key : keys) {
            initial.put(key, inventory.amountOf(key));
        }

        PlannerAmount required = PlannerAmount.of(amount).add(inventory.amountOf(network.goal()));
        var component = new CycleComponent(
                0,
                List.copyOf(keys),
                selected,
                List.of(),
                List.of(),
                List.of()
        );
        var witness = new BoundedCycleSolver().verifyFirings(
                new CycleSolveRequest(
                        component,
                        Map.of(network.goal(), required),
                        initial,
                        Set.of(),
                        List.of(),
                        new CycleSolveRequest.PlannerOptions(),
                        Map.of()
                ),
                firings,
                cancellation
        );
        if (witness == null) {
            return null;
        }

        if (witness.status() == CycleSolveStatus.INSUFFICIENT_EXTERNAL_INPUT) {
            prefixRequired = witness.exactSeedShortfall();
            prefixExecuted = verifiedPrefixFirings(witness.executionPlan(), initial, cancellation);
            return null;
        }

        if (witness.status() != CycleSolveStatus.SUCCESS || witness.executionPlan().isEmpty()) {
            return null;
        }

        if (!orderedActivationsCovered(
                network,
                selected,
                firings,
                amount,
                witness.exactRequiredSeed(),
                cancellation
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
        if (ECOPlanMaterialValidator.firstDeficit(
                state,
                network.goal(),
                amount,
                network
        ) != null) {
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
            var net = outputs(pattern);
            inputs(pattern).forEach((key, used) -> net.merge(key, used.multiply(-1), PlannerAmount::add));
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

            var in = inputs(run.pattern());
            var out = outputs(run.pattern());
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
            CompiledNetwork network,
            List<CompiledPattern> selected,
            Map<IPatternDetails, PlannerAmount> firings,
            long amount,
            Map<AEKey, PlannerAmount> stockCredits,
            ECOCancellation cancellation
    ) throws InterruptedException {
        Map<AEKey, PlannerAmount> demand = new LinkedHashMap<>();
        demand.put(network.goal(), PlannerAmount.of(amount));

        for (var pattern : selected) {
            inputs(pattern).forEach(
                    (key, input) -> demand.merge(
                            key,
                            input.multiply(firings.get(pattern.details())),
                            PlannerAmount::add
                    )
            );
        }

        stockCredits.forEach(
                (key, held) -> demand.computeIfPresent(
                        key,
                        (ignored, needed) -> needed.subtract(held).max(PlannerAmount.ZERO)
                )
        );
        Set<AEKey> useful = new LinkedHashSet<>();
        useful.add(network.goal());
        ReferenceSet<IPatternDetails> activated = new ReferenceOpenHashSet<>();
        boolean progress;
        do {
            progress = false;

            for (CompiledPattern pattern : selected) {
                cancellation.checkpoint();
                if (activated.contains(pattern.details())) {
                    continue;
                }

                boolean justified = useful.stream().anyMatch(
                        key -> demand.getOrDefault(key, PlannerAmount.ZERO).signum() > 0
                                && network.producersOf(key).stream()
                                        .anyMatch(view -> view.details() == pattern.details())
                );
                if (justified) {
                    activated.add(pattern.details());
                    inputs(pattern).keySet().forEach(useful::add);
                    progress = true;
                }
            }
        } while (progress);
        if (activated.size() != selected.size()) {
            return false;
        }

        Map<AEKey, PlannerAmount> remaining = new LinkedHashMap<>(demand);

        for (CompiledPattern pattern : selected) {
            cancellation.checkpoint();
            AEKey activationKey = null;
            PlannerAmount allocation = null;

            for (AEKey key : useful) {
                if (network.producersOf(key).stream().noneMatch(view -> view.details() == pattern.details())) {
                    continue;
                }

                PlannerAmount output = outputs(pattern).getOrDefault(key, PlannerAmount.ZERO);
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
        var fastest = producers.getFirst();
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
        return dagProposal(network, inventory, amount, List.of(fastest), new PlannerAmount[] { required },
                "DIRECT_MINIMUM", cancellation);
    }

    private static boolean fixedRecipes(List<CompiledPattern> patterns, ECOCancellation cancellation)
            throws InterruptedException {
        for (var pattern : patterns) {
            cancellation.checkpoint();
            if (!MaterialBalanceProof.fixedPhysicalContract(pattern)) {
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

    /** AE2 may credit every output, but only an advertised producer view may activate physical firings. */
    private static boolean activatedFiringsCovered(
            CompiledNetwork network,
            SolveState state,
            List<CompiledPattern> patterns,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var provenance = state.executionProvenance();

        for (var task : state.patternTimes.entrySet()) {
            cancellation.checkpoint();
            Map<AEKey, PlannerAmount> allocated = new LinkedHashMap<>();

            for (var allocation : provenance.allocations()) {
                cancellation.checkpoint();
                if (allocation.source() instanceof MaterialSource.PatternOutput source
                        && source.pattern() == task.getKey()) {
                    allocated.merge(allocation.material(), allocation.amount(), PlannerAmount::add);
                }
            }

            CompiledPattern physical = patterns.stream().filter(p -> p.details() == task.getKey()).findFirst()
                    .orElseThrow();
            Map<AEKey, PlannerAmount> output = outputs(physical);
            PlannerAmount activations = PlannerAmount.ZERO;

            for (var view : network.producers().entrySet()) {
                if (view.getValue().stream().noneMatch(p -> p.details() == task.getKey())) {
                    continue;
                }

                PlannerAmount supplied = allocated.getOrDefault(view.getKey(), PlannerAmount.ZERO);
                PlannerAmount perFiring = output.getOrDefault(view.getKey(), PlannerAmount.ZERO);
                if (supplied.signum() > 0 && perFiring.signum() > 0) {
                    activations = activations.max(supplied.ceilDiv(perFiring));
                }
            }

            if (task.getValue().compareTo(activations) > 0) {
                return false;
            }
        }

        return true;
    }

    private static Map<AEKey, PlannerAmount> inputs(CompiledPattern pattern) {
        Map<AEKey, PlannerAmount> result = new LinkedHashMap<>();
        pattern.inputs().forEach(input -> result.merge(input.key(), input.amountPerPattern(), PlannerAmount::add));
        return result;
    }

    private static Map<AEKey, PlannerAmount> outputs(CompiledPattern pattern) {
        Map<AEKey, PlannerAmount> result = new LinkedHashMap<>();
        pattern.grossOutputs()
                .forEach(
                        output -> result.merge(
                                output.what(),
                                PlannerAmount.of(output.amount()),
                                PlannerAmount::add
                        )
                );
        return result;
    }

    private static boolean dominates(CompiledNetwork network, CompiledPattern left, CompiledPattern right) {
        Map<AEKey, PlannerAmount> li = inputs(left), ri = inputs(right), lo = outputs(left), ro = outputs(right);

        // More output is not automatically better under AE's advertised activation contract:
        // fewer primary firings may then provide too little of an unadvertised coproduct.
        return left.priority() >= right.priority() && lo.equals(ro)
                && network.producers().values().stream().allMatch(
                        views -> views.stream().noneMatch(view -> view.details() == right.details())
                                || views.stream().anyMatch(view -> view.details() == left.details())
                )
                && li.entrySet().stream()
                        .allMatch(
                                e -> e.getValue().compareTo(
                                        ri.getOrDefault(
                                                e.getKey(),
                                                PlannerAmount.ZERO
                                        )
                                ) <= 0
                        );
    }

    private static SolveState replay(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            List<CompiledPattern> patterns,
            PlannerAmount[] counts,
            ECOCancellation cancellation
    ) throws InterruptedException {
        SolveState state = new SolveState(inventory);
        state.stored.set(network.goal(), PlannerAmount.ZERO);
        boolean[] completed = new boolean[patterns.size()];
        int remaining = 0;

        for (int i = 0; i < counts.length; i++) {
            if (counts[i].signum() < 0) {
                return null;
            }

            completed[i] = counts[i].isZero();
            if (!completed[i]) {
                remaining++;
            }
        }

        while (remaining > 0) {
            boolean progress = false;

            for (int p = 0; p < patterns.size(); p++) {
                cancellation.checkpoint();
                if (completed[p]) {
                    continue;
                }

                CompiledPattern pattern = patterns.get(p);
                boolean ready = true;

                for (var input : inputs(pattern).entrySet()) {
                    PlannerAmount needed = input.getValue().multiply(counts[p]);
                    if (state.stored.isUnbounded(input.getKey())
                            || network.emittable().contains(input.getKey()) && !input.getKey().equals(network.goal())) {
                        continue;
                    }

                    if (state.stored.get(input.getKey()).add(state.craftedAmount(input.getKey()))
                            .compareTo(needed) < 0) {
                        ready = false;
                        break;
                    }
                }

                if (!ready) {
                    continue;
                }

                for (int slot = 0; slot < pattern.inputs().size(); slot++) {
                    var input = pattern.inputs().get(slot);
                    MaterialDemand demand = MaterialDemand.input(
                            pattern.details(),
                            slot,
                            input.key(),
                            input.amountPerPattern().multiply(counts[p])
                    );
                    state.provenance.register(demand);
                    state.demand.merge(demand.key(), demand.amount(), PlannerAmount::add);
                    PlannerAmount stored = state.stored.available(demand.key(), demand.amount());
                    if (stored.signum() > 0) {
                        state.stored.remove(demand.key(), stored);
                        state.used.add(demand.key(), stored);
                        state.provenance.allocate(demand, demand.key(), MaterialSource.Stock.INSTANCE, stored);
                    }

                    PlannerAmount crafted = state.craftedAmount(demand.key()).min(state.provenance.remaining(demand));
                    if (crafted.signum() > 0) {
                        state.consumeCrafted(demand, demand.key(), crafted);
                    }

                    PlannerAmount emitted = state.provenance.remaining(demand);
                    if (emitted.signum() > 0) {
                        if (demand.key().equals(network.goal()) || !network.emittable().contains(demand.key())) {
                            return null;
                        }

                        state.emitted.add(demand.key(), emitted);
                        state.provenance.allocate(demand, demand.key(), MaterialSource.Emitted.INSTANCE, emitted);
                    }
                }

                PlannerAmount times = counts[p];
                outputs(pattern)
                        .forEach(
                                (key, output) -> state.creditCrafted(
                                        key,
                                        pattern.details(),
                                        output.multiply(times)
                                )
                        );
                state.patternTimes.put(pattern.details(), counts[p]);
                completed[p] = true;
                remaining--;
                progress = true;
            }

            // A balance vector needing repeated seed circulation belongs to the existing cycle solver.
            if (!progress) {
                return null;
            }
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
