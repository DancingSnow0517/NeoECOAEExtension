package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.AEKey;
import appeng.hooks.ticking.TickHandler;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOExactBatchPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.HashSet;
import java.util.Set;

/**
 * Optional batch dispatch boundary. It owns FastPath preparation, energy reservation, physical push, and rollback;
 * the task scheduler only observes an accepted immutable result.
 */
public final class ECOCraftingFastPathDispatcher {
    private static final Logger LOGGER = LoggerFactory.getLogger(NeoECOAE.MOD_ID);
    // Server-thread only; release diagnostics when this CPU starts another job.
    private final Set<ExactDiagnosticKey> exactDiagnostics = new HashSet<>();
    private java.util.UUID diagnosticJob;
    private record ExactDiagnosticKey(Object provider, Object pattern, String reason) {}

    private final ECOCraftingEnergyTransaction energyTransaction;
    private final ECOCraftingDispatchAccounting accounting;

    public ECOCraftingFastPathDispatcher(
            ECOCraftingEnergyTransaction energyTransaction,
            ECOCraftingDispatchAccounting accounting
    ) {
        this.energyTransaction = energyTransaction;
        this.accounting = accounting;
    }

    PlannerAmount tryExactDispatch(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double singlePower,
            IEnergyService energyService,
            Consumer<ICraftingProvider> recordAttempt
    ) {
        if (!request.job().exactOrder
                || !(request.inventory() instanceof ECOExactInventory inventory)) {
            exactDiagnostic(request, provider, "not-an-exact-inventory", null);
            return PlannerAmount.ZERO;
        }
        var target = ECOFastPathFacade.resolveProvider(provider);
        if (target == null) {
            exactDiagnostic(request, provider, "no-fast-path-adapter", null);
            return PlannerAmount.ZERO;
        }
        var initialRequest = request.job().tasks.get(request.pattern()).remainingQuantity();
        // Use the exact task count here. The runtime bounds it by the active cycle step.
        PlannerAmount requested = initialRequest;
        exactDiagnostic(request, provider, "requested", requested);
        var runtime = request.job().executionRuntime;
        if (runtime != null) {
            requested = runtime.exactAllowance(request.candidate(), requested);
        }
        exactDiagnostic(request, provider, "after-runtime-allowance", requested);
        var runtimeAllowance = requested;
        if (!Double.isFinite(singlePower) || singlePower < 0) {
            return PlannerAmount.ZERO;
        }
        if (singlePower > 0) {
            requested = PlannerAmount.of(ECOBatchCraftingHelper.maxAffordableCrafts(
                    singlePower, requested.toBigInteger(),
                    offer -> energyService.extractAEPower(offer, Actionable.SIMULATE, PowerMultiplier.CONFIG)
            ));
            if (requested.signum() <= 0) {
                exactDiagnostic(request, provider, "energy-limit", requested);
                return PlannerAmount.ZERO;
            }
        }
        exactDiagnostic(request, provider, "after-energy-allowance", requested);
        var context = ECOBatchDispatchContext.create(request.pattern(),
            request.inputs(), request.outputs(), request.remainders(), request.level(), request.job().link.getCraftingID());
        var energyAllowance = requested;
        var materialAllowance = new PlannerAmount[1];
        var batch = ECOExactBatchPlanner.prepare(
            target, context, inventory, requested,
            runtime == null ? Map.of() : runtime.protectedStartupSeed(request.candidate()),
            amount -> {
                materialAllowance[0] = amount;
                exactDiagnostic(request, provider, "after-material-allowance", amount);
            });
        if (batch == null) {
            exactDiagnostic(request, provider, "provider-rejected-or-long-only", requested);
            return PlannerAmount.ZERO;
        }
        exactDiagnostic(request, provider, "provider-admitted", batch.craftQuantity(),
            () -> "initial=" + initialRequest + " runtime=" + runtimeAllowance
                + " energy=" + energyAllowance + " material=" + materialAllowance[0]);
        var energy = energyTransaction.reserve(energyService, singlePower, batch.craftCount());
        if (energy == null) {
            exactDiagnostic(request, provider, "exact-energy-reservation-failed", batch.craftQuantity());
            return PlannerAmount.ZERO;
        }
        recordAttempt.accept(provider);
        try {
            if (!batch.submit(energy)) {
                exactDiagnostic(request, provider, "provider-commit-rejected", batch.craftQuantity());
                return PlannerAmount.ZERO;
            }
        } catch (ECOIndeterminateBatchException failure) {
            request.job().failPermanently("INDETERMINATE_EXACT_BATCH_ACCEPTANCE");
            throw failure;
        }
        try {
            accounting.applyExact(request, batch, provider);
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_EXACT_BATCH_ACCOUNTING_FAILURE");
            throw failure;
        }
        return batch.craftQuantity();
    }

    private void exactDiagnostic(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            String reason, PlannerAmount amount) {
        exactDiagnostic(request, provider, reason, amount, () -> "");
    }

    private void exactDiagnostic(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            String reason, PlannerAmount amount, java.util.function.Supplier<String> details) {
        var jobId = request.job().link.getCraftingID();
        if (!java.util.Objects.equals(jobId, diagnosticJob)) {
            exactDiagnostics.clear();
            diagnosticJob = jobId;
        }
        var key = new ExactDiagnosticKey(provider, request.pattern(), reason);
        if (exactDiagnostics.size() < 4096 && exactDiagnostics.add(key)) {
            LOGGER.warn("[big-order] exact dispatch diagnostic reason={} requested={} provider={} job={} pattern={} inputs={} limits={}",
                reason, amount, provider.getClass().getName(), jobId,
                request.pattern().getOutputs(), java.util.Arrays.toString(request.inputs()), details.get());
        }
    }

    long tryDispatch(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double singlePower,
            IEnergyService energyService,
            ECODispatchStallDiagnostics diagnostics,
            Consumer<ICraftingProvider> recordProviderAttempt
    ) {
        ECOFastPathFacade.PreparedBatch batch = ECOFastPathFacade.prepare(
                provider,
                request.pattern(),
                request.inputs(),
                request.outputs(),
                request.remainders(),
                request.inventory(),
                safeWaitingBatch(request, singlePower),
                singlePower,
                energyService,
                request.level(),
                request.job().link.getCraftingID(),
                request.job().exactOrder
        );
        if (batch != null
                && request.job().executionRuntime != null
                && !(request.job().exactOrder
                        ? request.job().executionRuntime.preservesStartupSeeds(
                                request.candidate(),
                                batch.exactInputTotal(),
                                request.inventory()
                        )
                        : request.job().executionRuntime.preservesStartupSeeds(
                                request.candidate(),
                                batch.inputTotal(),
                                request.inventory()
                        ))) {
            // The batch calculator sees the physical CPU inventory. Do not cross another phase's seed lease;
            // ordinary fallback still uses the protected input preview selected by the scheduler.
            batch = null;
        }

        if (batch == null) {
            return 0L;
        }

        long batchCount = batch.craftCount();
        boolean accepted = false;
        recordProviderAttempt.accept(provider);
        try {
            accepted = batch.submit(ignored -> energyTransaction.reserve(energyService, singlePower, batchCount));
        } catch (ECOIndeterminateBatchException failure) {
            request.job().failPermanently("INDETERMINATE_FAST_PATH_ACCEPTANCE");
            throw failure;
        } catch (RuntimeException failure) {
            if (NEConfig.ecoDispatchWatchdogDebug) {
                LOGGER.warn("Atomic batch rejected; inputs restored, trying ordinary provider push", failure);
            }
        }

        if (!accepted) {
            diagnostics.batchRejected(request.pattern(), provider);
            return 0L;
        }

        ECOCraftingDispatchResult result = ECOCraftingDispatchResult.batch(
                batch.craftCount(),
                batch.outputs(),
                batch.remainders()
        );

        try {
            accounting.apply(request, result, provider);
        } catch (RuntimeException failure) {
            request.job().failPermanently("POST_ACCEPT_FAST_PATH_ACCOUNTING_FAILURE");
            throw failure;
        }

        diagnostics.progress(TickHandler.instance().getCurrentTick());
        return result.acceptedCrafts();
    }

    static long safeWaitingBatch(ECOCraftingDispatchRequest request, double singlePower) {
        long limit = Math.min(request.allowedCrafts(), ECOCraftingEnergyTransaction.maxSafeCrafts(singlePower));
        if (request.job().exactOrder) {
            return limit;
        }

        var perCraft = new HashMap<AEKey, Long>();

        try {
            for (var entry : request.outputs()) {
                perCraft.merge(entry.getKey(), entry.getLongValue(), Math::addExact);
            }

            for (var entry : request.remainders()) {
                perCraft.merge(entry.getKey(), entry.getLongValue(), Math::addExact);
            }

            for (var entry : perCraft.entrySet()) {
                if (entry.getValue() <= 0L) {
                    return 0L;
                }

                long waiting = request.job().waitingFor.list.get(entry.getKey());
                if (waiting < 0L) {
                    return 0L;
                }

                limit = Math.min(limit, (Long.MAX_VALUE - waiting) / entry.getValue());
            }

            return limit;
        } catch (ArithmeticException overflow) {
            return 0L;
        }
    }
}
