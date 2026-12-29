package cn.dancingsnow.neoecoae.computation.engine.exec;

import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.InputSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.ProcessSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult.SolverToken;
import com.y271727uy.computatio.api.dispensatio.Plan;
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
import java.util.Set;

/**
 * Immutable, stage-ordered execution plan consumed by {@link ExecutionEngine}.
 *
 * <p>Compiles a verified {@code Computatio} {@link Plan} into uniform-input {@link CompiledTask}s
 * suitable for high-throughput batch dispatch. Consecutive rounds that share the exact same task
 * signatures (such as exponential seed-doubling waves {@code 1->2->4->8...} or multi-step cycles
 * {@code A->B->2A}) are merged into a single reactive stage so fast machines never stall waiting
 * on slow machines while strictly protecting seeds from premature downstream consumption.</p>
 */
public record CompiledExecutionPlan<N, P>(
    N finalTarget,
    long finalAmount,
    List<CompiledTask<N, P>> tasks,
    Map<N, Long> emittedItems,
    Map<N, Long> returnableSeeds
) {
    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    public CompiledExecutionPlan(
        N finalTarget,
        long finalAmount,
        List<CompiledTask<N, P>> tasks,
        Map<N, Long> emittedItems
    ) {
        this(finalTarget, finalAmount, tasks, emittedItems, Map.of());
    }

    public CompiledExecutionPlan {
        Objects.requireNonNull(finalTarget, "finalTarget");
        if (finalAmount < 0L) {
            throw new IllegalArgumentException("finalAmount cannot be negative: " + finalAmount);
        }
        tasks = List.copyOf(tasks);
        emittedItems = Collections.unmodifiableMap(new LinkedHashMap<>(emittedItems));
        returnableSeeds = returnableSeeds == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(returnableSeeds));
    }

    /**
     * A uniform-input crafting task within a stage. Every single execution consumes the exact same
     * {@code unitInputs} per slot and produces the exact same {@code unitOutputs}, allowing direct
     * multi-craft batching without per-craft re-planning.
     */
    public record CompiledTask<N, P>(
        int id,
        int stageOrder,
        P process,
        long totalRuns,
        List<Map<N, Long>> unitInputs,
        Map<N, Long> totalUnitInputs,
        Map<N, Long> unitOutputs,
        boolean selfAmplifying,
        boolean dynamicInputs,
        boolean inCycle,
        Set<N> cycleSeedKeys
    ) {
        public CompiledTask {
            Objects.requireNonNull(process, "process");
            if (totalRuns <= 0L) {
                throw new IllegalArgumentException("totalRuns must be positive: " + totalRuns);
            }
            unitInputs = List.copyOf(unitInputs);
            totalUnitInputs = Collections.unmodifiableMap(new LinkedHashMap<>(totalUnitInputs));
            unitOutputs = Collections.unmodifiableMap(new LinkedHashMap<>(unitOutputs));
            cycleSeedKeys = Collections.unmodifiableSet(new LinkedHashSet<>(cycleSeedKeys));
        }

        public CompiledTask(
            int id,
            int stageOrder,
            P process,
            long totalRuns,
            List<Map<N, Long>> unitInputs,
            Map<N, Long> totalUnitInputs,
            Map<N, Long> unitOutputs,
            boolean selfAmplifying,
            boolean dynamicInputs
        ) {
            this(id, stageOrder, process, totalRuns, unitInputs, totalUnitInputs, unitOutputs,
                selfAmplifying, dynamicInputs, selfAmplifying,
                selfAmplifying ? detectSelfAmplifyingKeys(totalUnitInputs, unitOutputs) : Set.of());
        }

        public long unitInputAmount(N key) {
            return totalUnitInputs.getOrDefault(key, 0L);
        }

        public long unitOutputAmount(N key) {
            return unitOutputs.getOrDefault(key, 0L);
        }
    }

    private record TaskSignature<N, P>(
        P process,
        List<Map<N, Long>> unitInputs,
        Map<N, Long> unitOutputs
    ) {
    }

    /**
     * Compiles a solved {@link PlanResult} into a {@link CompiledExecutionPlan}.
     */
    public static <N, P> CompiledExecutionPlan<N, P> compile(PlanResult<N, P> result) {
        if (result.simulation() || result.rawPlan() == null) {
            throw new IllegalArgumentException("Cannot compile an unsolved or simulation PlanResult");
        }
        long finalAmt = saturateLong(result.plannedAmount());
        Map<N, Long> emitted = new LinkedHashMap<>();
        result.emittedItems().forEach((k, v) -> {
            long amt = saturateLong(v);
            if (amt > 0L) {
                emitted.put(k, amt);
            }
        });

        List<CompiledTask<N, P>> tasks = compileTasks(result.rawPlan());
        Map<N, Long> returnable = new LinkedHashMap<>();
        result.returnableSeeds().forEach((k, v) -> {
            long amt = saturateLong(v);
            if (amt > 0L) {
                returnable.put(k, amt);
            }
        });
        return new CompiledExecutionPlan<>(result.target(), finalAmt, tasks, emitted, returnable);
    }

    /**
     * Extracts stage- and cycle-annotated tasks for UI preview (works for both solved plans and
     * simulated missing-item previews whenever {@code rawPlan} is available).
     */
    public static <N, P> List<CompiledTask<N, P>> extractPreviewTasks(PlanResult<N, P> result) {
        if (result.rawPlan() == null) {
            return List.of();
        }
        return compileTasks(result.rawPlan());
    }

    private static <N, P> List<CompiledTask<N, P>> compileTasks(Plan<N, SolverToken<N, P>> rawPlan) {
        List<Map<TaskSignature<N, P>, Long>> stageBuckets = new ArrayList<>();

        for (Plan.Round<N, SolverToken<N, P>> round : rawPlan.rounds()) {
            long roundTimes = saturateLong(round.times());
            if (roundTimes <= 0L) {
                continue;
            }
            Map<TaskSignature<N, P>, Long> roundTasks = new LinkedHashMap<>();
            for (Plan.Step<N, SolverToken<N, P>> step : round.steps()) {
                if (!(step.process() instanceof SolverToken.RealProcess<N, P>(ProcessSpec<N, P> spec))) {
                    continue;
                }
                long stepTimes = saturateLong(step.times());
                if (stepTimes <= 0L) {
                    continue;
                }
                Map<N, Long> unitOutputs = toLongMap(spec.outputs());
                List<UniformSlice<N>> slices = decomposeStepInputs(spec.inputs(), step.used(), stepTimes);
                for (UniformSlice<N> slice : slices) {
                    long runs = saturatingMul(slice.runs(), roundTimes);
                    if (runs <= 0L) {
                        continue;
                    }
                    TaskSignature<N, P> sig = new TaskSignature<>(spec.key(), slice.unitInputs(), unitOutputs);
                    roundTasks.merge(sig, runs, CompiledExecutionPlan::saturatingAdd);
                }
            }
            if (roundTasks.isEmpty()) {
                continue;
            }
            // Merge consecutive rounds that have the exact same task signature set (doubling / cycle waves)
            // so the executor streams them reactively without stalling fast machines on slow ones.
            if (!stageBuckets.isEmpty() && stageBuckets.getLast().keySet().equals(roundTasks.keySet())) {
                Map<TaskSignature<N, P>, Long> prev = stageBuckets.getLast();
                for (Map.Entry<TaskSignature<N, P>, Long> e : roundTasks.entrySet()) {
                    prev.merge(e.getKey(), e.getValue(), CompiledExecutionPlan::saturatingAdd);
                }
            } else {
                stageBuckets.add(roundTasks);
            }
        }

        List<CompiledTask<N, P>> rawTasks = new ArrayList<>();
        int nextId = 0;
        for (int stage = 0; stage < stageBuckets.size(); stage++) {
            for (Map.Entry<TaskSignature<N, P>, Long> entry : stageBuckets.get(stage).entrySet()) {
                TaskSignature<N, P> sig = entry.getKey();
                Map<N, Long> totalInputs = sumSlotInputs(sig.unitInputs());
                boolean selfAmp = isSelfAmplifying(totalInputs, sig.unitOutputs());
                rawTasks.add(new CompiledTask<>(
                    nextId++,
                    stage,
                    sig.process(),
                    entry.getValue(),
                    sig.unitInputs(),
                    totalInputs,
                    sig.unitOutputs(),
                    selfAmp,
                    false
                ));
            }
        }
        return annotateCycles(rawTasks);
    }

    /**
     * Detects all tasks participating in directed cycles (single-step self-amplifying loops or
     * multi-step cycles like {@code A -> B -> 2A}) and records the exact cyclic seed keys each
     * cyclic task depends on so non-cyclic DAG stages never unnecessarily block each other.
     */
    private static <N, P> List<CompiledTask<N, P>> annotateCycles(List<CompiledTask<N, P>> rawTasks) {
        int count = rawTasks.size();
        if (count == 0) {
            return rawTasks;
        }
        Map<N, List<Integer>> consumersByKey = new HashMap<>();
        for (int i = 0; i < count; i++) {
            for (N inKey : rawTasks.get(i).totalUnitInputs().keySet()) {
                consumersByKey.computeIfAbsent(inKey, k -> new ArrayList<>()).add(i);
            }
        }

        boolean[] inCycle = new boolean[count];
        List<Set<N>> seedKeysByTask = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            seedKeysByTask.add(new LinkedHashSet<>());
        }

        for (int start = 0; start < count; start++) {
            CompiledTask<N, P> startTask = rawTasks.get(start);
            if (startTask.selfAmplifying()) {
                inCycle[start] = true;
                seedKeysByTask.get(start).addAll(
                    detectSelfAmplifyingKeys(startTask.totalUnitInputs(), startTask.unitOutputs())
                );
            }
            // Check whether any output of startTask can reach startTask again via >= 1 step
            // (excluding pure 1:1 non-growing catalyst loops unless part of a multi-task cycle).
            boolean[] visited = new boolean[count];
            ArrayDeque<Integer> q = new ArrayDeque<>();
            for (N outKey : startTask.unitOutputs().keySet()) {
                for (int next : consumersByKey.getOrDefault(outKey, List.of())) {
                    if (next == start) {
                        continue;
                    }
                    if (!visited[next]) {
                        visited[next] = true;
                        q.add(next);
                    }
                }
            }
            boolean reachesSelf = false;
            while (!q.isEmpty() && !reachesSelf) {
                int cur = q.poll();
                for (N outKey : rawTasks.get(cur).unitOutputs().keySet()) {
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
                inCycle[start] = true;
            }
        }

        // For multi-step cycle tasks, any input key produced by another cycle task is a cycle seed key.
        Set<N> cycleProducedKeys = new HashSet<>();
        for (int i = 0; i < count; i++) {
            if (inCycle[i]) {
                cycleProducedKeys.addAll(rawTasks.get(i).unitOutputs().keySet());
            }
        }
        List<CompiledTask<N, P>> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            CompiledTask<N, P> t = rawTasks.get(i);
            if (!inCycle[i]) {
                result.add(t);
                continue;
            }
            Set<N> seeds = seedKeysByTask.get(i);
            for (N inKey : t.totalUnitInputs().keySet()) {
                if (cycleProducedKeys.contains(inKey)) {
                    seeds.add(inKey);
                }
            }
            result.add(new CompiledTask<>(
                t.id(),
                t.stageOrder(),
                t.process(),
                t.totalRuns(),
                t.unitInputs(),
                t.totalUnitInputs(),
                t.unitOutputs(),
                t.selfAmplifying(),
                t.dynamicInputs(),
                true,
                seeds
            ));
        }
        return result;
    }

    private static <N> Set<N> detectSelfAmplifyingKeys(Map<N, Long> totalInputs, Map<N, Long> unitOutputs) {
        Set<N> keys = new LinkedHashSet<>();
        for (Map.Entry<N, Long> out : unitOutputs.entrySet()) {
            long inAmt = totalInputs.getOrDefault(out.getKey(), 0L);
            if (inAmt > 0L && out.getValue() > inAmt) {
                keys.add(out.getKey());
            }
        }
        return keys;
    }

    private record UniformSlice<N>(long runs, List<Map<N, Long>> unitInputs) {}

    /**
     * Decomposes a {@code Plan.Step}'s aggregate per-slot usage maps into the fewest uniform
     * single-execution input templates whose sum exactly equals {@code stepUsed}.
     */
    private static <N> List<UniformSlice<N>> decomposeStepInputs(
        List<InputSpec<N>> specs,
        List<Map<N, BigInteger>> stepUsed,
        long stepTimes
    ) {
        int slotCount = specs.size();
        if (slotCount == 0) {
            return List.of(new UniformSlice<>(stepTimes, List.of()));
        }

        // Fast path: every slot uses a single option across all executions in this step.
        boolean allSingleOption = true;
        for (int s = 0; s < slotCount; s++) {
            if (stepUsed.get(s).size() > 1) {
                allSingleOption = false;
                break;
            }
        }
        if (allSingleOption) {
            List<Map<N, Long>> unitSlots = new ArrayList<>(slotCount);
            for (int s = 0; s < slotCount; s++) {
                long mult = saturateLong(specs.get(s).multiplier());
                Map<N, BigInteger> usedSlot = stepUsed.get(s);
                if (usedSlot.isEmpty()) {
                    unitSlots.add(Map.of());
                } else {
                    N onlyKey = usedSlot.keySet().iterator().next();
                    unitSlots.add(Map.of(onlyKey, mult));
                }
            }
            return List.of(new UniformSlice<>(stepTimes, unitSlots));
        }

        // General path: greedily peel off maximal identical slices while maintaining exact conservation.
        List<LinkedHashMap<N, Long>> remaining = new ArrayList<>(slotCount);
        long[] mults = new long[slotCount];
        for (int s = 0; s < slotCount; s++) {
            mults[s] = saturateLong(specs.get(s).multiplier());
            LinkedHashMap<N, Long> copy = new LinkedHashMap<>();
            stepUsed.get(s).forEach((k, v) -> {
                long amt = saturateLong(v);
                if (amt > 0L) {
                    copy.put(k, amt);
                }
            });
            remaining.add(copy);
        }

        List<UniformSlice<N>> slices = new ArrayList<>();
        long runsLeft = stepTimes;
        while (runsLeft > 0L) {
            List<Map<N, Long>> template = new ArrayList<>(slotCount);
            long batchRuns = runsLeft;

            for (int s = 0; s < slotCount; s++) {
                long need = mults[s];
                LinkedHashMap<N, Long> pool = remaining.get(s);
                // Prefer taking the whole slot from one option when possible for maximal batching.
                N pureOption = null;
                long pureAvail = 0L;
                for (Map.Entry<N, Long> e : pool.entrySet()) {
                    if (e.getValue() >= need) {
                        pureOption = e.getKey();
                        pureAvail = e.getValue();
                        break;
                    }
                }
                if (pureOption != null) {
                    template.add(Map.of(pureOption, need));
                    batchRuns = Math.min(batchRuns, pureAvail / need);
                } else {
                    // Mixed within a single execution: build an exact 1-craft mix across options.
                    batchRuns = 1L;
                    Map<N, Long> mix = new LinkedHashMap<>();
                    long leftNeed = need;
                    for (Map.Entry<N, Long> e : pool.entrySet()) {
                        if (leftNeed <= 0L) {
                            break;
                        }
                        long take = Math.min(leftNeed, e.getValue());
                        if (take > 0L) {
                            mix.put(e.getKey(), take);
                            leftNeed -= take;
                        }
                    }
                    template.add(Collections.unmodifiableMap(mix));
                }
            }

            // Deduct batchRuns * template from remaining pools.
            for (int s = 0; s < slotCount; s++) {
                LinkedHashMap<N, Long> pool = remaining.get(s);
                for (Map.Entry<N, Long> e : template.get(s).entrySet()) {
                    long used = saturatingMul(e.getValue(), batchRuns);
                    long next = pool.getOrDefault(e.getKey(), 0L) - used;
                    if (next <= 0L) {
                        pool.remove(e.getKey());
                    } else {
                        pool.put(e.getKey(), next);
                    }
                }
            }

            slices.add(new UniformSlice<>(batchRuns, template));
            runsLeft -= batchRuns;
        }
        return slices;
    }

    private static <N> Map<N, Long> sumSlotInputs(List<Map<N, Long>> unitInputs) {
        Map<N, Long> totals = new LinkedHashMap<>();
        for (Map<N, Long> slot : unitInputs) {
            for (Map.Entry<N, Long> e : slot.entrySet()) {
                if (e.getValue() > 0L) {
                    totals.merge(e.getKey(), e.getValue(), CompiledExecutionPlan::saturatingAdd);
                }
            }
        }
        return totals;
    }

    private static <N> boolean isSelfAmplifying(Map<N, Long> totalInputs, Map<N, Long> unitOutputs) {
        for (Map.Entry<N, Long> out : unitOutputs.entrySet()) {
            long inAmt = totalInputs.getOrDefault(out.getKey(), 0L);
            if (inAmt > 0L && out.getValue() > inAmt) {
                return true;
            }
        }
        return false;
    }

    private static <N> Map<N, Long> toLongMap(Map<N, BigInteger> map) {
        Map<N, Long> out = new LinkedHashMap<>();
        map.forEach((k, v) -> {
            long amt = saturateLong(v);
            if (amt > 0L) {
                out.put(k, amt);
            }
        });
        return out;
    }

    public static long saturateLong(BigInteger value) {
        if (value.signum() <= 0) {
            return 0L;
        }
        if (value.compareTo(MAX_LONG) >= 0) {
            return Long.MAX_VALUE;
        }
        return value.longValue();
    }

    public static long saturatingAdd(long a, long b) {
        long r = a + b;
        if (((a ^ r) & (b ^ r)) < 0L) {
            return Long.MAX_VALUE;
        }
        return r;
    }

    public static long saturatingMul(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }
}
