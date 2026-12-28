/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2021, TeamAppliedEnergistics, All rights reserved.
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Applied Energistics 2 is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Applied Energistics 2.  If not, see <http://www.gnu.org/licenses/lgpl>.
 */

package cn.dancingsnow.neoecoae.grid.crafting.execution.job;

import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.math.BigInteger;

import org.apache.commons.lang3.mutable.MutableObject;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEItemKey;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.CraftingLink;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.grid.crafting.amount.NEMath;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.ECOExactCraftingPlan;
import cn.dancingsnow.neoecoae.integration.extendedaeplus.ECOExternalPatternNormalization;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.ECOGrowthDispatchBarrier;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.ECOExecutionPlan;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.ECOExecutionSchedule;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.ECOPhaseScheduler;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.ExecutionMode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.PlannedInputAllocation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.PlanIdentity;
import cn.dancingsnow.neoecoae.grid.crafting.graph.CraftingGraphProgress;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshotFactory;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ElapsedTimeTracker;

public class ExecutingCraftingJob extends cn.dancingsnow.neoecoae.api.me.ExecutingCraftingJob {
    private static final String NBT_LINK = "link";
    private static final String NBT_PLAYER_ID = "playerId";
    private static final String NBT_FINAL_OUTPUT = "finalOutput";
    private static final String NBT_WAITING_FOR = "waitingFor";
    private static final String NBT_TIME_TRACKER = "timeTracker";
    private static final String NBT_REMAINING_AMOUNT = "remainingAmount";
    private static final String NBT_TASKS = "tasks";
    private static final String NBT_SUSPENDED = "suspended";
    private static final String NBT_PERMANENT_EXECUTION_ERROR = "permanentExecutionError";
    private static final String NBT_CRAFTING_PROGRESS = "#craftingProgress";
    private static final String NBT_EXECUTION_PLAN = "executionPlan";
    private static final String NBT_EXECUTION_RUNTIME = "executionRuntime";
    private static final String NBT_EXECUTION_PERSISTENCE_FAILED = "executionPersistenceFailed";
    private static final String NBT_BATCHED_OUTPUTS = "batchedOutputs";

    public final CraftingLink link;
    public final ListCraftingInventory waitingFor;
    public final Map<IPatternDetails, TaskProgress> tasks = new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<>();
    {
        @SuppressWarnings({"rawtypes", "unchecked"})
        Map<IPatternDetails, Object> legacyTasks = (Map) tasks;
        super.tasks = legacyTasks;
    }
    @Nullable
    public ECOExecutionPlan executionPlan;
    @Nullable
    public ECOExecutionRuntime executionRuntime;
    @Nullable cn.dancingsnow.neoecoae.grid.crafting.planner.ECOPlanningImprovements improvements;
    final Set<AEKey> seedKeys = new HashSet<>();
    final long reservedBytes;
    private ECOGrowthDispatchBarrier growthBarrier;
    public final ElapsedTimeTracker timeTracker;
    public GenericStack finalOutput;
    public long remainingAmount;
    public boolean exactOrder;
    public final Map<AEKey, PlannerAmount> deferredStock = new LinkedHashMap<>();
    public final Map<AEKey, PlannerAmount> deferredEmitted = new LinkedHashMap<>();
    /** Outputs of successful multi-craft dispatches in this job, used by the ECO status page. */
    public final Set<AEKey> batchedOutputs = new HashSet<>();
    public final Set<AEKey> stoppedProcessingOutputs = new HashSet<>();
    private Set<AEKey> stoppedProcessingDisplay;

    public boolean isProcessingStepStopped(IPatternDetails pattern) {
        for (var output : pattern.getOutputs()) if (stoppedProcessingOutputs.contains(output.what())) return true;
        return false;
    }

    public boolean isProcessingOutputStopped(AEKey output) {
        if (stoppedProcessingOutputs.isEmpty()) return false;
        if (stoppedProcessingDisplay == null) {
            var display = new HashSet<AEKey>();
            for (var pattern : tasks.keySet()) if (isProcessingStepStopped(pattern)) {
                for (var result : pattern.getOutputs()) display.add(result.what());
            }
            stoppedProcessingDisplay = Set.copyOf(display);
        }
        return stoppedProcessingDisplay.contains(output);
    }

    public void invalidateProcessingSteps() { stoppedProcessingDisplay = null; }
    public Set<net.minecraft.resources.ResourceLocation> fuzzyPlanningItemIds = Set.of();
    @Nullable
    public Integer playerId;
    public boolean suspended;
    @Nullable
    public String permanentExecutionError;

    // Presentation data is retained separately from the shrinking executable task vector.
    @Nullable private ICraftingPlan graphPlan;
    @Nullable private CraftingGraphSnapshot graphSnapshot;
    @Nullable private CompoundTag graphData;
    private final Set<Integer> graphCompleted = new HashSet<>();
    private Map<Integer, CraftingGraphProgress.Amounts> graphAmounts = Map.of();
    @Nullable private Boolean graphSuccess;
    @Nullable private MutableObject<ExecutingCraftingJob> liveGraphJob;

    @FunctionalInterface
    public interface CraftingDifferenceListener {
        void onCraftingDifference(AEKey what);
    }

    public ExecutingCraftingJob(ICraftingPlan plan, CraftingDifferenceListener postCraftingDifference, CraftingLink link,
            @Nullable Integer playerId) {
        this(plan, null, postCraftingDifference, link, playerId);
    }

    public ExecutingCraftingJob(
            ICraftingPlan plan,
            @Nullable ECOExecutionPlan executionPlan,
            CraftingDifferenceListener postCraftingDifference,
            CraftingLink link,
            @Nullable Integer playerId
    ) {
        this(plan, executionPlan, importedTasks(plan, executionPlan), postCraftingDifference, link, playerId);
    }

    // ECO execution schedules and exact orders already use base recipes and their own counts.
    static @Nullable Map<IPatternDetails, PlannerAmount> importedTasks(
            ICraftingPlan plan,
            @Nullable ECOExecutionPlan executionPlan
    ) {
        if (executionPlan != null || plan instanceof ECOExactCraftingPlan) {
            return null;
        }
        return ECOExternalPatternNormalization.normalizeQuantities(plan.patternTimes());
    }

    ExecutingCraftingJob(
            ICraftingPlan plan,
            @Nullable ECOExecutionPlan executionPlan,
            @Nullable Map<IPatternDetails, PlannerAmount> importedTasks,
            CraftingDifferenceListener postCraftingDifference,
            CraftingLink link,
            @Nullable Integer playerId
    ) {
        this.finalOutput = plan.finalOutput();
        this.reservedBytes = plan.bytes();
        if (executionPlan != null) {
            executionPlan.phases().forEach(phase -> seedKeys.addAll(phase.plannerInitialSeed().keySet()));
        }
        this.graphPlan = plan;
        this.remainingAmount = this.finalOutput.amount();
        this.exactOrder = plan instanceof ECOExactCraftingPlan;
        this.waitingFor = createWaitingInventory(exactOrder, postCraftingDifference);

        // Fill waiting for and tasks
        this.timeTracker = new ElapsedTimeTracker();
        for (var entry : plan.emittedItems()) {
            waitingFor.insert(entry.getKey(), entry.getLongValue(), Actionable.MODULATE);
            timeTracker.addMaxItems(entry.getLongValue(), entry.getKey().getType());
        }
        // EAEP's vanilla/quantum mixins do not run on ECO's independent executor.
        // Use the normal persisted ledger so missing inputs survive reload and follow normal insertion/cancellation.
        for (var entry : cn.dancingsnow.neoecoae.integration.extendedaeplus.EAEPForcedCrafting.manualMissing(plan)) {
            waitingFor.insert(entry.getKey(), entry.getLongValue(), Actionable.MODULATE);
            timeTracker.addMaxItems(entry.getLongValue(), entry.getKey().getType());
        }
        // Keep time estimates based on the plan's original output stacks, including scaled wrappers.
        for (var entry : plan.patternTimes().entrySet()) {
            if (importedTasks == null) {
                tasks.computeIfAbsent(entry.getKey(), p -> new TaskProgress()).value += entry.getValue();
            }
            for (var output : entry.getKey().getOutputs()) {
                var amount = NEMath.saturatingMultiply(output.amount(), entry.getValue());
                amount = NEMath.saturatingMultiply(amount, output.what().getAmountPerUnit());
                timeTracker.addMaxItems(amount, output.what().getType());
            }
        }
        if (importedTasks != null) {
            importedTasks.forEach((pattern, count) -> {
                var progress = new TaskProgress();
                if (count.fitsLong()) {
                    progress.value = count.longValueExact();
                } else {
                    progress.setExact(count, count);
                }
                tasks.put(pattern, progress);
            });
        }

        this.executionPlan = executionPlan;
        if (plan instanceof ECOExactCraftingPlan exact) {
            exactOrder = true;
            exact.exactTasks().forEach((pattern, count) -> tasks.get(pattern).setExact(count, count));
            deferredStock.putAll(cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory.fromBigIntegers(exact.deferredStock()));
            deferredEmitted.putAll(cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory.fromBigIntegers(exact.deferredEmitted()));
            timeTracker.startExactWork();
            exact.exactTasks().forEach((pattern, count) -> java.util.Arrays.stream(pattern.getOutputs()).forEach(output ->
                timeTracker.addMaxItems(PlannerAmount.of(count).multiply(output.amount())
                    .multiply(output.what().getAmountPerUnit()), output.what().getType())));
            for (var entry : plan.emittedItems()) timeTracker.addMaxItems(
                PlannerAmount.of(entry.getLongValue()), entry.getKey().getType());
            deferredEmitted.forEach((key, amount) -> timeTracker.addMaxItems(amount, key.getType()));
        }
        if (executionPlan == null) {
            this.executionRuntime = null;
        } else {
            Map<Integer, IPatternDetails> boundPatterns = bindExecutionPatterns(executionPlan);
            this.executionRuntime = new ECOExecutionRuntime(executionPlan, boundPatterns,
                bindExecutionProgress(executionPlan, boundPatterns));
        }
        this.link = link;
        this.playerId = playerId;
        this.suspended = false;
        this.permanentExecutionError = null;
    }

    public ExecutingCraftingJob(CompoundTag data, CraftingDifferenceListener postCraftingDifference, ECOCraftingCPULogic cpu) {
        this.link = new CraftingLink(data.getCompound(NBT_LINK), cpu.cpu);
        this.graphData = data.contains("craftingGraph", Tag.TAG_COMPOUND) ? data.getCompound("craftingGraph") : null;

        this.finalOutput = ECOKeyFactory.readTag(data.getCompound(NBT_FINAL_OUTPUT));
        this.reservedBytes = data.getLong("optimizationReservedBytes");
        this.remainingAmount = data.getLong(NBT_REMAINING_AMOUNT);
        this.exactOrder = data.getBoolean("exactOrder");
        var fuzzyItems = new HashSet<net.minecraft.resources.ResourceLocation>();
        for (var tag : data.getList("fuzzyPlanningItemIds", Tag.TAG_STRING)) {
            var id = net.minecraft.resources.ResourceLocation.tryParse(tag.getAsString());
            if (id != null) fuzzyItems.add(id);
        }
        this.fuzzyPlanningItemIds = Set.copyOf(fuzzyItems);
        this.waitingFor = createWaitingInventory(exactOrder, postCraftingDifference);
        this.waitingFor.readFromNBT(data.getList(NBT_WAITING_FOR, Tag.TAG_COMPOUND));
        for (var tag : data.getList(NBT_BATCHED_OUTPUTS, Tag.TAG_COMPOUND)) {
            var key = ECOKeyFactory.fromTagGeneric((CompoundTag) tag);
            if (key != null) batchedOutputs.add(key);
        }
        this.timeTracker = new ElapsedTimeTracker(data.getCompound(NBT_TIME_TRACKER));
        for (var tag : data.getList("stoppedProcessingOutputs", Tag.TAG_COMPOUND)) {
            var key = ECOKeyFactory.fromTagGeneric((CompoundTag) tag);
            if (key != null) stoppedProcessingOutputs.add(key);
        }
        if (data.contains(NBT_PLAYER_ID, Tag.TAG_INT)) {
            this.playerId = data.getInt(NBT_PLAYER_ID);
        } else {
            this.playerId = null;
        }

        ListTag tasksTag = data.getList(NBT_TASKS, Tag.TAG_COMPOUND);
        boolean taskDefinitionLost = false;
        for (int i = 0; i < tasksTag.size(); ++i) {
            final CompoundTag item = tasksTag.getCompound(i);
            var pattern = ECOKeyFactory.itemFromTag(item);
            var details = PatternDetailsHelper.decodePattern(pattern, cpu.cpu.getLevel());
            if (details != null) {
                final TaskProgress tp = new TaskProgress();
                tp.value = item.getLong(NBT_CRAFTING_PROGRESS);
                if (item.contains("exactRemaining")) tp.setExact(
                    PlannerAmount.parse(item.getString("exactTotal")),
                    PlannerAmount.parse(item.getString("exactRemaining")));
                this.tasks.put(details, tp);
            } else taskDefinitionLost = true;
        }

        ECOExecutionPlan restoredPlan = null;
        exactOrder = data.getBoolean("exactOrder");
        readDeferred(data, "deferredStock", deferredStock);
        readDeferred(data, "deferredEmitted", deferredEmitted);
        ECOExecutionRuntime restoredRuntime = null;
        boolean executionMetadataLost = data.getBoolean(NBT_EXECUTION_PERSISTENCE_FAILED)
            || exactOrder && taskDefinitionLost;
        if (data.contains(NBT_EXECUTION_PLAN)) {
            try {
                restoredPlan = ECOExecutionPlanNbtCodec.decode(
                    data.getCompound(NBT_EXECUTION_PLAN), cpu, this.finalOutput);
                Map<Integer, IPatternDetails> boundPatterns = bindExecutionPatterns(restoredPlan, false);
                TaskProgress[] boundProgress = bindExecutionProgress(restoredPlan, boundPatterns);
                if (data.contains(NBT_EXECUTION_RUNTIME)) {
                    restoredRuntime = ECOExecutionRuntime.fromNBT(restoredPlan, boundPatterns,
                        boundProgress, data.getCompound(NBT_EXECUTION_RUNTIME));
                } else {
                    restoredRuntime = new ECOExecutionRuntime(restoredPlan, boundPatterns, boundProgress);
                }
            } catch (RuntimeException failure) {
                executionMetadataLost = true;
            }
        }
        this.executionPlan = restoredPlan;
        this.executionRuntime = restoredRuntime;
        if (restoredPlan != null) {
            restoredPlan.phases().forEach(phase -> seedKeys.addAll(phase.plannerInitialSeed().keySet()));
        }
        for (var tag : data.getList("optimizationSeeds", Tag.TAG_COMPOUND)) {
            var key = ECOKeyFactory.fromTagGeneric((CompoundTag) tag);
            if (key != null) {
                seedKeys.add(key);
            }
        }
        this.suspended = data.getBoolean(NBT_SUSPENDED) || executionMetadataLost;
        this.permanentExecutionError = data.contains(NBT_PERMANENT_EXECUTION_ERROR, Tag.TAG_STRING)
            ? data.getString(NBT_PERMANENT_EXECUTION_ERROR) : null;
        if (executionMetadataLost && this.permanentExecutionError == null) {
            this.permanentExecutionError = "EXECUTION_METADATA_LOST";
        }
    }

    private Map<Integer, IPatternDetails> bindExecutionPatterns(ECOExecutionPlan plan) {
        return bindExecutionPatterns(plan, true);
    }

    private Map<Integer, IPatternDetails> bindExecutionPatterns(ECOExecutionPlan plan, boolean validateTotals) {
        Map<Integer, IPatternDetails> result = new HashMap<>();
        // AE2 may reconstruct equivalent pattern-detail wrappers while building the execution
        // plan. The old implementation searched every live task for every execution task and
        // recomputed the structural identity on each comparison (O(n^2)). Large cyclic plans
        // made this synchronous submission step visible to the server tick. Build the identity
        // index once and consume one live pattern per execution task instead.
        Map<PlanIdentity.PatternIdentity, ArrayDeque<IPatternDetails>> candidates = new HashMap<>();
        Map<IPatternDetails, ArrayDeque<IPatternDetails>> objectCandidates = new java.util.IdentityHashMap<>();
        for (IPatternDetails candidate : tasks.keySet()) {
            var identity = PlanIdentity.patternIdentityFor(candidate);
            if (identity != null) {
                candidates.computeIfAbsent(identity, ignored -> new ArrayDeque<>()).addLast(candidate);
            } else {
                objectCandidates.computeIfAbsent(candidate, ignored -> new ArrayDeque<>()).addLast(candidate);
            }
        }
        for (var task : plan.tasks()) {
            IPatternDetails match = null;
            var identity = PlanIdentity.patternIdentityFor(task.pattern());
            if (identity != null) {
                var matches = candidates.get(identity);
                if (matches != null) match = matches.pollFirst();
            } else {
                var matches = objectCandidates.get(task.pattern());
                if (matches != null) match = matches.pollFirst();
            }
            if (match == null) {
                throw new IllegalArgumentException("Execution plan task is absent from submitted plan: " + task.id());
            }
            TaskProgress progress = tasks.get(match);
            if (progress == null || progress.remainingQuantity().signum() < 0
                    || progress.remainingQuantity().compareTo(task.plannerTotalCount()) > 0
                    || (validateTotals && !progress.remainingQuantity().equals(task.plannerTotalCount()))) {
                throw new IllegalArgumentException("Execution plan count does not match submitted task: " + task.id());
            }
            result.put(task.id(), match);
        }
        return result;
    }

    private TaskProgress[] bindExecutionProgress(ECOExecutionPlan plan,
            Map<Integer, IPatternDetails> boundPatterns) {
        TaskProgress[] result = new TaskProgress[plan.tasks().size()];
        for (var task : plan.tasks()) {
            IPatternDetails pattern = boundPatterns.get(task.id());
            TaskProgress progress = tasks.get(pattern);
            if (progress == null) {
                throw new IllegalArgumentException("Execution plan task has no live progress: " + task.id());
            }
            result[task.id()] = progress;
        }
        return result;
    }

    /** The original graph stays stable as tasks dispatch, finish and disappear from the execution ledger. */
    public CraftingGraphSnapshot craftingGraph() {
        return craftingGraph(null);
    }

    public CraftingGraphSnapshot craftingGraph(@Nullable ICraftingService crafting) {
        if (graphSnapshot != null) return graphSnapshot;
        if (graphData != null) {
            try {
                graphSnapshot = CraftingGraphSnapshot.readPersistent(graphData);
                return graphSnapshot;
            } catch (RuntimeException unavailable) {
                // This optional presentation data must never prevent the executable job from recovering.
                if (NEConfig.ecoDispatchWatchdogDebug) appeng.core.AELog.warn("Cannot restore ECO crafting graph: %s", unavailable.getMessage());
            }
        }
        if (graphPlan != null) {
            graphSnapshot = CraftingGraphSnapshotFactory.fromPlan(graphPlan, crafting);
            graphPlan = null;
        } else {
            // Saves written before live graphs existed have only the remaining task definitions.
            Map<IPatternDetails, PlannerAmount> remaining = new LinkedHashMap<>();
            tasks.forEach((pattern, progress) -> remaining.put(pattern, progress.remainingQuantity()));
            graphSnapshot = CraftingGraphSnapshotFactory.fromExecution(finalOutput, remaining, Map.of(), crafting);
        }
        return graphSnapshot;
    }

    public Supplier<ExecutingCraftingJob> followCraftingGraph() {
        if (liveGraphJob == null) liveGraphJob = new MutableObject<>(this);
        return liveGraphJob::getValue;
    }

    public boolean isCraftingGraphFinished() {
        return graphSuccess != null;
    }

    public CraftingGraphProgress graphProgress(ListCraftingInventory inventory) {
        var graph = craftingGraph();
        boolean canceled = Boolean.FALSE.equals(graphSuccess) || link.isCanceled();
        boolean done = Boolean.TRUE.equals(graphSuccess) || link.isDone();
        if (canceled) return new CraftingGraphProgress(Set.of(), graphCompleted, graphAmounts, false, true);
        Map<AEKey, PlannerAmount> pending = new HashMap<>();
        if (!canceled && !done) {
            tasks.forEach((pattern, progress) -> {
                var count = progress.remainingQuantity();
                for (var output : pattern.getOutputs()) pending.merge(output.what(), count.multiply(output.amount()),
                    PlannerAmount::add);
            });
            deferredEmitted.forEach((key, count) -> pending.merge(key, count, PlannerAmount::add));
        }
        Set<Integer> running = new HashSet<>();
        Map<Integer, CraftingGraphProgress.Amounts> amounts = new LinkedHashMap<>();
        for (var material : graph.nodes()) {
            int id = material.nodeId();
            var activeAmount = done ? BigInteger.ZERO
                : cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory.quantity(waitingFor, material.key()).toBigInteger();
            var pendingAmount = done ? BigInteger.ZERO
                : pending.getOrDefault(material.key(), PlannerAmount.ZERO).toBigInteger();
            var storedAmount = done && graphAmounts.containsKey(id) ? graphAmounts.get(id).stored()
                : cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory.quantity(inventory, material.key()).toBigInteger();
            var produced = material.producedBigInteger().max(material.toCraftBigInteger())
                .subtract(activeAmount).subtract(pendingAmount).max(BigInteger.ZERO);
            amounts.put(id, new CraftingGraphProgress.Amounts(storedAmount, activeAmount, pendingAmount, produced));
            boolean active = activeAmount.signum() > 0;
            boolean queued = pendingAmount.signum() > 0;
            if (!active && !queued && material.missingBigInteger().signum() == 0) graphCompleted.add(id);
            else graphCompleted.remove(id);
            if (active && material.toCraftBigInteger().signum() > 0 && !suspended && permanentExecutionError == null) {
                running.add(id);
            }
        }
        graphAmounts = Map.copyOf(amounts);
        return new CraftingGraphProgress(running, graphCompleted, graphAmounts, suspended, false);
    }

    public void finishCraftingGraph(ListCraftingInventory inventory, boolean success) {
        // Freeze actual quantities before cancellation clears the waiting inventory or the CPU starts another job.
        if (graphSnapshot != null) graphProgress(inventory);
        graphSuccess = success;
    }

    public void inheritCraftingGraph(ExecutingCraftingJob previous) {
        if (!link.getCraftingID().equals(previous.link.getCraftingID())) return;
        liveGraphJob = previous.liveGraphJob;
        if (liveGraphJob != null) liveGraphJob.setValue(this);
        graphPlan = previous.graphPlan;
        graphSnapshot = previous.graphSnapshot;
        graphData = previous.graphData;
        graphCompleted.addAll(previous.graphCompleted);
        graphAmounts = previous.graphAmounts;
    }

    public void writeCraftingGraph(CompoundTag data, @Nullable ICraftingService crafting) {
        if (graphData == null) graphData = craftingGraph(crafting).writePersistent();
        data.put("craftingGraph", graphData);
    }

    public CompoundTag writeToNBT() {
        CompoundTag data = new CompoundTag();

        CompoundTag linkData = new CompoundTag();
        link.writeToNBT(linkData);
        data.put(NBT_LINK, linkData);

        data.put(NBT_FINAL_OUTPUT, GenericStack.writeTag(finalOutput));

        data.put(NBT_WAITING_FOR, waitingFor.writeToNBT());
        ListTag batched = new ListTag();
        batchedOutputs.forEach(key -> batched.add(key.toTagGeneric()));
        data.put(NBT_BATCHED_OUTPUTS, batched);
        ListTag stopped = new ListTag();
        stoppedProcessingOutputs.forEach(key -> stopped.add(key.toTagGeneric()));
        if (!stopped.isEmpty()) data.put("stoppedProcessingOutputs", stopped);
        data.putLong("optimizationReservedBytes", reservedBytes);
        var seeds = new net.minecraft.nbt.ListTag();
        seedKeys.forEach(key -> seeds.add(key.toTagGeneric()));
        data.put("optimizationSeeds", seeds);
        data.put(NBT_TIME_TRACKER, timeTracker.writeToNBT());

        final ListTag list = new ListTag();
        for (var e : this.tasks.entrySet()) {
            var item = e.getKey().getDefinition().toTag();
            item.putLong(NBT_CRAFTING_PROGRESS, e.getValue().value);
            if (e.getValue().exactTotal != null) {
                item.putString("exactTotal", e.getValue().exactTotal.toString());
                item.putString("exactRemaining", e.getValue().exactRemaining.toString());
            }
            list.add(item);
        }
        data.put(NBT_TASKS, list);

        data.putLong(NBT_REMAINING_AMOUNT, remainingAmount);
        data.putBoolean("exactOrder", exactOrder);
        var fuzzyItems = new ListTag();
        fuzzyPlanningItemIds.stream().sorted().forEach(id ->
            fuzzyItems.add(net.minecraft.nbt.StringTag.valueOf(id.toString())));
        data.put("fuzzyPlanningItemIds", fuzzyItems);
        writeDeferred(data, "deferredStock", deferredStock);
        writeDeferred(data, "deferredEmitted", deferredEmitted);
        if (this.playerId != null) {
            data.putInt(NBT_PLAYER_ID, this.playerId);
        }

        data.putBoolean(NBT_SUSPENDED, suspended);
        if (permanentExecutionError == null) {
            data.remove(NBT_PERMANENT_EXECUTION_ERROR);
        } else {
            data.putString(NBT_PERMANENT_EXECUTION_ERROR, permanentExecutionError);
        }
        if (executionPlan != null && executionRuntime != null) {
            try {
                data.put(NBT_EXECUTION_PLAN, ECOExecutionPlanNbtCodec.encode(executionPlan));
                CompoundTag runtime = new CompoundTag();
                executionRuntime.writeToNBT(runtime);
                data.put(NBT_EXECUTION_RUNTIME, runtime);
            } catch (RuntimeException failure) {
                // A phased job must never be restored as a native unordered job when a pattern definition cannot
                // be encoded. The read path turns this marker into a suspended job instead.
                data.putBoolean(NBT_EXECUTION_PERSISTENCE_FAILED, true);
            }
        }
        return data;
    }

    public boolean canDispatchAfterGrowth(IPatternDetails pattern) {
        // Derived from task patterns, including after NBT restore; no independent persisted cursor is needed.
        if (growthBarrier == null) {
            growthBarrier = new ECOGrowthDispatchBarrier(tasks.keySet());
        }
        return growthBarrier.canDispatch(pattern, member -> {
            var task = tasks.get(member);
            return task == null ? 0L : task.value;
        });
    }

    void replaceRemainingPlan(ExecutingCraftingJob prepared) {
        timeTracker.replaceRemainingWork(prepared.timeTracker);
        tasks.clear();
        tasks.putAll(prepared.tasks);
        executionPlan = prepared.executionPlan;
        executionRuntime = prepared.executionRuntime;
        growthBarrier = null;
        invalidateProcessingSteps();
        seedKeys.addAll(prepared.seedKeys);
    }

    public void failPermanently(String reason) {
        permanentExecutionError = reason;
        suspended = true;
    }

    public static class TaskProgress extends cn.dancingsnow.neoecoae.api.me.ExecutingCraftingJob.TaskProgress {
        private PlannerAmount exactTotal;
        private PlannerAmount exactRemaining;

        public void setExact(java.math.BigInteger total, java.math.BigInteger remaining) {
            setExact(PlannerAmount.of(total), PlannerAmount.of(remaining));
        }

        public void setExact(PlannerAmount total, PlannerAmount remaining) {
            if (remaining.signum() < 0 || total.compareTo(remaining) < 0)
                throw new IllegalArgumentException("Invalid exact task progress");
            exactTotal = total;
            exactRemaining = remaining;
            value = remaining.longValueSaturated();
        }
        public java.math.BigInteger remainingExact() {
            return remainingQuantity().toBigInteger();
        }
        public PlannerAmount remainingQuantity() { return exactRemaining == null ? PlannerAmount.of(value) : exactRemaining; }
        public boolean isExact() { return exactTotal != null; }
        public long completedBounded(long total) {
            return completedQuantity(PlannerAmount.of(total)).longValueSaturated();
        }
        public PlannerAmount completedQuantity(PlannerAmount total) {
            return (exactTotal == null ? total : exactTotal).subtract(remainingQuantity()).max(PlannerAmount.ZERO);
        }
        public void accept(long count) {
            if (count < 0 || count > value) throw new IllegalArgumentException("Dispatch exceeds remaining task");
            if (exactRemaining == null) value -= count;
            else setExact(exactTotal, exactRemaining.subtract(count));
        }

        public void accept(java.math.BigInteger count) {
            accept(PlannerAmount.of(count));
        }

        public void accept(PlannerAmount count) {
            if (count.signum() < 0 || count.compareTo(remainingQuantity()) > 0)
                throw new IllegalArgumentException("Dispatch exceeds remaining task");
            if (exactRemaining == null) accept(count.longValueExact());
            else setExact(exactTotal, exactRemaining.subtract(count));
        }
    }

    private static ListCraftingInventory createWaitingInventory(boolean exact, CraftingDifferenceListener listener) {
        if (!exact) return new ListCraftingInventory(listener::onCraftingDifference);
        var inventory = new cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory(listener::onCraftingDifference);
        inventory.setEnabled(true);
        return inventory;
    }

    private static void writeDeferred(CompoundTag data, String name, Map<AEKey, PlannerAmount> amounts) {
        var list = new ListTag();
        amounts.forEach((key, amount) -> {
            var entry = new CompoundTag();
            entry.put("key", GenericStack.writeTag(new GenericStack(key, 1)));
            entry.putString("amount", amount.toString());
            list.add(entry);
        });
        data.put(name, list);
    }

    private static void readDeferred(CompoundTag data, String name, Map<AEKey, PlannerAmount> amounts) {
        var list = data.getList(name, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            var entry = list.getCompound(i);
            var key = ECOKeyFactory.readTag(entry.getCompound("key"));
            var amount = PlannerAmount.parse(entry.getString("amount"));
            if (key == null || amount.signum() <= 0) throw new IllegalArgumentException("Invalid deferred material");
            amounts.put(key.what(), amount);
        }
    }
}
