package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.crafting.execution.CraftingCpuHelper;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOPatternPushDiagnostics;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtDirectDispatch;
import cn.dancingsnow.neoecoae.integration.mmcr.ECOMmcrPatternDispatch;
import java.util.Iterator;
import java.util.function.Consumer;

/**
 * Tries providers in the already-selected order. This is the boundary between task scheduling and provider-level
 * dispatch. Every selected lane plans and commits through execution.batch.
 */
public final class ECOCraftingProviderDispatcher {
    private final ECOCraftingCPULogic owner;
    private final ECOCraftingFastPathDispatcher fastPath;
    private final ECOProcessingPatternDispatcher processing;
    private final ECOLinearBatchDispatch linear;

    public ECOCraftingProviderDispatcher(
            ECOCraftingCPULogic owner,
            ECOCraftingFastPathDispatcher fastPath,
            ECOCraftingEnergyTransaction energyTransaction,
            ECOCraftingDispatchAccounting accounting
    ) {
        this.owner = owner;
        this.fastPath = fastPath;
        this.linear = new ECOLinearBatchDispatch(owner, energyTransaction, accounting);
        this.processing = new ECOProcessingPatternDispatcher(linear);
    }

    void beginTick(long gameTick) {
        processing.beginTick(gameTick);
    }

    void reset() {
        processing.reset();
    }

    private boolean smartDoublingEnabled() {
        if (owner == null) {
            return true;
        }

        var settings = ECOCraftingNetworkSettings.of(owner.cpu.getGrid());
        return settings == null || settings.neoecoae$isSmartDoublingEnabled();
    }

    boolean isPaused(ICraftingProvider provider, IPatternDetails pattern) {
        return processing.isPaused(provider, pattern);
    }

    void observeProcessingTarget(ExecutingCraftingJob job, IPatternDetails pattern, ICraftingProvider provider) {
        if (owner != null) {
            owner.getProcessingMonitor().considered(job.link.getCraftingID(), pattern, provider);
        }
    }

    boolean dispatchCandidate(
            ECOCraftingDispatchRequest task,
            Iterator<ICraftingProvider> providers,
            ECOCraftingDispatchBudget budget,
            IEnergyService energyService,
            ECODispatchStallDiagnostics diagnostics,
            Consumer<ICraftingProvider> markProviderAttempt,
            Runnable markNormalResume,
            ECOCraftingNormalPush normalPush
    ) {
        boolean smartDoubling = smartDoublingEnabled();
        var request = task.limitedTo(budget.remainingInPass());
        var pattern = request.pattern();
        double singlePower = CraftingCpuHelper.calculatePatternPower(request.inputs());

        Consumer<ICraftingProvider> markNormalAttempt = provider -> {
            markProviderAttempt.accept(provider);
            diagnostics.probe();
            markNormalResume.run();
        };

        while (!request.job().suspended && providers.hasNext()) {
            var provider = providers.next();
            boolean blocking = ECOExternalProviderBlocking.isEnabled(provider);
            boolean merge = smartDoubling && !blocking;
            var processingRequest = merge ? task : request;

            if (!blocking && request.job().exactOrder) {
                long accepted = fastPath.tryExactDispatch(
                        request,
                        provider,
                        singlePower,
                        energyService,
                        markProviderAttempt
                );

                if (accepted > 0 || request.job().suspended) {
                    return budget.accept(accepted);
                }
            }

            var nativeBatch = blocking ? null : processing.nativeBatch(provider, pattern);
            if (nativeBatch != null) {
                long accepted = processing.dispatchNative(
                        processingRequest,
                        provider,
                        nativeBatch,
                        singlePower,
                        energyService,
                        markProviderAttempt
                );

                if (accepted > 0 || request.job().suspended) {
                    return budget.accept(accepted, merge);
                }

                continue;
            }

            boolean allowScaling = !(provider instanceof ECOParallelCraftingProvider)
                    && !ECOParallelCraftingProviders.ownsJobPush(provider);
            boolean useAe2Lt = allowScaling && ECOAe2LtDirectDispatch.supports(provider);
            boolean allowGenericBatch = !blocking && !useAe2Lt;

            var ae2LtSession = useAe2Lt ? processing.inspectDirect(processingRequest, provider) : null;
            var mmcrSession = allowScaling && allowGenericBatch
                    ? ECOMmcrPatternDispatch.open(provider, pattern)
                    : null;

            boolean canScalePattern = allowScaling
                    && allowGenericBatch
                    && smartDoubling
                    && processing.canScale(provider, pattern);

            if (ae2LtSession != null || mmcrSession != null || canScalePattern) {
                boolean accepted = processing.dispatchScaled(
                        processingRequest, provider,
                        singlePower, energyService,
                        markProviderAttempt, normalPush,
                        budget, merge,
                        ae2LtSession, mmcrSession
                );

                if (accepted) {
                    return true;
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
                    return budget.accept(accepted);
                }

                accepted = tryDispatchParallel(
                        request,
                        provider,
                        singlePower,
                        energyService,
                        diagnostics,
                        markNormalAttempt
                );

                if (accepted > 0 || request.job().suspended) {
                    return budget.accept(accepted);
                }
            }

            long accepted = tryDispatchSingle(
                    request,
                    provider,
                    singlePower,
                    energyService,
                    diagnostics,
                    markNormalAttempt,
                    normalPush
            );
            if (accepted > 0 || request.job().suspended) {
                return budget.accept(accepted);
            }
        }

        return false;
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

        var prepared = linear.prepare(request, provider, singlePower, energyService);
        var plan = prepared.plan(providerCapacity, Long.MAX_VALUE);
        if (plan == null) {
            return 0L;
        }

        return prepared.executeOrdinary(
                plan,
                diagnostics,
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
    }

    private long tryDispatchSingle(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double singlePower,
            IEnergyService energyService,
            ECODispatchStallDiagnostics diagnostics,
            Consumer<ICraftingProvider> markNormalAttempt,
            ECOCraftingNormalPush normalPush
    ) {
        var prepared = linear.prepare(request, provider, singlePower, energyService);
        var plan = prepared.planSingle();
        if (plan == null) {
            return 0L;
        }

        return prepared.executeOrdinary(
                plan,
                diagnostics,
                batch -> {
                    markNormalAttempt.accept(provider);
                    if (diagnostics.isActive()) {
                        clearProviderDiagnostics(provider);
                    }

                    var single = request.forPush(batch.identity().originalPattern(), batch);
                    if (normalPush.push(single, provider)) {
                        return ECOBatchAdmission.accepted(1L, false);
                    }

                    processing.pause(provider, request.pattern());
                    return ECOBatchAdmission.rejected();
                }
        );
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

    @FunctionalInterface
    public interface ECOCraftingNormalPush {
        boolean push(ECOCraftingDispatchRequest request, ICraftingProvider provider);
    }
}
