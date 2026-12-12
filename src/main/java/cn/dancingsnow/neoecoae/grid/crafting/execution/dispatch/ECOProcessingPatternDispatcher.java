package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.*;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.KeyCounter;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderLogic;
import cn.dancingsnow.neoecoae.mixins.ae2.accessor.PatternProviderLogicAccessor;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderPatternIntrospection;
import cn.dancingsnow.neoecoae.integration.ae2.ECOUnboundedInputCapacity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission.StopReason;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtNativeBatch;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.gregtech.ECOGregTechProcessingDispatch;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import cn.dancingsnow.neoecoae.integration.advanced_ae.ECOAdvancedAEPatternScaling;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProvider;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;

/**
 * ECO bounds processing batches; AE2LT owns the ramp for its overload providers.
 *
 * <p>The per-tick budget counts provider submissions, never crafts: one counted GT/GTL buffer push carrying a
 * billion copies costs one attempt. Batch size comes from the task, materials, energy, cycle seeds, the target's
 * capacity contract and numeric bounds.
 */
final class ECOProcessingPatternDispatcher {
    private static final long ELIGIBILITY_CACHE_TICKS = 10L;
    private static final int CACHE_CONCURRENCY = 1;
    static final int MAX_ATTEMPTS_PER_TICK = 64;
    /** One continuously accepting pattern may use half of a tick; other ready tasks keep the rest. */
    static final int MAX_ATTEMPTS_PER_PATTERN_PER_TICK = MAX_ATTEMPTS_PER_TICK / 2;
    static final int MAX_ATTEMPTS_PER_VISIT = 32;
    private static final List<String> DIRECTIONAL_ACCESSORS =
        List.of("getProviderMode", "getWirelessDispatchMode", "getPushDirection");
    private final ECOCraftingCPULogic owner;
    private final ECOCraftingEnergyTransaction energy;
    private final ECOCraftingDispatchAccounting accounting;
    private final Map<ICraftingProvider, Map<IPatternDetails, ProbeState>> states =
            new com.google.common.collect.MapMaker().concurrencyLevel(CACHE_CONCURRENCY).weakKeys().makeMap();
    private final Map<ICraftingProvider, Reference2ObjectOpenHashMap<IPatternDetails, Eligibility>> eligibility = new Reference2ObjectOpenHashMap<>();
    private final Reference2IntOpenHashMap<IPatternDetails> patternAttempts = new Reference2IntOpenHashMap<>();
    private long tick = Long.MIN_VALUE;
    private int attempts;

    ECOProcessingPatternDispatcher(ECOCraftingCPULogic owner, ECOCraftingEnergyTransaction energy,
            ECOCraftingDispatchAccounting accounting) { this.owner = owner; this.energy = energy; this.accounting = accounting; }
    void beginTick(long gameTick) { if (tick != gameTick) { tick = gameTick; attempts = 0; patternAttempts.clear(); } }
    void reset() { eligibility.clear(); patternAttempts.clear(); tick = Long.MIN_VALUE; attempts = 0; }

    boolean isScaledAttemptBudgetExhausted() {
        return attempts >= MAX_ATTEMPTS_PER_TICK;
    }

    /** A pattern that used its share pauses until the next tick; this is not a provider failure. */
    boolean isScaledAttemptBudgetExhausted(IPatternDetails pattern) {
        return isScaledAttemptBudgetExhausted() || patternAttempts.getInt(pattern) >= MAX_ATTEMPTS_PER_PATTERN_PER_TICK;
    }

    /** Whether a batch-capable provider may still receive a submission for this pattern this tick. */
    boolean mayAttemptBatch(ICraftingProvider provider, IPatternDetails pattern) {
        if (isScaledAttemptBudgetExhausted(pattern) || provider instanceof ECOParallelCraftingProvider
                || ECOExternalProviderBlocking.isEnabled(provider)) return false;
        var byPattern = eligibility.get(provider);
        var cached = byPattern == null ? null : byPattern.get(pattern);
        if (cached != null && tick - cached.tick() < ELIGIBILITY_CACHE_TICKS) return cached.supported();
        return ECOGregTechProcessingDispatch.isBatchProvider(provider) || ECOAe2LtNativeBatch.isProvider(provider)
                || provider instanceof PatternProviderLogic || ECOAdvancedAEPatternScaling.isProvider(provider)
                || hasProviderLogic(provider);
    }

    boolean claimFallbackAttempt(IPatternDetails pattern) {
        if (isScaledAttemptBudgetExhausted(pattern)) return false;
        claimAttempt(pattern);
        return true;
    }

    private void claimAttempt(IPatternDetails pattern) {
        attempts++;
        patternAttempts.addTo(pattern, 1);
    }

    boolean isScaledDispatchDeferred(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var byPattern = states.get(provider);
        var state = byPattern == null ? null : byPattern.get(request.pattern());
        return state != null && tick < state.nextDispatchTick;
    }

    boolean isScaledFallbackDeferred(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var byPattern = states.get(provider);
        var state = byPattern == null ? null : byPattern.get(request.pattern());
        return state != null && tick < state.nextFallbackTick;
    }
    boolean supportsScaledDispatchCached(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        if (cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade.takesPrecedenceOverScaling(provider)) return false;
        Reference2ObjectOpenHashMap<IPatternDetails, Eligibility> byPattern = eligibility.computeIfAbsent(provider,
                ignored -> new Reference2ObjectOpenHashMap<>());
        Eligibility cached = byPattern.get(request.pattern());
        if (cached != null && tick - cached.tick() < ELIGIBILITY_CACHE_TICKS) return cached.supported();
        boolean supported = supportsScaledDispatch(request, provider);
        byPattern.put(request.pattern(), new Eligibility(tick, supported));
        return supported;
    }
    /** Learns from fully inserted chunks; target saturation ends a visit without erasing its successes. */
    @Nullable ECOCraftingDispatchResult tryScaledDispatch(ECOCraftingDispatchRequest request,
            ICraftingProvider provider, double onePower, IEnergyService service,
            Consumer<ICraftingProvider> mark, ECOCraftingProviderDispatcher.ECOCraftingNormalPush normalPush) {
        if (ECOExternalProviderBlocking.isEnabled(provider)
                || isScaledAttemptBudgetExhausted(request.pattern()) || isScaledDispatchDeferred(request, provider)
                || !supportsScaledDispatchCached(request, provider)) return null;
        var nativeBatch = ECOAe2LtNativeBatch.open(provider);
        long transportLimit = nativeBatch == null ? Long.MAX_VALUE : nativeBatch.capacity(request.pattern());
        if (transportLimit <= 1L) return null;
        double planningPower = onePower;
        double idleReserve = 0.0;
        if (nativeBatch != null) {
            var quote = nativeBatch.powerBudget(owner == null ? null : owner.cpu.getGrid(), request.inputs());
            if (quote == null) return null;
            planningPower += quote.perCraft();
            idleReserve = quote.idleReserve();
        }
        boolean gtBatch = nativeBatch == null && ECOGregTechProcessingDispatch.isBatchProvider(provider);
        Object logic = nativeBatch == null ? providerLogic(provider) : null;
        Object gtTarget = logic == null ? provider : logic;
        var inputScaling = nativeBatch == null ? ECOGregTechProcessingDispatch.inputScaling(gtTarget)
                : ECOBatchInputScaling.LINEAR;
        // GTL's provider limit includes its own auto-expand switch and policy. ECO jobs
        // learn from actual acceptance instead. Native buffers retain their physical
        // overflow guard; a configuration item must travel once with the whole batch.
        boolean atomicBatch = gtBatch || java.util.Arrays.stream(request.inputs())
                .anyMatch(counter -> counter.keySet().stream().anyMatch(inputScaling.perBatch()));
        boolean advancedPattern = nativeBatch == null && ECOAdvancedAEPatternScaling.isAdvancedPattern(request.pattern());
        var overload = ECOOverloadCpuAccountingBridge.prepare(owner, request.pattern(),
                request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(), request.job().waitingFor.list);
        if (!overload.canDispatch()) return null;
        ProbeState state = nativeBatch == null ? states.computeIfAbsent(provider, ignored ->
                new com.google.common.collect.MapMaker().concurrencyLevel(CACHE_CONCURRENCY).weakKeys().<IPatternDetails, ProbeState>makeMap())
                .computeIfAbsent(request.pattern(), x -> new ProbeState()) : null;
        // Atomic GT/GTL buffers take the whole remainder; their capacity contract below bounds the chunk.
        long limit = request.allowedCrafts();
        var ramp = state == null ? null : state.new Run();
        var planning = ECOBatchDispatchPlanning.prepare(request, provider, inputScaling);
        var outputsPerCraft = ECOFastPathStacks.copyCounter(request.outputs());
        var remaindersPerCraft = ECOFastPathStacks.copyCounter(request.remainders());
        IPatternDetails cachedExecutionPattern = null;
        long cachedCopies = 0;
        int visitAttempts = 0;
        long remaining = limit;
        while (remaining > 0L && !isScaledAttemptBudgetExhausted(request.pattern())
                && visitAttempts < MAX_ATTEMPTS_PER_VISIT && !provider.isBusy()) {
            visitAttempts++;
            if (ramp != null) claimAttempt(request.pattern());
            boolean direct = atomicBatch || (ramp != null && !state.adaptive
                    && ECOUnboundedInputCapacity.route(logic, request.inputs()) != ECOUnboundedInputCapacity.Route.BUFFERABLE);
            long offer = Math.min(ramp == null ? remaining : ramp.offer(remaining, direct, tick), transportLimit);
            var plan = planning.plan(offer, remaining, planningPower, idleReserve, service, ECOBatchMode.LINEAR);
            if (plan == null) {
                if (ramp != null) ramp.pause(tick);
                break;
            }
            if (gtBatch) {
                long capacity = ECOGregTechProcessingDispatch.maxOperations(gtTarget, request.pattern(),
                        request.inputs(), plan.craftCount());
                if (capacity == 0) {
                    state.nextDispatchTick = state.nextFallbackTick = tick + 1;
                    break;
                }
                if (capacity < plan.craftCount()) {
                    plan = planning.plan(capacity, remaining, onePower, service, ECOBatchMode.LINEAR);
                    if (plan == null) break;
                }
            }
            offer = plan.craftCount();
            if (nativeBatch != null) {
                if (offer <= 1L) break;
                claimAttempt(request.pattern());
            } else if (cachedCopies != offer) {
                cachedExecutionPattern = offer == 1 ? request.pattern()
                        : advancedPattern ? ECOAdvancedAEPatternScaling.scale(request.pattern(), offer)
                        : new ECOProcessingExecutionPattern(request.pattern(), offer, inputScaling);
                cachedCopies = offer;
            }
            IPatternDetails executionPattern = cachedExecutionPattern;
            var dispatchPlan = plan;
            ECOBatchAdmission admission;
            try {
                admission = ECOBatchExecutor.execute(plan, request.inputs(), request.outputs(), request.remainders(),
                        request.inventory(), request.level(), request.job().link.getCraftingID(),
                        () -> energy.reserve(service, onePower, dispatchPlan.craftCount()), batch -> {
                            mark.accept(provider);
                            if (nativeBatch != null) {
                                return nativeBatch.submit(request.pattern(), request.inputs(), batch.craftCount());
                            }
                            if (gtBatch) {
                                return ECOGregTechProcessingDispatch.pushBuffer(provider, request.pattern(),
                                        executionPattern, batch.inputCounters())
                                        ? ECOBatchAdmission.accepted(batch.craftCount(), batch.craftCount(), StopReason.NONE)
                                        : ECOBatchAdmission.rejected(provider.isBusy()
                                                ? StopReason.TARGET_UNAVAILABLE : StopReason.CAPACITY);
                            }
                            if (executionPattern == null) return ECOBatchAdmission.rejected(StopReason.TARGET_UNAVAILABLE);
                            var scaledRequest = new ECOCraftingDispatchRequest(request.job(), request.candidate(), executionPattern,
                                    batch.inputCounters(), batch.outputCounter(), batch.remainderCounter(),
                                    batch.craftCount(), request.inventory(), request.level());
                            if (!normalPush.push(scaledRequest, provider)) {
                                return ECOBatchAdmission.rejected(provider.isBusy()
                                        ? StopReason.TARGET_UNAVAILABLE : StopReason.CAPACITY);
                            }
                            boolean inserted = fullyInserted(logic);
                            return ECOBatchAdmission.accepted(batch.craftCount(), inserted ? batch.craftCount() : 0L,
                                    inserted ? StopReason.NONE : StopReason.BUFFERED);
                        }, inputScaling);
            } catch (ECOIndeterminateBatchException failure) {
                request.job().failPermanently("AMBIGUOUS_SCALED_PROVIDER_OWNERSHIP");
                return null;
            } catch (RuntimeException failure) {
                request.job().failPermanently("SCALED_BATCH_SETTLEMENT_FAILURE");
                throw failure;
            }
            if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
                if (ramp != null && ramp.record(offer, admission, tick)) continue;
                break;
            }
            try {
                overload.registerAccepted(admission.acceptedCrafts());
                accounting.apply(request, scaledResult(outputsPerCraft, remaindersPerCraft,
                        admission.acceptedCrafts()), () -> {}, provider);
            } catch (RuntimeException failure) {
                request.job().failPermanently("POST_ACCEPT_PROCESSING_ACCOUNTING_FAILURE");
                throw failure;
            }
            remaining -= admission.acceptedCrafts();
            if (ramp == null || !ramp.record(offer, admission, tick)) break;
        }
        // Every accepted chunk is already settled. The caller only consumes the accepted count;
        // rebuilding aggregate long stacks here would overflow perfectly valid exact orders.
        long accepted = limit - remaining;
        return accepted > 0L ? ECOCraftingDispatchResult.batch(accepted, List.of(), List.of()) : null;
    }

    private static ECOCraftingDispatchResult scaledResult(List<GenericStack> outputsPerCraft,
            List<GenericStack> remaindersPerCraft, long copies) {
        return ECOCraftingDispatchResult.batch(copies,
                ECOBatchCraftingHelper.multiply(outputsPerCraft, copies),
                ECOBatchCraftingHelper.multiply(remaindersPerCraft, copies));
    }

    private static boolean fullyInserted(Object logic) {
        if (ECOAdvancedAEPatternScaling.isProvider(logic)) return !((ICraftingProvider) logic).isBusy();
        return logic instanceof PatternProviderLogicAccessor accessor && accessor.neoecoae$getSendList().isEmpty();
    }

    private static boolean isProcessingPattern(Object pattern) {
        return pattern instanceof AEProcessingPattern || ECOAdvancedAEPatternScaling.isAdvancedPattern(pattern);
    }

    private static Object providerLogic(ICraftingProvider provider) {
        if (provider instanceof PatternProviderLogic || ECOAdvancedAEPatternScaling.isProvider(provider)) return provider;
        try {
            var accessor = ProcessingReflection.publicNoArgMethod(provider.getClass(), "getLogic");
            return accessor == null ? null : accessor.invoke(provider);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    private static boolean hasProviderLogic(ICraftingProvider provider) {
        try {
            return ProcessingReflection.publicNoArgMethod(provider.getClass(), "getLogic") != null;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /**
     * Selects providers for aggregate submission. AE2LT uses its native counted
     * transport; ordinary providers receive an execution view preserving sparse input order.
     * Acceptance transfers the entire chunk; the send buffer separately determines capacity proof.
     */
    static boolean supportsScaledDispatch(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) return false;
        if (provider instanceof ECOParallelCraftingProvider) return false;
        if (ECOGregTechProcessingDispatch.isBatchProvider(provider)) {
            return request.pattern().supportsPushInputsToExternalInventory()
                    && request.pattern().getInputs().length > 0 && request.pattern().getOutputs().length > 0
                    && ECOGregTechProcessingDispatch.supportsInputs(request.inputs());
        }
        if (ECOAe2LtNativeBatch.isProvider(provider)) {
            return ECOAe2LtNativeBatch.open(provider) != null
                    && isProcessingPattern(ECOProviderPatternIntrospection.unwrap(request.pattern()))
                    && request.pattern().getInputs().length > 0 && request.pattern().getOutputs().length > 0
                    && request.pattern().supportsPushInputsToExternalInventory();
        }
        // A successful push can still own overflow. Require a live observation of AE2's send buffer.
        Object providerLogic = providerLogic(provider);
        boolean ae2Logic = providerLogic instanceof PatternProviderLogic
                && providerLogic instanceof PatternProviderLogicAccessor;
        boolean advancedLogic = ECOAdvancedAEPatternScaling.isProvider(providerLogic);
        if (!ae2Logic && !advancedLogic) return false;
        IPatternDetails base = ECOProviderPatternIntrospection.unwrap(request.pattern());
        if (!isProcessingPattern(base)
                || (ECOAdvancedAEPatternScaling.isAdvancedPattern(base) && !advancedLogic)
                || base != request.pattern()
                || request.pattern().getInputs().length == 0
                || request.pattern().getOutputs().length == 0
                || !request.pattern().supportsPushInputsToExternalInventory()) return false;
        // Known directional/wireless provider modes split one push across targets and are not atomic here.
        for (String method : DIRECTIONAL_ACCESSORS) {
            try {
                var accessor = ProcessingReflection.publicNoArgMethod(provider.getClass(), method);
                if (accessor == null) continue;
                Object value = accessor.invoke(provider);
                if (value != null && !value.toString().equalsIgnoreCase("NORMAL")) return false;
            } catch (ReflectiveOperationException | RuntimeException unavailable) { return false; }
        }
        return true;
    }

    private record Eligibility(long tick, boolean supported) { }
    static final class ProbeState {
        private static final int MIN_INTERVAL = 20;
        private static final int MAX_INTERVAL = 320;
        long remembered;
        long upper;
        long nextProbeTick;
        private int steadySuccesses;
        long nextDispatchTick = Long.MIN_VALUE;
        long nextFallbackTick = Long.MIN_VALUE;
        private long lastSuccess = Long.MIN_VALUE;
        private int interval = MIN_INTERVAL;
        private int misses;
        private boolean adaptive;

        private long candidate(long tick) {
            if (remembered == 0) return 1;
            long growth = remembered >= Integer.MAX_VALUE / 4L ? Integer.MAX_VALUE : remembered * 4;
            if (upper == 0 || upper > growth) return growth;
            if (upper - remembered > 1) return remembered + (upper - remembered) / 2;
            return steadySuccesses >= 4 && tick >= nextProbeTick && lastSuccess != tick ? upper : remembered;
        }

        private void narrow(long rejected, long tick) {
            if (upper == 0 || rejected < upper) upper = rejected;
            if (upper - remembered == 1) {
                steadySuccesses = 0;
                nextProbeTick = tick + interval;
                interval = Math.min(MAX_INTERVAL, interval * 2);
            }
        }

        final class Run {
            long owned;
            private boolean recovery;
            private boolean single;
            private boolean full;

            long offer(long remaining, boolean direct, long tick) {
                full = direct && !adaptive && !single;
                if (full) return remaining;
                long target = single ? 1 : recovery ? Math.max(1, remembered) : candidate(tick);
                return Math.min(remaining, target);
            }

            void pause(long tick) {
                nextDispatchTick = nextFallbackTick = tick + 1;
            }

            boolean record(long offered, ECOBatchAdmission admission, long tick) {
                boolean filled = owned > 0 || lastSuccess == tick;
                owned += admission.acceptedCrafts();
                if (admission.canRepeatSingle()) {
                    single = true;
                    return true;
                }
                long inserted = admission.fullyInsertedCrafts();
                if (inserted > 0 && !full && !single && inserted >= remembered) {
                    adaptive = true;
                    misses = 0;
                    if (inserted > remembered) {
                        remembered = inserted;
                        interval = MIN_INTERVAL;
                        if (remembered >= upper) upper = 0;
                        else if (upper - remembered == 1) narrow(upper, tick);
                    } else if (inserted == offered && steadySuccesses < 4) {
                        steadySuccesses++;
                    }
                }
                if (inserted == offered) {
                    lastSuccess = tick;
                    if (!admission.canContinue() || recovery) {
                        pause(tick);
                        return false;
                    }
                    return true;
                }
                boolean rejected = admission.status() == ECOBatchAdmission.Status.REJECTED
                        && admission.stopReason() == StopReason.CAPACITY;
                boolean limited = admission.acceptedCrafts() > 0 && (admission.stopReason() == StopReason.BUFFERED
                        || admission.stopReason() == StopReason.CAPACITY);
                if (filled || single || recovery || (!rejected && !limited)) {
                    pause(tick);
                    return false;
                }
                if (offered > remembered && offered > 1) {
                    adaptive = true;
                    narrow(offered, tick);
                } else if (offered == remembered && offered > 1 && ++misses >= 3) {
                    upper = offered;
                    remembered = 0;
                    misses = 0;
                    interval = MIN_INTERVAL;
                }
                if (!rejected || offered <= 1) {
                    pause(tick);
                    return false;
                }
                recovery = remembered > 0;
                single = offered <= remembered;
                return true;
            }
        }
    }
}
