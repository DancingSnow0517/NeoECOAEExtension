package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import cn.dancingsnow.neoecoae.integration.ae2craftingtime.ECOCraftingTimeCompat;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import appeng.api.config.Actionable;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingDispatchEvent;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobContext;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOExactBatchPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;
import cn.dancingsnow.neoecoae.integration.extendedaeplus.ECOExtendedAEPlusVirtualCrafting;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.util.function.Consumer;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Applies an accepted ordinary or batch result to the CPU-owned job ledger. */
public final class ECOCraftingDispatchAccounting {
    private static final Logger LOGGER = LoggerFactory.getLogger("neoecoae.dispatch");

    private final Consumer<AEKey> postChange;
    private final Runnable markDirty;
    private final Function<ExecutingCraftingJob, ECOCraftingJobContext> contextFactory;
    private final Consumer<ECOCraftingDispatchEvent> dispatchEvent;

    public ECOCraftingDispatchAccounting(
            Consumer<AEKey> postChange,
            Runnable markDirty,
            Function<ExecutingCraftingJob, ECOCraftingJobContext> contextFactory,
            Consumer<ECOCraftingDispatchEvent> dispatchEvent
    ) {
        this.postChange = postChange;
        this.markDirty = markDirty;
        this.contextFactory = contextFactory;
        this.dispatchEvent = dispatchEvent;
    }

    void applyExact(
            ECOCraftingDispatchRequest request,
            ECOExactBatchPlanner.PreparedBatch batch,
            ICraftingProvider provider
    ) {
        var job = request.job();
        if (!job.exactOrder) {
            throw new IllegalStateException("Exact dispatch requires a big order");
        }

        audit(
                request,
                batch.craftQuantity(),
                batch.outputQuantities(),
                batch.remainderQuantities(),
                "exact-batch",
                () -> {
                    var waiting = (ECOExactInventory) job.waitingFor;
                    waiting.restoreQuantities(batch.outputQuantities());
                    waiting.restoreQuantities(batch.remainderQuantities());
                    batch.remainderQuantities()
                            .forEach(
                                    (key, amount) -> job.timeTracker.addMaxItems(
                                            amount,
                                            key.getType()
                                    )
                            );
                    job.tasks.get(request.pattern()).accept(batch.craftQuantity());
                    if (job.executionRuntime != null) {
                        job.executionRuntime.onAcceptedExact(
                                request.candidate(),
                                batch.craftQuantity(),
                                request.inputs()
                        );
                    }

                    if (batch.craftQuantity().compareTo(PlannerAmount.ONE) > 0) {
                        batch.outputQuantities().forEach((key, amount) -> {
                            if (amount.signum() > 0) {
                                job.batchedOutputs.add(key);
                            }
                        });
                    }

                    dispatchEvent.accept(
                            new ECOCraftingDispatchEvent(
                                    contextFactory.apply(job),
                                    request.pattern(),
                                    batch.craftCount(),
                                    provider
                            )
                    );
                    ECOParallelCraftingProviders.afterCpuAccounting(provider);
                    batch.outputQuantities().keySet().forEach(postChange);
                    batch.remainderQuantities().keySet().forEach(postChange);
                    markDirty.run();
                }
        );
    }

    /** Applies an accepted result and emits the stable dispatch event after ledger mutation. */
    void apply(
            ECOCraftingDispatchRequest request,
            ECOCraftingDispatchResult result,
            ICraftingProvider provider
    ) {
        var job = request.job();

        audit(
                request,
                result.acceptedCrafts(),
                result.outputs(),
                result.remainders(),
                "dispatch",
                () -> {
                    boolean virtual = !job.exactOrder
                            && ECOExtendedAEPlusVirtualCrafting.isEnabled(provider)
                            && hasTerminalVirtualOutput(request);
                    for (var output : result.outputs()) {
                        boolean virtualOutput = virtual && output.what().equals(job.finalOutput.what());
                        long virtualAmount = virtualOutput ? Math.min(output.amount(), Math.max(0L, job.remainingAmount)) : 0L;
                        job.remainingAmount -= virtualAmount;
                        if (virtualAmount > 0L) {
                            job.timeTracker.decrementItems(virtualAmount, output.what().getType());
                        }

                        // Virtual final products need no return. Intermediate products and containers still do.
                        if (!virtualOutput) {
                            job.waitingFor.insert(output.what(), output.amount(), Actionable.MODULATE);
                        }
                    }

                    for (var remainder : result.remainders()) {
                        job.waitingFor.insert(remainder.what(), remainder.amount(), Actionable.MODULATE);
                        job.timeTracker.addMaxItems(remainder.amount(), remainder.what().getType());
                    }

                    job.tasks.get(request.pattern()).accept(result.acceptedCrafts());
                    if (job.executionRuntime != null) {
                        job.executionRuntime.onAccepted(request.candidate(), result.acceptedCrafts(), request.inputs());
                    }

                    if (result.acceptedCrafts() > 1L) {
                        for (var output : result.outputs()) {
                            if (output.amount() > 0L) {
                                job.batchedOutputs.add(output.what());
                            }
                        }
                    }

                    var context = contextFactory.apply(job);
                    if (!job.exactOrder && ECOCraftingTimeCompat.available()
                            && context.cpu() instanceof ECOCraftingCPU cpu) {
                        for (var output : result.outputs()) {
                            if (!virtual || !output.what().equals(job.finalOutput.what())) {
                                ECOCraftingTimeCompat.expect(cpu, output.what(), output.amount());
                            }
                        }
                        for (var remainder : result.remainders()) {
                            ECOCraftingTimeCompat.expect(cpu, remainder.what(), remainder.amount());
                        }
                    }
                    dispatchEvent.accept(
                            new ECOCraftingDispatchEvent(
                                    context,
                                    request.pattern(),
                                    result.acceptedCrafts(),
                                    provider
                            )
                    );
                    ECOParallelCraftingProviders.afterCpuAccounting(provider);

                    for (var output : request.pattern().getOutputs()) {
                        postChange.accept(output.what());
                    }

                    markDirty.run();
                }
        );
    }

    private static boolean hasTerminalVirtualOutput(ECOCraftingDispatchRequest request) {
        var job = request.job();
        if (job.finalOutput == null) {
            return false;
        }

        var key = job.finalOutput.what();

        // Never virtually consume a product used as a dependency or a cycle seed in this plan.
        for (var pattern : job.tasks.keySet()) {
            for (var input : pattern.getInputs()) {
                for (var possible : input.getPossibleInputs()) {
                    if (key.equals(possible.what())) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    private static void audit(
            ECOCraftingDispatchRequest request,
            Object acceptedCrafts,
            Object outputs,
            Object remainders,
            String path,
            Runnable accounting
    ) {
        if (!NEConfig.ecoDispatchWatchdogDebug) {
            accounting.run();
            return;
        }

        String before = accountingState(request);
        LOGGER.info(
                "[ECO-DISPATCH-REASON] stage=accounting-before path={} job={} phase={} task={} pattern={} acceptedCrafts={} taskRemaining={} jobRemaining={} outputs={} remainders={} state={}",
                path,
                request.job().link.getCraftingID(),
                request.candidate().phaseIndex(),
                request.candidate().taskId(),
                request.pattern().getDefinition(),
                acceptedCrafts,
                remainingTask(request),
                request.job().remainingAmount,
                outputs,
                remainders,
                before
        );

        try {
            accounting.run();
        } catch (RuntimeException | Error failure) {
            LOGGER.error(
                    "[ECO-DISPATCH-REASON] stage=accounting-failed path={} job={} phase={} task={} acceptedCrafts={} state={}",
                    path,
                    request.job().link.getCraftingID(),
                    request.candidate().phaseIndex(),
                    request.candidate().taskId(),
                    acceptedCrafts,
                    accountingState(request),
                    failure
            );
            throw failure;
        }

        LOGGER.info(
                "[ECO-DISPATCH-REASON] stage=accounting-after path={} job={} phase={} task={} acceptedCrafts={} taskRemaining={} jobRemaining={} state={}",
                path,
                request.job().link.getCraftingID(),
                request.candidate().phaseIndex(),
                request.candidate().taskId(),
                acceptedCrafts,
                remainingTask(request),
                request.job().remainingAmount,
                accountingState(request)
        );
    }

    private static long remainingTask(ECOCraftingDispatchRequest request) {
        var progress = request.job().tasks.get(request.pattern());
        return progress == null ? -1L : progress.value;
    }

    private static String accountingState(ECOCraftingDispatchRequest request) {
        var runtime = request.job().executionRuntime;
        return runtime == null ? "legacy-runtime" : runtime.describeDispatchState(request.candidate());
    }
}
