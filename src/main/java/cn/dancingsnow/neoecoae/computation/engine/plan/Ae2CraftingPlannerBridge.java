package cn.dancingsnow.neoecoae.computation.engine.plan;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.InputSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.ProcessSpec;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Bridges AE2's {@link IGrid} / {@link ICraftingService} into immutable pure-Java
 * {@link PlanGraph} snapshots (captured safely on the server thread) and converts solved
 * {@link PlanResult}s into AE2-compatible {@link EcoCraftingPlan}s on background threads.
 */
public final class Ae2CraftingPlannerBridge {
    private static final long BASE_PROCESS_COST = 100L;
    private static final int MAX_BFS_NODES = 16_384;
    private static final int MAX_BFS_PATTERNS = 16_384;

    private Ae2CraftingPlannerBridge() {
    }

    public record PlanningSnapshot(
        PlanGraph<AEKey, IPatternDetails> graph,
        AEKey target,
        long requestedAmount,
        PlannerOptions options
    ) {
    }

    /**
     * Captures a thread-safe, immutable reachable subgraph and verified extractable stock snapshot
     * from {@code grid}. MUST be called on the server thread before dispatching to {@code CRAFTING_POOL}.
     */
    public static PlanningSnapshot captureSnapshot(
        Level level,
        IGrid grid,
        ICraftingSimulationRequester simRequester,
        AEKey target,
        long amount,
        CalculationStrategy strategy,
        boolean allowSubstitutions,
        boolean cyclePlanning
    ) {
        ICraftingService craftingService = grid.getCraftingService();
        MEStorage storage = grid.getStorageService().getInventory();
        KeyCounter availableStacks = storage.getAvailableStacks();
        IActionSource actionSource = simRequester.getActionSource();

        PlannerOptions options = PlannerOptions.defaults(
            allowSubstitutions,
            cyclePlanning,
            strategy == CalculationStrategy.CRAFT_LESS
        );

        Set<AEKey> visitedNodes = new LinkedHashSet<>();
        Set<IPatternDetails> visitedPatterns = new HashSet<>();
        Set<AEKey> emittable = new LinkedHashSet<>();
        List<ProcessSpec<AEKey, IPatternDetails>> processes = new ArrayList<>();
        ArrayDeque<AEKey> queue = new ArrayDeque<>();
        boolean multiplePaths = false;

        visitedNodes.add(target);
        queue.add(target);

        while (!queue.isEmpty() && visitedNodes.size() < MAX_BFS_NODES && visitedPatterns.size() < MAX_BFS_PATTERNS) {
            AEKey key = queue.poll();
            boolean canEmit = craftingService.canEmitFor(key);
            if (canEmit) {
                emittable.add(key);
            }

            Collection<IPatternDetails> patterns = craftingService.getCraftingFor(key);
            if (patterns.size() > 1 || (!patterns.isEmpty() && canEmit)) {
                multiplePaths = true;
            }

            int rank = 0;
            for (IPatternDetails pattern : patterns) {
                if (visitedPatterns.size() >= MAX_BFS_PATTERNS) {
                    break;
                }
                if (!visitedPatterns.add(pattern)) {
                    rank++;
                    continue;
                }
                int priority = resolvePatternPriority(craftingService, pattern, rank);
                rank++;

                ProcessSpec<AEKey, IPatternDetails> spec = convertPattern(
                    pattern,
                    BASE_PROCESS_COST,
                    priority,
                    level,
                    availableStacks,
                    allowSubstitutions
                );
                if (spec == null) {
                    continue;
                }
                processes.add(spec);

                for (InputSpec<AEKey> in : spec.inputs()) {
                    for (AEKey opt : in.options()) {
                        if (visitedNodes.size() < MAX_BFS_NODES && visitedNodes.add(opt)) {
                            queue.add(opt);
                        }
                    }
                }
                for (AEKey outKey : spec.outputs().keySet()) {
                    visitedNodes.add(outKey);
                }
            }
        }

        // Snapshot verified extractable stock for every touched key so submitted plans never fail
        // on insert-only storage buses, while probing up to Long.MAX_VALUE so Creative Cells and
        // infinite storage providers (which report Integer.MAX_VALUE in getAvailableStacks) expose
        // their full extractable capacity.
        Map<AEKey, BigInteger> stock = new LinkedHashMap<>();
        for (AEKey node : visitedNodes) {
            long listed = availableStacks.get(node);
            if (listed <= 0L) {
                continue;
            }
            long extractable = storage.extract(node, Long.MAX_VALUE, Actionable.SIMULATE, actionSource);
            if (extractable > 0L) {
                stock.put(node, BigInteger.valueOf(extractable));
            }
        }

        // Snapshot anchored returnable seeds currently held by active ECO CPUs on this grid so
        // concurrent follow-up orders can plan and borrow seeds without net-consuming them.
        Map<AEKey, Long> gridAnchored = new LinkedHashMap<>();
        if (cyclePlanning) {
            for (EcoComputationSystemBlockEntity host : grid.getMachines(EcoComputationSystemBlockEntity.class)) {
                if (host.isRemoved() || !host.isMultiblockFormed()) {
                    continue;
                }
                for (EcoCraftingCpu activeCpu : host.localActiveCpus()) {
                    activeCpu.logic().collectAnchoredReturnableSeeds(gridAnchored);
                }
            }
        }
        Map<AEKey, BigInteger> loanableSeeds = new LinkedHashMap<>();
        if (!gridAnchored.isEmpty()) {
            for (AEKey node : visitedNodes) {
                long loanable = gridAnchored.getOrDefault(node, 0L);
                if (loanable > 0L) {
                    loanableSeeds.put(node, BigInteger.valueOf(loanable));
                }
            }
        }

        PlanGraph<AEKey, IPatternDetails> graph = new PlanGraph<>(
            Collections.unmodifiableMap(stock),
            Collections.unmodifiableList(processes),
            Collections.unmodifiableSet(emittable),
            multiplePaths,
            Collections.unmodifiableMap(loanableSeeds)
        );
        return new PlanningSnapshot(graph, target, Math.max(1L, amount), options);
    }

    /**
     * Solves {@code snapshot} completely off-thread and builds an AE2-compatible {@link EcoCraftingPlan}.
     */
    public static EcoCraftingPlan solve(PlanningSnapshot snapshot) {
        long startNanos = System.nanoTime();
        PlanResult<AEKey, IPatternDetails> result = ComputatioPlanner.plan(
            snapshot.graph(),
            snapshot.target(),
            BigInteger.valueOf(snapshot.requestedAmount()),
            snapshot.options()
        );
        long elapsedNanos = Math.max(0L, System.nanoTime() - startNanos);
        return toAe2Plan(result, snapshot.graph(), elapsedNanos);
    }

    public static EcoCraftingPlan toAe2Plan(PlanResult<AEKey, IPatternDetails> result) {
        return toAe2Plan(result, null, 0L);
    }

    public static EcoCraftingPlan toAe2Plan(
        PlanResult<AEKey, IPatternDetails> result,
        @Nullable PlanGraph<AEKey, IPatternDetails> graph,
        long planningTimeNanos
    ) {
        long requestedAmt = Math.max(1L, CompiledExecutionPlan.saturateLong(result.requestedAmount()));
        long finalAmt = result.simulation()
            ? requestedAmt
            : Math.max(1L, CompiledExecutionPlan.saturateLong(result.plannedAmount()));
        GenericStack finalOutput = new GenericStack(result.target(), finalAmt);

        KeyCounter usedItems = toKeyCounter(result.requiredInitialStock());
        KeyCounter emittedItems = toKeyCounter(result.emittedItems());
        KeyCounter missingItems = toKeyCounter(result.missingItems());

        Map<IPatternDetails, Long> patternTimes = new LinkedHashMap<>();
        for (Map.Entry<IPatternDetails, BigInteger> e : result.processCounts().entrySet()) {
            long count = CompiledExecutionPlan.saturateLong(e.getValue());
            if (count > 0L) {
                patternTimes.put(e.getKey(), count);
            }
        }

        CompiledExecutionPlan<AEKey, IPatternDetails> compiled = result.simulation()
            ? null
            : CompiledExecutionPlan.compile(result);
        List<CompiledExecutionPlan.CompiledTask<AEKey, IPatternDetails>> annotatedTasks = compiled != null
            ? compiled.tasks()
            : CompiledExecutionPlan.extractPreviewTasks(result);

        Map<AEKey, Long> returnableSeeds = new LinkedHashMap<>();
        result.returnableSeeds().forEach((k, v) -> {
            long amt = CompiledExecutionPlan.saturateLong(v);
            if (amt > 0L) {
                returnableSeeds.put(k, amt);
            }
        });

        Map<AEKey, Long> borrowedSeeds = new LinkedHashMap<>();
        if (graph != null && !graph.loanableSeeds().isEmpty() && !returnableSeeds.isEmpty()) {
            for (Map.Entry<AEKey, BigInteger> req : result.requiredInitialStock().entrySet()) {
                AEKey key = req.getKey();
                BigInteger needed = req.getValue();
                if (needed == null || needed.signum() <= 0) {
                    continue;
                }
                BigInteger stock = graph.stock().getOrDefault(key, BigInteger.ZERO);
                BigInteger deficit = needed.subtract(stock);
                if (deficit.signum() <= 0) {
                    continue;
                }
                BigInteger loanable = graph.loanableSeeds().getOrDefault(key, BigInteger.ZERO);
                BigInteger returnable = result.returnableSeeds().getOrDefault(key, BigInteger.ZERO);
                BigInteger borrowed = deficit.min(loanable).min(returnable);
                long borrowedLong = CompiledExecutionPlan.saturateLong(borrowed);
                if (borrowedLong > 0L) {
                    borrowedSeeds.put(key, borrowedLong);
                }
            }
        }

        Map<AEKey, EcoCraftingPlan.CycleRole> cycleRoles = new LinkedHashMap<>();
        Map<AEKey, Integer> stageByKey = new LinkedHashMap<>();
        int cycleTaskCount = 0;
        for (CompiledExecutionPlan.CompiledTask<AEKey, IPatternDetails> task : annotatedTasks) {
            for (AEKey outKey : task.unitOutputs().keySet()) {
                stageByKey.merge(outKey, task.stageOrder(), Math::max);
            }
            if (!task.inCycle()) {
                continue;
            }
            cycleTaskCount++;
            for (Map.Entry<AEKey, Long> out : task.unitOutputs().entrySet()) {
                AEKey key = out.getKey();
                long outAmt = CompiledExecutionPlan.saturatingMul(out.getValue(), task.totalRuns());
                boolean isSeed = task.cycleSeedKeys().contains(key);
                cycleRoles.merge(
                    key,
                    new EcoCraftingPlan.CycleRole(task.selfAmplifying(), isSeed, task.totalRuns(), outAmt, task.stageOrder()),
                    (a, b) -> new EcoCraftingPlan.CycleRole(
                        a.selfAmplifying() || b.selfAmplifying(),
                        a.isSeed() || b.isSeed(),
                        CompiledExecutionPlan.saturatingAdd(a.cycleRuns(), b.cycleRuns()),
                        CompiledExecutionPlan.saturatingAdd(a.cycleOutputAmount(), b.cycleOutputAmount()),
                        Math.min(a.stageOrder(), b.stageOrder())
                    )
                );
            }
            for (AEKey seedKey : task.cycleSeedKeys()) {
                cycleRoles.putIfAbsent(
                    seedKey,
                    new EcoCraftingPlan.CycleRole(task.selfAmplifying(), true, task.totalRuns(), 0L, task.stageOrder())
                );
            }
        }

        long bytes = estimateAe2Bytes(usedItems, missingItems, emittedItems, patternTimes, finalOutput);

        return new EcoCraftingPlan(
            finalOutput,
            bytes,
            result.simulation(),
            result.multiplePaths(),
            usedItems,
            emittedItems,
            missingItems,
            patternTimes,
            compiled,
            result.status(),
            requestedAmt,
            planningTimeNanos,
            borrowedSeeds,
            returnableSeeds,
            cycleRoles,
            stageByKey,
            cycleTaskCount
        );
    }

    private static int resolvePatternPriority(
        ICraftingService craftingService,
        IPatternDetails pattern,
        int fallbackRank
    ) {
        if (craftingService instanceof CraftingService cs) {
            int maxPriority = Integer.MIN_VALUE;
            for (ICraftingProvider provider : cs.getProviders(pattern)) {
                int p = provider.getPatternPriority();
                if (p > maxPriority) {
                    maxPriority = p;
                }
            }
            if (maxPriority != Integer.MIN_VALUE) {
                return maxPriority;
            }
        }
        // Fallback when ICraftingService is a non-CraftingService implementation:
        // getCraftingFor(key) is already sorted highest-priority first.
        return -fallbackRank;
    }

    private static @Nullable ProcessSpec<AEKey, IPatternDetails> convertPattern(
        IPatternDetails pattern,
        long cost,
        int priority,
        Level level,
        KeyCounter availableStacks,
        boolean allowSubstitutions
    ) {
        List<GenericStack> rawOutputs = pattern.getOutputs();
        if (rawOutputs.isEmpty()) {
            return null;
        }
        Map<AEKey, BigInteger> outputs = new LinkedHashMap<>();
        for (GenericStack out : rawOutputs) {
            if (out != null && out.amount() > 0L) {
                outputs.merge(out.what(), BigInteger.valueOf(out.amount()), BigInteger::add);
            }
        }
        if (outputs.isEmpty()) {
            return null;
        }

        IPatternDetails.IInput[] rawInputs = pattern.getInputs();
        List<InputSpec<AEKey>> inputs = new ArrayList<>(rawInputs.length);

        for (IPatternDetails.IInput rawInput : rawInputs) {
            long multiplier = rawInput.getMultiplier();
            GenericStack[] possible = rawInput.getPossibleInputs();
            if (multiplier <= 0L || possible.length == 0 || possible[0] == null || possible[0].amount() <= 0L) {
                return null;
            }
            GenericStack primary = possible[0];
            long unitAmount = primary.amount();
            AEKey primaryRemaining = rawInput.getRemainingKey(primary.what());
            BigInteger effectiveNeed = BigInteger.valueOf(unitAmount).multiply(BigInteger.valueOf(multiplier));

            Set<AEKey> options = new LinkedHashSet<>();
            options.add(primary.what());

            if (allowSubstitutions) {
                for (int i = 1; i < possible.length; i++) {
                    GenericStack alt = possible[i];
                    if (alt == null || alt.amount() != unitAmount) {
                        continue;
                    }
                    if (!sameNullable(rawInput.getRemainingKey(alt.what()), primaryRemaining)) {
                        continue;
                    }
                    options.add(alt.what());
                }
                // Also include any in-storage fuzzy matches (e.g., damaged tools / NBT-compatible items)
                // that share the same remaining key and satisfy isValid.
                for (Object2LongMap.Entry<AEKey> fuzzy : availableStacks.findFuzzy(primary.what(), FuzzyMode.IGNORE_ALL)) {
                    if (fuzzy.getLongValue() <= 0L) {
                        continue;
                    }
                    AEKey candidate = fuzzy.getKey();
                    if (options.contains(candidate)) {
                        continue;
                    }
                    if (rawInput.isValid(candidate, level)
                        && sameNullable(rawInput.getRemainingKey(candidate), primaryRemaining)) {
                        options.add(candidate);
                    }
                }
            }

            inputs.add(new InputSpec<>(effectiveNeed, List.copyOf(options)));

            // Container remaining items (e.g., empty bucket / reusable catalyst tool) are returned
            // after each execution, so model them as outputs of this process.
            if (primaryRemaining != null) {
                outputs.merge(primaryRemaining, effectiveNeed, BigInteger::add);
            }
        }

        return new ProcessSpec<>(pattern, cost, inputs, outputs, false, priority);
    }

    /**
     * Estimates AE2-equivalent crafting storage bytes (matching AE2's unit-normalized accounting:
     * 1 byte per item-unit of inputs used, emitted items, and crafted outputs).
     */
    private static long estimateAe2Bytes(
        KeyCounter usedItems,
        KeyCounter missingItems,
        KeyCounter emittedItems,
        Map<IPatternDetails, Long> patternTimes,
        GenericStack finalOutput
    ) {
        long bytes = 0L;
        for (Object2LongMap.Entry<AEKey> e : usedItems) {
            bytes = CompiledExecutionPlan.saturatingAdd(bytes, toByteUnits(e.getKey(), e.getLongValue()));
        }
        for (Object2LongMap.Entry<AEKey> e : missingItems) {
            bytes = CompiledExecutionPlan.saturatingAdd(bytes, toByteUnits(e.getKey(), e.getLongValue()));
        }
        for (Object2LongMap.Entry<AEKey> e : emittedItems) {
            bytes = CompiledExecutionPlan.saturatingAdd(bytes, toByteUnits(e.getKey(), e.getLongValue()));
        }
        for (Map.Entry<IPatternDetails, Long> e : patternTimes.entrySet()) {
            long runs = e.getValue();
            if (runs <= 0L) {
                continue;
            }
            for (GenericStack out : e.getKey().getOutputs()) {
                if (out != null && out.amount() > 0L) {
                    long total = CompiledExecutionPlan.saturatingMul(out.amount(), runs);
                    bytes = CompiledExecutionPlan.saturatingAdd(bytes, toByteUnits(out.what(), total));
                }
            }
        }
        if (bytes <= 0L) {
            bytes = toByteUnits(finalOutput.what(), finalOutput.amount());
        }
        return Math.max(1L, bytes);
    }

    private static long toByteUnits(AEKey key, long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        int unit = Math.max(1, key.getAmountPerUnit());
        return Math.max(1L, Math.ceilDiv(amount, unit));
    }

    private static KeyCounter toKeyCounter(Map<AEKey, BigInteger> map) {
        KeyCounter counter = new KeyCounter();
        for (Map.Entry<AEKey, BigInteger> e : map.entrySet()) {
            long amt = CompiledExecutionPlan.saturateLong(e.getValue());
            if (amt > 0L) {
                counter.add(e.getKey(), amt);
            }
        }
        return counter;
    }

    private static boolean sameNullable(@Nullable Object a, @Nullable Object b) {
        return a == null ? b == null : a.equals(b);
    }
}
