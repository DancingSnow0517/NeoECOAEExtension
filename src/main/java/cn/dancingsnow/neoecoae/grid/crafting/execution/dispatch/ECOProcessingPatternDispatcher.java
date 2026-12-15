package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.hooks.ticking.TickHandler;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOPatternPushDiagnostics;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingProviderDispatcher.ECOCraftingNormalPush;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingProviderDispatcher.Result;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission.StopReason;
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
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtDirectDispatch;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCallbacks;
import cn.dancingsnow.neoecoae.integration.mmcr.ECOMmcrPatternDispatch;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import cn.dancingsnow.neoecoae.integration.ae2.ECOUnboundedInputCapacity;
import cn.dancingsnow.neoecoae.integration.mekenergistics.ECOMekEnergisticsBatchCapability;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.common.ECOProcessingBatch;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import cn.dancingsnow.neoecoae.integration.advanced_ae.ECOAdvancedAEPatternScaling;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProvider;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/**
 * ECO owns processing batch growth; optional adapters only transport the selected batch.
 *
 * <p>The per-tick budget counts provider submissions, never crafts: one counted submission carrying a billion
 * copies costs one attempt. Batch size comes from the task, materials, energy, cycle seeds, the target's
 * capacity and numeric bounds.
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

    boolean isEligible(ICraftingProvider provider, IPatternDetails pattern, ECOCraftingDispatchBudget budget,
            ECOCraftingFastPathDispatcher fastPath) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) {
            return budget.canAttemptOrdinary() || ECOAe2LtDirectDispatch.canBatchWhileBlocking(provider);
        }
        return budget.canAttemptOrdinary()
                || fastPath.supportsBatch(provider)
                || ECOParallelCraftingProviders.find(provider) != null
                || ECOAe2LtDirectDispatch.open(provider) != null
                || processingBatch(provider) != null
                || mayAttemptScaledDispatch(provider, pattern);
    }

    private boolean mayAttemptScaledDispatch(ICraftingProvider provider, IPatternDetails pattern) {
        if (isScaledAttemptBudgetExhausted(pattern) || provider instanceof ECOParallelCraftingProvider) return false;
        var byPattern = eligibility.get(provider);
        var cached = byPattern == null ? null : byPattern.get(pattern);
        if (cached != null && tick - cached.tick() < ELIGIBILITY_CACHE_TICKS) return cached.supported();
        return provider instanceof PatternProviderLogic || ECOAdvancedAEPatternScaling.isProvider(provider)
                || hasProviderLogic(provider);
    }

    private void claimAttempt(IPatternDetails pattern) {
        attempts++;
        patternAttempts.addTo(pattern, 1);
    }

    @Nullable private ProbeState probeState(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var byPattern = states.get(provider);
        return byPattern == null ? null : byPattern.get(request.pattern());
    }

    private boolean isScaledDispatchDeferred(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var state = probeState(request, provider);
        return state != null && tick < state.nextDispatchTick;
    }

    private boolean isScaledFallbackDeferred(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var state = probeState(request, provider);
        return state != null && tick < state.nextFallbackTick;
    }

    @Nullable Result dispatchOrFallback(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            boolean blocking, double singlePower, IEnergyService energyService, ECOCraftingDispatchBudget budget,
            ECODispatchStallDiagnostics diagnostics, Consumer<ICraftingProvider> markProviderAttempt,
            Runnable markNormalResume, ECOCraftingNormalPush normalPush, Supplier<@Nullable Result> otherBatches) {
        // Processing providers get the CPU-owned batch attempt before other optional dispatch paths.
        var processingResult = blocking ? null : tryDispatch(
                request, provider, singlePower, energyService, markProviderAttempt);
        if (processingResult != null) {
            return Result.accepted(processingResult.acceptedCrafts(), true);
        }
        if (request.job().suspended) return Result.none();
        // Native batch providers already own their one-copy fallback and target recovery.
        if (!blocking && supports(provider, request.pattern())) {
            // Exhausted submissions pause this pattern until the next tick; the provider did not fail.
            if (isScaledAttemptBudgetExhausted(request.pattern())) diagnostics.budget();
            return null;
        }

        // Keep blocking in force for every other batch path. AE2LT's direct transport checks
        // each physical target against its canonical pattern before accepting a scaled chunk.
        boolean scaledProvider = (!blocking || ECOAe2LtDirectDispatch.canBatchWhileBlocking(provider))
                && supportsScaledDispatchCached(request, provider);
        if (scaledProvider) {
            if (isScaledAttemptBudgetExhausted(request.pattern())) {
                diagnostics.budget();
                return null;
            }
            if (isScaledFallbackDeferred(request, provider)) return null;
            if (!isScaledDispatchDeferred(request, provider)) {
                var scaledProcessingResult = tryScaledDispatch(
                        request, provider, singlePower, energyService, markProviderAttempt, normalPush);
                if (scaledProcessingResult != null) {
                    return Result.accepted(scaledProcessingResult.acceptedCrafts(), true);
                }
                if (request.job().suspended) return Result.none();
                if (isScaledFallbackDeferred(request, provider)) return null;
            }
            // A definite size rejection may still use AE2's ordinary one-copy contract.
            // Scheduling/resource pauses cannot bypass their gate through that fallback.
        }

        var other = otherBatches.get();
        if (other != null) return other;

        // Only definite non-acceptance can reach the normal one-copy fallback.
        if (!budget.canAttemptOrdinary()) {
            diagnostics.budget();
            return null;
        }

        var plan = ECOBatchDispatchPlanning.plan(request, provider, 1, 1, singlePower,
                energyService, ECOBatchMode.SINGLE);
        if (plan == null) return null;
        var overload = ECOOverloadCpuAccountingBridge.prepare(
                owner, request.pattern(), request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(),
                request.job().waitingFor.list);
        if (!overload.canDispatch()) return null;
        if (scaledProvider) {
            if (isScaledAttemptBudgetExhausted(request.pattern())) {
                diagnostics.budget();
                return null;
            }
            claimAttempt(request.pattern());
        }
        ECOBatchAdmission admission;
        try {
            admission = ECOBatchExecutor.execute(plan, request.inputs(), request.outputs(), request.remainders(),
                    request.inventory(), request.level(), request.job().link.getCraftingID(),
                    () -> energy.reserve(energyService, singlePower, plan.craftCount()), batch -> {
                        markProviderAttempt.accept(provider);
                        budget.recordNormalProbe();
                        diagnostics.probe();
                        markNormalResume.run();
                        if (diagnostics.isActive()) clearProviderDiagnostics(provider);
                        var single = new ECOCraftingDispatchRequest(request.job(), request.candidate(),
                                batch.identity().originalPattern(), batch.inputCounters(), batch.outputCounter(),
                                batch.remainderCounter(), batch.craftCount(), request.inventory(), request.level());
                        return normalPush.push(single, provider)
                                ? ECOBatchAdmission.accepted(1, false) : ECOBatchAdmission.rejected();
                    });
        } catch (ECOIndeterminateBatchException failure) {
            ECOCraftingProviderDispatcher.failAmbiguousDispatch(request, provider, "ordinary", failure);
            return Result.none();
        } catch (RuntimeException failure) {
            request.job().failPermanently("ORDINARY_BATCH_SETTLEMENT_FAILURE");
            throw failure;
        }
        if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
            if (scaledProvider) {
                var state = probeState(request, provider);
                if (state != null) state.nextFallbackTick = Math.max(tick + 1, state.nextDispatchTick);
            }
            diagnostics.pushRejected(request.pattern(), provider);
            return null;
        }
        try {
            overload.registerAccepted(1L);
            accounting.apply(request, ECOCraftingDispatchResult.single(request.outputs(), request.remainders()),
                    budget::recordAcceptedNormalPush, provider);
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_ORDINARY_ACCOUNTING_FAILURE");
            throw failure;
        }
        diagnostics.progress(TickHandler.instance().getCurrentTick());
        return Result.accepted(1L, false);
    }

    private static void clearProviderDiagnostics(ICraftingProvider provider) {
        if (provider instanceof ECOPatternPushDiagnostics diagnostics) {
            try {
                diagnostics.neoecoae$clearPushDiagnostics();
            } catch (RuntimeException ignored) {
                // Observability must not prevent dispatch or interfere with ownership transfer.
            }
        }
    }

    private boolean supportsScaledDispatchCached(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        if (ECOParallelCraftingProviders.ownsJobPush(provider)) return false;
        Reference2ObjectOpenHashMap<IPatternDetails, Eligibility> byPattern = eligibility.computeIfAbsent(provider,
                ignored -> new Reference2ObjectOpenHashMap<>());
        Eligibility cached = byPattern.get(request.pattern());
        if (cached != null && tick - cached.tick() < ELIGIBILITY_CACHE_TICKS) return cached.supported();
        boolean supported = supportsScaledDispatch(request, provider);
        byPattern.put(request.pattern(), new Eligibility(tick, supported));
        return supported;
    }
    private boolean supports(ICraftingProvider provider, IPatternDetails pattern) {
        return processingBatch(provider) != null
                && isProcessingPattern(ECOProviderPatternIntrospection.unwrap(pattern));
    }

    @Nullable private ECOCraftingDispatchResult tryDispatch(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            double onePower, IEnergyService service, Consumer<ICraftingProvider> mark) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) return null;
        var batchProvider = processingBatch(provider);
        if (batchProvider == null) return null;
        IPatternDetails base = ECOProviderPatternIntrospection.unwrap(request.pattern());
        if (!isProcessingPattern(base)) return null;
        var overload = ECOOverloadCpuAccountingBridge.prepare(owner, request.pattern(),
                request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(), request.job().waitingFor.list);
        if (!overload.canDispatch() || isScaledAttemptBudgetExhausted(request.pattern())) return null;
        // The counted queue takes one-copy inputs plus a count: its own capacity, not a craft budget, bounds it.
        long cap = batchProvider.inspect(request.pattern(), request.inputs(), request.allowedCrafts());
        var plan = ECOBatchDispatchPlanning.plan(request, provider, cap, Long.MAX_VALUE, onePower, service,
                ECOBatchMode.LINEAR);
        if (plan == null) return null;
        claimAttempt(request.pattern());
        ECOBatchAdmission admission;
        try {
            admission = ECOBatchExecutor.execute(plan, request.inputs(), request.outputs(), request.remainders(),
                    request.inventory(), request.level(), request.job().link.getCraftingID(),
                    () -> energy.reserve(service, onePower, plan.craftCount()), batch -> {
                        mark.accept(provider);
                        // Native APIs take one-copy counters plus a count; the materializer owns the total debit.
                        var prototype = new KeyCounter[request.inputs().length];
                        for (int i = 0; i < prototype.length; i++) {
                            prototype[i] = new KeyCounter();
                            prototype[i].addAll(request.inputs()[i]);
                        }
                        long leftover = batchProvider.submit(batch.identity().originalPattern(), prototype, batch.craftCount());
                        if (leftover < 0 || leftover > batch.craftCount()) return ECOBatchAdmission.indeterminate();
                        long accepted = batch.craftCount() - leftover;
                        return accepted == 0 ? ECOBatchAdmission.rejected()
                                : ECOBatchAdmission.accepted(accepted, leftover == 0);
                    });
        } catch (ECOIndeterminateBatchException failure) {
            request.job().failPermanently("AMBIGUOUS_PROCESSING_PROVIDER_OWNERSHIP");
            return null;
        } catch (RuntimeException failure) {
            request.job().failPermanently("PROCESSING_BATCH_SETTLEMENT_FAILURE");
            throw failure;
        }
        if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) return null;
        long totalAccepted = admission.acceptedCrafts();
        var result = ECOCraftingDispatchResult.batch(totalAccepted,
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.outputs()), totalAccepted),
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.remainders()), totalAccepted));
        try {
            overload.registerAccepted(totalAccepted);
            accounting.apply(request, result, () -> {}, provider);
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_PROCESSING_ACCOUNTING_FAILURE");
            throw failure;
        }
        return result;
    }

    /** Learns from fully inserted chunks; target saturation ends a visit without erasing its successes. */
    @Nullable private ECOCraftingDispatchResult tryScaledDispatch(ECOCraftingDispatchRequest request,
            ICraftingProvider provider, double onePower, IEnergyService service,
            Consumer<ICraftingProvider> mark, ECOCraftingNormalPush normalPush) {
        var direct = ECOAe2LtDirectDispatch.open(provider);
        if (blocksScaledDispatch(provider, direct)
                || isScaledAttemptBudgetExhausted(request.pattern()) || isScaledDispatchDeferred(request, provider)
                || !supportsScaledDispatchCached(request, provider)) return null;
        var mmcr = direct == null ? ECOMmcrPatternDispatch.open(provider, request.pattern()) : null;
        Object logic = direct == null && mmcr == null ? providerLogic(provider) : null;
        boolean advancedPattern = direct == null && mmcr == null && ECOAdvancedAEPatternScaling.isAdvancedPattern(request.pattern());
        long transportLimit = direct == null ? Long.MAX_VALUE : direct.maxBatchSize(request.pattern());
        var overload = ECOOverloadCpuAccountingBridge.prepare(owner, request.pattern(),
                request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(), request.job().waitingFor.list);
        if (!overload.canDispatch()) return null;
        ProbeState state = states.computeIfAbsent(provider, ignored ->
                new com.google.common.collect.MapMaker().concurrencyLevel(CACHE_CONCURRENCY).weakKeys().<IPatternDetails, ProbeState>makeMap())
                .computeIfAbsent(request.pattern(), x -> new ProbeState());
        long limit = request.allowedCrafts();
        var ramp = state.new Run();
        var planning = ECOBatchDispatchPlanning.prepare(request, provider);
        var outputsPerCraft = ECOFastPathStacks.copyCounter(request.outputs());
        var remaindersPerCraft = ECOFastPathStacks.copyCounter(request.remainders());
        IPatternDetails cachedExecutionPattern = null;
        long cachedCopies = 0;
        int visitAttempts = 0;
        while (ramp.owned < limit && !isScaledAttemptBudgetExhausted(request.pattern())
                && visitAttempts < MAX_ATTEMPTS_PER_VISIT && !provider.isBusy()
                && !blocksScaledDispatch(provider, direct)) {
            claimAttempt(request.pattern());
            visitAttempts++;
            long remaining = limit - ramp.owned;
            var route = ECOUnboundedInputCapacity.route(logic, request.inputs());
            boolean declaredCapacity = mmcr != null || (direct != null
                    ? direct.hasUnboundedInputCapacity(request.pattern(), request.inputs())
                    : route == ECOUnboundedInputCapacity.Route.UNBOUNDED);
            long finiteTargetOffer = ramp.offer(remaining, route == ECOUnboundedInputCapacity.Route.DIRECT, tick);
            long capacity = Math.min(declaredCapacity ? remaining : finiteTargetOffer, transportLimit);
            var fundedPlan = planning.plan(capacity, remaining, onePower, service, ECOBatchMode.LINEAR);
            if (fundedPlan == null) {
                ramp.pause(tick);
                break;
            }
            // MMCR previews which native lane the offered materials can actually fund.
            long offer = mmcr == null ? fundedPlan.craftCount()
                    : mmcr.suggestCopies(request.inputs(), fundedPlan.craftCount());
            if (offer <= 0L) {
                ramp.pause(tick);
                break;
            }
            var plan = offer == fundedPlan.craftCount() ? fundedPlan
                    : new ECOBatchPlan(fundedPlan.identity(), offer, fundedPlan.mode(), fundedPlan.limits());
            if (direct == null && mmcr == null && cachedCopies != offer) {
                cachedExecutionPattern = offer == 1 ? request.pattern()
                        : advancedPattern ? ECOAdvancedAEPatternScaling.scale(request.pattern(), offer)
                        : new ECOProcessingExecutionPattern(request.pattern(), offer);
                cachedCopies = offer;
            }
            IPatternDetails executionPattern = cachedExecutionPattern;
            ECOBatchAdmission admission;
            try {
                admission = ECOBatchExecutor.execute(plan, request.inputs(), request.outputs(), request.remainders(),
                        request.inventory(), request.level(), request.job().link.getCraftingID(),
                        () -> energy.reserve(service, onePower, plan.craftCount()), batch -> {
                            mark.accept(provider);
                            if (direct != null) return direct.submit(request.pattern(), request.inputs(),
                                    batch.craftCount(), finiteTargetOffer);
                            if (mmcr != null) return mmcr.submit(batch.inputCounters(), batch.craftCount());
                            // Only this external API boundary needs an AE2 pattern-shaped execution view.
                            // The task, plan and accounting retain the original pattern identity.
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
                        });
            } catch (ECOIndeterminateBatchException failure) {
                request.job().failPermanently("AMBIGUOUS_SCALED_PROVIDER_OWNERSHIP");
                return null;
            } catch (RuntimeException failure) {
                request.job().failPermanently("SCALED_BATCH_SETTLEMENT_FAILURE");
                throw failure;
            }
            if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
                if (declaredCapacity ? ramp.recordDeclared(offer, admission, tick) : ramp.record(offer, admission, tick)) continue;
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
            if (!(declaredCapacity ? ramp.recordDeclared(offer, admission, tick) : ramp.record(offer, admission, tick))) break;
        }
        // Every accepted chunk is already settled. The caller only consumes the accepted count;
        // rebuilding aggregate long stacks here would overflow perfectly valid exact orders.
        return ramp.owned > 0 ? ECOCraftingDispatchResult.batch(ramp.owned, List.of(), List.of()) : null;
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
     * Selects providers for ECO-owned aggregate submission. AE2LT uses a direct counted
     * transport; ordinary providers receive an execution view preserving sparse input order.
     * Acceptance transfers the entire chunk; the send buffer separately determines capacity proof.
     */
    private static boolean supportsScaledDispatch(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var direct = ECOAe2LtDirectDispatch.open(provider);
        if (blocksScaledDispatch(provider, direct)) return false;
        if (provider instanceof ECOParallelCraftingProvider) return false;
        if (processingBatch(provider) != null) return false;
        // A successful push can still own overflow. Require a live observation of AE2's send buffer.
        if (direct != null) {
            return isProcessingPattern(ECOProviderPatternIntrospection.unwrap(request.pattern()))
                    && request.pattern().getInputs().length > 0 && !request.pattern().getOutputs().isEmpty()
                    && request.pattern().supportsPushInputsToExternalInventory();
        }
        if (ECOMmcrPatternDispatch.open(provider, request.pattern()) != null) return true;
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
                || request.pattern().getOutputs().isEmpty()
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

    private static boolean blocksScaledDispatch(ICraftingProvider provider,
            @Nullable ECOAe2LtDirectDispatch.Session direct) {
        return ECOExternalProviderBlocking.isEnabled(provider)
                && (direct == null || !direct.canBatchWhileBlocking());
    }

    private static @Nullable ECOProcessingBatch processingBatch(ICraftingProvider provider) {
        // Prefer Mek-E's smart queue. AE2LT opts in only providers without adaptive ramps.
        var mek = ECOMekEnergisticsBatchCapability.open(provider);
        return mek != null ? mek : ECOAe2LtCallbacks.processingProvider(provider);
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

            boolean recordDeclared(long offered, ECOBatchAdmission admission, long currentTick) {
                owned += admission.acceptedCrafts();
                if (admission.canRepeatSingle()) return true;
                if (admission.fullyInsertedCrafts() != offered || !admission.canContinue()) {
                    pause(currentTick);
                    return false;
                }
                return true;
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
