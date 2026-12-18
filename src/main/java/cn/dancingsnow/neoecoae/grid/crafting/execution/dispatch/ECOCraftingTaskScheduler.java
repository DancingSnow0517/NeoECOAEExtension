package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.AEKey;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.hooks.ticking.TickHandler;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.api.me.dispatch.ECOCraftingCpuContext;
import cn.dancingsnow.neoecoae.api.me.dispatch.ECOCraftingDispatchPolicyRegistry;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingInputBuffer;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingInputPreview;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingInputResolver;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingInputTemplateCache;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingRemainderCache;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ECOExecutionRuntime;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;
import cn.dancingsnow.neoecoae.grid.crafting.pattern.ECOProcessingComponentMatching;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns candidate/phase traversal and input resolution. It deliberately exposes only a small pass result to the CPU
 * logic; provider algorithms and FastPath internals live behind {@link ECOCraftingProviderDispatcher}.
 */
public final class ECOCraftingTaskScheduler {
    private static final Logger LOGGER = LoggerFactory.getLogger("neoecoae.dispatch");
    private static final int MIN_NORMAL_PROBES_PER_TICK = 64;

    // A large exact order can contain thousands of task candidates. Walking every
    // candidate in one CPU callback turns a temporary provider stall into a multi-
    // second server tick. The cursor resumes at the next candidate on the next call.
    private static final int MAX_CANDIDATE_INSPECTIONS_PER_EXECUTE = 64;

    private final ECOProviderCursor providerCursor = new ECOProviderCursor();
    private final ECOCraftingInputTemplateCache inputTemplateCache = new ECOCraftingInputTemplateCache();
    private ECOCraftingInputBuffer inputBuffer = new ECOCraftingInputBuffer();
    private final ECOCraftingRemainderCache remainderCache = ECOCraftingRemainderCache.shared();
    private final ECODispatchStallDiagnostics stallDiagnostics = new ECODispatchStallDiagnostics();
    private final ECOCraftingProviderDispatcher providerDispatcher;
    private final List<ECOExecutionRuntime.DispatchCandidate> nativeCandidateBuffer = new ArrayList<>();
    private final Map<FailedCandidateKey, InputAvailabilityEpoch> missingInputFailures =
            new Object2ObjectOpenHashMap<>();
    private final Object2LongMap<AEKey> physicalInsertGenerations = new Object2LongOpenHashMap<>();

    private long physicalInsertGeneration;
    private IPatternDetails resumeDispatchPattern;

    // A successful pattern keeps priority across callbacks until it can no longer dispatch.
    // Keep this separate from the bounded scan cursor used to walk stalled candidates.
    private IPatternDetails preferredDispatchPattern;
    private String lastDispatchReasonSignature;
    private long lastDispatchReasonTick = Long.MIN_VALUE;
    private int sharedRemainingNormalProbes = -1;
    private DispatchPassResult lastPass = DispatchPassResult.EMPTY;

    public ECOCraftingTaskScheduler(ECOCraftingProviderDispatcher providerDispatcher) {
        this.providerDispatcher = providerDispatcher;
    }

    public void resetDispatchState() {
        inputTemplateCache.clear();
        inputBuffer = new ECOCraftingInputBuffer();
        providerCursor.clear();
        resumeDispatchPattern = null;
        preferredDispatchPattern = null;
        resetMissingInputMemo();
    }

    public void reset() {
        resetDispatchState();
        providerDispatcher.reset();
        sharedRemainingNormalProbes = -1;
        lastPass = DispatchPassResult.EMPTY;
        lastDispatchReasonSignature = null;
        lastDispatchReasonTick = Long.MIN_VALUE;
        stallDiagnostics.reset();
    }

    public void bindDiagnostics(UUID jobId, long tick) {
        stallDiagnostics.bind(jobId, tick);
    }

    public void beginResolveTick(long tick) {
        stallDiagnostics.beginResolveTick(tick);
    }

    public void finishResolveTick() {
        stallDiagnostics.finishResolveTick();
    }

    public void check(ExecutingCraftingJob job) {
        stallDiagnostics.check(TickHandler.instance().getCurrentTick(), job);
    }

    public void progress(long tick) {
        stallDiagnostics.progress(tick);
    }

    public void finalDeliveryBlocked(AEKey key, long amount) {
        stallDiagnostics.finalDeliveryBlocked(key, amount);
    }

    public boolean hasPendingTasks(ExecutingCraftingJob current) {
        if (!current.deferredStock.isEmpty() || !current.deferredEmitted.isEmpty()) {
            return true;
        }

        for (var task : current.tasks.values()) {
            if (task.value > 0L) {
                return true;
            }
        }

        return false;
    }

    public void recordPhysicalInsert(AEKey key) {
        if (key == null) {
            return;
        }

        long current = physicalInsertGenerations.getLong(key);
        if (current != Long.MAX_VALUE) {
            physicalInsertGenerations.put(key, current + 1L);
        }

        if (physicalInsertGeneration != Long.MAX_VALUE) {
            physicalInsertGeneration++;
        }
    }

    public void invalidateInputTemplates(@Nullable AEKey key) {
        inputTemplateCache.inventoryChanged(key);
    }

    public void beginSharedProbeBudget(int operationLimit) {
        sharedRemainingNormalProbes = Math.max(MIN_NORMAL_PROBES_PER_TICK, operationLimit);
    }

    public void consumeSharedProbeBudget(int normalProbes) {
        if (sharedRemainingNormalProbes >= 0) {
            sharedRemainingNormalProbes = Math.max(0, sharedRemainingNormalProbes - normalProbes);
        }
    }

    public void endSharedProbeBudget() {
        sharedRemainingNormalProbes = -1;
    }

    public DispatchPassResult lastPass() {
        return lastPass;
    }

    public DispatchPassResult execute(
            int maxPatterns,
            CraftingService craftingService,
            IEnergyService energyService,
            Level level,
            ExecutingCraftingJob current,
            ListCraftingInventory inventory,
            Function<IPatternDetails, Iterable<ICraftingProvider>> providerSupplier,
            BooleanSupplier jobStillActive,
            ECOCraftingCpuContext cpuContext,
            ECOCraftingProviderDispatcher.ECOCraftingNormalPush normalPush
    ) {
        providerCursor.beginPass(craftingService, TickHandler.instance().getCurrentTick());
        providerDispatcher.beginTick(TickHandler.instance().getCurrentTick());
        int ordinaryLimit = Math.max(0, maxPatterns);
        int probeLimit = sharedRemainingNormalProbes >= 0
                ? sharedRemainingNormalProbes
                : Math.max(MIN_NORMAL_PROBES_PER_TICK, ordinaryLimit);
        var budget = new ECOCraftingDispatchBudget(ordinaryLimit, probeLimit);
        stallDiagnostics.beginDispatch(ordinaryLimit, probeLimit);

        int totalPushed = 0;

        // A CPU callback may advance several independent ready tasks. Keep the existing
        // operation limit as the task-start budget so verified provider batches cannot
        // turn one callback into an unbounded walk over the whole execution graph.
        int taskDispatchLimit = Math.max(1, Math.min(MAX_CANDIDATE_INSPECTIONS_PER_EXECUTE, Math.max(0, maxPatterns)));
        int acceptedDispatches = 0;
        BitSet blockedOrderedPhases = new BitSet();

        while (!current.suspended && jobStillActive.getAsBoolean()) {
            var candidates = current.executionRuntime == null
                    ? nativeDispatchCandidates(current)
                    : current.executionRuntime.candidates();
            stallDiagnostics.candidates(candidates.size());
            if (candidates.isEmpty()) {
                preferredDispatchPattern = null;
                logReason(
                        current,
                        null,
                        "no-runnable-candidates",
                        () -> current.executionRuntime == null
                                ? "legacy scheduler has no pending candidate"
                                : current.executionRuntime.describeSchedulingState()
                );
                if (stallDiagnostics.isActive()) {
                    stallDiagnostics.noCandidates(current.executionRuntime != null && hasPendingTasks(current));
                }

                break;
            }

            int start = resumeIndex(candidates);
            blockedOrderedPhases.clear();
            boolean acceptedInPass = false;
            int inspected = 0;

            for (int offset = 0; offset < candidates.size()
                    && inspected < MAX_CANDIDATE_INSPECTIONS_PER_EXECUTE; offset++) {
                int candidateIndex = (start + offset) % candidates.size();
                var candidate = candidates.get(candidateIndex);
                inspected++;
                if (blockedOrderedPhases.get(candidate.phaseIndex())) {
                    continue;
                }

                var progress = current.tasks.get(candidate.pattern());
                if (progress == null || progress.value <= 0L) {
                    logReason(
                            current,
                            candidate,
                            progress == null ? "task-progress-missing" : "task-already-complete",
                            () -> "taskRemaining=" + (progress == null ? "<missing>" : progress.value)
                    );
                    providerCursor.forget(candidate.pattern());
                    releasePreferredPattern(candidate.pattern());
                    continue;
                }

                long allowedCount = Math.min(candidate.maxDispatchCount(), progress.value);
                if (allowedCount <= 0L) {
                    logReason(
                            current,
                            candidate,
                            "dispatch-allowance-empty",
                            () -> "candidateMax=" + candidate.maxDispatchCount() + " taskRemaining=" + progress.value
                    );
                    if (candidate.blocksOrderedPhase()) {
                        stallDiagnostics.phaseBarrier();
                    }

                    releasePreferredPattern(candidate.pattern());
                    continue;
                }

                var pattern = candidate.pattern();

                // The explicit execution runtime owns phase/cycle gating. Legacy jobs retain the growth barrier.
                if (current.executionRuntime == null && !current.canDispatchAfterGrowth(pattern)) {
                    logReason(
                            current,
                            candidate,
                            "legacy-growth-barrier",
                            () -> "pattern is blocked by growth ordering"
                    );
                    stallDiagnostics.phaseBarrier();
                    releasePreferredPattern(pattern);
                    continue;
                }

                FailedCandidateKey failedCandidateKey = current.executionRuntime == null
                        ? null
                        : new FailedCandidateKey(candidate.phaseIndex(), candidate.taskId());
                Set<AEKey> dependencyKeys = current.executionRuntime == null
                        ? Set.of()
                        : current.executionRuntime.inputKeys(candidate.taskId());
                boolean preciseFailureEpoch = failedCandidateKey != null
                        && !dependencyKeys.isEmpty()
                        && current.fuzzyPlanningItemIds.isEmpty()
                        && !ECOCraftingInputPreview.hasReusableTemplates(pattern, remainderCache);
                if (failedCandidateKey != null) {
                    var previousFailure = missingInputFailures.get(failedCandidateKey);
                    if (previousFailure != null
                            && availabilityUnchanged(
                                    previousFailure,
                                    dependencyKeys,
                                    current.executionRuntime,
                                    preciseFailureEpoch
                            )) {
                        logReason(
                                current,
                                candidate,
                                "input-resolution-failed-same-availability",
                                () -> "dependencies=" + dependencyKeys
                        );
                        stallDiagnostics.repeatedFailureSameEpoch();
                        releasePreferredPattern(pattern);
                        if (candidate.blocksOrderedPhase()) {
                            stallDiagnostics.phaseBarrier();
                            blockedOrderedPhases.set(candidate.phaseIndex());
                        }

                        continue;
                    }
                }

                // Exhausted ordinary budgets pause priority; busy/missing providers release it.
                boolean[] providerEligibility = new boolean[2];
                var providers = providerCursor.availableProviders(
                        pattern,
                        () -> providerSupplier.apply(pattern),
                        providerCandidate -> {
                            boolean eligible = providerDispatcher.isEligible(providerCandidate, pattern, budget);
                            providerEligibility[eligible ? 0 : 1] = true;
                            stallDiagnostics.providerConsidered(eligible);
                            return eligible;
                        },
                        (providerCandidate, busy) -> {
                            providerDispatcher.observeProcessingTarget(current, pattern, providerCandidate);
                            stallDiagnostics.provider(pattern, providerCandidate, busy);
                        },
                        (providerCandidate, busy) -> ECOCraftingDispatchPolicyRegistry.isProviderAvailable(
                                cpuContext,
                                providerCandidate,
                                busy
                        )
                );
                if (!providers.hasNext()) {
                    logReason(
                            current,
                            candidate,
                            "no-ready-provider",
                            () -> "provider availability or dispatch policy rejected all providers"
                    );
                    stallDiagnostics.noReadyProvider();
                    if (providerEligibility[0] || !providerEligibility[1]) {
                        releasePreferredPattern(pattern);
                    }

                    if (candidate.blocksOrderedPhase()) {
                        blockedOrderedPhases.set(candidate.phaseIndex());
                    }

                    continue;
                }

                long physicalGenerationBeforeResolve = physicalInsertGeneration;
                long seedGenerationBeforeResolve = current.executionRuntime == null
                        ? 0L
                        : current.executionRuntime.startupSeedGeneration();
                long reloadGenerationBeforeResolve = AE2PatternIntrospection.reloadGeneration();
                var protectedStartupSeed = current.executionRuntime == null
                        ? Map.<AEKey, PlannerAmount>of()
                        : current.executionRuntime.protectedStartupSeed(candidate);
                var inputInventory = current.executionRuntime == null && current.fuzzyPlanningItemIds.isEmpty()
                        ? new ECOCraftingInputPreview(inventory, inputTemplateCache)
                        : new ECOCraftingInputPreview(
                                inventory,
                                pattern,
                                protectedStartupSeed,
                                remainderCache,
                                current.fuzzyPlanningItemIds
                        );
                stallDiagnostics.resolveAttempt();
                var inputBuffer = this.inputBuffer;
                var inputs = ECOCraftingInputResolver.extractPatternInputsFromDisposablePreview(
                        pattern,
                        inputInventory,
                        level,
                        inputBuffer,
                        remainderCache
                );
                if (inputs == null) {
                    releasePreferredPattern(pattern);
                    logReason(
                            current,
                            candidate,
                            "required-inputs-unavailable",
                            () -> "dependencies=" + dependencyKeys + " protectedStartupSeed=" + protectedStartupSeed
                    );
                    stallDiagnostics.resolveFailure();
                    if (failedCandidateKey != null) {
                        boolean stable = physicalGenerationBeforeResolve == physicalInsertGeneration
                                && seedGenerationBeforeResolve == current.executionRuntime.startupSeedGeneration()
                                && reloadGenerationBeforeResolve == AE2PatternIntrospection.reloadGeneration();
                        if (stable) {
                            missingInputFailures.put(
                                    failedCandidateKey,
                                    captureAvailabilityEpoch(
                                            dependencyKeys,
                                            current.executionRuntime,
                                            preciseFailureEpoch
                                    )
                            );
                        } else {
                            missingInputFailures.remove(failedCandidateKey);
                        }
                    }

                    if (stallDiagnostics.isActive()) {
                        var diagnosticInventory = current.executionRuntime == null
                                && current.fuzzyPlanningItemIds.isEmpty()
                                        ? new ECOCraftingInputPreview(inventory)
                                        : new ECOCraftingInputPreview(
                                                inventory,
                                                pattern,
                                                protectedStartupSeed,
                                                remainderCache,
                                                current.fuzzyPlanningItemIds
                                        );
                        stallDiagnostics.missingInputs(pattern, diagnosticInventory);
                    }

                    if (candidate.blocksOrderedPhase()) {
                        stallDiagnostics.phaseBarrier();
                        blockedOrderedPhases.set(candidate.phaseIndex());
                    }

                    continue;
                }

                if (current.executionRuntime != null) {
                    allowedCount = current.executionRuntime.limitCycleBatch(candidate, inputs, inventory, allowedCount);
                }

                var dispatchCandidate = allowedCount == candidate.maxDispatchCount()
                        ? candidate
                        : new ECOExecutionRuntime.DispatchCandidate(
                                candidate.taskId(),
                                candidate.phaseIndex(),
                                pattern,
                                allowedCount,
                                candidate.blocksOrderedPhase(),
                                candidate.orderedStepIndex()
                        );
                var request = new ECOCraftingDispatchRequest(
                        current,
                        dispatchCandidate,
                        pattern,
                        inputs,
                        inputBuffer.outputs(),
                        inputBuffer.remainders(),
                        allowedCount,
                        inventory,
                        level
                );

                long acceptedCrafts;
                boolean[] providerAttempted = {false};
                try (var ignored = ECOProcessingComponentMatching.openDispatch(current.fuzzyPlanningItemIds)) {
                    acceptedCrafts = providerDispatcher.dispatchCandidate(
                            request,
                            providers,
                            budget,
                            energyService,
                            stallDiagnostics,
                            provider -> {
                                providerAttempted[0] = true;
                                providerCursor.advanceAfter(pattern, provider);
                            },
                            () -> resumeDispatchPattern = nextCandidatePattern(candidates, candidateIndex),
                            normalPush
                    );
                }

                if (acceptedCrafts > 0) {
                    totalPushed = addPushed(totalPushed, acceptedCrafts);

                    // Rebuild legal candidates and inputs after each acceptance. Prefer this
                    // pattern without a streak cap; callback/tick budgets still bound the work.
                    preferredDispatchPattern = progress.value > 0L ? pattern : null;
                    resumeDispatchPattern = nextCandidatePattern(candidates, candidateIndex);
                    acceptedDispatches++;
                    acceptedInPass = true;
                    if (failedCandidateKey != null) {
                        missingInputFailures.remove(failedCandidateKey);
                    }

                    break;
                }

                if (current.suspended) {
                    break;
                }

                logReason(
                        current,
                        candidate,
                        "provider-dispatch-not-accepted",
                        () -> "providerAttempted=" + providerAttempted[0] + " allowedCrafts="
                                + dispatchCandidate.maxDispatchCount()
                );
                if (providerAttempted[0]) {
                    releasePreferredPattern(pattern);
                }

                if (candidate.blocksOrderedPhase()) {
                    blockedOrderedPhases.set(candidate.phaseIndex());
                }
            }

            if (!acceptedInPass && inspected > 0 && inspected < candidates.size()) {
                // Preserve progress through a stalled candidate set. This is deliberately
                // separate from provider round-robin state: no provider was accepted.
                resumeDispatchPattern = candidates.get((start + inspected) % candidates.size()).pattern();
            }

            if (!acceptedInPass) {
                break;
            }

            if (acceptedDispatches >= taskDispatchLimit) {
                break;
            }

            // Re-enter with a fresh candidate snapshot so independent tasks can advance
            // in the same CPU callback without allowing an old dependency snapshot to leak.
        }

        lastPass = new DispatchPassResult(totalPushed, budget.normalProbes(), budget.acceptedNormalPushes());
        return lastPass;
    }

    private void logReason(
            ExecutingCraftingJob job,
            @Nullable ECOExecutionRuntime.DispatchCandidate candidate,
            String reason,
            Supplier<String> describeDetails
    ) {
        // Repeated stuck states are summarized once per second per job/reason, while changes log immediately.
        // Accepted-ledger before/after records remain one pair per actual dispatch.
        if (!NEConfig.ecoDispatchWatchdogDebug) {
            return;
        }

        String details = describeDetails.get();
        long tick = TickHandler.instance().getCurrentTick();
        String signature = job.link.getCraftingID() + "/" + reason + "/"
                + (candidate == null ? "-" : candidate.phaseIndex() + "/" + candidate.taskId()) + "/" + details;
        if (signature.equals(lastDispatchReasonSignature)
                && tick >= lastDispatchReasonTick
                && tick - lastDispatchReasonTick < 20L) {
            return;
        }

        lastDispatchReasonSignature = signature;
        lastDispatchReasonTick = tick;
        LOGGER.info(
                "[ECO-DISPATCH-REASON] stage=candidate job={} reason={} phase={} task={} pattern={} details={}",
                job.link.getCraftingID(),
                reason,
                candidate == null ? "<none>" : candidate.phaseIndex(),
                candidate == null ? "<none>" : candidate.taskId(),
                candidate == null ? "<none>" : candidate.pattern().getDefinition(),
                details
        );
    }

    private void releasePreferredPattern(IPatternDetails pattern) {
        if (pattern.equals(preferredDispatchPattern)) {
            preferredDispatchPattern = null;
        }
    }

    private int resumeIndex(List<ECOExecutionRuntime.DispatchCandidate> candidates) {
        if (preferredDispatchPattern != null) {
            for (int i = 0; i < candidates.size(); i++) {
                if (candidates.get(i).pattern().equals(preferredDispatchPattern)) {
                    return i;
                }
            }

            preferredDispatchPattern = null;
        }

        if (resumeDispatchPattern == null) {
            return 0;
        }

        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i).pattern().equals(resumeDispatchPattern)) {
                return i;
            }
        }

        return 0;
    }

    private static IPatternDetails nextCandidatePattern(
            List<ECOExecutionRuntime.DispatchCandidate> candidates,
            int candidateIndex
    ) {
        return candidates.get((candidateIndex + 1) % candidates.size()).pattern();
    }

    private static int addPushed(int current, long accepted) {
        return (int) Math.min(Integer.MAX_VALUE, (long) current + Math.max(0L, accepted));
    }

    private List<ECOExecutionRuntime.DispatchCandidate> nativeDispatchCandidates(ExecutingCraftingJob current) {
        var result = nativeCandidateBuffer;
        result.clear();

        for (var entry : current.tasks.entrySet()) {
            if (entry.getValue().value > 0L) {
                // Native jobs do not consult task ids; the placeholder id is never committed to a runtime.
                result.add(
                        new ECOExecutionRuntime.DispatchCandidate(
                                0,
                                0,
                                entry.getKey(),
                                entry.getValue().value,
                                false
                        )
                );
            }
        }

        return result;
    }

    private void resetMissingInputMemo() {
        missingInputFailures.clear();
        physicalInsertGenerations.clear();
        physicalInsertGeneration = 0L;
    }

    private InputAvailabilityEpoch captureAvailabilityEpoch(
            Set<AEKey> dependencyKeys,
            ECOExecutionRuntime runtime,
            boolean precise
    ) {
        if (!precise) {
            return new InputAvailabilityEpoch(
                    false,
                    physicalInsertGeneration,
                    runtime.startupSeedGeneration(),
                    Object2LongMaps.emptyMap(),
                    Object2LongMaps.emptyMap(),
                    AE2PatternIntrospection.reloadGeneration()
            );
        }

        Object2LongMap<AEKey> physical = new Object2LongOpenHashMap<>(dependencyKeys.size());
        Object2LongMap<AEKey> startupSeeds = new Object2LongOpenHashMap<>(dependencyKeys.size());

        for (AEKey key : dependencyKeys) {
            physical.put(key, physicalInsertGenerations.getLong(key));
            startupSeeds.put(key, runtime.startupSeedGeneration(key));
        }

        // These snapshots are privately owned by the epoch.
        return new InputAvailabilityEpoch(
                precise,
                physicalInsertGeneration,
                runtime.startupSeedGeneration(),
                physical,
                startupSeeds,
                AE2PatternIntrospection.reloadGeneration()
        );
    }

    private boolean availabilityUnchanged(
            InputAvailabilityEpoch previous,
            Set<AEKey> dependencyKeys,
            ECOExecutionRuntime runtime,
            boolean precise
    ) {
        if (previous.reloadGeneration() != AE2PatternIntrospection.reloadGeneration()) {
            return false;
        }

        if (previous.precise() != precise) {
            return false;
        }

        if (!precise) {
            return previous.globalPhysicalInsertGeneration() == physicalInsertGeneration
                    && previous.globalStartupSeedGeneration() == runtime.startupSeedGeneration();
        }

        for (AEKey key : dependencyKeys) {
            if (previous.physicalInsertGenerations().getLong(key) != physicalInsertGenerations.getLong(key)
                    || previous.startupSeedGenerations().getLong(key) != runtime.startupSeedGeneration(key)) {
                return false;
            }
        }

        return true;
    }

    public record DispatchPassResult(int totalPushed, int normalProbes, int acceptedNormalPushes) {
        static final DispatchPassResult EMPTY = new DispatchPassResult(0, 0, 0);
    }

    private record FailedCandidateKey(int phaseIndex, int taskId) {
    }

    private record InputAvailabilityEpoch(
            boolean precise,
            long globalPhysicalInsertGeneration,
            long globalStartupSeedGeneration,
            Object2LongMap<AEKey> physicalInsertGenerations,
            Object2LongMap<AEKey> startupSeedGenerations,
            long reloadGeneration
    ) {
    }
}
