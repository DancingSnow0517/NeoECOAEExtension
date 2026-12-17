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
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderPatternIntrospection;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtDirectDispatch;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCallbacks;
import cn.dancingsnow.neoecoae.integration.mmcr.ECOMmcrPatternDispatch;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import cn.dancingsnow.neoecoae.integration.mekenergistics.ECOMekEnergisticsBatchCapability;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.common.ECOProcessingBatch;
import cn.dancingsnow.neoecoae.integration.advanced_ae.ECOAdvancedAEPatternScaling;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProvider;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/**
 * Processing batches use the current simulation, explicit capacity or a counted receipt.
 */
final class ECOProcessingPatternDispatcher {
    /** Bound a single provider visit when a transport accepts only one copy per call. */
    private static final int MAX_ATTEMPTS_PER_VISIT = 32;
    private final ECOCraftingCPULogic owner;
    private final ECOCraftingEnergyTransaction energy;
    private final ECOCraftingDispatchAccounting accounting;
    private final Map<ICraftingProvider, Set<IPatternDetails>> paused = new Reference2ObjectOpenHashMap<>();
    private long tick = Long.MIN_VALUE;

    ECOProcessingPatternDispatcher(ECOCraftingCPULogic owner, ECOCraftingEnergyTransaction energy,
            ECOCraftingDispatchAccounting accounting) { this.owner = owner; this.energy = energy; this.accounting = accounting; }
    void beginTick(long gameTick) {
        if (tick == gameTick) return;
        reset();
        tick = gameTick;
    }

    void reset() {
        paused.clear();
        tick = Long.MIN_VALUE;
    }

    boolean isEligible(ICraftingProvider provider, IPatternDetails pattern, ECOCraftingDispatchBudget budget,
            ECOCraftingFastPathDispatcher fastPath) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) {
            return budget.canAttemptOrdinary() || ECOAe2LtDirectDispatch.supports(provider);
        }
        return budget.canAttemptOrdinary()
                || fastPath.supportsBatch(provider)
                || ECOParallelCraftingProviders.find(provider) != null
                || ECOAe2LtDirectDispatch.supports(provider)
                || processingBatch(provider) != null
                || usesNativePush(provider)
                || ECOMmcrPatternDispatch.open(provider, pattern) != null;
    }

    @Nullable Result dispatchOrFallback(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            boolean blocking, boolean smartDoubling, double singlePower, IEnergyService energyService, ECOCraftingDispatchBudget budget,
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
        if (!blocking && supports(provider, request.pattern())) return null;

        var pattern = request.pattern();
        var deferred = paused.get(provider);
        if (deferred != null && deferred.contains(pattern)) return null;
        boolean eligible = !(provider instanceof ECOParallelCraftingProvider)
                && !ECOParallelCraftingProviders.ownsJobPush(provider);
        boolean lightning = eligible && ECOAe2LtDirectDispatch.supports(provider);
        boolean processing = eligible && (lightning || smartDoubling && !blocking && usesNativePush(provider))
                && pattern.supportsPushInputsToExternalInventory()
                && pattern.getInputs().length > 0 && !pattern.getOutputs().isEmpty();
        // AE2LT checks blocking on the selected local or wireless target.
        var direct = lightning && processing && isProcessingPattern(ECOProviderPatternIntrospection.unwrap(pattern))
                ? ECOAe2LtDirectDispatch.inspect(provider, pattern, request.inputs(), request.allowedCrafts()) : null;
        var mmcr = eligible && !lightning && !blocking ? ECOMmcrPatternDispatch.open(provider, pattern) : null;
        boolean scaled = processing && !lightning && pattern instanceof AEProcessingPattern
                && ECOProviderPatternIntrospection.unwrap(pattern) == pattern;
        if (direct != null || mmcr != null || scaled) {
            var result = tryScaledDispatch(request, provider, singlePower, energyService, markProviderAttempt,
                    normalPush, direct, mmcr);
            if (request.job().suspended) return Result.none();
            if (result != null) return Result.accepted(result.acceptedCrafts(), true);
            return null;
        }

        var other = lightning ? null : otherBatches.get();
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
        if (!overload.canDispatch()) return null;
        // The counted queue takes one-copy inputs plus a count: its own capacity, not a craft budget, bounds it.
        long cap = batchProvider.inspect(request.pattern(), request.inputs(), request.allowedCrafts());
        var plan = ECOBatchDispatchPlanning.plan(request, provider, cap, Long.MAX_VALUE, onePower, service,
                ECOBatchMode.LINEAR);
        if (plan == null) return null;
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

    @Nullable private ECOCraftingDispatchResult tryScaledDispatch(ECOCraftingDispatchRequest request,
            ICraftingProvider provider, double onePower, IEnergyService service,
            Consumer<ICraftingProvider> mark, ECOCraftingNormalPush normalPush,
            @Nullable ECOAe2LtDirectDispatch.Session direct, @Nullable ECOMmcrPatternDispatch.Session mmcr) {
        long transportLimit = direct == null ? Long.MAX_VALUE : direct.capacity();
        var overload = ECOOverloadCpuAccountingBridge.prepare(owner, request.pattern(),
                request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(), request.job().waitingFor.list);
        if (!overload.canDispatch()) return null;
        long limit = request.allowedCrafts();
        long owned = 0L;
        var planning = ECOBatchDispatchPlanning.prepare(request, provider);
        var outputsPerCraft = ECOFastPathStacks.copyCounter(request.outputs());
        var remaindersPerCraft = ECOFastPathStacks.copyCounter(request.remainders());
        int visitAttempts = 0;
        while (owned < limit && visitAttempts < MAX_ATTEMPTS_PER_VISIT && !provider.isBusy()
                && (direct != null || !ECOExternalProviderBlocking.isEnabled(provider))) {
            visitAttempts++;
            long remaining = limit - owned;
            long capacity = Math.min(remaining, transportLimit);
            var fundedPlan = planning.plan(capacity, remaining, onePower, service, ECOBatchMode.LINEAR);
            if (fundedPlan == null) break;
            // MMCR previews which native lane the offered materials can actually fund.
            long offer = mmcr == null ? fundedPlan.craftCount()
                    : mmcr.suggestCopies(request.inputs(), fundedPlan.craftCount());
            if (offer <= 0L) break;
            var plan = offer == fundedPlan.craftCount() ? fundedPlan
                    : new ECOBatchPlan(fundedPlan.identity(), offer, fundedPlan.mode(), fundedPlan.limits());
            IPatternDetails executionPattern = direct == null && mmcr == null && offer > 1
                    ? new ECOProcessingExecutionPattern(request.pattern(), offer) : request.pattern();
            ECOBatchAdmission admission;
            try {
                admission = ECOBatchExecutor.execute(plan, request.inputs(), request.outputs(), request.remainders(),
                        request.inventory(), request.level(), request.job().link.getCraftingID(),
                        () -> energy.reserve(service, onePower, plan.craftCount()), batch -> {
                            mark.accept(provider);
                            if (direct != null) return direct.submit(batch.craftCount());
                            if (mmcr != null) return mmcr.submit(batch.inputCounters(), batch.craftCount());
                            // Only this external API boundary needs an AE2 pattern-shaped execution view.
                            // The task, plan and accounting retain the original pattern identity.
                            var scaledRequest = new ECOCraftingDispatchRequest(request.job(), request.candidate(), executionPattern,
                                    batch.inputCounters(), batch.outputCounter(), batch.remainderCounter(),
                                    batch.craftCount(), request.inventory(), request.level());
                            if (!normalPush.push(scaledRequest, provider)) {
                                return ECOBatchAdmission.rejected(provider.isBusy()
                                        ? StopReason.TARGET_UNAVAILABLE : StopReason.CAPACITY);
                            }
                            boolean inserted = !provider.isBusy();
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
                // Only a zero-ownership capacity refusal permits another attempt.
                if (admission.status() != ECOBatchAdmission.Status.REJECTED
                        || admission.stopReason() != StopReason.CAPACITY || offer <= 1) break;
                if (!(executionPattern instanceof ECOProcessingExecutionPattern scaled)) break;
                transportLimit = visitAttempts >= 3 ? 1L : scaled.retryCopies();
                continue;
            }
            try {
                overload.registerAccepted(admission.acceptedCrafts());
                accounting.apply(request, scaledResult(outputsPerCraft, remaindersPerCraft,
                        admission.acceptedCrafts()), () -> {}, provider);
            } catch (RuntimeException failure) {
                request.job().failPermanently("POST_ACCEPT_PROCESSING_ACCOUNTING_FAILURE");
                throw failure;
            }
            owned += admission.acceptedCrafts();
            if (!admission.canContinue() || admission.fullyInsertedCrafts() != offer) break;
        }
        // Do not bypass a stopped batch with another push in this tick.
        if (owned < limit) paused.computeIfAbsent(provider, ignored -> new ReferenceOpenHashSet<>()).add(request.pattern());
        // Every accepted chunk is already settled. The caller only consumes the accepted count;
        // rebuilding aggregate long stacks here would overflow perfectly valid exact orders.
        return owned > 0 ? ECOCraftingDispatchResult.batch(owned, List.of(), List.of()) : null;
    }

    private static ECOCraftingDispatchResult scaledResult(List<GenericStack> outputsPerCraft,
            List<GenericStack> remaindersPerCraft, long copies) {
        return ECOCraftingDispatchResult.batch(copies,
                ECOBatchCraftingHelper.multiply(outputsPerCraft, copies),
                ECOBatchCraftingHelper.multiply(remaindersPerCraft, copies));
    }

    private static boolean isProcessingPattern(Object pattern) {
        return pattern instanceof AEProcessingPattern || ECOAdvancedAEPatternScaling.isAdvancedPattern(pattern);
    }

    // Only inherited AE2 pushes are guaranteed to pass through the same simulation hook.
    private static final ClassValue<Boolean> NATIVE_PUSH = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("pushPattern", IPatternDetails.class, KeyCounter[].class)
                        .getDeclaringClass() == PatternProviderLogic.class;
            } catch (NoSuchMethodException | SecurityException unavailable) {
                return false;
            }
        }
    };

    private static boolean usesNativePush(ICraftingProvider provider) {
        return provider instanceof PatternProviderLogic && NATIVE_PUSH.get(provider.getClass());
    }

    private static @Nullable ECOProcessingBatch processingBatch(ICraftingProvider provider) {
        // Prefer Mek-E's smart queue. AE2LT opts in only providers without adaptive ramps.
        var mek = ECOMekEnergisticsBatchCapability.open(provider);
        return mek != null ? mek : ECOAe2LtCallbacks.processingProvider(provider);
    }
}
