package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderLogic;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchExecutor;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchMode;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchPlan;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission.StopReason;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingProviderDispatcher.ECOCraftingNormalPush;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.integration.advanced_ae.ECOAdvancedAEPatternScaling;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderPatternIntrospection;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCallbacks;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtDirectDispatch;
import cn.dancingsnow.neoecoae.integration.common.ECOProcessingBatch;
import cn.dancingsnow.neoecoae.integration.mekenergistics.ECOMekEnergisticsBatchCapability;
import cn.dancingsnow.neoecoae.integration.mmcr.ECOMmcrPatternDispatch;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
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

    ECOProcessingPatternDispatcher(
            ECOCraftingCPULogic owner,
            ECOCraftingEnergyTransaction energy,
            ECOCraftingDispatchAccounting accounting
    ) {
        this.owner = owner;
        this.energy = energy;
        this.accounting = accounting;
    }

    void beginTick(long gameTick) {
        if (tick == gameTick) {
            return;
        }

        reset();
        tick = gameTick;
    }

    void reset() {
        paused.clear();
        tick = Long.MIN_VALUE;
    }

    boolean supportsBatch(ICraftingProvider provider, IPatternDetails pattern) {
        return processingBatch(provider) != null
                || usesNativePush(provider)
                || ECOMmcrPatternDispatch.open(provider, pattern) != null;
    }

    boolean isPaused(ICraftingProvider provider, IPatternDetails pattern) {
        var deferred = paused.get(provider);
        return deferred != null && deferred.contains(pattern);
    }

    @Nullable
    ECOProcessingBatch nativeBatch(ICraftingProvider provider, IPatternDetails pattern) {
        var batch = processingBatch(provider);
        return batch != null && isProcessingPattern(ECOProviderPatternIntrospection.unwrap(pattern)) ? batch : null;
    }

    @Nullable
    ECOAe2LtDirectDispatch.Session inspectDirect(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var pattern = request.pattern();
        return hasExternalInputs(pattern) && isProcessingPattern(ECOProviderPatternIntrospection.unwrap(pattern))
                ? ECOAe2LtDirectDispatch.inspect(provider, pattern, request.inputs(), request.allowedCrafts())
                : null;
    }

    boolean canScale(ICraftingProvider provider, IPatternDetails pattern) {
        return usesNativePush(provider)
                && hasExternalInputs(pattern)
                && pattern instanceof AEProcessingPattern
                && ECOProviderPatternIntrospection.unwrap(pattern) == pattern;
    }

    private static boolean hasExternalInputs(IPatternDetails pattern) {
        return pattern.supportsPushInputsToExternalInventory()
                && pattern.getInputs().length > 0
                && !pattern.getOutputs().isEmpty();
    }

    long dispatchNative(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            ECOProcessingBatch batchProvider,
            double onePower,
            IEnergyService service,
            Consumer<ICraftingProvider> mark
    ) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) {
            return 0L;
        }

        var overload = ECOOverloadCpuAccountingBridge.prepare(
                owner,
                request.pattern(),
                request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(),
                request.job().waitingFor.list
        );
        if (!overload.canDispatch()) {
            return 0L;
        }

        // The counted queue takes one-copy inputs plus a count: its own capacity, not a craft budget, bounds it.
        long cap = batchProvider.inspect(request.pattern(), request.inputs(), request.allowedCrafts());
        var plan = ECOBatchDispatchPlanning.plan(
                request,
                provider,
                cap,
                Long.MAX_VALUE,
                onePower,
                service,
                ECOBatchMode.LINEAR
        );
        if (plan == null) {
            return 0L;
        }

        ECOBatchAdmission admission;
        try {
            admission = ECOBatchExecutor.execute(
                    plan,
                    request.inputs(),
                    request.outputs(),
                    request.remainders(),
                    request.inventory(),
                    request.level(),
                    request.job().link.getCraftingID(),
                    () -> energy.reserve(service, onePower, plan.craftCount()),
                    batch -> {
                        mark.accept(provider);

                        // Native APIs take one-copy counters plus a count; the materializer owns the total debit.
                        var prototype = new KeyCounter[request.inputs().length];

                        for (int i = 0; i < prototype.length; i++) {
                            prototype[i] = new KeyCounter();
                            prototype[i].addAll(request.inputs()[i]);
                        }

                        long leftover = batchProvider.submit(
                                batch.identity().originalPattern(),
                                prototype,
                                batch.craftCount()
                        );
                        if (leftover < 0 || leftover > batch.craftCount()) {
                            return ECOBatchAdmission.indeterminate();
                        }

                        long accepted = batch.craftCount() - leftover;
                        return accepted == 0
                                ? ECOBatchAdmission.rejected()
                                : ECOBatchAdmission.accepted(accepted, leftover == 0);
                    }
            );
        } catch (ECOIndeterminateBatchException failure) {
            request.job().failPermanently("AMBIGUOUS_PROCESSING_PROVIDER_OWNERSHIP");
            return 0L;
        } catch (RuntimeException failure) {
            request.job().failPermanently("PROCESSING_BATCH_SETTLEMENT_FAILURE");
            throw failure;
        }

        if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
            return 0L;
        }

        long totalAccepted = admission.acceptedCrafts();
        var result = ECOCraftingDispatchResult.batch(
                totalAccepted,
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.outputs()), totalAccepted),
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.remainders()), totalAccepted)
        );

        try {
            overload.registerAccepted(totalAccepted);
            accounting.apply(request, result, () -> {}, provider);
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_PROCESSING_ACCOUNTING_FAILURE");
            throw failure;
        }

        return totalAccepted;
    }

    long dispatchScaled(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double onePower,
            IEnergyService service,
            Consumer<ICraftingProvider> mark,
            ECOCraftingNormalPush normalPush,
            @Nullable ECOAe2LtDirectDispatch.Session direct,
            @Nullable ECOMmcrPatternDispatch.Session mmcr
    ) {
        long transportLimit = direct == null ? Long.MAX_VALUE : direct.capacity();
        var overload = ECOOverloadCpuAccountingBridge.prepare(
                owner,
                request.pattern(),
                request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(),
                request.job().waitingFor.list
        );
        if (!overload.canDispatch()) {
            return 0L;
        }

        long limit = request.allowedCrafts();
        long owned = 0L;

        var planning = ECOBatchDispatchPlanning.prepare(request, provider);

        var outputsPerCraft = ECOFastPathStacks.copyCounter(request.outputs());
        var remaindersPerCraft = ECOFastPathStacks.copyCounter(request.remainders());

        int visitAttempts = 0;
        while (!request.job().suspended
                && owned < limit
                && visitAttempts < MAX_ATTEMPTS_PER_VISIT
                && !provider.isBusy()
                && (direct != null || !ECOExternalProviderBlocking.isEnabled(provider))) {
            visitAttempts++;
            long remaining = limit - owned;
            long capacity = Math.min(remaining, transportLimit);

            var fundedPlan = planning.plan(
                    capacity,
                    remaining,
                    onePower,
                    service,
                    ECOBatchMode.LINEAR
            );
            if (fundedPlan == null) {
                break;
            }

            // MMCR previews which native lane the offered materials can actually fund.
            long offer = mmcr == null
                    ? fundedPlan.craftCount()
                    : mmcr.suggestCopies(request.inputs(), fundedPlan.craftCount());
            if (offer <= 0L) {
                break;
            }

            var plan = offer == fundedPlan.craftCount()
                    ? fundedPlan
                    : new ECOBatchPlan(fundedPlan.identity(), offer, fundedPlan.mode(), fundedPlan.limits());
            IPatternDetails executionPattern = direct == null && mmcr == null && offer > 1
                    ? new ECOProcessingExecutionPattern(request.pattern(), offer)
                    : request.pattern();
            ECOBatchAdmission admission;
            try {
                admission = ECOBatchExecutor.execute(
                        plan,
                        request.inputs(),
                        request.outputs(),
                        request.remainders(),
                        request.inventory(),
                        request.level(),
                        request.job().link.getCraftingID(),
                        () -> energy.reserve(service, onePower, plan.craftCount()),
                        batch -> {
                            mark.accept(provider);
                            if (direct != null) {
                                return direct.submit(batch.craftCount());
                            }

                            if (mmcr != null) {
                                return mmcr.submit(batch.inputCounters(), batch.craftCount());
                            }

                            // Only this external API boundary needs an AE2 pattern-shaped execution view.
                            // The task, plan and accounting retain the original pattern identity.
                            var scaledRequest = request.forPush(executionPattern, batch);
                            if (!normalPush.push(scaledRequest, provider)) {
                                return ECOBatchAdmission.rejected(
                                        provider.isBusy() ? StopReason.TARGET_UNAVAILABLE : StopReason.CAPACITY
                                );
                            }

                            boolean inserted = !provider.isBusy();
                            return ECOBatchAdmission.accepted(
                                    batch.craftCount(),
                                    inserted ? batch.craftCount() : 0L,
                                    inserted ? StopReason.NONE : StopReason.BUFFERED
                            );
                        }
                );
            } catch (ECOIndeterminateBatchException failure) {
                request.job().failPermanently("AMBIGUOUS_SCALED_PROVIDER_OWNERSHIP");
                return 0L;
            } catch (RuntimeException failure) {
                request.job().failPermanently("SCALED_BATCH_SETTLEMENT_FAILURE");
                throw failure;
            }

            if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
                // Only a zero-ownership capacity refusal permits another attempt.
                if (admission.status() != ECOBatchAdmission.Status.REJECTED
                        || admission.stopReason() != StopReason.CAPACITY
                        || offer <= 1) {
                    break;
                }

                if (!(executionPattern instanceof ECOProcessingExecutionPattern scaled)) {
                    break;
                }

                transportLimit = visitAttempts >= 3 ? 1L : scaled.retryCopies();
                continue;
            }

            try {
                overload.registerAccepted(admission.acceptedCrafts());
                accounting.apply(
                        request,
                        scaledResult(outputsPerCraft, remaindersPerCraft, admission.acceptedCrafts()),
                        () -> {},
                        provider
                );
            } catch (RuntimeException failure) {
                request.job().failPermanently("POST_ACCEPT_PROCESSING_ACCOUNTING_FAILURE");
                throw failure;
            }

            owned += admission.acceptedCrafts();
            if (!admission.canContinue() || admission.fullyInsertedCrafts() != offer) {
                break;
            }
        }

        // Do not bypass a stopped batch with another push in this tick.
        if (owned < limit) {
            paused.computeIfAbsent(provider, ignored -> new ReferenceOpenHashSet<>()).add(request.pattern());
        }

        return owned;
    }

    private static ECOCraftingDispatchResult scaledResult(
            List<GenericStack> outputsPerCraft,
            List<GenericStack> remaindersPerCraft,
            long copies
    ) {
        return ECOCraftingDispatchResult.batch(
                copies,
                ECOBatchCraftingHelper.multiply(outputsPerCraft, copies),
                ECOBatchCraftingHelper.multiply(remaindersPerCraft, copies)
        );
    }

    private static boolean isProcessingPattern(Object pattern) {
        return pattern instanceof AEProcessingPattern || ECOAdvancedAEPatternScaling.isAdvancedPattern(pattern);
    }

    // Only inherited AE2 pushes are guaranteed to pass through the same simulation hook.
    private static final ClassValue<Boolean> NATIVE_PUSH = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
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
