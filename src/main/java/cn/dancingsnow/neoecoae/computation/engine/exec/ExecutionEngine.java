package cn.dancingsnow.neoecoae.computation.engine.exec;

import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan.CompiledTask;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/**
 * Pure-Java event-driven, credit-gated, batch-capable crafting execution engine.
 *
 * <p>Core scheduling invariants:
 * <ol>
 *   <li><b>Strict 3-state conservation</b>: every resource unit is explicitly accounted for in
 *       {@code stored} (owned inventory), {@code inFlight} (dispatched to machines / level emitters),
 *       or {@code pendingOutputs} (un-dispatched planned outputs).</li>
 *   <li><b>Reactive wave streaming without hard round barriers</b>: merged doubling/cycle stages
 *       immediately re-dispatch returning seeds on fast machines without waiting on slower sibling
 *       machines.</li>
 *   <li><b>Credit-gated seed protection</b>: stage {@code S} reserves {@code remainingRuns * unitInput}
 *       for strictly earlier stages {@code < S} in O(tasks), guaranteeing zero deadlock while letting
 *       surplus seeds pipeline immediately into downstream consumers.</li>
 *   <li><b>Tail-latency-aware load balancing</b>: across multiple ready providers, dispatches are
 *       sharded by fair share ({@code ceil(want / readyProviders)}) with round-robin rotation and
 *       exponential per-provider backoff ({@code 1 -> 2 -> 4 -> 8 -> 20} ticks) cleared instantly
 *       on item return.</li>
 * </ol>
 */
public final class ExecutionEngine<N, P> {
    private static final int MAX_BACKOFF_TICKS = 20;

    public interface InventoryPort<N> {
        long getStored(N key);

        long extractStored(N key, long amount);

        long insertStored(N key, long amount);

        void onKeyChanged(N key);
    }

    public interface ProviderHandle<N, P> {
        Object identity();

        /**
         * Pattern provider priority (higher is tried before lower). Providers sharing the same
         * priority tier are load-balanced via fair-share round-robin; lower-priority tiers only
         * receive overflow when all higher-priority ready providers are busy or full.
         */
        default int priority() {
            return 0;
        }

        boolean isBusy();

        boolean supportsBatch();

        long maxBatchSize(P process);

        /**
         * Total parallel batch capacity across all lanes of this provider (busy + idle), used to
         * gauge when cyclic seed amplification has saturated downstream machines.
         */
        default long totalParallelCapacity(P process) {
            return supportsBatch() ? Math.max(1L, maxBatchSize(process)) : 1L;
        }

        /**
         * Attempts to dispatch up to {@code maxBatchCount} identical runs of {@code process}.
         * Returns the exact number of accepted runs ({@code 0..maxBatchCount}).
         * Implementations must NOT mutate {@link InventoryPort}; the engine deducts exactly
         * {@code accepted * unitInputs} after this call returns.
         */
        long pushBatch(P process, List<Map<N, Long>> unitInputs, long maxBatchCount);
    }

    public interface DispatchPort<N, P> {
        List<ProviderHandle<N, P>> providersFor(P process);

        /**
         * Optional fallback for legacy/dynamic tasks without fixed {@code unitInputs} (e.g. plans
         * created by AE2's legacy planner with fuzzy inputs). Returns {@code true} if 1 craft was
         * dispatched and its expected outputs/containers were recorded in {@code outExpected}.
         */
        default boolean dispatchDynamicSingle(
            P process,
            ProviderHandle<N, P> provider,
            Map<N, Long> outExpected
        ) {
            return false;
        }
    }

    public static final class TaskRuntime<N, P> {
        private final CompiledTask<N, P> task;
        private final boolean dynamicLegacy;
        private final @Nullable N primaryOutput;
        private long remainingRuns;
        private long dispatchedRuns;
        private int roundRobinCursor;
        // Per-wave scratch fields used strictly within ExecutionEngine#tick for zero-allocation sorting.
        private long sortPrimarySupply;
        private long cachedAffordableRuns;
        private long cachedProviderCap;

        public TaskRuntime(CompiledTask<N, P> task, long remainingRuns, long dispatchedRuns, boolean dynamicLegacy) {
            this.task = task;
            this.remainingRuns = Math.max(0L, remainingRuns);
            this.dispatchedRuns = Math.max(0L, dispatchedRuns);
            this.dynamicLegacy = dynamicLegacy;
            this.primaryOutput = task.unitOutputs().isEmpty()
                ? null
                : task.unitOutputs().keySet().iterator().next();
        }

        public CompiledTask<N, P> task() {
            return task;
        }

        public boolean isDynamicLegacy() {
            return dynamicLegacy;
        }

        public long remainingRuns() {
            return remainingRuns;
        }

        public long dispatchedRuns() {
            return dispatchedRuns;
        }
    }

    private record BackoffKey(int taskId, Object providerId) {}

    private final ToIntFunction<N> amountPerUnit;
    private final NormalizedProgressTracker progressTracker = new NormalizedProgressTracker();
    private final List<TaskRuntime<N, P>> runtimes = new ArrayList<>();
    private final Map<N, Long> plannedOutputs = new LinkedHashMap<>();
    private final Map<N, Long> inFlight = new LinkedHashMap<>();
    private final Map<N, Long> pendingOutputs = new LinkedHashMap<>();
    private final Map<N, Long> earlyReturnQuota = new LinkedHashMap<>();
    private final Map<N, Long> waitingSeeds = new LinkedHashMap<>();
    private final Map<BackoffKey, Long> backoffUntilTick = new HashMap<>();
    private final Map<BackoffKey, Integer> backoffDuration = new HashMap<>();

    private boolean active;
    private boolean suspended;
    private long inventoryEpoch;

    public ExecutionEngine(ToIntFunction<N> amountPerUnit) {
        this.amountPerUnit = Objects.requireNonNull(amountPerUnit, "amountPerUnit");
    }

    public boolean isActive() {
        return active;
    }

    public boolean isSuspended() {
        return suspended;
    }

    public void setSuspended(boolean suspended) {
        this.suspended = suspended;
    }

    public NormalizedProgressTracker progressTracker() {
        return progressTracker;
    }

    public List<TaskRuntime<N, P>> runtimes() {
        return Collections.unmodifiableList(runtimes);
    }

    public Map<N, Long> plannedOutputsView() {
        return Collections.unmodifiableMap(plannedOutputs);
    }

    public long getPlannedOutput(N key) {
        return plannedOutputs.getOrDefault(key, 0L);
    }

    public Map<N, Long> inFlightView() {
        return Collections.unmodifiableMap(inFlight);
    }

    public Map<N, Long> pendingOutputsView() {
        return Collections.unmodifiableMap(pendingOutputs);
    }

    public Map<N, Long> earlyReturnQuotaView() {
        return Collections.unmodifiableMap(earlyReturnQuota);
    }

    public Map<N, Long> waitingSeedsView() {
        return Collections.unmodifiableMap(waitingSeeds);
    }

    public boolean hasWaitingSeeds() {
        return !waitingSeeds.isEmpty();
    }

    public boolean hasEarlyReturnQuota() {
        return !earlyReturnQuota.isEmpty();
    }

    /**
     * Returns the guaranteed returnable seed quota anchored by this CPU for {@code key}, or {@code 0}
     * if this CPU does not anchor a real seed (i.e. inactive, no quota, or itself still waiting for
     * {@code key}). Requiring {@code waitingSeeds[key] == 0} guarantees an acyclic handoff chain
     * with at least one real physical seed in flight or held on the grid.
     */
    public long anchoredReturnableQuota(N key) {
        if (!active || waitingSeeds.getOrDefault(key, 0L) > 0L) {
            return 0L;
        }
        return earlyReturnQuota.getOrDefault(key, 0L);
    }

    /**
     * Collects all anchored returnable seeds currently promised by this CPU into {@code out}.
     */
    public void collectAnchoredReturnableSeeds(Map<N, Long> out) {
        if (!active || earlyReturnQuota.isEmpty()) {
            return;
        }
        for (Map.Entry<N, Long> entry : earlyReturnQuota.entrySet()) {
            long quota = entry.getValue();
            if (quota > 0L && waitingSeeds.getOrDefault(entry.getKey(), 0L) == 0L) {
                out.merge(entry.getKey(), quota, CompiledExecutionPlan::saturatingAdd);
            }
        }
    }

    public long getInFlight(N key) {
        return inFlight.getOrDefault(key, 0L);
    }

    public long getPendingOutput(N key) {
        return pendingOutputs.getOrDefault(key, 0L);
    }

    public void collectInFlightKeys(Set<N> out) {
        for (Map.Entry<N, Long> e : inFlight.entrySet()) {
            if (e.getValue() > 0L) {
                out.add(e.getKey());
            }
        }
    }

    public boolean hasRemainingTasks() {
        for (TaskRuntime<N, P> rt : runtimes) {
            if (rt.remainingRuns > 0L) {
                return true;
            }
        }
        return false;
    }

    public boolean isJobComplete() {
        return active && !hasRemainingTasks() && inFlight.isEmpty();
    }

    /**
     * Starts a compiled execution plan.
     */
    public void start(CompiledExecutionPlan<N, P> plan, InventoryPort<N> inventory, long nowNanos) {
        start(plan, inventory, nowNanos, Map.of());
    }

    /**
     * Starts a compiled execution plan with an optional set of deferred borrowed seeds that will
     * arrive via direct handoff from another active CPU or from network storage.
     */
    public void start(
        CompiledExecutionPlan<N, P> plan,
        InventoryPort<N> inventory,
        long nowNanos,
        Map<N, Long> initialWaitingSeeds
    ) {
        clearState();
        progressTracker.reset(nowNanos);

        List<CompiledTask<N, P>> sorted = new ArrayList<>(plan.tasks());
        sorted.sort(Comparator.<CompiledTask<N, P>>comparingInt(CompiledTask::stageOrder)
            .thenComparingInt(CompiledTask::id));

        for (CompiledTask<N, P> task : sorted) {
            runtimes.add(new TaskRuntime<>(task, task.totalRuns(), 0L, task.dynamicInputs()));
            for (Map.Entry<N, Long> out : task.unitOutputs().entrySet()) {
                long totalOut = CompiledExecutionPlan.saturatingMul(out.getValue(), task.totalRuns());
                if (totalOut > 0L) {
                    addPositive(plannedOutputs, out.getKey(), totalOut);
                    addPositive(pendingOutputs, out.getKey(), totalOut);
                    progressTracker.addExpectedWork(totalOut, amountPerUnit.applyAsInt(out.getKey()));
                    inventory.onKeyChanged(out.getKey());
                }
            }
        }

        for (Map.Entry<N, Long> emit : plan.emittedItems().entrySet()) {
            long amt = emit.getValue();
            if (amt > 0L) {
                addPositive(plannedOutputs, emit.getKey(), amt);
                addPositive(inFlight, emit.getKey(), amt);
                progressTracker.addExpectedWork(amt, amountPerUnit.applyAsInt(emit.getKey()));
                inventory.onKeyChanged(emit.getKey());
            }
        }

        plan.returnableSeeds().forEach((k, v) -> {
            if (v != null && v > 0L) {
                earlyReturnQuota.put(k, v);
            }
        });
        if (initialWaitingSeeds != null) {
            initialWaitingSeeds.forEach((k, v) -> {
                if (v != null && v > 0L) {
                    waitingSeeds.put(k, v);
                }
            });
        }

        if (progressTracker.startedWorkSnapshot().isEmpty() && plan.finalAmount() > 0L) {
            progressTracker.addExpectedWork(plan.finalAmount(), amountPerUnit.applyAsInt(plan.finalTarget()));
        }

        this.active = true;
        this.suspended = false;
    }

    /**
     * Restores persisted runtime state (used after chunk/world reload).
     */
    public void restore(
        boolean active,
        boolean suspended,
        List<TaskRuntime<N, P>> restoredRuntimes,
        Map<N, Long> restoredInFlight,
        Map<N, Long> restoredPending,
        long elapsedNanos,
        Map<Integer, Long> startedWork,
        Map<Integer, Long> completedWork,
        long nowNanos
    ) {
        restore(
            active,
            suspended,
            restoredRuntimes,
            restoredInFlight,
            restoredPending,
            Map.of(),
            Map.of(),
            elapsedNanos,
            startedWork,
            completedWork,
            nowNanos
        );
    }

    /**
     * Restores persisted runtime state including early-return quotas and deferred seed loans.
     */
    public void restore(
        boolean active,
        boolean suspended,
        List<TaskRuntime<N, P>> restoredRuntimes,
        Map<N, Long> restoredInFlight,
        Map<N, Long> restoredPending,
        Map<N, Long> restoredEarlyReturnQuota,
        Map<N, Long> restoredWaitingSeeds,
        long elapsedNanos,
        Map<Integer, Long> startedWork,
        Map<Integer, Long> completedWork,
        long nowNanos
    ) {
        clearState();
        this.active = active;
        this.suspended = suspended;
        this.runtimes.addAll(restoredRuntimes);
        this.runtimes.sort(Comparator.comparingInt((TaskRuntime<N, P> r) -> r.task().stageOrder())
            .thenComparingInt(r -> r.task().id()));
        restoredInFlight.forEach((k, v) -> {
            if (v != null && v > 0L) {
                inFlight.put(k, v);
            }
        });
        restoredPending.forEach((k, v) -> {
            if (v != null && v > 0L) {
                pendingOutputs.put(k, v);
            }
        });
        restoredEarlyReturnQuota.forEach((k, v) -> {
            if (v != null && v > 0L) {
                earlyReturnQuota.put(k, v);
            }
        });
        restoredWaitingSeeds.forEach((k, v) -> {
            if (v != null && v > 0L) {
                waitingSeeds.put(k, v);
            }
        });
        // Reconstruct lower-bound plannedOutputs from restored tasks, pending, and in-flight maps.
        for (TaskRuntime<N, P> rt : restoredRuntimes) {
            long totalRuns = CompiledExecutionPlan.saturatingAdd(rt.remainingRuns(), rt.dispatchedRuns());
            for (Map.Entry<N, Long> out : rt.task().unitOutputs().entrySet()) {
                long totalOut = CompiledExecutionPlan.saturatingMul(out.getValue(), totalRuns);
                if (totalOut > 0L) {
                    addPositive(plannedOutputs, out.getKey(), totalOut);
                }
            }
        }
        restoredInFlight.forEach((k, v) -> {
            if (v != null && v > 0L) {
                long sum = CompiledExecutionPlan.saturatingAdd(v, pendingOutputs.getOrDefault(k, 0L));
                plannedOutputs.merge(k, sum, Math::max);
            }
        });
        restoredPending.forEach((k, v) -> {
            if (v != null && v > 0L) {
                long sum = CompiledExecutionPlan.saturatingAdd(v, inFlight.getOrDefault(k, 0L));
                plannedOutputs.merge(k, sum, Math::max);
            }
        });
        progressTracker.restore(elapsedNanos, startedWork, completedWork, nowNanos);
    }

    /**
     * Merges persisted per-key planned output totals (used after world reload when some tasks were
     * already fully dispatched and pruned from {@code runtimes}).
     */
    public void restorePlannedOutputs(Map<N, Long> persistedPlanned) {
        if (persistedPlanned == null || persistedPlanned.isEmpty()) {
            return;
        }
        persistedPlanned.forEach((k, v) -> {
            if (k != null && v != null && v > 0L) {
                plannedOutputs.merge(k, v, Math::max);
            }
        });
    }

    /**
     * Clears all active job tracking state and returns the set of keys whose displays need refresh.
     */
    public Set<N> finishAndReset() {
        Map<N, Long> notify = new LinkedHashMap<>();
        notify.putAll(inFlight);
        notify.putAll(pendingOutputs);
        notify.putAll(earlyReturnQuota);
        notify.putAll(waitingSeeds);
        clearState();
        return notify.keySet();
    }

    private void clearState() {
        runtimes.clear();
        plannedOutputs.clear();
        inFlight.clear();
        pendingOutputs.clear();
        earlyReturnQuota.clear();
        waitingSeeds.clear();
        backoffUntilTick.clear();
        backoffDuration.clear();
        active = false;
        suspended = false;
        inventoryEpoch = 0L;
    }

    /**
     * Advances execution by one tick up to {@code actionBudget} dispatch actions.
     *
     * <p>Each {@code IEcoBatchCraftingProvider#pushPatternBatch} call counts as 1 action regardless
     * of batch size (bounded by provider {@code maxBatchSize} and available stock), whereas each
     * non-batch single craft counts as 1 action.</p>
     *
     * @return total number of pattern executions dispatched during this tick
     */
    public long tick(
        long gameTick,
        long nowNanos,
        int actionBudget,
        InventoryPort<N> inventory,
        DispatchPort<N, P> dispatchPort
    ) {
        if (!active) {
            return 0L;
        }
        progressTracker.tick(nowNanos);
        if (suspended || actionBudget <= 0 || runtimes.isEmpty()) {
            return 0L;
        }

        int remainingActions = actionBudget;
        long totalDispatchedCrafts = 0L;
        int runtimeCount = runtimes.size();

        boolean anyCycleTasks = false;
        for (int i = 0; i < runtimeCount; i++) {
            TaskRuntime<N, P> rt = runtimes.get(i);
            if (rt.remainingRuns > 0L && rt.task.inCycle()) {
                anyCycleTasks = true;
                break;
            }
        }

        // Single-tick local scratch buffers and provider lookup cache to avoid repeated per-wave
        // allocations and redundant provider queries within the same server tick.
        Map<P, List<ProviderHandle<N, P>>> providerCache = new HashMap<>();
        List<TaskRuntime<N, P>> passB = new ArrayList<>();
        boolean[] ranInPassA = anyCycleTasks ? new boolean[runtimeCount] : null;
        Map<N, Long> cycleSeedReserve = anyCycleTasks ? new HashMap<>() : Map.of();
        Map<N, Long> targetSeedReserve = anyCycleTasks ? new HashMap<>() : Map.of();
        List<ProviderHandle<N, P>> readyScratch = new ArrayList<>();
        Set<BackoffKey> acceptedInTick = new java.util.HashSet<>();
        Set<BackoffKey> exhaustedInTick = new java.util.HashSet<>();

        // Multi-round same-tick fair-share loop: each batch push allocates 1 worker lane per task
        // per round, so parallel branches (e.g., oak planks / sticks / diamond swords / netherite
        // ingots) fairly share the same FX worker pool while a single-recipe job still fills every
        // idle worker in the same tick.
        int maxRounds = Math.min(256, remainingActions);
        for (int wave = 0; wave < maxRounds && remainingActions > 0; wave++) {
            long waveDispatched = 0L;

            // Pass A: Cyclic / seed-amplifying tasks whose seed pool has NOT yet exceeded their
            // providers' total parallel capacity get priority over downstream consumers.
            if (anyCycleTasks) {
                Arrays.fill(ranInPassA, false);
                cycleSeedReserve.clear();
                targetSeedReserve.clear();
                boolean hasActiveCycleTasks = false;
                for (int i = 0; i < runtimeCount; i++) {
                    TaskRuntime<N, P> rt = runtimes.get(i);
                    if (rt.remainingRuns <= 0L || !rt.task.inCycle()) {
                        continue;
                    }
                    hasActiveCycleTasks = true;
                    rt.cachedProviderCap = -1L;
                    if (remainingActions > 0 && needsSeedRampUp(rt, inventory, dispatchPort, providerCache)) {
                        ranInPassA[i] = true;
                        DispatchOutcome outcome = dispatchTask(
                            rt, gameTick, remainingActions, -1L, Map.of(), inventory, dispatchPort,
                            providerCache, readyScratch, acceptedInTick, exhaustedInTick, true
                        );
                        remainingActions -= outcome.actionsUsed();
                        waveDispatched += outcome.craftsDispatched();
                    }
                }

                if (hasActiveCycleTasks) {
                    for (int i = 0; i < runtimeCount; i++) {
                        TaskRuntime<N, P> rt = runtimes.get(i);
                        if (rt.remainingRuns <= 0L || !rt.task.inCycle() || rt.task.cycleSeedKeys().isEmpty()) {
                            continue;
                        }
                        long providerCap = rt.cachedProviderCap >= 0L
                            ? rt.cachedProviderCap
                            : totalProviderParallelCapacity(rt.task.process(), dispatchPort, providerCache);
                        long capRuns = Math.min(rt.remainingRuns, Math.max(1L, providerCap));
                        for (N seedKey : rt.task.cycleSeedKeys()) {
                            long unitNeed = rt.task.unitInputAmount(seedKey);
                            if (unitNeed > 0L) {
                                long want = CompiledExecutionPlan.saturatingMul(capRuns, unitNeed);
                                targetSeedReserve.merge(seedKey, want, CompiledExecutionPlan::saturatingAdd);
                            }
                        }
                    }
                    for (Map.Entry<N, Long> entry : targetSeedReserve.entrySet()) {
                        long guaranteedReturning = inFlight.getOrDefault(entry.getKey(), 0L);
                        long effective = Math.max(0L, entry.getValue() - guaranteedReturning);
                        if (effective > 0L) {
                            cycleSeedReserve.put(entry.getKey(), effective);
                        }
                    }
                } else {
                    anyCycleTasks = false;
                }
            }

            // Pass B: Scarcity-aware Product-First order across all remaining craftable tasks:
            //   1. Pre-filter tasks lacking inputs before sorting (they cannot become affordable
            //      without a dispatch), shrinking sort work from O(M log M) to O(K log K).
            //   2. Precompute primary output supply (stored + inFlight) once per candidate and
            //      sort strictly on cached primitive keys (scarce first, then higher stageOrder,
            //      then lower primarySupply).
            //   3. Each task claims at most 1 batch lane per wave so all ready branches interleave.
            passB.clear();
            long epochBeforePassB = inventoryEpoch;
            for (int i = runtimeCount - 1; i >= 0; i--) {
                TaskRuntime<N, P> rt = runtimes.get(i);
                if (rt.remainingRuns <= 0L || (ranInPassA != null && ranInPassA[i])) {
                    continue;
                }
                Map<N, Long> reserve = rt.task.inCycle() ? Map.of() : cycleSeedReserve;
                long affordable = rt.dynamicLegacy
                    ? rt.remainingRuns
                    : computeMaxAffordableRuns(rt.task, rt.remainingRuns, reserve, inventory);
                if (affordable <= 0L) {
                    continue;
                }
                rt.cachedAffordableRuns = affordable;
                rt.sortPrimarySupply = primaryOutputSupply(rt, inventory);
                passB.add(rt);
            }
            if (passB.size() > 1) {
                passB.sort(ExecutionEngine::comparePassB);
            }

            boolean inventoryMayHaveChanged = false;
            for (int i = 0; i < passB.size(); i++) {
                TaskRuntime<N, P> rt = passB.get(i);
                if (remainingActions <= 0 || rt.remainingRuns <= 0L) {
                    continue;
                }
                Map<N, Long> reserve = rt.task.inCycle() ? Map.of() : cycleSeedReserve;
                long precomputedAffordable = (!inventoryMayHaveChanged && inventoryEpoch == epochBeforePassB)
                    ? rt.cachedAffordableRuns
                    : -1L;
                DispatchOutcome outcome = dispatchTask(
                    rt, gameTick, remainingActions, precomputedAffordable, reserve, inventory,
                    dispatchPort, providerCache, readyScratch, acceptedInTick, exhaustedInTick, true
                );
                if (outcome.actionsUsed() > 0 || outcome.craftsDispatched() > 0L) {
                    inventoryMayHaveChanged = true;
                }
                remainingActions -= outcome.actionsUsed();
                waveDispatched += outcome.craftsDispatched();
            }

            totalDispatchedCrafts += waveDispatched;
            if (waveDispatched <= 0L) {
                break;
            }
        }

        // Prune fully dispatched tasks once remainingRuns hits 0.
        runtimes.removeIf(rt -> rt.remainingRuns <= 0L);
        return totalDispatchedCrafts;
    }

    private long primaryOutputSupply(TaskRuntime<N, P> rt, InventoryPort<N> inventory) {
        N primary = rt.primaryOutput;
        if (primary == null) {
            return 0L;
        }
        long stored = Math.max(0L, inventory.getStored(primary));
        long returning = inFlight.getOrDefault(primary, 0L);
        return CompiledExecutionPlan.saturatingAdd(stored, returning);
    }

    private static <N, P> int comparePassB(TaskRuntime<N, P> a, TaskRuntime<N, P> b) {
        long aSupply = a.sortPrimarySupply;
        long bSupply = b.sortPrimarySupply;
        boolean aScarce = aSupply == 0L;
        boolean bScarce = bSupply == 0L;
        if (aScarce != bScarce) {
            return Boolean.compare(bScarce, aScarce);
        }
        int stageCmp = Integer.compare(b.task.stageOrder(), a.task.stageOrder());
        if (stageCmp != 0) {
            return stageCmp;
        }
        return aScarce ? 0 : Long.compare(aSupply, bSupply);
    }

    private boolean needsSeedRampUp(
        TaskRuntime<N, P> rt,
        InventoryPort<N> inventory,
        DispatchPort<N, P> dispatchPort,
        Map<P, List<ProviderHandle<N, P>>> providerCache
    ) {
        if (rt.task.cycleSeedKeys().isEmpty()) {
            return true;
        }
        long providerCap = totalProviderParallelCapacity(rt.task.process(), dispatchPort, providerCache);
        rt.cachedProviderCap = providerCap;
        long targetRuns = Math.min(rt.remainingRuns, Math.max(1L, providerCap));
        for (N seedKey : rt.task.cycleSeedKeys()) {
            long unitNeed = rt.task.unitInputAmount(seedKey);
            if (unitNeed <= 0L) {
                continue;
            }
            long threshold = CompiledExecutionPlan.saturatingMul(targetRuns, unitNeed);
            long pool = CompiledExecutionPlan.saturatingAdd(
                inventory.getStored(seedKey),
                inFlight.getOrDefault(seedKey, 0L)
            );
            if (pool <= threshold) {
                return true;
            }
        }
        return false;
    }

    private List<ProviderHandle<N, P>> cachedProvidersFor(
        P process,
        DispatchPort<N, P> dispatchPort,
        Map<P, List<ProviderHandle<N, P>>> providerCache
    ) {
        return providerCache.computeIfAbsent(process, dispatchPort::providersFor);
    }

    private long totalProviderParallelCapacity(
        P process,
        DispatchPort<N, P> dispatchPort,
        Map<P, List<ProviderHandle<N, P>>> providerCache
    ) {
        long total = 0L;
        for (ProviderHandle<N, P> provider : cachedProvidersFor(process, dispatchPort, providerCache)) {
            long cap = Math.max(0L, provider.totalParallelCapacity(process));
            total = CompiledExecutionPlan.saturatingAdd(total, cap);
        }
        return total;
    }

    /**
     * Records an incoming item returned by a crafting machine or level emitter.
     *
     * @return the exact amount accepted by this engine ({@code 0..amount})
     */
    public long onItemReturned(N key, long amount, boolean simulate) {
        if (!active || amount <= 0L) {
            return 0L;
        }
        long waiting = inFlight.getOrDefault(key, 0L);
        if (waiting <= 0L) {
            return 0L;
        }
        long accept = Math.min(amount, waiting);
        if (simulate) {
            return accept;
        }

        removePositive(inFlight, key, accept);
        inventoryEpoch++;
        progressTracker.recordCompletedWork(accept, amountPerUnit.applyAsInt(key));

        // Instant event-driven wakeup for both tasks producing this key (their machine just freed
        // a slot) and downstream tasks consuming this returned key.
        wakeTasksForReturnedKey(key);
        return accept;
    }

    /**
     * Accepts a real borrowed seed delivered either via direct inter-CPU handoff, machine output
     * interception after a lender canceled, or pull from ME storage. Does NOT mutate crafting
     * progress because borrowed seeds represent deferred initial stock rather than craft output.
     *
     * @return exact amount accepted ({@code 0..amount})
     */
    public long onSeedReceived(N key, long amount, boolean simulate) {
        if (!active || amount <= 0L) {
            return 0L;
        }
        long need = waitingSeeds.getOrDefault(key, 0L);
        if (need <= 0L) {
            return 0L;
        }
        long accept = Math.min(amount, need);
        if (simulate) {
            return accept;
        }
        removePositive(waitingSeeds, key, accept);
        inventoryEpoch++;
        wakeTasksConsuming(key);
        return accept;
    }

    /**
     * Computes how many units of each {@code earlyReturnQuota} seed can be safely released right now
     * without ever starving this CPU's remaining crafts:
     * <ul>
     *   <li>If no remaining task consumes {@code key}, up to {@code min(quota, stored)} is releasable
     *       immediately (handles 1:1 catalysts as soon as their last step finishes).</li>
     *   <li>If remaining tasks still consume {@code key}, releases only surplus units while keeping
     *       at least {@code minKeep} in hand AND preserving {@code stored + pending + inFlight >= remainingDemand}
     *       (handles doubling seeds right after their very first {@code 1 -> 2} craft returns).</li>
     * </ul>
     */
    public Map<N, Long> computeReleasableSeeds(InventoryPort<N> inventory) {
        if (!active || earlyReturnQuota.isEmpty()) {
            return Map.of();
        }
        Map<N, Long> releasable = null;
        for (Map.Entry<N, Long> entry : earlyReturnQuota.entrySet()) {
            N key = entry.getKey();
            long quota = entry.getValue();
            if (quota <= 0L) {
                continue;
            }
            long stored = inventory.getStored(key);
            if (stored <= 0L) {
                continue;
            }
            long remainingDemand = 0L;
            long minKeep = 0L;
            for (TaskRuntime<N, P> rt : runtimes) {
                if (rt.remainingRuns <= 0L) {
                    continue;
                }
                long unitIn = rt.task().unitInputAmount(key);
                if (unitIn > 0L) {
                    remainingDemand = CompiledExecutionPlan.saturatingAdd(
                        remainingDemand,
                        CompiledExecutionPlan.saturatingMul(rt.remainingRuns, unitIn)
                    );
                    if (rt.task().inCycle()) {
                        minKeep = Math.max(minKeep, unitIn);
                    }
                }
            }

            long canRelease;
            if (remainingDemand == 0L) {
                canRelease = Math.min(quota, stored);
            } else {
                long keepFloor = Math.max(1L, minKeep);
                if (stored <= keepFloor) {
                    continue;
                }
                long futureSupply = CompiledExecutionPlan.saturatingAdd(
                    pendingOutputs.getOrDefault(key, 0L),
                    inFlight.getOrDefault(key, 0L)
                );
                long totalSupply = CompiledExecutionPlan.saturatingAdd(stored, futureSupply);
                long excess = Math.max(0L, totalSupply - remainingDemand);
                canRelease = Math.min(quota, Math.min(stored - keepFloor, excess));
            }
            if (canRelease > 0L) {
                if (releasable == null) {
                    releasable = new LinkedHashMap<>();
                }
                releasable.put(key, canRelease);
            }
        }
        return releasable == null ? Map.of() : releasable;
    }

    /**
     * Records that {@code released} physical units of {@code key} were actually handed off or
     * returned to network storage, decrementing {@code earlyReturnQuota}.
     */
    public void recordEarlySeedReleased(N key, long released) {
        if (released > 0L) {
            removePositive(earlyReturnQuota, key, released);
        }
    }

    /**
     * Computes how many units of {@code finalTarget} currently held in {@code inventory} can be
     * immediately delivered to the crafting requester or returned to ME storage without starving
     * remaining tasks or reducing cyclic seed-amplification parallelism.
     *
     * <p>For cyclic tasks consuming {@code finalTarget} as a cycle seed, this mirrors the exact
     * parallel-capacity reserve ({@code min(remainingRuns, max(1, providerCap)) * unitIn - inFlight})
     * used in {@link #tick}, keeping enough seeds on hand to saturate all provider lanes while
     * streaming true surplus final outputs out immediately.</p>
     */
    public long computeReleasableFinalOutput(
        N finalTarget,
        InventoryPort<N> inventory,
        @Nullable DispatchPort<N, P> dispatchPort
    ) {
        if (!active || finalTarget == null) {
            return 0L;
        }
        long stored = inventory.getStored(finalTarget);
        if (stored <= 0L) {
            return 0L;
        }

        long remainingDemand = 0L;
        long nonCyclicDemand = 0L;
        long cyclicParallelReserve = 0L;
        Map<P, List<ProviderHandle<N, P>>> providerCache = null;

        for (TaskRuntime<N, P> rt : runtimes) {
            if (rt.remainingRuns <= 0L) {
                continue;
            }
            if (rt.isDynamicLegacy()) {
                return 0L;
            }
            long unitIn = rt.task.unitInputAmount(finalTarget);
            if (unitIn <= 0L) {
                continue;
            }
            long taskDemand = CompiledExecutionPlan.saturatingMul(rt.remainingRuns, unitIn);
            remainingDemand = CompiledExecutionPlan.saturatingAdd(remainingDemand, taskDemand);
            if (rt.task.inCycle() && rt.task.cycleSeedKeys().contains(finalTarget)) {
                long providerCap = 1L;
                if (dispatchPort != null) {
                    if (providerCache == null) {
                        providerCache = new HashMap<>();
                    }
                    providerCap = Math.max(1L, totalProviderParallelCapacity(rt.task.process(), dispatchPort, providerCache));
                }
                long capRuns = Math.min(rt.remainingRuns, providerCap);
                long want = CompiledExecutionPlan.saturatingMul(capRuns, unitIn);
                cyclicParallelReserve = CompiledExecutionPlan.saturatingAdd(cyclicParallelReserve, want);
            } else {
                nonCyclicDemand = CompiledExecutionPlan.saturatingAdd(nonCyclicDemand, taskDemand);
            }
        }

        if (remainingDemand == 0L) {
            return stored;
        }

        long returning = inFlight.getOrDefault(finalTarget, 0L);
        long effectiveCyclicKeep = Math.max(0L, cyclicParallelReserve - returning);
        long requiredKeep = CompiledExecutionPlan.saturatingAdd(nonCyclicDemand, effectiveCyclicKeep);
        if (stored <= requiredKeep) {
            return 0L;
        }

        long futureSupply = CompiledExecutionPlan.saturatingAdd(
            pendingOutputs.getOrDefault(finalTarget, 0L),
            returning
        );
        long totalSupply = CompiledExecutionPlan.saturatingAdd(stored, futureSupply);
        long conservationExcess = Math.max(0L, totalSupply - remainingDemand);
        return Math.min(stored - requiredKeep, conservationExcess);
    }

    /**
     * Clears all provider backoffs (e.g. when ME network crafting providers change).
     */
    public void wakeAllProviders() {
        backoffUntilTick.clear();
        backoffDuration.clear();
    }

    private void wakeTasksForReturnedKey(N key) {
        if (backoffUntilTick.isEmpty()) {
            return;
        }
        for (TaskRuntime<N, P> rt : runtimes) {
            if (rt.task().unitInputAmount(key) > 0L
                || rt.task().unitOutputs().containsKey(key)
                || rt.isDynamicLegacy()) {
                int tid = rt.task().id();
                backoffUntilTick.keySet().removeIf(k -> k.taskId() == tid);
                backoffDuration.keySet().removeIf(k -> k.taskId() == tid);
            }
        }
    }

    private void wakeTasksConsuming(N key) {
        if (backoffUntilTick.isEmpty()) {
            return;
        }
        for (TaskRuntime<N, P> rt : runtimes) {
            if (rt.task().unitInputAmount(key) > 0L || rt.isDynamicLegacy()) {
                int tid = rt.task().id();
                backoffUntilTick.keySet().removeIf(k -> k.taskId() == tid);
                backoffDuration.keySet().removeIf(k -> k.taskId() == tid);
            }
        }
    }

    private DispatchOutcome dispatchTask(
        TaskRuntime<N, P> rt,
        long gameTick,
        int actionBudget,
        long precomputedAffordableRuns,
        Map<N, Long> earlierReserved,
        InventoryPort<N> inventory,
        DispatchPort<N, P> dispatchPort,
        Map<P, List<ProviderHandle<N, P>>> providerCache,
        List<ProviderHandle<N, P>> ready,
        Set<BackoffKey> acceptedInTick,
        Set<BackoffKey> exhaustedInTick,
        boolean oneBatchWave
    ) {
        CompiledTask<N, P> task = rt.task;
        long maxAffordableRuns;
        if (precomputedAffordableRuns >= 0L) {
            maxAffordableRuns = precomputedAffordableRuns;
        } else {
            maxAffordableRuns = rt.dynamicLegacy
                ? rt.remainingRuns
                : computeMaxAffordableRuns(task, rt.remainingRuns, earlierReserved, inventory);
        }
        if (maxAffordableRuns <= 0L) {
            return DispatchOutcome.ZERO;
        }

        List<ProviderHandle<N, P>> allProviders = cachedProvidersFor(task.process(), dispatchPort, providerCache);
        if (allProviders.isEmpty()) {
            return DispatchOutcome.ZERO;
        }

        ready.clear();
        boolean hasBackoffs = !backoffUntilTick.isEmpty();
        boolean hasExhausted = !exhaustedInTick.isEmpty();
        int taskId = task.id();
        for (int i = 0; i < allProviders.size(); i++) {
            ProviderHandle<N, P> p = allProviders.get(i);
            if (p.isBusy()) {
                continue;
            }
            if (hasBackoffs || hasExhausted) {
                BackoffKey bk = new BackoffKey(taskId, p.identity());
                if (hasExhausted && exhaustedInTick.contains(bk)) {
                    continue;
                }
                if (hasBackoffs && gameTick < backoffUntilTick.getOrDefault(bk, 0L)) {
                    continue;
                }
            }
            ready.add(p);
        }
        if (ready.isEmpty()) {
            return DispatchOutcome.ZERO;
        }

        int actionsUsed = 0;
        long craftsDispatched = 0L;
        int readyCount = ready.size();

        boolean mixedPriorities = false;
        if (readyCount > 1) {
            int firstPriority = ready.get(0).priority();
            for (int i = 1; i < readyCount; i++) {
                if (ready.get(i).priority() != firstPriority) {
                    mixedPriorities = true;
                    break;
                }
            }
        }
        if (mixedPriorities) {
            ready.sort(Comparator.comparingInt(ProviderHandle<N, P>::priority).reversed());
        }

        int tierStart = 0;
        while (tierStart < readyCount && maxAffordableRuns > 0L && actionsUsed < actionBudget) {
            int tierEnd = readyCount;
            if (mixedPriorities) {
                int tierPriority = ready.get(tierStart).priority();
                tierEnd = tierStart + 1;
                while (tierEnd < readyCount && ready.get(tierEnd).priority() == tierPriority) {
                    tierEnd++;
                }
            }

            int tierSize = tierEnd - tierStart;
            int startOffset = Math.floorMod(rt.roundRobinCursor, tierSize);
            int maxPasses = oneBatchWave ? 1 : 2;
            boolean tierAcceptedAny = false;

            for (int pass = 0; pass < maxPasses && maxAffordableRuns > 0L && actionsUsed < actionBudget; pass++) {
                boolean anyAcceptedInPass = false;
                long fairCap = (pass == 0 && tierSize > 1)
                    ? Math.max(1L, Math.ceilDiv(maxAffordableRuns, tierSize))
                    : maxAffordableRuns;

                for (int offset = 0; offset < tierSize && maxAffordableRuns > 0L && actionsUsed < actionBudget; offset++) {
                    int relIdx = (startOffset + offset) % tierSize;
                    ProviderHandle<N, P> provider = ready.get(tierStart + relIdx);
                    if (provider.isBusy()) {
                        continue;
                    }
                    BackoffKey bk = new BackoffKey(taskId, provider.identity());
                    if (exhaustedInTick.contains(bk)) {
                        continue;
                    }
                    if (!backoffUntilTick.isEmpty() && gameTick < backoffUntilTick.getOrDefault(bk, 0L)) {
                        continue;
                    }

                    long targetRuns = Math.min(maxAffordableRuns, fairCap);
                    int actionsLeft = actionBudget - actionsUsed;

                    if (rt.dynamicLegacy) {
                        long accepted = 0L;
                        long limit = Math.min(targetRuns, actionsLeft);
                        for (long k = 0L; k < limit && !provider.isBusy(); k++) {
                            Map<N, Long> expectedOut = new LinkedHashMap<>();
                            if (!dispatchPort.dispatchDynamicSingle(task.process(), provider, expectedOut)) {
                                exhaustedInTick.add(bk);
                                if (accepted == 0L && !acceptedInTick.contains(bk)) {
                                    applyBackoff(taskId, provider.identity(), gameTick);
                                }
                                break;
                            }
                            recordOutputsInFlight(task, 1L, expectedOut, inventory);
                            accepted++;
                            actionsUsed++;
                        }
                        if (accepted > 0L) {
                            acceptedInTick.add(bk);
                            clearBackoff(taskId, provider.identity());
                            rt.remainingRuns -= accepted;
                            rt.dispatchedRuns += accepted;
                            maxAffordableRuns -= accepted;
                            craftsDispatched += accepted;
                            rt.roundRobinCursor = (relIdx + 1) % tierSize;
                            anyAcceptedInPass = true;
                            tierAcceptedAny = true;
                        }
                    } else if (provider.supportsBatch()) {
                        long cap = provider.maxBatchSize(task.process());
                        long request = Math.min(targetRuns, cap);
                        if (request <= 0L) {
                            exhaustedInTick.add(bk);
                            if (!acceptedInTick.contains(bk)) {
                                applyBackoff(taskId, provider.identity(), gameTick);
                            }
                            continue;
                        }
                        long accepted = Math.min(request, Math.max(0L,
                            provider.pushBatch(task.process(), task.unitInputs(), request)));
                        if (accepted <= 0L) {
                            exhaustedInTick.add(bk);
                            if (!acceptedInTick.contains(bk)) {
                                applyBackoff(taskId, provider.identity(), gameTick);
                            }
                            continue;
                        }
                        acceptedInTick.add(bk);
                        clearBackoff(taskId, provider.identity());
                        commitFixedDispatch(rt, accepted, inventory);
                        actionsUsed++;
                        maxAffordableRuns -= accepted;
                        craftsDispatched += accepted;
                        rt.roundRobinCursor = (relIdx + 1) % tierSize;
                        anyAcceptedInPass = true;
                        tierAcceptedAny = true;
                        if (oneBatchWave) {
                            break;
                        }
                    } else {
                        // Standard AE2 single-craft ICraftingProvider: push up to min(targetRuns, actionsLeft).
                        long limit = Math.min(targetRuns, actionsLeft);
                        long accepted = 0L;
                        for (long k = 0L; k < limit && !provider.isBusy(); k++) {
                            long one = provider.pushBatch(task.process(), task.unitInputs(), 1L);
                            if (one <= 0L) {
                                exhaustedInTick.add(bk);
                                if (accepted == 0L && !acceptedInTick.contains(bk)) {
                                    applyBackoff(taskId, provider.identity(), gameTick);
                                }
                                break;
                            }
                            commitFixedDispatch(rt, 1L, inventory);
                            accepted++;
                            actionsUsed++;
                        }
                        if (accepted > 0L) {
                            acceptedInTick.add(bk);
                            clearBackoff(taskId, provider.identity());
                            maxAffordableRuns -= accepted;
                            craftsDispatched += accepted;
                            rt.roundRobinCursor = (relIdx + 1) % tierSize;
                            anyAcceptedInPass = true;
                            tierAcceptedAny = true;
                        }
                    }
                }
                if (!anyAcceptedInPass) {
                    break;
                }
            }

            if (oneBatchWave && tierAcceptedAny) {
                break;
            }
            tierStart = tierEnd;
        }

        return new DispatchOutcome(actionsUsed, craftsDispatched);
    }

    private long computeMaxAffordableRuns(
        CompiledTask<N, P> task,
        long remainingRuns,
        Map<N, Long> earlierReserved,
        InventoryPort<N> inventory
    ) {
        long affordable = remainingRuns;
        boolean hasReserved = !earlierReserved.isEmpty();
        for (Map.Entry<N, Long> in : task.totalUnitInputs().entrySet()) {
            long unitNeed = in.getValue();
            if (unitNeed <= 0L) {
                continue;
            }
            long stored = inventory.getStored(in.getKey());
            long reserved = hasReserved ? earlierReserved.getOrDefault(in.getKey(), 0L) : 0L;
            long usable = stored - reserved;
            if (usable < unitNeed) {
                return 0L;
            }
            long byKey = usable / unitNeed;
            if (byKey < affordable) {
                affordable = byKey;
            }
        }
        return affordable;
    }

    private void commitFixedDispatch(TaskRuntime<N, P> rt, long accepted, InventoryPort<N> inventory) {
        CompiledTask<N, P> task = rt.task;
        inventoryEpoch++;
        for (Map.Entry<N, Long> in : task.totalUnitInputs().entrySet()) {
            long totalIn = CompiledExecutionPlan.saturatingMul(in.getValue(), accepted);
            if (totalIn > 0L) {
                long extracted = inventory.extractStored(in.getKey(), totalIn);
                if (extracted != totalIn) {
                    throw new IllegalStateException(
                        "Conservation violation extracting " + in.getKey()
                            + ": expected " + totalIn + ", got " + extracted
                    );
                }
                inventory.onKeyChanged(in.getKey());
            }
        }
        for (Map.Entry<N, Long> out : task.unitOutputs().entrySet()) {
            long totalOut = CompiledExecutionPlan.saturatingMul(out.getValue(), accepted);
            if (totalOut > 0L) {
                addPositive(inFlight, out.getKey(), totalOut);
                removePositive(pendingOutputs, out.getKey(), totalOut);
                inventory.onKeyChanged(out.getKey());
            }
        }
        rt.remainingRuns -= accepted;
        rt.dispatchedRuns += accepted;
    }

    private void recordOutputsInFlight(
        CompiledTask<N, P> task,
        long accepted,
        Map<N, Long> actualExpected,
        InventoryPort<N> inventory
    ) {
        inventoryEpoch++;
        for (Map.Entry<N, Long> out : actualExpected.entrySet()) {
            long amt = out.getValue();
            if (amt > 0L) {
                addPositive(inFlight, out.getKey(), amt);
                if (task.unitOutputs().containsKey(out.getKey())) {
                    removePositive(pendingOutputs, out.getKey(), amt);
                }
                inventory.onKeyChanged(out.getKey());
            }
        }
    }

    private void applyBackoff(int taskId, Object providerId, long gameTick) {
        BackoffKey key = new BackoffKey(taskId, providerId);
        int prev = backoffDuration.getOrDefault(key, 0);
        int next = prev <= 0 ? 1 : Math.min(MAX_BACKOFF_TICKS, prev * 2);
        backoffDuration.put(key, next);
        backoffUntilTick.put(key, gameTick + next);
    }

    private void clearBackoff(int taskId, Object providerId) {
        if (backoffDuration.isEmpty() && backoffUntilTick.isEmpty()) {
            return;
        }
        BackoffKey key = new BackoffKey(taskId, providerId);
        backoffDuration.remove(key);
        backoffUntilTick.remove(key);
    }

    private static <N> void addPositive(Map<N, Long> map, N key, long delta) {
        if (delta <= 0L) {
            return;
        }
        map.merge(key, delta, CompiledExecutionPlan::saturatingAdd);
    }

    private static <N> void removePositive(Map<N, Long> map, N key, long delta) {
        if (delta <= 0L) {
            return;
        }
        long prev = map.getOrDefault(key, 0L);
        long next = prev - delta;
        if (next <= 0L) {
            map.remove(key);
        } else {
            map.put(key, next);
        }
    }

    private record DispatchOutcome(int actionsUsed, long craftsDispatched) {
        static final DispatchOutcome ZERO = new DispatchOutcome(0, 0L);
    }
}
