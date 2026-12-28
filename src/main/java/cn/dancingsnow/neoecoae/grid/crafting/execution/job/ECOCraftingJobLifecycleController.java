package cn.dancingsnow.neoecoae.grid.crafting.execution.job;

import cn.dancingsnow.neoecoae.integration.ae2craftingtime.ECOCraftingTimeCompat;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.ECOExactCraftingPlan;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltApi;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.features.IPlayerRegistry;
import appeng.crafting.CraftingLink;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlanningResultRegistry;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobResult;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingLifecycle;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.config.NEConfig;
import appeng.core.AELog;
import appeng.core.sync.packets.CraftingJobStatusPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;

/** Coordinates CPU job ownership, attachment lifetime and terminal transitions. */
public final class ECOCraftingJobLifecycleController {
    private final ECOCraftingCPULogic host;

    public ECOCraftingJobLifecycleController(ECOCraftingCPULogic host) {
        this.host = host;
    }

    public ICraftingSubmitResult submit(IGrid grid, ICraftingPlan plan, IActionSource src,
                                 @Nullable ICraftingRequester requester) {
        if (host.getJob() != null || host.hasOwnedItems() || host.getPermanentExecutionError() != null) {
            return CraftingSubmitResult.CPU_BUSY;
        }
        if (!host.cpu.isActive()) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
        if (host.cpu.getAvailableStorage() < plan.bytes()) {
            return CraftingSubmitResult.CPU_TOO_SMALL;
        }

        var attachedPlanningResult = (Object) plan instanceof ECOCraftingPlanDiagnostics diagnostics
                ? diagnostics.neoecoae$getPlanningResult() : null;
        if (attachedPlanningResult == null) {
            attachedPlanningResult = ECOPlanningResultRegistry.findExact(plan);
        }
        var contract = ECOPlanningResultRegistry.resolveContract(plan, attachedPlanningResult);
        var executionPlan = contract == null ? ECOPlanningResultRegistry.resolveExecutionPlan(plan)
                : contract.executionPlan();
        if (plan instanceof ECOExactCraftingPlan exact) {
            executionPlan = exact.execution();
        }

        // Validate before extracting materials and give the job the exact counts we checked.
        Map<IPatternDetails, PlannerAmount> importedTasks;
        try {
            importedTasks = ExecutingCraftingJob.importedTasks(plan, executionPlan);
        } catch (RuntimeException invalidWrapper) {
            if (NEConfig.ecoCraftSubmissionDebug) {
                AELog.warn("Cannot normalize imported crafting plan: %s", invalidWrapper.getMessage());
            }
            return CraftingSubmitResult.INCOMPLETE_PLAN;
        }

        var patterns = importedTasks == null ? plan.patternTimes().keySet() : importedTasks.keySet();
        if (ThunderboltApi.containsTianshuLoop(patterns)) {
            return CraftingSubmitResult.NO_CPU_FOUND;
        }

        host.exactInventory().setEnabled(plan instanceof ECOExactCraftingPlan);
        var missingIngredient = host.extractInitialItems(plan, grid, src);
        if (missingIngredient != null) {
            return CraftingSubmitResult.missingIngredient(missingIngredient);
        }

        var playerId = src.player()
                .map(player -> player instanceof ServerPlayer serverPlayer
                        ? IPlayerRegistry.getPlayerId(serverPlayer) : null)
                .orElse(null);
        var craftId = UUID.randomUUID();
        ECOCraftingJobLifecycle.startNewJob(host.cpu.getLevel(), craftId);
        var linkCpu = new CraftingLink(
                CraftingCpuHelper.generateLinkData(craftId, requester == null, false), host.cpu);
        var job = new ExecutingCraftingJob(
                plan, executionPlan, importedTasks,
                host::postChange, linkCpu, playerId
        );
        if (contract != null) {
            job.fuzzyPlanningItemIds = contract.fuzzyPlanningItemIds();
            if (attachedPlanningResult != null && contract.planningId().equals(attachedPlanningResult.planningId())) {
                var improvements = attachedPlanningResult.improvements();
                if (improvements != null && improvements.belongsTo(grid.getCraftingService())) {
                    job.improvements = improvements;
                }
            }
        }
        if (plan instanceof ECOExactCraftingPlan exact) {
            job.fuzzyPlanningItemIds = exact.fuzzyPlanningItemIds();
        }
        host.setJobFromLifecycle(job);
        if (job.exactOrder && linkCpu.isStandalone())
            linkCpu.setNexus(new appeng.crafting.CraftingLinkNexus(linkCpu.getCraftingID()));
        var admission = cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderRequest.forSubmission(plan);
        if (admission != null) {
            host.bigOrder.start(admission, src);
        }
        host.outputDeliveryForPersistence().clearPendingFinalOutputs();
        initializeJobAttachments();

        var taskScheduler = host.taskSchedulerForLifecycle();
        taskScheduler.resetDispatchState();
        taskScheduler.bindDiagnostics(craftId, appeng.hooks.ticking.TickHandler.instance().getCurrentTick());
        // Publish planned outputs immediately so AE2 can display and cancel the new job before the first machine tick.
        var initialStatusItems = new appeng.api.stacks.KeyCounter();
        host.getAllItems(initialStatusItems);
        for (var entry : initialStatusItems) {
            host.postChange(entry.getKey());
        }

        host.markCpuDirty();
        host.notifyJobOwner(job, CraftingJobStatusPacket.Status.STARTED);
        if (!job.exactOrder) ECOCraftingTimeCompat.start(host.cpu, grid, plan, src);

        if (requester != null) {
            var linkReq = new CraftingLink(
                    CraftingCpuHelper.generateLinkData(craftId, false, true), requester);
            var craftingService = (CraftingService) grid.getCraftingService();
            craftingService.addLink(linkCpu);
            craftingService.addLink(linkReq);
            ECOCraftingLifecycle.fireJobStarted(host.createJobContext(job));
            return CraftingSubmitResult.successful(linkReq);
        }

        ECOCraftingLifecycle.fireJobStarted(host.createJobContext(job));
        return CraftingSubmitResult.successful(null);
    }

    public void finish(boolean success) {
        var finishingJob = host.getJob();
        if (finishingJob == null) {
            return;
        }
        if (success && host.bigOrder.finishChild()) return;
        // Standalone links may have no nexus to retain markDone(); keep the final live-graph state explicit.
        finishingJob.finishCraftingGraph(host.getInventory(), success);
        var context = host.createJobContext(finishingJob);
        long remainingAmount = Math.max(0L, finishingJob.remainingAmount);
        long completedAmount = Math.max(0L, context.requestedAmount() - remainingAmount);
        var result = new ECOCraftingJobResult(
                success ? ECOCraftingJobResult.Status.SUCCESS : ECOCraftingJobResult.Status.CANCELLED,
                context.requestedAmount(), completedAmount, remainingAmount);

        ECOCraftingJobLifecycle.finishOwner(host.cpu.getLevel(), finishingJob.link.getCraftingID(), success,
                () -> hasJob(finishingJob.link.getCraftingID()));
        if (success) {
            finishingJob.link.markDone();
        } else {
            finishingJob.link.cancel();
        }

        finishingJob.waitingFor.clear();
        for (var entry : finishingJob.tasks.entrySet()) {
            for (var output : entry.getKey().getOutputs()) {
                host.postChange(output.what());
            }
        }

        host.notifyJobOwner(
                finishingJob,
                success ? CraftingJobStatusPacket.Status.FINISHED : CraftingJobStatusPacket.Status.CANCELLED);
        clearJobAttachments(result);
        host.setJobFromLifecycle(null);
        host.taskSchedulerForLifecycle().reset();
        host.storeItems();
        host.outputDeliveryForPersistence().clearPendingFinalOutputs();
        if (!finishingJob.exactOrder) ECOCraftingTimeCompat.finish(host.cpu, success);
        ECOCraftingLifecycle.fireJobFinished(context, result);
        host.bigOrder.clear();
    }

    public void cancel() {
        var current = host.getJob();
        if (current == null) {
            return;
        }
        if (host.bigOrder.progress() != null) {
            host.bigOrder.cancel();
            ECOCraftingJobLifecycle.finishOwner(host.cpu.getLevel(), current.link.getCraftingID(), false,
                    () -> hasJob(current.link.getCraftingID()));
        }
        finish(false);
    }

    private boolean hasJob(UUID jobId) {
        var current = host.getJob();
        return current != null && jobId.equals(current.link.getCraftingID());
    }

    public void initializeJobAttachments() {
        var job = host.getJob();
        if (job != null) {
            host.jobAttachmentsForLifecycle().initialize(host.createJobContext(job));
        }
    }

    public void clearJobAttachments(ECOCraftingJobResult result) {
        host.jobAttachmentsForLifecycle().clear(result);
    }
}
