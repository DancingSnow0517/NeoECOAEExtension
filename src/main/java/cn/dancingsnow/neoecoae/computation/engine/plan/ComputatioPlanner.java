package cn.dancingsnow.neoecoae.computation.engine.plan;

import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.InputSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.ProcessSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult.SolverToken;
import com.y271727uy.computatio.api.dispensatio.Dispensatio;
import com.y271727uy.computatio.api.dispensatio.Plan;
import com.y271727uy.computatio.api.dispensatio.Solver;
import com.y271727uy.computatio.api.dispensatio.Strategy;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Pure-Java crafting planner backed by {@code Computatio}'s {@link Dispensatio} hypergraph solver.
 *
 * <p>Key capabilities:
 * <ul>
 *   <li>Arbitrary-precision {@link BigInteger} internal accounting with zero mid-plan overflow.</li>
 *   <li>Exact O(rounds * steps) closed-form high-water deficit extraction for catalysts and
 *       exponential seed-doubling cycles.</li>
 *   <li>Automatic seed preservation ({@code keepSeed}): attempts to retain at least 1 unit of any
 *       self-amplifying seed already in stock, falling back cleanly to consuming the seed if
 *       secondary ingredients are insufficient.</li>
 *   <li>{@code CRAFT_LESS} maximum-feasible binary search reusing {@link Dispensatio.Builder}
 *       process sharing.</li>
 *   <li>Bounded wall-clock budgets and {@link Thread#isInterrupted()} cooperative cancellation.</li>
 * </ul>
 */
public final class ComputatioPlanner {
    private static final long EMIT_COST = 1L;
    private static final int MAX_CRAFT_LESS_PROBES = 48;

    private ComputatioPlanner() {
    }

    public static <N, P> PlanResult<N, P> plan(
        PlanGraph<N, P> graph,
        N target,
        BigInteger requestedAmount,
        PlannerOptions options
    ) {
        Objects.requireNonNull(graph, "graph");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(requestedAmount, "requestedAmount");
        Objects.requireNonNull(options, "options");
        if (requestedAmount.signum() <= 0) {
            throw new IllegalArgumentException("requestedAmount must be positive: " + requestedAmount);
        }

        long startNanos = System.nanoTime();
        long deadlineNanos = options.maxTimeMillis() > 0L
            ? startNanos + options.maxTimeMillis() * 1_000_000L
            : Long.MAX_VALUE;

        List<ProcessSpec<N, P>> activeProcesses = options.cyclePlanning()
            ? graph.processes()
            : pruneCycles(graph.processes(), target);

        Map<N, BigInteger> activeLoanableSeeds = activeLoanableSeeds(graph, target, options);
        Dispensatio.Builder<N, SolverToken<N, P>> builder = buildBaseModel(graph, activeProcesses, activeLoanableSeeds);
        BigInteger targetStock = graph.stock().getOrDefault(target, BigInteger.ZERO);

        Set<N> preserveSeeds = options.cyclePlanning() && options.keepSeed()
            ? detectPreservableSeeds(graph.stock(), activeProcesses, target)
            : Set.of();

        // First attempt: full requested amount (with seed preservation when applicable)
        SolveOutcome<N, P> full = solveForAmount(
            builder, target, targetStock, requestedAmount, preserveSeeds, activeLoanableSeeds, options, deadlineNanos
        );
        if (full.plan() != null) {
            return buildSolvedResult(graph, target, requestedAmount, requestedAmount, full.plan());
        }

        if (options.craftLess() && requestedAmount.compareTo(BigInteger.ONE) > 0 && !isCancelled(deadlineNanos)) {
            PlanResult<N, P> partial = searchMaxFeasible(
                graph, builder, target, targetStock, requestedAmount, preserveSeeds, activeLoanableSeeds, options, deadlineNanos
            );
            if (partial != null) {
                return partial;
            }
        }

        Map<N, BigInteger> missing = full.missing();
        if (missing.isEmpty()) {
            missing = Map.of(target, requestedAmount);
        }
        PlanResult.Status status = full.status() == Solver.Status.UNDECIDED
            ? PlanResult.Status.UNDECIDED
            : PlanResult.Status.MISSING_ITEMS;

        // Build a complete simulated plan using the shortage addition so AE2's confirmation screen
        // shows available/used stock, intermediate crafts ("To Craft"), exact missing counts, and
        // accurate byte usage rather than only bare missing ingredients.
        if (!isCancelled(deadlineNanos)) {
            Map<N, BigInteger> missingCycleSeeds = options.cyclePlanning()
                ? detectMissingCycleSeeds(graph.stock(), activeLoanableSeeds, activeProcesses)
                : Map.of();
            if (!missingCycleSeeds.isEmpty()) {
                PlanResult<N, P> seededSimulated = buildSeededMissingResult(
                    graph,
                    activeProcesses,
                    target,
                    targetStock,
                    requestedAmount,
                    missingCycleSeeds,
                    activeLoanableSeeds,
                    status,
                    options,
                    deadlineNanos
                );
                if (seededSimulated != null) {
                    return seededSimulated;
                }
            }
            if (!full.missing().isEmpty()) {
                PlanResult<N, P> simulated = buildSimulatedMissingResult(
                    graph,
                    buildBaseModel(graph, activeProcesses, activeLoanableSeeds),
                    target,
                    targetStock,
                    requestedAmount,
                    full.missing(),
                    activeLoanableSeeds,
                    status,
                    options,
                    deadlineNanos
                );
                if (simulated != null) {
                    return simulated;
                }
            }
        }

        return new PlanResult<>(
            status,
            target,
            requestedAmount,
            BigInteger.ZERO,
            true,
            graph.multiplePaths(),
            Map.of(),
            Map.of(),
            Collections.unmodifiableMap(missing),
            Map.of(),
            null
        );
    }

    /**
     * When a cycle-enabled plan fails and one or more cyclic processes lack their startup seed,
     * the base solver cannot traverse through the zero-seed cycle and reports the downstream target
     * itself as missing. Probing with minimal virtual startup seeds lets the solver expand the
     * cycle and pinpoint the exact missing seed(s) plus any secondary ingredient shortages, while
     * filtering out unrelated cycles whose virtual seeds are never touched by the solved plan.
     */
    private static <N, P> @Nullable PlanResult<N, P> buildSeededMissingResult(
        PlanGraph<N, P> graph,
        List<ProcessSpec<N, P>> activeProcesses,
        N target,
        BigInteger targetStock,
        BigInteger requestedAmount,
        Map<N, BigInteger> missingCycleSeeds,
        Map<N, BigInteger> loanableSeeds,
        PlanResult.Status status,
        PlannerOptions options,
        long deadlineNanos
    ) {
        Dispensatio.Builder<N, SolverToken<N, P>> probeBuilder =
            buildBaseModel(graph, activeProcesses, loanableSeeds);
        for (Map.Entry<N, BigInteger> seed : missingCycleSeeds.entrySet()) {
            BigInteger base = graph.stock().getOrDefault(seed.getKey(), BigInteger.ZERO)
                .add(loanableSeeds.getOrDefault(seed.getKey(), BigInteger.ZERO));
            probeBuilder.stock(seed.getKey(), base.add(seed.getValue()));
        }

        // Probe once with virtual startup seeds. Keep target demand relative to ORIGINAL stock
        // so that if target itself is a seeded cycle key, requesting N items still expands the cycle.
        SolveOutcome<N, P> probe = solveForAmount(
            probeBuilder,
            target,
            targetStock,
            requestedAmount,
            Set.of(),
            loanableSeeds,
            options,
            deadlineNanos
        );
        if (probe.plan() != null) {
            return finalizeSimulatedMissingPlan(
                graph, target, requestedAmount, probe.plan(), missingCycleSeeds, loanableSeeds, status
            );
        }

        if (probe.missing().isEmpty() || isCancelled(deadlineNanos)) {
            return null;
        }
        // If even with virtual seeds the target itself is still unexpandable, fall back cleanly.
        if (probe.missing().size() == 1 && probe.missing().containsKey(target) && !missingCycleSeeds.containsKey(target)) {
            return null;
        }

        Map<N, BigInteger> combinedShortage = new LinkedHashMap<>(missingCycleSeeds);
        probe.missing().forEach((k, v) -> {
            if (v != null && v.signum() > 0) {
                combinedShortage.merge(k, v, BigInteger::add);
            }
        });
        return buildSimulatedMissingResult(
            graph,
            buildBaseModel(graph, activeProcesses, loanableSeeds),
            target,
            targetStock,
            requestedAmount,
            combinedShortage,
            loanableSeeds,
            status,
            options,
            deadlineNanos
        );
    }

    private static <N, P> @Nullable PlanResult<N, P> buildSimulatedMissingResult(
        PlanGraph<N, P> graph,
        Dispensatio.Builder<N, SolverToken<N, P>> builder,
        N target,
        BigInteger targetStock,
        BigInteger requestedAmount,
        Map<N, BigInteger> shortage,
        Map<N, BigInteger> loanableSeeds,
        PlanResult.Status status,
        PlannerOptions options,
        long deadlineNanos
    ) {
        for (Map.Entry<N, BigInteger> entry : shortage.entrySet()) {
            BigInteger base = graph.stock().getOrDefault(entry.getKey(), BigInteger.ZERO)
                .add(loanableSeeds.getOrDefault(entry.getKey(), BigInteger.ZERO));
            builder.stock(entry.getKey(), base.add(entry.getValue()));
        }
        // Keep target demand relative to the ORIGINAL stock + requestedAmount when target itself is in shortage.
        SolveOutcome<N, P> simOutcome = solveForAmount(
            builder,
            target,
            targetStock,
            requestedAmount,
            Set.of(),
            loanableSeeds,
            options,
            deadlineNanos
        );
        if (simOutcome.plan() == null) {
            return null;
        }
        return finalizeSimulatedMissingPlan(
            graph, target, requestedAmount, simOutcome.plan(), shortage, loanableSeeds, status
        );
    }

    private static <N, P> PlanResult<N, P> finalizeSimulatedMissingPlan(
        PlanGraph<N, P> graph,
        N target,
        BigInteger requestedAmount,
        Plan<N, SolverToken<N, P>> simPlan,
        Map<N, BigInteger> fallbackShortage,
        Map<N, BigInteger> loanableSeeds,
        PlanResult.Status status
    ) {
        PlanResult<N, P> solvedSim = buildSolvedResult(
            graph, target, requestedAmount, requestedAmount, simPlan
        );

        Map<N, BigInteger> usedItems = new LinkedHashMap<>();
        Map<N, BigInteger> missingItems = new LinkedHashMap<>();
        for (Map.Entry<N, BigInteger> entry : solvedSim.requiredInitialStock().entrySet()) {
            N key = entry.getKey();
            BigInteger needed = entry.getValue();
            BigInteger returnable = solvedSim.returnableSeeds().getOrDefault(key, BigInteger.ZERO);
            BigInteger loanable = loanableSeeds.getOrDefault(key, BigInteger.ZERO).min(returnable);
            BigInteger have = graph.stock().getOrDefault(key, BigInteger.ZERO).add(loanable);
            BigInteger used = needed.min(have);
            BigInteger miss = needed.subtract(used);
            if (used.signum() > 0) {
                usedItems.put(key, used);
            }
            if (miss.signum() > 0) {
                missingItems.put(key, miss);
            }
        }
        if (missingItems.isEmpty()) {
            missingItems.putAll(fallbackShortage);
        }

        return new PlanResult<>(
            status,
            target,
            requestedAmount,
            BigInteger.ZERO,
            true,
            graph.multiplePaths(),
            Collections.unmodifiableMap(usedItems),
            solvedSim.emittedItems(),
            Collections.unmodifiableMap(missingItems),
            solvedSim.processCounts(),
            simPlan,
            solvedSim.returnableSeeds()
        );
    }

    /**
     * Detects cyclic startup seeds whose current available stock (network + loanable) is below the
     * minimum input required to run their cycle even once (both 1-step self-amplifying loops like
     * {@code template -> 2 template} and multi-step cycles like {@code A -> B -> 2A}).
     */
    private static <N, P> Map<N, BigInteger> detectMissingCycleSeeds(
        Map<N, BigInteger> stock,
        Map<N, BigInteger> loanableSeeds,
        List<ProcessSpec<N, P>> processes
    ) {
        Map<N, BigInteger> missingSeeds = new LinkedHashMap<>();

        // 1. Single-step self-amplifying processes: output(k) > input(k) > 0
        for (ProcessSpec<N, P> spec : processes) {
            Map<N, BigInteger> singleInputs = new HashMap<>();
            for (InputSpec<N> input : spec.inputs()) {
                if (input.options().size() == 1) {
                    singleInputs.merge(input.options().getFirst(), input.multiplier(), BigInteger::add);
                }
            }
            for (Map.Entry<N, BigInteger> out : spec.outputs().entrySet()) {
                N key = out.getKey();
                BigInteger inAmt = singleInputs.get(key);
                if (inAmt != null && inAmt.signum() > 0 && out.getValue().compareTo(inAmt) > 0) {
                    BigInteger have = stock.getOrDefault(key, BigInteger.ZERO)
                        .add(loanableSeeds.getOrDefault(key, BigInteger.ZERO));
                    if (have.compareTo(inAmt) < 0) {
                        missingSeeds.merge(key, inAmt.subtract(have), BigInteger::max);
                    }
                }
            }
        }

        // 2. Multi-step directed cycles where every node in the cycle has zero stock: pick the
        //    minimal single-input key on a cyclic process so the solver can break into the loop.
        if (processes.size() >= 2) {
            Map<N, List<Integer>> consumersByKey = new HashMap<>();
            for (int i = 0; i < processes.size(); i++) {
                for (InputSpec<N> in : processes.get(i).inputs()) {
                    for (N opt : in.options()) {
                        consumersByKey.computeIfAbsent(opt, k -> new ArrayList<>()).add(i);
                    }
                }
            }
            for (int start = 0; start < processes.size(); start++) {
                ProcessSpec<N, P> startSpec = processes.get(start);
                boolean[] visited = new boolean[processes.size()];
                ArrayDeque<Integer> q = new ArrayDeque<>();
                for (N outKey : startSpec.outputs().keySet()) {
                    for (int next : consumersByKey.getOrDefault(outKey, List.of())) {
                        if (next != start && !visited[next]) {
                            visited[next] = true;
                            q.add(next);
                        }
                    }
                }
                boolean reachesSelf = false;
                while (!q.isEmpty() && !reachesSelf) {
                    int cur = q.poll();
                    for (N outKey : processes.get(cur).outputs().keySet()) {
                        for (int next : consumersByKey.getOrDefault(outKey, List.of())) {
                            if (next == start) {
                                reachesSelf = true;
                                break;
                            }
                            if (!visited[next]) {
                                visited[next] = true;
                                q.add(next);
                            }
                        }
                        if (reachesSelf) {
                            break;
                        }
                    }
                }
                if (reachesSelf) {
                    for (InputSpec<N> in : startSpec.inputs()) {
                        if (in.options().size() == 1) {
                            N key = in.options().getFirst();
                            if (startSpec.outputs().containsKey(key)) {
                                continue;
                            }
                            // Only seed keys that are also produced by another process in this graph
                            boolean producedInGraph = false;
                            for (int j = 0; j < processes.size(); j++) {
                                if (j != start && processes.get(j).outputs().containsKey(key)) {
                                    producedInGraph = true;
                                    break;
                                }
                            }
                            if (!producedInGraph) {
                                continue;
                            }
                            BigInteger have = stock.getOrDefault(key, BigInteger.ZERO)
                                .add(loanableSeeds.getOrDefault(key, BigInteger.ZERO));
                            if (have.compareTo(in.multiplier()) < 0) {
                                missingSeeds.merge(key, in.multiplier().subtract(have), BigInteger::max);
                            }
                        }
                    }
                }
            }
        }

        return missingSeeds;
    }

    private static <N, P> @Nullable PlanResult<N, P> searchMaxFeasible(
        PlanGraph<N, P> graph,
        Dispensatio.Builder<N, SolverToken<N, P>> builder,
        N target,
        BigInteger targetStock,
        BigInteger requestedAmount,
        Set<N> preserveSeeds,
        Map<N, BigInteger> loanableSeeds,
        PlannerOptions options,
        long deadlineNanos
    ) {
        // Quick check for amount == 1 so impossible requests terminate immediately.
        SolveOutcome<N, P> one = solveForAmount(
            builder, target, targetStock, BigInteger.ONE, preserveSeeds, loanableSeeds, options, deadlineNanos
        );
        if (one.plan() == null) {
            return null;
        }

        BigInteger bestAmount = BigInteger.ONE;
        Plan<N, SolverToken<N, P>> bestPlan = one.plan();
        BigInteger lo = BigInteger.TWO;
        BigInteger hi = requestedAmount.subtract(BigInteger.ONE);

        int probes = 0;
        while (lo.compareTo(hi) <= 0 && probes < MAX_CRAFT_LESS_PROBES && !isCancelled(deadlineNanos)) {
            probes++;
            BigInteger mid = lo.add(hi).shiftRight(1);
            SolveOutcome<N, P> attempt = solveForAmount(
                builder, target, targetStock, mid, preserveSeeds, loanableSeeds, options, deadlineNanos
            );
            if (attempt.plan() != null) {
                bestAmount = mid;
                bestPlan = attempt.plan();
                lo = mid.add(BigInteger.ONE);
            } else {
                hi = mid.subtract(BigInteger.ONE);
            }
        }
        return buildSolvedResult(graph, target, requestedAmount, bestAmount, bestPlan);
    }

    private static <N, P> SolveOutcome<N, P> solveForAmount(
        Dispensatio.Builder<N, SolverToken<N, P>> builder,
        N target,
        BigInteger targetStock,
        BigInteger amount,
        Set<N> preserveSeeds,
        Map<N, BigInteger> loanableSeeds,
        PlannerOptions options,
        long deadlineNanos
    ) {
        BigInteger targetDemand = targetStock.add(amount);

        // Mandatory ending demand for every borrowed seed: borrowed seeds can NEVER be net-consumed
        // by the plan (every borrowed unit must remain as ending surplus to return).
        for (Map.Entry<N, BigInteger> loan : loanableSeeds.entrySet()) {
            builder.demand(loan.getKey(), loan.getValue());
        }

        if (!preserveSeeds.isEmpty()) {
            builder.demand(target, targetDemand);
            for (N seed : preserveSeeds) {
                BigInteger mandatory = loanableSeeds.getOrDefault(seed, BigInteger.ZERO);
                builder.demand(seed, mandatory.add(BigInteger.ONE));
            }
            SolveOutcome<N, P> kept = runSolver(builder.build(), options, deadlineNanos, false);
            for (N seed : preserveSeeds) {
                BigInteger mandatory = loanableSeeds.getOrDefault(seed, BigInteger.ZERO);
                builder.demand(seed, mandatory);
            }
            if (kept.plan() != null) {
                return kept;
            }
            if (isCancelled(deadlineNanos)) {
                return kept;
            }
        }

        builder.demand(target, targetDemand);
        return runSolver(builder.build(), options, deadlineNanos, true);
    }

    private static <N, P> SolveOutcome<N, P> runSolver(
        Dispensatio<N, SolverToken<N, P>> problem,
        PlannerOptions options,
        long deadlineNanos,
        boolean computeShortageOnFailure
    ) {
        Solver<N, SolverToken<N, P>> solver = problem.solver(Strategy.CHEAP, options.toLimits());
        long improveDeadlineNanos = Long.MAX_VALUE;
        boolean sawPlan = false;

        while (!isCancelled(deadlineNanos)) {
            boolean running = solver.step();
            if (!sawPlan && solver.hasPlan()) {
                sawPlan = true;
                if (options.maxImprovementMillis() == 0L) {
                    break;
                }
                if (options.maxImprovementMillis() > 0L) {
                    improveDeadlineNanos = Math.min(
                        deadlineNanos,
                        System.nanoTime() + options.maxImprovementMillis() * 1_000_000L
                    );
                }
            }
            if (!running) {
                break;
            }
            if (sawPlan && System.nanoTime() >= improveDeadlineNanos) {
                break;
            }
        }

        if (solver.hasPlan()) {
            return new SolveOutcome<>(Solver.Status.SOLVED, solver.plan(), Map.of());
        }

        Solver.Status status = solver.status();
        Map<N, BigInteger> missing = Map.of();
        if (computeShortageOnFailure && !isCancelled(deadlineNanos)) {
            Optional<Map<N, BigInteger>> shortage = solver.shortage();
            if (shortage.isPresent() && !shortage.get().isEmpty()) {
                missing = new LinkedHashMap<>(shortage.get());
            }
        }
        return new SolveOutcome<>(status, null, missing);
    }

    private static <N, P> Map<N, BigInteger> activeLoanableSeeds(
        PlanGraph<N, P> graph,
        N target,
        PlannerOptions options
    ) {
        if (!options.cyclePlanning() || graph.loanableSeeds().isEmpty()) {
            return Map.of();
        }
        Map<N, BigInteger> active = new LinkedHashMap<>();
        for (Map.Entry<N, BigInteger> entry : graph.loanableSeeds().entrySet()) {
            N key = entry.getKey();
            BigInteger amt = entry.getValue();
            if (key != null && !key.equals(target) && amt != null && amt.signum() > 0) {
                active.put(key, amt);
            }
        }
        return active.isEmpty() ? Map.of() : Collections.unmodifiableMap(active);
    }

    private static <N, P> Dispensatio.Builder<N, SolverToken<N, P>> buildBaseModel(
        PlanGraph<N, P> graph,
        List<ProcessSpec<N, P>> processes,
        Map<N, BigInteger> loanableSeeds
    ) {
        Dispensatio.Builder<N, SolverToken<N, P>> builder = Dispensatio.problem();
        Set<N> stockKeys = new LinkedHashSet<>(graph.stock().keySet());
        stockKeys.addAll(loanableSeeds.keySet());
        for (N key : stockKeys) {
            BigInteger total = graph.stock().getOrDefault(key, BigInteger.ZERO)
                .add(loanableSeeds.getOrDefault(key, BigInteger.ZERO));
            if (total.signum() > 0) {
                builder.stock(key, total);
            }
        }
        for (ProcessSpec<N, P> spec : processes) {
            if (spec.outputs().isEmpty()) {
                continue;
            }
            Dispensatio.Process<N, SolverToken<N, P>> proc = builder.process(
                new SolverToken.RealProcess<>(spec),
                spec.cost()
            ).priority(spec.priority());
            for (InputSpec<N> input : spec.inputs()) {
                proc.input(input.multiplier(), input.options());
            }
            for (Map.Entry<N, BigInteger> out : spec.outputs().entrySet()) {
                if (out.getValue().signum() > 0) {
                    proc.output(out.getKey(), out.getValue());
                }
            }
            proc.add();
        }
        for (N emitKey : graph.emittable()) {
            builder.process(new SolverToken.EmitSupply<>(emitKey), EMIT_COST)
                .output(emitKey, BigInteger.ONE)
                .add();
        }
        return builder;
    }

    /**
     * Identifies in-stock nodes (excluding {@code target}) that act as self-amplifying seeds
     * (participating in a net-positive growth process and consumed elsewhere) so the planner can
     * retain at least 1 copy at the end of the job.
     */
    private static <N, P> Set<N> detectPreservableSeeds(
        Map<N, BigInteger> stock,
        List<ProcessSpec<N, P>> processes,
        N target
    ) {
        Set<N> growingNodes = new LinkedHashSet<>();
        Set<N> consumedNodes = new HashSet<>();

        for (ProcessSpec<N, P> spec : processes) {
            Map<N, BigInteger> minInputPerNode = new HashMap<>();
            for (InputSpec<N> input : spec.inputs()) {
                for (N opt : input.options()) {
                    consumedNodes.add(opt);
                }
                if (input.options().size() == 1) {
                    N single = input.options().getFirst();
                    minInputPerNode.merge(single, input.multiplier(), BigInteger::add);
                }
            }
            for (Map.Entry<N, BigInteger> out : spec.outputs().entrySet()) {
                N key = out.getKey();
                BigInteger inAmt = minInputPerNode.get(key);
                if (inAmt != null && out.getValue().compareTo(inAmt) > 0) {
                    growingNodes.add(key);
                }
            }
        }

        if (growingNodes.isEmpty()) {
            return Set.of();
        }

        Set<N> seeds = new LinkedHashSet<>();
        for (N node : growingNodes) {
            if (!node.equals(target)
                && consumedNodes.contains(node)
                && stock.getOrDefault(node, BigInteger.ZERO).signum() > 0) {
                seeds.add(node);
            }
        }
        return seeds;
    }

    /**
     * When {@code cyclePlanning} is disabled, breaks cycles deterministically via BFS distance
     * from {@code target} by dropping self-looping or back-edge processes.
     */
    private static <N, P> List<ProcessSpec<N, P>> pruneCycles(
        List<ProcessSpec<N, P>> processes,
        N target
    ) {
        Map<N, List<ProcessSpec<N, P>>> byOutput = new HashMap<>();
        for (ProcessSpec<N, P> spec : processes) {
            for (N out : spec.outputs().keySet()) {
                byOutput.computeIfAbsent(out, k -> new ArrayList<>()).add(spec);
            }
        }

        Map<N, Integer> depth = new HashMap<>();
        ArrayDeque<N> queue = new ArrayDeque<>();
        depth.put(target, 0);
        queue.add(target);

        while (!queue.isEmpty()) {
            N cur = queue.poll();
            int nextDepth = depth.get(cur) + 1;
            for (ProcessSpec<N, P> producer : byOutput.getOrDefault(cur, List.of())) {
                for (InputSpec<N> input : producer.inputs()) {
                    for (N opt : input.options()) {
                        if (depth.putIfAbsent(opt, nextDepth) == null) {
                            queue.add(opt);
                        }
                    }
                }
            }
        }

        List<ProcessSpec<N, P>> acyclic = new ArrayList<>(processes.size());
        for (ProcessSpec<N, P> spec : processes) {
            if (isSelfLoopOrBackEdge(spec, depth)) {
                continue;
            }
            acyclic.add(spec);
        }
        return acyclic;
    }

    private static <N, P> boolean isSelfLoopOrBackEdge(ProcessSpec<N, P> spec, Map<N, Integer> depth) {
        int minOutDepth = Integer.MAX_VALUE;
        for (N out : spec.outputs().keySet()) {
            Integer d = depth.get(out);
            if (d != null && d < minOutDepth) {
                minOutDepth = d;
            }
        }
        if (minOutDepth == Integer.MAX_VALUE) {
            return true;
        }
        for (InputSpec<N> input : spec.inputs()) {
            boolean allBackEdge = true;
            for (N opt : input.options()) {
                if (spec.outputs().containsKey(opt)) {
                    continue;
                }
                Integer inDepth = depth.get(opt);
                if (inDepth == null || inDepth > minOutDepth) {
                    allBackEdge = false;
                    break;
                }
            }
            if (allBackEdge) {
                return true;
            }
        }
        return false;
    }

    /**
     * Converts a verified {@link Plan} into a {@link PlanResult}, computing the exact minimum
     * initial stock to extract from ME storage in O(rounds * steps) closed form without unrolling
     * arbitrarily large {@code round.times()}.
     */
    private static <N, P> PlanResult<N, P> buildSolvedResult(
        PlanGraph<N, P> graph,
        N target,
        BigInteger requestedAmount,
        BigInteger plannedAmount,
        Plan<N, SolverToken<N, P>> plan
    ) {
        Map<N, BigInteger> balance = new HashMap<>();
        Map<N, BigInteger> minBalance = new HashMap<>();
        Map<N, BigInteger> emittedItems = new LinkedHashMap<>();
        Map<P, BigInteger> processCounts = new LinkedHashMap<>();

        for (Plan.Round<N, SolverToken<N, P>> round : plan.rounds()) {
            BigInteger roundTimes = round.times();
            if (roundTimes.signum() <= 0) {
                continue;
            }

            // Compute exact 1-lap delta and deepest intra-lap dip starting from 0.
            Map<N, BigInteger> lapBal = new HashMap<>();
            Map<N, BigInteger> lapMinDrop = new HashMap<>();

            for (Plan.Step<N, SolverToken<N, P>> step : round.steps()) {
                BigInteger stepTimes = step.times();
                if (stepTimes.signum() <= 0) {
                    continue;
                }
                BigInteger totalRuns = stepTimes.multiply(roundTimes);
                SolverToken<N, P> token = step.process();

                if (token instanceof SolverToken.EmitSupply<N, P>(N emitKey)) {
                    emittedItems.merge(emitKey, totalRuns, BigInteger::add);
                    lapBal.merge(emitKey, stepTimes, BigInteger::add);
                    continue;
                }

                SolverToken.RealProcess<N, P> real = (SolverToken.RealProcess<N, P>) token;
                processCounts.merge(real.spec().key(), totalRuns, BigInteger::add);

                // Inputs are consumed BEFORE outputs arrive in each step.
                for (Map<N, BigInteger> slotUsed : step.used()) {
                    for (Map.Entry<N, BigInteger> u : slotUsed.entrySet()) {
                        BigInteger amt = u.getValue();
                        if (amt.signum() <= 0) {
                            continue;
                        }
                        N key = u.getKey();
                        BigInteger next = lapBal.getOrDefault(key, BigInteger.ZERO).subtract(amt);
                        lapBal.put(key, next);
                        BigInteger prevMin = lapMinDrop.getOrDefault(key, BigInteger.ZERO);
                        if (next.compareTo(prevMin) < 0) {
                            lapMinDrop.put(key, next);
                        }
                    }
                }

                for (Map.Entry<N, BigInteger> out : real.spec().outputs().entrySet()) {
                    BigInteger amt = out.getValue().multiply(stepTimes);
                    if (amt.signum() <= 0) {
                        continue;
                    }
                    lapBal.merge(out.getKey(), amt, BigInteger::add);
                }
            }

            // Apply T identical laps in O(1):
            // - If lapDelta >= 0, deepest dip occurs in lap 1: drop = lapMinDrop
            // - If lapDelta <  0, deepest dip occurs in lap T: drop = (T - 1) * lapDelta + lapMinDrop
            BigInteger tMinusOne = roundTimes.subtract(BigInteger.ONE);
            Set<N> touched = new HashSet<>(lapBal.keySet());
            touched.addAll(lapMinDrop.keySet());

            for (N key : touched) {
                BigInteger curBal = balance.getOrDefault(key, BigInteger.ZERO);
                BigInteger delta = lapBal.getOrDefault(key, BigInteger.ZERO);
                BigInteger dip = lapMinDrop.getOrDefault(key, BigInteger.ZERO);

                BigInteger roundDrop = delta.signum() >= 0
                    ? dip
                    : delta.multiply(tMinusOne).add(dip);
                BigInteger lowest = curBal.add(roundDrop);
                BigInteger prevMin = minBalance.getOrDefault(key, BigInteger.ZERO);
                if (lowest.compareTo(prevMin) < 0) {
                    minBalance.put(key, lowest);
                }

                balance.put(key, curBal.add(delta.multiply(roundTimes)));
            }
        }

        Map<N, BigInteger> requiredInitialStock = new LinkedHashMap<>();
        for (Map.Entry<N, BigInteger> entry : minBalance.entrySet()) {
            if (entry.getValue().signum() < 0) {
                requiredInitialStock.put(entry.getKey(), entry.getValue().negate());
            }
        }

        // Ensure final target delivery is covered even if part of target was supplied directly.
        BigInteger producedTarget = balance.getOrDefault(target, BigInteger.ZERO)
            .add(requiredInitialStock.getOrDefault(target, BigInteger.ZERO));
        if (producedTarget.compareTo(plannedAmount) < 0) {
            BigInteger extra = plannedAmount.subtract(producedTarget);
            requiredInitialStock.merge(target, extra, BigInteger::add);
        }

        // Exact returnable seed/catalyst quota: any non-target key extracted as initial stock
        // whose net ending surplus (initial + produced - consumed) remains positive is guaranteed
        // to be returned by this job (e.g. preserved doubling seeds and 1:1 reusable catalysts).
        Map<N, BigInteger> returnableSeeds = new LinkedHashMap<>();
        for (Map.Entry<N, BigInteger> entry : requiredInitialStock.entrySet()) {
            N key = entry.getKey();
            if (key.equals(target)) {
                continue;
            }
            BigInteger initial = entry.getValue();
            BigInteger endingSurplus = initial.add(balance.getOrDefault(key, BigInteger.ZERO));
            BigInteger returnable = initial.min(endingSurplus);
            if (returnable.signum() > 0) {
                returnableSeeds.put(key, returnable);
            }
        }

        return new PlanResult<>(
            PlanResult.Status.SOLVED,
            target,
            requestedAmount,
            plannedAmount,
            false,
            graph.multiplePaths(),
            Collections.unmodifiableMap(requiredInitialStock),
            Collections.unmodifiableMap(emittedItems),
            Map.of(),
            Collections.unmodifiableMap(processCounts),
            plan,
            Collections.unmodifiableMap(returnableSeeds)
        );
    }

    private static boolean isCancelled(long deadlineNanos) {
        return Thread.currentThread().isInterrupted() || System.nanoTime() >= deadlineNanos;
    }

    private record SolveOutcome<N, P>(
        Solver.Status status,
        @Nullable Plan<N, SolverToken<N, P>> plan,
        Map<N, BigInteger> missing
    ) {
    }
}
