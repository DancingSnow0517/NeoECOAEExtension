package cn.dancingsnow.neoecoae.grid.crafting.execution.output;

import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import cn.dancingsnow.neoecoae.integration.ae2craftingtime.ECOCraftingTimeCompat;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimRequest;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimResult;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.ECOPhaseScheduler;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.amount.NEMath;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;

/** Owns CPU output claims, delivery retries and the dynamic final-output buffer. */
public final class ECOCraftingOutputDelivery {
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOCraftingCPULogic.class);

    private final ECOCraftingCPULogic host;
    private final Object2LongLinkedOpenHashMap<AEKey> pendingFinalOutputs = new Object2LongLinkedOpenHashMap<>();
    private boolean deliveringFinalOutput;
    private boolean receivingExactOutput;

    public ECOCraftingOutputDelivery(ECOCraftingCPULogic host) {
        this.host = host;
    }

    public void clearPendingFinalOutputs() {
        pendingFinalOutputs.clear();
    }

    public boolean hasPendingFinalOutputs() {
        return !pendingFinalOutputs.isEmpty();
    }

    public void deliverStoredFinalOutput() {
        var current = host.getJob();
        if (current == null || current.permanentExecutionError != null) {
            return;
        }
        deliverPendingFinalOutputs(current);
        if (host.getJob() != current || current.finalOutput == null || current.permanentExecutionError != null) {
            return;
        }
        AEKey key = current.finalOutput.what();
        long storedFinalOutput = host.getInventory().list.get(key);
        if (storedFinalOutput > 0L) {
            PlannerAmount reserve = finalOutputReserve(current, key);
            // Keep material reserved for the next growth phase, then deliver only the excess final output.
            PlannerAmount deliverable = PlannerAmount.of(storedFinalOutput)
                .subtract(reserve).max(PlannerAmount.ZERO);
            long amount = deliverable.min(PlannerAmount.of(Math.max(0L, current.remainingAmount))).longValueExact();
            if (amount > 0L) {
                long inserted = deliverFinalOutputToDestination(current, key, amount);
                host.getInventory().extract(key, inserted, Actionable.MODULATE);
                current.remainingAmount = Math.max(0L, current.remainingAmount - inserted);
                host.markCpuDirty();
                if (inserted > 0L) {
                    host.taskSchedulerForOutput().progress(appeng.hooks.ticking.TickHandler.instance().getCurrentTick());
                } else {
                    host.taskSchedulerForOutput().finalDeliveryBlocked(key, amount);
                }
            }
        }
        boolean tasksDone = !host.taskSchedulerForOutput().hasPendingTasks(current);
        boolean physicallyComplete = current.remainingAmount <= 0L
                && current.waitingFor.list.isEmpty()
                && tasksDone
                && pendingFinalOutputs.isEmpty();
        if (physicallyComplete) {
            if (current.executionRuntime != null && !current.executionRuntime.isComplete()) {
                if (NEConfig.ecoCraftingOutputDeliveryDebug) LOGGER.warn("ECO crafting job {} reached terminal crafting state but execution runtime is incomplete; "
                                + "forcing finalization", current.link.getCraftingID());
            }
            host.finishJob(true);
        }
    }

    public long insert(AEKey what, long amount, Actionable type) {
        return insert(what, amount, type, null);
    }

    public long insert(AEKey what, long amount, Actionable type, @Nullable Long preflightAccepted) {
        return insert(what, amount, type, preflightAccepted, null);
    }

    public long insert(AEKey what, long amount, Actionable type, @Nullable Long preflightAccepted,
            @Nullable Boolean preflightMatchesFinalOutput) {
        var current = host.getJob();
        if (what == null || amount <= 0L || current == null) {
            return 0L;
        }
        if (ECOCraftingJobLifecycle.isTerminated(host.cpu.getLevel(), current.link.getCraftingID())) {
            return 0L;
        }
        boolean matchesFinalOutput = preflightMatchesFinalOutput != null
                ? preflightMatchesFinalOutput
                : current.finalOutput != null && what.matches(current.finalOutput);
        if (deliveringFinalOutput && matchesFinalOutput) {
            return 0L;
        }
        long accepted = preflightAccepted != null
                ? preflightAccepted
                : current.waitingFor.extract(what, amount, Actionable.SIMULATE);
        if (accepted <= 0L) {
            return 0L;
        }
        if (type == Actionable.MODULATE) {
            host.getInventory().insert(what, accepted, Actionable.MODULATE);
            host.taskSchedulerForOutput().recordPhysicalInsert(what);
            current.waitingFor.extract(what, accepted, Actionable.MODULATE);
            host.recordCompletedCraftingWork(accepted, what.getType());
            if (!current.exactOrder) ECOCraftingTimeCompat.accept(host.cpu, what, accepted);
            host.markCpuDirty();
            host.taskSchedulerForOutput().progress(appeng.hooks.ticking.TickHandler.instance().getCurrentTick());
        }
        return accepted;
    }

    public long insertForJob(UUID craftingJobId, AEKey what, long amount, Actionable type) {
        var current = host.getJob();
        if (what == null || amount <= 0L || craftingJobId == null || current == null
                || !craftingJobId.equals(current.link.getCraftingID())
                || ECOCraftingJobLifecycle.isTerminated(host.cpu.getLevel(), craftingJobId)) {
            return 0L;
        }
        long accepted = host.insert(what, amount, type);
        if (accepted < 0L || accepted > amount) {
            throw new IllegalStateException("Invalid CPU insertion amount: " + accepted + " for " + amount);
        }
        // Directed output belongs to this CPU, but must not consume unrelated waiting entries.
        if (type == Actionable.MODULATE && accepted < amount) {
            host.getInventory().insert(what, amount - accepted, Actionable.MODULATE);
            host.taskSchedulerForOutput().recordPhysicalInsert(what);
            host.markCpuDirty();
        }
        return amount;
    }

    public java.math.BigInteger insertExactForJob(UUID jobId, AEKey key,
            java.math.BigInteger amount, Actionable mode) {
        var current = host.getJob();
        if (receivingExactOutput || jobId == null || key == null || amount.signum() <= 0
                || current == null || !jobId.equals(current.link.getCraftingID())
                || ECOCraftingJobLifecycle.isTerminated(host.cpu.getLevel(), jobId))
            return java.math.BigInteger.ZERO;
        PlannerAmount quantity = PlannerAmount.of(amount);
        if (quantity.fitsLong() || !current.exactOrder
                || !(current.waitingFor instanceof cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory waiting)
                || waiting.quantity(key).fitsLong()
                || cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge
                        .strictMatch(host, key, Long.MAX_VALUE, Long.MAX_VALUE) != Long.MAX_VALUE) {
            return java.math.BigInteger.valueOf(insertForJob(jobId, key, quantity.longValueSaturated(), mode));
        }
        if (mode == Actionable.SIMULATE) return amount;
        receivingExactOutput = true;
        try {
            var claimed = waiting.quantity(key).min(quantity);
            if (!waiting.debitQuantities(Map.of(key, claimed))) return java.math.BigInteger.ZERO;
            // ExactInventory commits all keys before notifying listeners. Even if a listener fails,
            // the physical receipt is retained and must not be replayed by its worker.
            try {
                host.exactInventory().setEnabled(true);
                host.exactInventory().restoreQuantities(Map.of(key, quantity));
            } catch (RuntimeException listenerFailure) {
                if (NEConfig.ecoCraftingOutputDeliveryDebug) LOGGER.warn("ECO exact output retained after an inventory listener failed", listenerFailure);
            }
            if (host.getJob() == current) {
                host.recordCompletedCraftingWork(claimed.longValueSaturated(), key.getType());
                host.taskSchedulerForOutput().recordPhysicalInsert(key);
                host.taskSchedulerForOutput().progress(appeng.hooks.ticking.TickHandler.instance().getCurrentTick());
            }
            host.markCpuDirty();
            return amount;
        } finally {
            receivingExactOutput = false;
        }
    }

    public ECOCraftingOutputClaimResult claimCraftingOutput(ECOCraftingOutputClaimRequest request) {
        long requested = request == null ? 0L : Math.max(0L, request.amount());
        if (request == null || request.craftingJobId() == null || request.expectedKey() == null
                || request.actualKey() == null || request.amount() <= 0L || request.mode() == null) {
            return claimResult(ECOCraftingOutputClaimResult.Status.INVALID_REQUEST, requested, 0L, 0L);
        }

        var current = host.getJob();
        if (current == null) {
            return claimResult(ECOCraftingOutputClaimResult.Status.NO_JOB, requested, 0L, 0L);
        }
        if (!request.craftingJobId().equals(current.link.getCraftingID())
                || ECOCraftingJobLifecycle.isTerminated(host.cpu.getLevel(), request.craftingJobId())) {
            return claimResult(ECOCraftingOutputClaimResult.Status.TERMINAL, requested, 0L,
                    Math.max(0L, current.remainingAmount));
        }

        long claim = current.waitingFor.extract(
                request.expectedKey(), request.amount(), Actionable.SIMULATE);
        if (claim <= 0L) {
            return claimResult(ECOCraftingOutputClaimResult.Status.NO_MATCH, requested, 0L,
                    Math.max(0L, current.remainingAmount));
        }

        boolean finalOutputClaim = current.finalOutput != null
                && request.expectedKey().equals(current.finalOutput.what());
        if (request.mode() == Actionable.SIMULATE) {
            OutputRoute route = routeFreshClaim(
                    current, request.actualKey(), claim, request.mode(), finalOutputClaim);
            long remaining = finalOutputClaim
                    ? Math.max(0L, current.remainingAmount - route.deliveredAmount())
                    : Math.max(0L, current.remainingAmount);
            return new ECOCraftingOutputClaimResult(
                    ECOCraftingOutputClaimResult.Status.ACCEPTED,
                    requested,
                    claim,
                    route.deliveredToRequester(),
                    route.deliveredToNetwork(),
                    route.storedInCpu(),
                    remaining,
                    false);
        }

        long claimed = current.waitingFor.extract(request.expectedKey(), claim, Actionable.MODULATE);
        if (claimed <= 0L) {
            return claimResult(ECOCraftingOutputClaimResult.Status.NO_MATCH, requested, 0L,
                    Math.max(0L, current.remainingAmount));
        }
        // The waiting inventory is server-thread local. A mismatch can only be caused by a re-entrant callback;
        // route no more than the amount actually removed and retain the uncommitted tail in the CPU.
        claim = Math.min(claim, claimed);
        OutputRoute route = routeFreshClaim(
                current, request.actualKey(), claim, Actionable.MODULATE, finalOutputClaim);

        if (route.storedInCpu() > 0L) {
            host.getInventory().insert(request.actualKey(), route.storedInCpu(), Actionable.MODULATE);
            host.taskSchedulerForOutput().recordPhysicalInsert(request.actualKey());
            if (finalOutputClaim && current.finalOutput != null
                    && !request.actualKey().equals(current.finalOutput.what())) {
                pendingFinalOutputs.mergeLong(request.actualKey(), route.storedInCpu(), NEMath::saturatingAdd);
            }
        }
        host.recordCompletedCraftingWork(claim, request.actualKey().getType());
        if (!current.exactOrder) ECOCraftingTimeCompat.accept(host.cpu, request.expectedKey(), claim);
        if (finalOutputClaim) {
            current.remainingAmount = Math.max(0L, current.remainingAmount - route.deliveredAmount());
        }
        if (route.deliveredToRequester() > 0L || route.deliveredToNetwork() > 0L) {
            host.postChange(request.actualKey());
        }
        host.markCpuDirty();
        host.taskSchedulerForOutput().progress(appeng.hooks.ticking.TickHandler.instance().getCurrentTick());

        boolean finished = finishIfComplete(current);
        long remaining = finished ? 0L : Math.max(0L, current.remainingAmount);
        return new ECOCraftingOutputClaimResult(
                ECOCraftingOutputClaimResult.Status.ACCEPTED,
                requested,
                claim,
                route.deliveredToRequester(),
                route.deliveredToNetwork(),
                route.storedInCpu(),
                remaining,
                finished);
    }

    private ECOCraftingOutputClaimResult claimResult(ECOCraftingOutputClaimResult.Status status,
                                                     long requested, long claimed, long remaining) {
        return new ECOCraftingOutputClaimResult(status, requested, claimed, 0L, 0L, 0L, remaining, false);
    }

    private PlannerAmount finalOutputReserve(ExecutingCraftingJob current, AEKey key) {
        PlannerAmount reserve = PlannerAmount.ZERO;
        for (var task : current.tasks.entrySet()) {
            reserve = reserve.add(ECOPhaseScheduler.growingPatternFeedbackReserveExact(
                    task.getKey(), task.getValue().value, key));
        }
        if (current.executionRuntime != null) {
            reserve = reserve.max(current.executionRuntime.reservedInputQuantity(key));
        }
        return reserve;
    }

    /** Fresh claims have not entered CPU inventory yet; retain feedback and surplus before routing them. */
    private OutputRoute routeFreshClaim(ExecutingCraftingJob current, AEKey key, long amount,
            Actionable mode, boolean finalOutputClaim) {
        if (!finalOutputClaim) {
            return new OutputRoute(0L, 0L, amount);
        }
        long routable = Math.min(amount, Math.max(0L, current.remainingAmount));
        if (current.finalOutput != null && key.equals(current.finalOutput.what())) {
            var available = PlannerAmount.of(host.getInventory().list.get(key)).add(PlannerAmount.of(amount))
                    .subtract(finalOutputReserve(current, key)).max(PlannerAmount.ZERO);
            routable = available.min(PlannerAmount.of(routable)).longValueExact();
        }
        if (routable == 0L) {
            return new OutputRoute(0L, 0L, amount);
        }
        OutputRoute route;
        boolean previous = deliveringFinalOutput;
        deliveringFinalOutput = true;
        try {
            route = routeClaimedOutput(current, key, routable, mode, true);
        } finally {
            deliveringFinalOutput = previous;
        }
        return new OutputRoute(route.deliveredToRequester(), route.deliveredToNetwork(),
                route.storedInCpu() + (amount - routable));
    }

    /** Routes a claimed final output without allowing a failing destination to consume the waiting ledger. */
    private OutputRoute routeClaimedOutput(ExecutingCraftingJob current, AEKey actualKey, long amount,
                                           Actionable mode, boolean finalOutputClaim) {
        if (!finalOutputClaim) {
            return new OutputRoute(0L, 0L, amount);
        }
        if (current.permanentExecutionError != null) {
            return new OutputRoute(0L, 0L, amount);
        }

        long deliveredToRequester = 0L;
        if (!current.link.isStandalone()) {
            try {
                deliveredToRequester = checkedRoutedAmount(current.link.insert(actualKey, amount, mode), amount);
            } catch (RuntimeException failure) {
                stopUncertainDelivery(current, failure, mode);
                return new OutputRoute(0L, 0L, amount);
            }
        }

        long remainder = amount - deliveredToRequester;
        if (remainder == 0L) {
            return new OutputRoute(deliveredToRequester, 0L, 0L);
        }
        // A crafting card's destination may fill while the order is running. Return only its explicitly
        // rejected remainder to ME storage, as AE2 does, so a produced order can release its requester link.
        IGrid grid = host.cpu.getGrid();
        if (grid == null) {
            return new OutputRoute(deliveredToRequester, 0L, remainder);
        }
        try {
            long inserted = grid.getStorageService().getInventory().insert(
                    actualKey, remainder, mode, host.cpu.getActionSource());
            inserted = checkedRoutedAmount(inserted, remainder);
            return new OutputRoute(deliveredToRequester, inserted, remainder - inserted);
        } catch (RuntimeException failure) {
            stopUncertainDelivery(current, failure, mode);
            return new OutputRoute(deliveredToRequester, 0L, remainder);
        }
    }

    private void stopUncertainDelivery(ExecutingCraftingJob current, RuntimeException failure, Actionable mode) {
        if (mode == Actionable.SIMULATE) {
            if (NEConfig.ecoCraftingOutputDeliveryDebug) {
                LOGGER.warn("ECO final output simulation failed", failure);
            }
            return;
        }
        current.failPermanently("FINAL_OUTPUT_DELIVERY_UNCERTAIN");
        // Cancelling this job must not automatically return the same uncertain inventory either.
        host.inventoryReturnForPersistence().stop("FINAL_OUTPUT_DELIVERY_UNCERTAIN");
        if (NEConfig.ecoCraftingOutputDeliveryDebug) {
            LOGGER.error("ECO final output acceptance is unknown; stopping automatic delivery for job {}",
                    current.link.getCraftingID(), failure);
        }
    }

    /** Retries dynamic final keys that could not be delivered during their original claim. */
    private void deliverPendingFinalOutputs(ExecutingCraftingJob current) {
        if (pendingFinalOutputs.isEmpty()) {
            return;
        }
        // Delivery can re-enter this CPU through the destination, so walk a key snapshot and re-read each amount.
        for (AEKey key : pendingFinalOutputs.keySet().toArray(new AEKey[0])) {
            if (current.permanentExecutionError != null || host.getJob() != current) {
                return;
            }
            long stored = Math.min(pendingFinalOutputs.getLong(key), host.getInventory().list.get(key));
            if (stored <= 0L) {
                pendingFinalOutputs.removeLong(key);
                continue;
            }
            long amount = Math.min(stored, current.remainingAmount);
            if (amount <= 0L) {
                // Surplus remains owned by the CPU and is returned normally after the requested amount finishes.
                pendingFinalOutputs.removeLong(key);
                continue;
            }
            long inserted = deliverFinalOutputToDestination(current, key, amount);
            host.getInventory().extract(key, inserted, Actionable.MODULATE);
            if (inserted > 0L) {
                long remaining = Math.max(0L, stored - inserted);
                if (remaining == 0L) {
                    pendingFinalOutputs.removeLong(key);
                } else {
                    pendingFinalOutputs.put(key, remaining);
                }
                current.remainingAmount = Math.max(0L, current.remainingAmount - inserted);
                host.markCpuDirty();
                host.taskSchedulerForOutput().progress(appeng.hooks.ticking.TickHandler.instance().getCurrentTick());
            } else {
                host.taskSchedulerForOutput().finalDeliveryBlocked(key, amount);
            }
        }
    }

    private long deliverFinalOutputToDestination(ExecutingCraftingJob current, AEKey key, long amount) {
        try {
            deliveringFinalOutput = true;
            return routeClaimedOutput(current, key, amount, Actionable.MODULATE, true).deliveredAmount();
        } catch (RuntimeException failure) {
            if (NEConfig.ecoCraftingOutputDeliveryDebug) LOGGER.error("Final output delivery failed; items remain in the CPU inventory", failure);
            return 0L;
        } finally {
            deliveringFinalOutput = false;
        }
    }

    private static long checkedRoutedAmount(long inserted, long offered) {
        if (inserted < 0L || inserted > offered) {
            throw new IllegalStateException("Invalid final output acceptance: " + inserted + " for " + offered);
        }
        return inserted;
    }

    private boolean finishIfComplete(ExecutingCraftingJob expected) {
        if (host.getJob() != expected) {
            return !host.hasJob();
        }
        if (expected.permanentExecutionError != null || expected.remainingAmount > 0L || !expected.waitingFor.list.isEmpty()
                || host.taskSchedulerForOutput().hasPendingTasks(expected)
                || !pendingFinalOutputs.isEmpty()
                || (expected.executionRuntime != null && !expected.executionRuntime.isComplete())) {
            return false;
        }
        host.finishJob(true);
        return !host.hasJob();
    }

    public void loadPendingFinalOutputs(CompoundTag jobData) {
        ListTag entries = jobData.getList("pendingFinalOutputs", Tag.TAG_COMPOUND);
        for (int index = 0; index < entries.size(); index++) {
            try {
                GenericStack stack = ECOKeyFactory.readTag(entries.getCompound(index));
                if (stack != null && stack.amount() > 0L) {
                    pendingFinalOutputs.mergeLong(stack.what(), stack.amount(), NEMath::saturatingAdd);
                }
            } catch (RuntimeException failure) {
                if (NEConfig.ecoCraftingOutputDeliveryDebug) LOGGER.warn("Ignoring invalid persisted dynamic final-output delivery entry {}", index, failure);
            }
        }
    }

    public void writePendingFinalOutputs(CompoundTag jobData) {
        if (pendingFinalOutputs.isEmpty()) {
            jobData.remove("pendingFinalOutputs");
            return;
        }
        ListTag entries = new ListTag();
        for (var entry : pendingFinalOutputs.object2LongEntrySet()) {
            if (entry.getLongValue() > 0L) {
                entries.add(GenericStack.writeTag(new GenericStack(entry.getKey(), entry.getLongValue())));
            }
        }
        if (entries.isEmpty()) {
            jobData.remove("pendingFinalOutputs");
        } else {
            jobData.put("pendingFinalOutputs", entries);
        }
    }

    private record OutputRoute(long deliveredToRequester, long deliveredToNetwork, long storedInCpu) {
        public long deliveredAmount() {
            return NEMath.saturatingAdd(deliveredToRequester, deliveredToNetwork);
        }
    }
}
