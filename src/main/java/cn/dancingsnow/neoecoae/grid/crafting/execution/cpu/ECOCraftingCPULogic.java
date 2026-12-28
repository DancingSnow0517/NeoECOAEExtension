package cn.dancingsnow.neoecoae.grid.crafting.execution.cpu;

import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ECOCraftingPlanUpdater;
import cn.dancingsnow.neoecoae.grid.crafting.execution.output.ECOCpuInventoryReturn;
import cn.dancingsnow.neoecoae.integration.ae2craftingtime.ECOCraftingTimeCompat;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

import cn.dancingsnow.neoecoae.api.me.attachment.ECOCraftingJobAttachments;
import cn.dancingsnow.neoecoae.api.me.completion.ECOVirtualCraftingCompletionSink;
import cn.dancingsnow.neoecoae.api.me.dispatch.ECOCraftingCpuContext;
import cn.dancingsnow.neoecoae.api.me.dispatch.ECOCraftingDispatchPolicyRegistry;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobContext;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobResult;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingLifecycle;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimRequest;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimResult;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimSink;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlanningResultRegistry;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.progress.ECOCraftingProgressSink;
import cn.dancingsnow.neoecoae.api.me.progress.ECOCraftingProgressSnapshot;
import cn.dancingsnow.neoecoae.api.me.progress.ECOCraftingProgressView;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.google.common.base.Preconditions;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import cn.dancingsnow.neoecoae.api.me.provider.ECOJobAwareCraftingProvider;
import appeng.api.features.IPlayerRegistry;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.core.AELog;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.CraftingJobStatusPacket;
import appeng.crafting.CraftingLink;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.hooks.ticking.TickHandler;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOSingleCraftingExecutor;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.ECOPhaseScheduler;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.amount.NEMath;
import cn.dancingsnow.neoecoae.grid.storage.supply.ECOCreativeSupply;
import cn.dancingsnow.neoecoae.grid.storage.StoragePerformance;
import cn.dancingsnow.neoecoae.grid.crafting.execution.bigorder.ECOBigOrderController;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingDispatchAccounting;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingDispatchRequest;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingEnergyTransaction;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingFastPathDispatcher;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ECOCraftingJobLifecycleController;
import cn.dancingsnow.neoecoae.grid.crafting.execution.output.ECOCraftingOutputDelivery;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingProviderDispatcher;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingTaskScheduler;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ECOExecutionRuntime;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;

public class ECOCraftingCPULogic extends cn.dancingsnow.neoecoae.api.me.ECOCraftingCPULogic
        implements ECOCraftingProgressSink,
        ECOCraftingOutputClaimSink, ECOVirtualCraftingCompletionSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(NeoECOAE.MOD_ID);

    public final ECOCraftingCPU cpu;

    /**
     * 当前合成任务。
     */
    @Getter
    private ExecutingCraftingJob job = null;
    @Nullable private ECOExactRefillSchedule exactRefill;
    /**
     * 库存。
     */
    @Getter
    private final ListCraftingInventory inventory = new cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory(ECOCraftingCPULogic.this::postChange);
    private final Set<Consumer<AEKey>> listeners = new HashSet<>();
    private final ECOCraftingJobAttachments jobAttachments = new ECOCraftingJobAttachments();
    private final ECOProcessingMonitor processingMonitor = new ECOProcessingMonitor();
    /**
     * 如果 CPU 正在尝试清空库存但无法完成，则为 true。
     */
    @Getter
    private boolean cantStoreItems = false;
    private final ECOCraftingPlanUpdater planUpdater = new ECOCraftingPlanUpdater(this);
    private final ECOCpuInventoryReturn inventoryReturn = new ECOCpuInventoryReturn(this);
    private final java.util.Set<AEKey> returningKeys = new java.util.LinkedHashSet<>();
    private boolean returningItemsToNetwork;

    @Getter
    private long lastModifiedOnTick = TickHandler.instance().getCurrentTick();
    /** Bumped on every posted change or job swap so read-only view aggregates can be reused safely. */
    private long viewRevision;

    @Getter
    private boolean markedForDeletion = false;

    private final ECOCraftingEnergyTransaction energyTransaction;
    private final ECOCraftingTaskScheduler taskScheduler;
    private final ECOCraftingOutputDelivery outputDelivery;
    private final ECOCraftingCpuView view;
    private final ECOCraftingCpuPersistence persistence;
    private final ECOCraftingJobLifecycleController lifecycle;
    public final ECOBigOrderController bigOrder = new ECOBigOrderController(this);

    public ECOCraftingCPULogic(ECOCraftingCPU cpu) {
        this.cpu = cpu;
        this.energyTransaction = new ECOCraftingEnergyTransaction(
                this::markCpuDirty, TickHandler.instance()::getCurrentTick);
        var dispatchAccounting = new ECOCraftingDispatchAccounting(
                this::postChange, this::markCpuDirty, this::createJobContext,
                event -> {
                    processingMonitor.dispatched(event);
                    ECOCraftingLifecycle.firePatternDispatched(event);
                });
        var fastPathDispatcher = new ECOCraftingFastPathDispatcher(energyTransaction, dispatchAccounting);
        var providerDispatcher = new ECOCraftingProviderDispatcher(
                this, fastPathDispatcher, energyTransaction, dispatchAccounting);
        this.taskScheduler = new ECOCraftingTaskScheduler(providerDispatcher);
        this.outputDelivery = new ECOCraftingOutputDelivery(this);
        this.view = new ECOCraftingCpuView(this);
        this.persistence = new ECOCraftingCpuPersistence(this);
        this.lifecycle = new ECOCraftingJobLifecycleController(this);
    }

    public ICraftingSubmitResult trySubmitJob(
            IGrid grid, ICraftingPlan plan, IActionSource src, @Nullable ICraftingRequester requester) {
        return lifecycle.submit(grid, plan, src, requester);
    }

    public void tickCraftingLogic(IEnergyService eg, CraftingService cc) {
        if (job != null && ECOCraftingJobLifecycle.isTerminated(cpu.getLevel(), job.link.getCraftingID())) {
            cancel();
            return;
        }
        if (!cpu.isActive()) {
            return;
        }
        if (bigOrder.tick()) return;
        cantStoreItems = false;
        if (this.job == null) {
            energyTransaction.returnIdleCredit(eg);
            this.storeItems();
            if (!this.inventory.list.isEmpty() || inventoryReturn.failure() != null) {
                cantStoreItems = true;
            } else {
                if (markedForDeletion) {
                    cpu.deactivate();
                }
            }
            return;
        }
        if (job.link.isCanceled()) {
            cancel();
            return;
        }

        long currentTick = TickHandler.instance().getCurrentTick();
        if (!job.suspended) refillExactMaterials(currentTick);
        if (job == null) return;
        taskScheduler.bindDiagnostics(job.link.getCraftingID(), currentTick);
        deliverStoredFinalOutput();
        if (job == null || job.suspended) {
            return;
        }
        Level level = cpu.getLevel();
        if (level == null) {
            return;
        }

        inventoryReturn.returnReleasedSeeds(job, currentTick);
        if (job == null || job.suspended) {
            return;
        }
        planUpdater.tick(currentTick);
        taskScheduler.beginResolveTick(currentTick);
        try {
            if (!ECOCraftingDispatchPolicyRegistry.mayTick(createCpuContext(currentTick))) {
                return;
            }

            // Thunderbolt wraps this call. Every invocation shares the CPU's remaining tick allowance.
            int parallelism = Math.max(1, cpu.getCoProcessors());
            executeCrafting(parallelism, cc, eg, level);
        } finally {
            taskScheduler.finishResolveTick();
        }
        if (job != null) {
            taskScheduler.check(job);
        }
    }

    /** 从所有配方输入共用的实际库存中重试交付产物。 */
    private void deliverStoredFinalOutput() {
        outputDelivery.deliverStoredFinalOutput();
    }

    private Iterable<ICraftingProvider> collectAvailableProviders(CraftingService craftingService,
            IPatternDetails details) {
        // 此处必须且只能保留一次 getProviders 调用；仅在 CPU 中提供转发桩方法不足以满足兼容要求。
        return craftingService.getProviders(details);
    }

    /**
     * 尝试将样板推送到可用接口中，即执行实际的合成操作。
     *
     * @param maxPatterns 本轮可用并行数，每成功发配一批占用一次，部分接收也计一次。
     * @return 实际接收的配方份数，超出 int 范围时返回 Integer.MAX_VALUE。
     */
    public int executeCrafting(
            int maxPatterns, CraftingService craftingService, IEnergyService energyService, Level level) {
        // Mixin 二进制兼容锚点：Thunderbolt 会包装本方法中的这一调用，必须保留其调用位置。
        // 实际调度实现拆分到下方各策略对应的方法中；此处的守卫条件在运行时刻意保持为假。
        // 这里仅用于提供兼容锚点，绝不会访问合成提供者。
        if (thunderboltMixinAnchorEnabled()) {
            ICraftingProvider anchorProvider = null;
            anchorProvider.pushPattern(null, null);
        }
        return executeNormalCrafting(maxPatterns, craftingService, energyService, level);
    }

    private static boolean thunderboltMixinAnchorEnabled() {
        return false;
    }

    /** 执行一轮调度。 */
    public int executeNormalCrafting(
            int maxPatterns, CraftingService craftingService, IEnergyService energyService, Level level) {
        var current = job;
        if (current == null || current.suspended) {
            return 0;
        }
        return taskScheduler.execute(
                maxPatterns,
                craftingService,
                energyService,
                level,
                current,
                inventory,
                pattern -> collectAvailableProviders(craftingService, pattern),
                () -> job == current,
                createCpuContext(TickHandler.instance().getCurrentTick()),
                this::invokeNormalProvider);
    }

    /**
     * 普通合成提供者调用的兼容适配器。候选项和提供者的顺序由调度器管理；
     * 此处将各提供者特有的 AE2、Thunderbolt 和 Useless 调用行为保留在所属 CPU 中。
     */
    private boolean invokeNormalProvider(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        if (provider instanceof ECOCraftingPatternBusBlockEntity) {
            return ECOSingleCraftingExecutor.pushPattern(
                    provider,
                    request.pattern(),
                    request.inputs(),
                    request.outputs(),
                    request.remainders(),
                    request.level(),
                    request.job().link.getCraftingID());
        }

        var parallelProvider = ECOParallelCraftingProviders.find(provider);
        if (parallelProvider != null) {
            return parallelProvider.eco$pushPatternBatch(
                    request.pattern(), request.inputs(), 1L, request.job().link.getCraftingID());
        }

        // 兼容性约定：
        // 必须在 ECOCraftingCPULogic 中原样保留此 ICraftingProvider.pushPattern 调用。
        // Useless 和 Thunderbolt 的集成可能针对其所属类、方法描述符或调用点进行包装。
        var registered = cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade.pushRegisteredProvider(
            provider, request.pattern(), request.inputs(), request.job().link.getCraftingID());
        if (registered != null) return registered;
        if (provider instanceof ECOJobAwareCraftingProvider aware) {
            return aware.pushPattern(request.pattern(), request.inputs(), request.job().link.getCraftingID());
        }
        return provider.pushPattern(request.pattern(), request.inputs());
    }

    /** 将尚待接收的产物存入 CPU 自有的实际库存。 */
    public long insert(AEKey what, long amount, Actionable type) {
        var current = job;
        if (current == null || what == null || amount <= 0L) {
            return outputDelivery.insert(what, amount, type);
        }

        // AE2 Utility 通过此方法中的真实调用点重定向带 NBT 物品的等待库存匹配；
        // 结果继续交给输出交付组件，避免破坏当前的任务校验、记账和完成流程。
        long accepted = current.waitingFor.extract(what, amount, Actionable.SIMULATE);
        accepted = cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge
                .strictMatch(this, what, accepted, current.waitingFor.list.get(what));
        // AE2 Utility 还会重定向此方法中的真实 matches 调用，用于判断最终产物交付阶段。
        boolean matchesFinalOutput = current.finalOutput != null && what.matches(current.finalOutput);
        long strict = outputDelivery.insert(what, amount, type, accepted, matchesFinalOutput);
        if (job != current || strict >= amount) return strict;
        return strict + cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge
                .claim(this, current.link.getCraftingID(), what, amount - strict, type);
    }

    /**
     * 仅在此 CPU 仍持有所指定的合成任务时接收工作单元的产物，并将多余产物保留在本地。
     *
     * <p>工作单元的产物携带任务标识，但 AE2 的旧版 {@code insertIntoCpus} 接口不携带该信息。
     * 在 CPU 边界保留此检查，可防止产物被分配给恰好也在等待相同资源键的其他 CPU。</p>
     */
    public long insertForJob(UUID craftingJobId, AEKey what, long amount, Actionable type) {
        return outputDelivery.insertForJob(craftingJobId, what, amount, type);
    }

    public java.math.BigInteger insertExactForJob(UUID jobId, AEKey key,
            java.math.BigInteger amount, Actionable mode) {
        return outputDelivery.insertExactForJob(jobId, key, amount, mode);
    }

    /**
     * Claims an output when the machine's actual key is not necessarily the key reserved by the plan.
     * The waiting ledger is consumed only after the request has been validated; all un-delivered output is retained
     * in this CPU so a requester that accepts only part of the result cannot lose the remainder.
     */
    @Override
    public ECOCraftingOutputClaimResult claimCraftingOutput(ECOCraftingOutputClaimRequest request) {
        return outputDelivery.claimCraftingOutput(request);
    }

    /**
     * Completes a virtual execution while retaining ECO's task, phase and physical-output guards.
     */
    @Override
    public boolean tryCompleteVirtualCrafting(IPatternDetails pattern, long completedCrafts) {
        var current = job;
        if (current == null || pattern == null || completedCrafts <= 0L
                || ECOCraftingJobLifecycle.isTerminated(cpu.getLevel(), current.link.getCraftingID())) {
            return false;
        }

        Map.Entry<IPatternDetails, ExecutingCraftingJob.TaskProgress> taskEntry;
        try {
            taskEntry = current.tasks.entrySet().stream()
                    .filter(entry -> entry.getKey() == pattern
                            || ECOPhaseScheduler.samePattern(entry.getKey(), pattern))
                    .findFirst()
                    .orElse(null);
        } catch (RuntimeException rejected) {
            return false;
        }
        if (taskEntry == null || taskEntry.getValue() == null || taskEntry.getValue().value < completedCrafts) {
            return false;
        }

        if (current.executionRuntime != null) {
            ECOExecutionRuntime.DispatchCandidate candidate;
            try {
                candidate = current.executionRuntime.candidates().stream()
                        .filter(value -> ECOPhaseScheduler.samePattern(value.pattern(), pattern))
                        .findFirst()
                        .orElse(null);
            } catch (RuntimeException rejected) {
                return false;
            }
            if (candidate == null || completedCrafts > candidate.maxDispatchCount()) {
                return false;
            }
            try {
                current.executionRuntime.onVirtualAccepted(candidate, completedCrafts);
            } catch (RuntimeException rejected) {
                return false;
            }
        } else {
            taskEntry.getValue().accept(completedCrafts);
        }

        taskScheduler.progress(TickHandler.instance().getCurrentTick());
        markCpuDirty();

        if (!taskScheduler.hasPendingTasks(current)
                && current.waitingFor.list.isEmpty()
                && (current.executionRuntime == null || current.executionRuntime.isComplete())) {
            // A virtual provider has already accounted for the requested final output; no physical output callback
            // will arrive to decrement this field later.
            current.remainingAmount = 0L;
            finishJob(true);
        }
        return true;
    }

    public boolean hasCraftingJob(UUID craftingJobId) {
        return craftingJobId != null && job != null && craftingJobId.equals(job.link.getCraftingID());
    }

    /**
     * 完成当前合成任务。
     *
     * @param success 任务完成则为 true，取消则为 false。
     */
    @Override
    public void finishJob(boolean success) {
        lifecycle.finish(success);
    }

    /**
     * 取消当前合成任务。
     */
    public void cancel() {
        lifecycle.cancel();
    }

    /**
     * 尝试将所有本地存储的物品转存回存储网络。
     */
    public void storeItems() {
        storeItems(false);
    }

    /** Permanent removal must attempt the complete remaining inventory before the ordinary drop path runs. */
    public void storeItemsForRemoval() {
        storeItems(true);
    }

    private void storeItems(boolean completePass) {
        Preconditions.checkState(job == null, "CPU should not have a job to prevent re-insertion when dumping items");
        if (returningItemsToNetwork) {
            return;
        }

        returningItemsToNetwork = true;
        returningKeys.clear();
        try {
            inventoryReturn.run(completePass);
        } finally {
            returningItemsToNetwork = false;
            if (!returningKeys.isEmpty()) {
                var changed = java.util.List.copyOf(returningKeys);
                returningKeys.clear();
                changed.forEach(this::notifyListeners);
            }
        }
    }

    public ECOCpuInventoryReturn inventoryReturnForPersistence() {
        return inventoryReturn;
    }

    /** Initial extraction remains synchronous; a failed submission retains every unreturned input. */
    public @Nullable GenericStack extractInitialItems(ICraftingPlan plan, IGrid grid, IActionSource source) {
        var storage = grid.getStorageService().getInventory();

        for (var entry : plan.usedItems()) {
            long wanted = entry.getLongValue();
            if (wanted < 0) {
                throw new IllegalArgumentException("Negative initial material requirement");
            }

            if (wanted == 0) {
                continue;
            }

            long taken;
            try {
                taken = storage.extract(entry.getKey(), wanted, Actionable.MODULATE, source);
                if (taken < 0 || taken > wanted) {
                    throw new IllegalStateException("Invalid initial material extraction");
                }
            } catch (RuntimeException failure) {
                inventoryReturn.stop("INITIAL_EXTRACTION_UNCERTAIN " + entry.getKey() + " x " + wanted);
                if (job != null) {
                    job.failPermanently(inventoryReturn.failure());
                }
                throw failure;
            }

            if (taken > 0) {
                inventory.insert(entry.getKey(), taken, Actionable.MODULATE);
                markCpuDirty();
            }

            if (taken < wanted) {
                if (job == null) {
                    storeItems();
                }
                return new GenericStack(entry.getKey(), wanted - taken);
            }
        }

        return null;
    }

    public void postChange(@Nullable AEKey what) {
        taskScheduler.invalidateInputTemplates(what);
        lastModifiedOnTick = TickHandler.instance().getCurrentTick();
        viewRevision++;
        if (returningItemsToNetwork && what != null) {
            returningKeys.add(what);
        } else {
            notifyListeners(what);
        }
    }

    private void notifyListeners(@Nullable AEKey what) {
        for (var listener : listeners) listener.accept(what);
    }

    public void markCpuDirty() {
        cpu.markDirty();
    }

    public ECOCraftingTaskScheduler taskSchedulerForOutput() {
        return taskScheduler;
    }

    ECOCraftingTaskScheduler taskSchedulerForPersistence() {
        return taskScheduler;
    }

    public ECOCraftingTaskScheduler taskSchedulerForLifecycle() {
        return taskScheduler;
    }

    ECOCraftingJobAttachments jobAttachmentsForPersistence() {
        return jobAttachments;
    }

    public ECOCraftingJobAttachments jobAttachmentsForLifecycle() {
        return jobAttachments;
    }

    public ECOProcessingMonitor getProcessingMonitor() { return processingMonitor; }

    @Nullable public UUID getProcessingJobId() { return job == null ? null : job.link.getCraftingID(); }

    public java.util.List<IPatternDetails> getProcessingPatterns(AEKey output) {
        if (job == null) return java.util.List.of();
        return job.tasks.keySet().stream().filter(pattern -> java.util.Arrays.stream(pattern.getOutputs())
            .anyMatch(stack -> output.equals(stack.what()))).toList();
    }

    public boolean isProcessingStepStopped(AEKey output) {
        return job != null && job.isProcessingOutputStopped(output);
    }

    public boolean canControlProcessingStep(AEKey output) {
        return job != null && getProcessingPatterns(output).stream()
            .anyMatch(pattern -> job.isProcessingStepStopped(pattern) || job.tasks.get(pattern).value > 0);
    }

    /** Stops future dispatch only. Already accepted inputs and their expected outputs retain their ownership. */
    public boolean setProcessingStepStopped(AEKey output, boolean stopped) {
        if (job == null || !canControlProcessingStep(output)) return false;
        boolean changed;
        if (stopped) changed = job.stoppedProcessingOutputs.add(output);
        else {
            changed = false;
            for (var pattern : getProcessingPatterns(output)) {
                for (var result : pattern.getOutputs()) changed |= job.stoppedProcessingOutputs.remove(result.what());
            }
        }
        if (changed) {
            job.invalidateProcessingSteps();
            taskScheduler.resetDispatchState();
            taskScheduler.progress(TickHandler.instance().getCurrentTick());
            markCpuDirty();
            for (var pattern : getProcessingPatterns(output)) for (var result : pattern.getOutputs()) postChange(result.what());
        }
        return changed;
    }

    public void refreshProcessingProgress() {
        Level level = cpu.getLevel();
        if (job != null && level != null) processingMonitor.advance(level, level.getGameTime());
    }

    public cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress getProcessingProgress(AEKey key) {
        Level level = cpu.getLevel();
        return job == null || (getWaitingFor(key) <= 0 && getPendingOutputs(key) <= 0) || level == null
            ? cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.EMPTY
            : processingMonitor.sample(level, key, level.getGameTime());
    }

    ECOCraftingEnergyTransaction energyTransactionForPersistence() {
        return energyTransaction;
    }

    public ECOCraftingOutputDelivery outputDeliveryForPersistence() {
        return outputDelivery;
    }

    void setJobFromPersistence(@Nullable ExecutingCraftingJob restoredJob) {
        releaseExactRefillSchedule();
        planUpdater.reset();
        this.job = restoredJob;
        viewRevision++;
        super.job = restoredJob;
        exactInventory().setEnabled(restoredJob != null && restoredJob.exactOrder);
    }

    public void setJobFromLifecycle(@Nullable ExecutingCraftingJob nextJob) {
        releaseExactRefillSchedule();
        if (nextJob != null && this.job != null) nextJob.inheritCraftingGraph(this.job);
        planUpdater.reset();
        this.job = nextJob;
        viewRevision++;
        super.job = nextJob;
        exactInventory().setEnabled(nextJob != null && nextJob.exactOrder);
    }

    public cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory exactInventory() {
        return (cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory) inventory;
    }

    public boolean hasJob() {
        return view.hasJob();
    }

    @Nullable
    public GenericStack getFinalJobOutput() {
        return view.getFinalJobOutput();
    }

    public long getRemainingJobOutputAmount() {
        return view.getRemainingJobOutputAmount();
    }

    /**
     * @deprecated Use {@link #getProgressView()} so integrations cannot mutate or depend on the tracker type.
     */
    @Deprecated(forRemoval = false)
    public ElapsedTimeTracker getElapsedTimeTracker() {
        return view.getElapsedTimeTracker();
    }

    /** Returns a detached progress snapshot for external displays and integrations. */
    public ECOCraftingProgressView getProgressView() {
        var base = view.getProgressView();
        var parent = bigOrder.progress();
        if (parent == null) return base;
        return new ECOCraftingProgressView() {
            public float progress() { return base.progress(); }
            public long elapsedTimeNanos() { return base.elapsedTimeNanos(); }
            public long startedWork(AEKeyType type) { return base.startedWork(type); }
            public long completedWork(AEKeyType type) { return base.completedWork(type); }
            public java.util.Optional<cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderProgress> bigOrder() {
                return java.util.Optional.of(parent);
            }
        };
    }

    @Override
    public void recordCompletedCraftingWork(long amount, AEKeyType keyType) {
        Preconditions.checkArgument(amount >= 0, "Completed crafting work must not be negative");
        Preconditions.checkNotNull(keyType, "keyType");
        if (this.job != null && amount != 0) {
            this.job.timeTracker.decrementItems(amount, keyType);
        }
    }

    public void readFromNBT(CompoundTag data) {
        readFromNBT(data,persistenceRegistries());
    }

    public void writeToNBT(CompoundTag data) {
        writeToNBT(data,persistenceRegistries());
    }

    @Override
    protected void readNativePersistentData(CompoundTag data) {
        persistence.read(data);
    }

    @Override
    protected void writeNativePersistentData(CompoundTag data) {
        persistence.write(data);
    }

    private net.minecraft.core.HolderLookup.Provider persistenceRegistries() {
        var level=cpu.getLevel();
        return level!=null?level.registryAccess():net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(
            net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
    }

    void loadJobAttachments(CompoundTag jobData) {
        if (job != null) jobAttachments.load(jobData, createJobContext(job));
    }

    void writeJobAttachments(CompoundTag jobData) {
        if (job != null) jobAttachments.save(jobData, createJobContext(job));
    }

    public ICraftingLink getLastLink() {
        if (this.job != null) {
            return this.job.link;
        }
        return null;
    }

    /**
     * 注册一个监听器，当存储物品、等待物品或待处理输出发生变化时接收通知。
     * 仅供菜单使用。务必通过 {@link #removeListener} 来移除。
     */
    public void addListener(Consumer<AEKey> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<AEKey> listener) {
        listeners.remove(listener);
    }

    public long getStored(AEKey template) {
        return view.getStored(template);
    }

    public long getWaitingFor(AEKey template) {
        return view.getWaitingFor(template);
    }

    /** Whether this output has actually used a multi-craft dispatch in the current job. */
    public boolean isBatchedOutput(AEKey template) {
        return view.isBatchedOutput(template);
    }

    public void getAllWaitingFor(Set<AEKey> waitingFor) {
        view.getAllWaitingFor(waitingFor);
    }

    public long getPendingOutputs(AEKey template) {
        return view.getPendingOutputs(template);
    }

    long viewRevision() {
        return viewRevision;
    }

    public java.util.Map<AEKey, java.math.BigInteger> getExactPendingPreview() {
        if (job != null && job.exactOrder) {
            var amounts = new java.util.HashMap<AEKey, PlannerAmount>();
            job.tasks.forEach((pattern, progress) -> java.util.Arrays.stream(pattern.getOutputs()).forEach(output ->
                amounts.merge(output.what(), progress.remainingQuantity().multiply(output.amount()), PlannerAmount::add)));
            job.deferredEmitted.forEach((key, amount) -> amounts.merge(key, amount, PlannerAmount::add));
            return cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory.toBigIntegers(amounts);
        }
        return bigOrder.exactPendingPreview();
    }

    public java.util.Map<AEKey, java.math.BigInteger> getExactStoredPreview() {
        return job != null && job.exactOrder
            ? ((cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory) inventory).snapshot() : java.util.Map.of();
    }

    public java.util.Map<AEKey, java.math.BigInteger> getExactActivePreview() {
        return job != null && job.exactOrder
            ? ((cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory) job.waitingFor).snapshot() : java.util.Map.of();
    }

    /** Refill physical buffers within one job, without creating or replanning child orders. */
    private void refillExactMaterials(long now) {
        var current = job;
        if (!current.exactOrder || current.deferredStock.isEmpty() && current.deferredEmitted.isEmpty()) return;
        var grid = cpu.getGrid();
        if (grid == null) return;
        var storage = grid.getStorageService().getInventory();
        if (!current.deferredStock.isEmpty() && (exactRefill == null || !exactRefill.isBoundTo(storage))) {
            releaseExactRefillSchedule();
            exactRefill = new ECOExactRefillSchedule(storage, current.deferredStock.keySet(), now);
        }
        var schedule = exactRefill;
        if ((schedule == null || !schedule.hasDue(now)) && current.deferredEmitted.isEmpty()) return;
        var source = cpu.getActionSource();
        if (current.playerId != null) {
            var level = cpu.getLevel();
            var player = level == null ? null : appeng.api.features.IPlayerRegistry.getConnected(
                level.getServer(), current.playerId);
            if (player == null) return;
            source = IActionSource.ofPlayer(player, source.machine().orElse(null));
        }
        {
            for (int attempt = 0; schedule != null && attempt < ECOExactRefillSchedule.ATTEMPTS_PER_TICK; attempt++) {
                AEKey key = schedule.poll(now);
                if (key == null) break;
                PlannerAmount missing = current.deferredStock.get(key);
                StoragePerformance.count(StoragePerformance.Counter.EXACT_REFILL_ATTEMPTS);
                PlannerAmount taken;
                try {
                    taken = PlannerAmount.of(ECOCreativeSupply.extract(grid, key, missing.toBigInteger(), source));
                    if (taken.signum() == 0) {
                        long wanted = missing.longValueSaturated();
                        StoragePerformance.count(StoragePerformance.Counter.EXACT_REFILL_FINITE_CALLS);
                        long extracted = storage.extract(key, wanted, Actionable.MODULATE, source);
                        if (extracted < 0 || extracted > wanted) {
                            throw new IllegalStateException("Invalid exact material extraction");
                        }
                        taken = PlannerAmount.of(extracted);
                    }
                } catch (RuntimeException failure) {
                    current.permanentExecutionError = "Indeterminate exact material extraction for " + key + ": " + failure;
                    setJobSuspended(true);
                    releaseExactRefillSchedule();
                    markCpuDirty();
                    return;
                }
                if (taken.signum() > 0) {
                    exactInventory().restoreQuantities(Map.of(key, taken));
                    var remaining = missing.subtract(taken);
                    if (remaining.signum() == 0) current.deferredStock.remove(key);
                    else {
                        current.deferredStock.put(key, remaining);
                        schedule.retry(key, now, true);
                    }
                    taskScheduler.recordPhysicalInsert(key);
                    postChange(key);
                    markCpuDirty();
                } else {
                    schedule.retry(key, now, false);
                }
            }
            if (current.deferredStock.isEmpty()) releaseExactRefillSchedule();
            for (var iterator = current.deferredEmitted.entrySet().iterator(); iterator.hasNext();) {
                var entry = iterator.next();
                AEKey key = entry.getKey();
                ((cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory) current.waitingFor)
                    .restoreQuantities(Map.of(key, entry.getValue()));
                iterator.remove();
                postChange(key);
                markCpuDirty();
            }
        }
    }

    public void releaseExactRefillSchedule() {
        if (exactRefill == null) return;
        exactRefill.release();
        exactRefill = null;
    }

    /**
     * 供菜单使用，收集所有类型的存储物品。
     */
    public void getAllItems(KeyCounter out) {
        view.getAllItems(out);
    }

    /** 仅收集此 CPU 实际持有的物品，不包括计划产物和尚未返回的产物。 */
    public void getOwnedItems(KeyCounter out) {
        view.getOwnedItems(out);
    }

    /** {@link #getOwnedItems(KeyCounter)} 对应的无内存分配检查；必须覆盖相同的库存记录。 */
    public boolean hasOwnedItems() {
        return view.hasOwnedItems();
    }

    public boolean isJobSuspended() {
        return job != null && job.suspended;
    }

    /** 供 CPU 菜单和集成使用的稳定诊断接口；返回 null 表示任务仍可执行。 */
    public @Nullable String getPermanentExecutionError() {
        return job == null ? inventoryReturn.failure() : job.permanentExecutionError;
    }

    public void setJobSuspended(boolean suspended) {
        if (!suspended && job != null && job.permanentExecutionError != null) {
            return;
        }
        if (job != null && job.suspended != suspended) {
            job.suspended = suspended;
            if (!job.exactOrder) ECOCraftingTimeCompat.setSuspended(cpu, suspended);
            taskScheduler.progress(TickHandler.instance().getCurrentTick());
            markCpuDirty();
        }
    }

    public void notifyJobOwner(ExecutingCraftingJob job, CraftingJobStatusPacket.Status status) {
        this.lastModifiedOnTick = TickHandler.instance().getCurrentTick();

        var playerId = job.playerId;
        if (playerId == null || job.finalOutput == null) {
            return;
        }

        Level level = cpu.getLevel();
        if (level == null) {
            return;
        }

        var server = level.getServer();
        var connectedPlayer = IPlayerRegistry.getConnected(server, playerId);
        if (connectedPlayer != null) {
            var jobId = job.link.getCraftingID();
            if (status == CraftingJobStatusPacket.Status.STARTED) {
                long networkId = ECOCraftingNetworkSettings.networkId(cpu.getGrid());
                if (networkId > 0L) {
                    cn.dancingsnow.neoecoae.network.ECONetwork.sendToPlayer(connectedPlayer,
                        new cn.dancingsnow.neoecoae.network.ECOCraftingJobNetworkS2CPacket(jobId, networkId));
                }
            }
            CraftingJobStatusPacket message = new CraftingJobStatusPacket(
                    jobId, job.finalOutput.what(), job.finalOutput.amount(), job.remainingAmount, status);
            NetworkHandler.instance().sendTo(message, connectedPlayer);
        }
    }

    public ECOCraftingJobContext createJobContext(ExecutingCraftingJob target) {
        GenericStack output = target.finalOutput;
        long requested = output == null ? 0L : Math.max(0L, output.amount());
        return new ECOCraftingJobContext(
                cpu,
                target.link.getCraftingID(),
                output,
                requested,
                Math.max(0L, target.remainingAmount));
    }

    private ECOCraftingCpuContext createCpuContext(long gameTick) {
        UUID craftingJobId = job == null ? null : job.link.getCraftingID();
        return new ECOCraftingCpuContext(
                cpu,
                craftingJobId,
                cpu.isActive(),
                Math.max(0, cpu.getCoProcessors()),
                gameTick);
    }

    public void markForDeletion() {
        this.markedForDeletion = true;
    }
}
