package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.hooks.ticking.TickHandler;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOPatternPushDiagnostics;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchExecutor;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchMode;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtDirectDispatch;
import cn.dancingsnow.neoecoae.integration.mmcr.ECOMmcrPatternDispatch;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge;
import java.util.Iterator;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tries providers in the already-selected order. This is the boundary between task scheduling and provider-level
 * dispatch. Every selected lane plans and commits through execution.batch; this class only selects adapters
 * and applies the CPU ledger after acceptance. It does not own material or energy transactions.
 */
public final class ECOCraftingProviderDispatcher {
    private static final Logger LOGGER = LoggerFactory.getLogger("neoecoae.dispatch");

    private final ECOCraftingCPULogic owner;
    private final ECOCraftingFastPathDispatcher fastPath;
    private final ECOProcessingPatternDispatcher processing;
    private final ECOCraftingEnergyTransaction energyTransaction;
    private final ECOCraftingDispatchAccounting accounting;

    public ECOCraftingProviderDispatcher(
            ECOCraftingCPULogic owner,
            ECOCraftingFastPathDispatcher fastPath,
            ECOCraftingEnergyTransaction energyTransaction,
            ECOCraftingDispatchAccounting accounting
    ) {
        this.owner = owner;
        this.fastPath = fastPath;
        this.processing = new ECOProcessingPatternDispatcher(owner, energyTransaction, accounting);
        this.energyTransaction = energyTransaction;
        this.accounting = accounting;
    }

    void beginTick(long gameTick) {
        processing.beginTick(gameTick);
    }

    void reset() {
        processing.reset();
    }

    private long dispatchLimit() {
        if (owner == null) {
            return Long.MAX_VALUE;
        }

        var settings = ECOCraftingNetworkSettings.of(owner.cpu.getGrid());
        return settings == null || settings.neoecoae$isSmartDoublingEnabled()
                ? Long.MAX_VALUE
                : Math.min(16_384L, Math.max(1L, owner.cpu.getCoProcessors()));
    }

    boolean isEligible(ICraftingProvider provider, IPatternDetails pattern, ECOCraftingDispatchBudget budget) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) {
            return budget.canAttemptOrdinary() || ECOAe2LtDirectDispatch.supports(provider);
        }

        return budget.canAttemptOrdinary()
                || fastPath.supportsBatch(provider)
                || ECOParallelCraftingProviders.find(provider) != null
                || ECOAe2LtDirectDispatch.supports(provider)
                || processing.supportsBatch(provider, pattern);
    }

    void observeProcessingTarget(ExecutingCraftingJob job, IPatternDetails pattern, ICraftingProvider provider) {
        if (owner != null) {
            owner.getProcessingMonitor().considered(job.link.getCraftingID(), pattern, provider);
        }
    }

    long dispatchCandidate(
            ECOCraftingDispatchRequest originalRequest,
            Iterator<ICraftingProvider> providers,
            ECOCraftingDispatchBudget budget,
            IEnergyService energyService,
            ECODispatchStallDiagnostics diagnostics,
            Consumer<ICraftingProvider> markProviderAttempt,
            Runnable markNormalResume,
            ECOCraftingNormalPush normalPush
    ) {
        long limit = dispatchLimit();
        boolean smartDoubling = limit == Long.MAX_VALUE;
        var request = originalRequest.limitedTo(limit);
        var pattern = request.pattern();
        double singlePower = CraftingCpuHelper.calculatePatternPower(request.inputs());

        Consumer<ICraftingProvider> markNormalAttempt = provider -> {
            markProviderAttempt.accept(provider);
            budget.recordNormalProbe();
            diagnostics.probe();
            markNormalResume.run();
        };

        while (!request.job().suspended && providers.hasNext()) {
            var provider = providers.next();
            boolean blocking = ECOExternalProviderBlocking.isEnabled(provider);

            if (!blocking && request.job().exactOrder) {
                long accepted = fastPath.tryExactDispatch(
                        request,
                        provider,
                        singlePower,
                        energyService,
                        markProviderAttempt,
                        limit
                );

                if (accepted > 0 || request.job().suspended) {
                    return accepted;
                }
            }

            var nativeBatch = blocking ? null : processing.nativeBatch(provider, pattern);
            if (nativeBatch != null) {
                long accepted = processing.dispatchNative(
                        request,
                        provider,
                        nativeBatch,
                        singlePower,
                        energyService,
                        markProviderAttempt
                );

                if (accepted > 0) {
                    return accepted;
                }

                continue;
            }

            if (processing.isPaused(provider, pattern)) {
                continue;
            }

            boolean allowScaling = !(provider instanceof ECOParallelCraftingProvider)
                    && !ECOParallelCraftingProviders.ownsJobPush(provider);
            boolean useAe2Lt = allowScaling && ECOAe2LtDirectDispatch.supports(provider);
            boolean allowGenericBatch = !blocking && !useAe2Lt;

            var ae2LtSession = useAe2Lt ? processing.inspectDirect(request, provider) : null;
            var mmcrSession = allowScaling && allowGenericBatch
                    ? ECOMmcrPatternDispatch.open(provider, pattern)
                    : null;

            boolean canScalePattern = allowScaling
                    && allowGenericBatch
                    && smartDoubling
                    && processing.canScale(provider, pattern);

            if (ae2LtSession != null || mmcrSession != null || canScalePattern) {
                long accepted = processing.dispatchScaled(
                        request,
                        provider,
                        singlePower,
                        energyService,
                        markProviderAttempt,
                        normalPush,
                        ae2LtSession,
                        mmcrSession
                );

                if (accepted > 0) {
                    return accepted;
                }

                continue;
            }

            if (allowGenericBatch) {
                long accepted = fastPath.tryDispatch(
                        request,
                        provider,
                        singlePower,
                        energyService,
                        diagnostics,
                        markProviderAttempt
                );

                if (accepted > 0 || request.job().suspended) {
                    return accepted;
                }

                accepted = tryDispatchParallel(
                        request,
                        provider,
                        singlePower,
                        energyService,
                        budget,
                        diagnostics,
                        markNormalAttempt
                );

                if (accepted > 0 || request.job().suspended) {
                    return accepted;
                }
            }

            if (!budget.canAttemptOrdinary()) {
                diagnostics.budget();
                continue;
            }

            if (tryDispatchSingle(
                    request,
                    provider,
                    singlePower,
                    energyService,
                    budget,
                    diagnostics,
                    markNormalAttempt,
                    normalPush
            )) {
                return 1L;
            }
        }

        return 0L;
    }

    /**
     * Ordinary-path batch dispatch for providers that explicitly own a parallel queue. This does not use the
     * FastPath cache or any FastPath recipe proof; the provider validates the complete scaled input contract.
     */
    private long tryDispatchParallel(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double singlePower,
            IEnergyService energyService,
            ECOCraftingDispatchBudget budget,
            ECODispatchStallDiagnostics diagnostics,
            Consumer<ICraftingProvider> markNormalAttempt
    ) {
        var parallelProvider = ECOParallelCraftingProviders.find(provider);
        if (parallelProvider == null) {
            return 0L;
        }

        int providerCapacity;
        try {
            providerCapacity = parallelProvider.eco$getAvailableParallelSlots();
        } catch (RuntimeException unavailable) {
            return 0L;
        }

        var plan = ECOBatchDispatchPlanning.plan(
                request,
                provider,
                providerCapacity,
                Long.MAX_VALUE,
                singlePower,
                energyService,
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
                    () -> energyTransaction.reserve(energyService, singlePower, plan.craftCount()),
                    batch -> {
                        markNormalAttempt.accept(provider);

                        boolean accepted = parallelProvider.eco$pushPatternBatch(
                                batch.identity().originalPattern(),
                                batch.inputCounters(),
                                batch.craftCount(),
                                batch.jobId()
                        );

                        return accepted
                                ? ECOBatchAdmission.accepted(batch.craftCount(), false)
                                : ECOBatchAdmission.rejected();
                    }
            );
        } catch (ECOIndeterminateBatchException failure) {
            failAmbiguousDispatch(request, provider, "parallel", failure);
            return 0L;
        } catch (RuntimeException failure) {
            request.job().failPermanently("PARALLEL_BATCH_SETTLEMENT_FAILURE");
            throw failure;
        }

        if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
            diagnostics.pushRejected(request.pattern(), provider);
            return 0L;
        }

        long accepted = admission.acceptedCrafts();
        var result = ECOCraftingDispatchResult.batch(
                accepted,
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.outputs()), accepted),
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.remainders()), accepted)
        );

        try {
            accounting.apply(request, result, budget::recordAcceptedNormalPush, provider);
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_PARALLEL_ACCOUNTING_FAILURE");
            throw failure;
        }

        diagnostics.progress(TickHandler.instance().getCurrentTick());
        return accepted;
    }

    private boolean tryDispatchSingle(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double singlePower,
            IEnergyService energyService,
            ECOCraftingDispatchBudget budget,
            ECODispatchStallDiagnostics diagnostics,
            Consumer<ICraftingProvider> markNormalAttempt,
            ECOCraftingNormalPush normalPush
    ) {
        var plan = ECOBatchDispatchPlanning.plan(
                request,
                provider,
                1,
                1,
                singlePower,
                energyService,
                ECOBatchMode.SINGLE
        );
        if (plan == null) {
            return false;
        }

        var overload = ECOOverloadCpuAccountingBridge.prepare(
                owner,
                request.pattern(),
                request.job().link.getCraftingID(),
                request.job().finalOutput == null ? null : request.job().finalOutput.what(),
                request.job().waitingFor.list
        );
        if (!overload.canDispatch()) {
            return false;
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
                    () -> energyTransaction.reserve(energyService, singlePower, plan.craftCount()),
                    batch -> {
                        markNormalAttempt.accept(provider);
                        if (diagnostics.isActive()) {
                            clearProviderDiagnostics(provider);
                        }

                        var single = request.forPush(batch.identity().originalPattern(), batch);
                        return normalPush.push(single, provider)
                                ? ECOBatchAdmission.accepted(1, false)
                                : ECOBatchAdmission.rejected();
                    }
            );
        } catch (ECOIndeterminateBatchException failure) {
            failAmbiguousDispatch(request, provider, "ordinary", failure);
            return false;
        } catch (RuntimeException failure) {
            request.job().failPermanently("ORDINARY_BATCH_SETTLEMENT_FAILURE");
            throw failure;
        }

        if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
            diagnostics.pushRejected(request.pattern(), provider);
            return false;
        }

        try {
            overload.registerAccepted(1L);
            accounting.apply(
                    request,
                    ECOCraftingDispatchResult.single(request.outputs(), request.remainders()),
                    budget::recordAcceptedNormalPush,
                    provider
            );
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_ORDINARY_ACCOUNTING_FAILURE");
            throw failure;
        }

        diagnostics.progress(TickHandler.instance().getCurrentTick());
        return true;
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

    private static void failAmbiguousDispatch(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            String path,
            RuntimeException failure
    ) {
        String reason = "AMBIGUOUS_" + path.toUpperCase(java.util.Locale.ROOT) + "_PROVIDER_OWNERSHIP";
        request.job().failPermanently(reason);

        if (NEConfig.ecoDispatchWatchdogDebug) {
            LOGGER.error(
                    "ECO {} provider {} threw after dispatch began; the job is suspended without replaying inputs",
                    path,
                    provider.getClass().getName(),
                    failure
            );
        }
    }

    @FunctionalInterface
    public interface ECOCraftingNormalPush {
        boolean push(ECOCraftingDispatchRequest request, ICraftingProvider provider);
    }
}
