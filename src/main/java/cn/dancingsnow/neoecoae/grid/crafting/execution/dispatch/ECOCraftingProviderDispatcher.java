package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOPatternPushDiagnostics;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.*;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;

import java.util.List;
import java.util.Collections;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.Iterator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.crafting.execution.CraftingCpuHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import appeng.hooks.ticking.TickHandler;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;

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

    public ECOCraftingProviderDispatcher(ECOCraftingCPULogic owner, ECOCraftingFastPathDispatcher fastPath,
            ECOCraftingEnergyTransaction energyTransaction, ECOCraftingDispatchAccounting accounting) {
        this.owner = owner;
        this.fastPath = fastPath;
        this.processing = new ECOProcessingPatternDispatcher(owner, energyTransaction, accounting);
        this.energyTransaction = energyTransaction;
        this.accounting = accounting;
    }

    public void beginTick(long gameTick) {
        processing.beginTick(gameTick);
    }

    public void reset() {
        processing.reset();
    }

    private long dispatchLimit() {
        if (owner == null) return Long.MAX_VALUE;
        var settings = cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings.of(owner.cpu.getGrid());
        return settings == null || settings.neoecoae$isSmartDoublingEnabled()
            ? Long.MAX_VALUE : Math.min(16_384L, Math.max(1L, owner.cpu.getCoProcessors()));
    }

    public boolean isEligible(ICraftingProvider provider, IPatternDetails pattern, ECOCraftingDispatchBudget budget) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) return budget.canAttemptOrdinary();
        return budget.canAttemptOrdinary()
                || fastPath.supportsBatch(provider)
                || ECOParallelCraftingProviders.find(provider) != null
                // The ordinary one-copy budget must not hide a target whose batch lane still has submissions left.
                || processing.mayAttemptBatch(provider, pattern);
    }

    public void observeProcessingTarget(ExecutingCraftingJob job, IPatternDetails pattern, ICraftingProvider provider) {
        if (owner != null) owner.getProcessingMonitor().considered(job.link.getCraftingID(), pattern, provider);
    }

    public Result dispatchCandidate(ECOCraftingDispatchRequest originalRequest, Iterator<ICraftingProvider> providers,
            ECOCraftingDispatchBudget budget, IEnergyService energyService,
            ECODispatchStallDiagnostics diagnostics, Consumer<ICraftingProvider> markProviderAttempt,
            Runnable markNormalResume, ECOCraftingNormalPush normalPush) {
        long limit = dispatchLimit();
        var request = originalRequest.allowedCrafts() <= limit ? originalRequest
            : new ECOCraftingDispatchRequest(originalRequest.job(), originalRequest.candidate(), originalRequest.pattern(),
                originalRequest.inputs(), originalRequest.outputs(), originalRequest.remainders(), limit,
                originalRequest.inventory(), originalRequest.level());
        double singlePower = CraftingCpuHelper.calculatePatternPower(request.inputs());

        while (providers.hasNext()) {
            var provider = providers.next();
            boolean blocking = ECOExternalProviderBlocking.isEnabled(provider);
            if (!blocking && request.job().exactOrder) {
                var exact = limit == Long.MAX_VALUE
                    ? fastPath.tryExactDispatch(request, provider, singlePower, energyService, markProviderAttempt)
                    : fastPath.tryExactDispatch(request, provider, singlePower, energyService, markProviderAttempt, limit);
                if (exact != null) return Result.accepted(
                    cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.ECOExactCraftingPlan.bounded(exact), true);
                if (request.job().suspended) return Result.none();
            }
            boolean scaledProvider = !blocking && processing.supportsScaledDispatchCached(request, provider);
            if (scaledProvider) {
                if (processing.isScaledAttemptBudgetExhausted(request.pattern())) {
                    // Exhausted submissions pause this pattern until the next tick; the provider did not fail.
                    diagnostics.budget();
                    continue;
                }
                if (processing.isScaledFallbackDeferred(request, provider)) continue;
                if (!processing.isScaledDispatchDeferred(request, provider)) {
                    var scaledProcessingResult = processing.tryScaledDispatch(
                            request, provider, singlePower, energyService, markProviderAttempt, normalPush);
                    if (scaledProcessingResult != null) {
                        return Result.accepted(scaledProcessingResult.acceptedCrafts(), true);
                    }
                    if (request.job().suspended) return Result.none();
                    if (processing.isScaledFallbackDeferred(request, provider)) continue;
                }
                // A scaled adapter is an optimization boundary.  Its eligibility can be
                // valid while the live target rejects the current offer (stale target,
                // backpressure, or a version-specific transport mismatch).  Do not let
                // that rejection suppress AE2's ordinary one-copy transaction; otherwise
                // an overloaded provider becomes completely undispatchable.
            }

            var fastResult = blocking ? null : fastPath.tryDispatch(
                    request, provider, singlePower, energyService, diagnostics, markProviderAttempt);
            if (fastResult != null) {
                return Result.accepted(fastResult.acceptedCrafts(), true);
            }
            if (request.job().suspended) return Result.none();

            var parallelResult = blocking ? null : tryDispatchOrdinaryBatch(
                    request, provider, singlePower, energyService, budget, diagnostics,
                    markProviderAttempt, markNormalResume);
            if (parallelResult != null) {
                return parallelResult;
            }

            // A batch is an optional optimization. If it is unavailable, rejected, or dynamically ambiguous,
            // the same provider still receives the normal one-copy fallback.
            if (!budget.canAttemptOrdinary()) {
                diagnostics.budget();
                continue;
            }

            var plan = ECOBatchDispatchPlanning.plan(request, provider, 1, 1, singlePower,
                    energyService, ECOBatchMode.SINGLE);
            if (plan == null) continue;
            var overload = cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge.prepare(
                    owner, request.pattern(), request.job().link.getCraftingID(),
                    request.job().finalOutput == null ? null : request.job().finalOutput.what(),
                    request.job().waitingFor.list);
            if (!overload.canDispatch()) continue;
            if (scaledProvider && !processing.claimFallbackAttempt(request.pattern())) {
                diagnostics.budget();
                continue;
            }
            ECOBatchAdmission admission;
            try {
                admission = ECOBatchExecutor.execute(plan, request.inputs(), request.outputs(), request.remainders(),
                        request.inventory(), request.level(), request.job().link.getCraftingID(),
                        () -> energyTransaction.reserve(energyService, singlePower, plan.craftCount()), batch -> {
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
                failAmbiguousDispatch(request, provider, "ordinary", failure);
                return Result.none();
            } catch (RuntimeException failure) {
                request.job().failPermanently("ORDINARY_BATCH_SETTLEMENT_FAILURE");
                throw failure;
            }
            if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
                diagnostics.pushRejected(request.pattern(), provider);
                continue;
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

        return Result.none();
    }

    /**
     * Ordinary-path batch dispatch for providers that explicitly own a parallel queue. This does not use the
     * FastPath cache or any FastPath recipe proof; the provider validates the complete scaled input contract.
     */
    @Nullable
    private Result tryDispatchOrdinaryBatch(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double singlePower,
            IEnergyService energyService,
            ECOCraftingDispatchBudget budget,
            ECODispatchStallDiagnostics diagnostics,
            Consumer<ICraftingProvider> markProviderAttempt,
            Runnable markNormalResume) {
        var parallelProvider = ECOParallelCraftingProviders.find(provider);
        if (parallelProvider == null) {
            return null;
        }

        int providerCapacity;
        try {
            providerCapacity = parallelProvider.eco$getAvailableParallelSlots();
        } catch (RuntimeException unavailable) {
            return null;
        }
        var plan = ECOBatchDispatchPlanning.plan(request, provider, providerCapacity, Long.MAX_VALUE,
                singlePower, energyService, ECOBatchMode.LINEAR);
        if (plan == null) return null;
        ECOBatchAdmission admission;
        try {
            admission = ECOBatchExecutor.execute(plan, request.inputs(), request.outputs(), request.remainders(),
                    request.inventory(), request.level(), request.job().link.getCraftingID(),
                    () -> energyTransaction.reserve(energyService, singlePower, plan.craftCount()), batch -> {
                        markProviderAttempt.accept(provider);
                        budget.recordNormalProbe();
                        diagnostics.probe();
                        markNormalResume.run();
                        return parallelProvider.eco$pushPatternBatch(batch.identity().originalPattern(),
                                batch.inputCounters(), batch.craftCount(), batch.jobId())
                                ? ECOBatchAdmission.accepted(batch.craftCount(), false) : ECOBatchAdmission.rejected();
                    });
        } catch (ECOIndeterminateBatchException failure) {
            failAmbiguousDispatch(request, provider, "parallel", failure);
            return Result.none();
        } catch (RuntimeException failure) {
            request.job().failPermanently("PARALLEL_BATCH_SETTLEMENT_FAILURE");
            throw failure;
        }
        if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
            diagnostics.pushRejected(request.pattern(), provider);
            return null;
        }
        long accepted = admission.acceptedCrafts();
        var result = ECOCraftingDispatchResult.batch(accepted,
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.outputs()), accepted),
                ECOBatchCraftingHelper.multiply(ECOFastPathStacks.copyCounter(request.remainders()), accepted));
        try {
            accounting.apply(request, result, budget::recordAcceptedNormalPush, provider);
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_PARALLEL_ACCOUNTING_FAILURE");
            throw failure;
        }
        diagnostics.progress(TickHandler.instance().getCurrentTick());
        return Result.accepted(accepted, false);
    }

    private static void failAmbiguousDispatch(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            String path, RuntimeException failure) {
        String reason = "AMBIGUOUS_" + path.toUpperCase(java.util.Locale.ROOT) + "_PROVIDER_OWNERSHIP";
        request.job().failPermanently(reason);
        if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error("ECO {} provider {} threw after dispatch began; the job is suspended without replaying inputs",
                path, provider.getClass().getName(), failure);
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

    public record Result(long acceptedCrafts, boolean accepted, boolean fastPath) {
        public static Result accepted(long count, boolean fastPath) {
            return new Result(count, true, fastPath);
        }

        public static Result none() {
            return new Result(0L, false, false);
        }
    }
}
