package cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchMode;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchPlan;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchDispatchRequest;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.level.Level;

/** Converts one pure plan into one disposable physical dispatch attempt. */
public final class ECOBatchMaterializer {
    /** Verified stateful totals are already calculated; never multiply reusable tools again. */
    public ECOBatchInputLease materializePreparedQuantities(
            ListCraftingInventory inventory,
            List<GenericStack> inputs,
            Map<AEKey, PlannerAmount> exactInputs
    ) {
        return exactInputs.isEmpty()
                ? ECOBatchInputLease.acquire(inventory, inputs)
                : ECOBatchInputLease.acquireExactQuantities((ECOExactInventory) inventory, exactInputs);
    }

    public ECOBatchMaterialized materialize(
            ECOBatchPlan plan,
            KeyCounter[] perCraftInputs,
            KeyCounter perCraftOutputs,
            KeyCounter perCraftRemainders,
            ListCraftingInventory inventory,
            Level level,
            UUID jobId
    ) {
        if (plan.mode() == ECOBatchMode.STATEFUL_FAST_PATH) {
            throw new IllegalArgumentException("Stateful batches require verified prepared totals");
        }

        long count = plan.craftCount();
        var inputs = scaleCounters(perCraftInputs, count);
        var outputs = scaleCounter(perCraftOutputs, count);
        var remainders = scaleCounter(perCraftRemainders, count);
        var lease = ECOBatchInputLease.acquire(inventory, physicalInputs(inputs));
        if (lease == null) {
            return null;
        }

        try {
            var request = new ECOBatchDispatchRequest(
                    plan.identity(), inputs, outputs, remainders,
                    count, level, jobId
            );
            return new ECOBatchMaterialized(request, lease);
        } catch (RuntimeException | Error failure) {
            lease.rollback();
            throw failure;
        }
    }

    /** Fresh per-slot totals for an atomic linear submission; never mutates the single-copy holders. */
    public static KeyCounter[] scaleCounters(KeyCounter[] counters, long count) {
        KeyCounter[] result = new KeyCounter[counters.length];
        for (int slot = 0; slot < counters.length; slot++) {
            result[slot] = scaleCounter(counters[slot], count);
        }
        return result;
    }

    public static KeyCounter scaleCounter(KeyCounter counter, long count) {
        KeyCounter result = new KeyCounter();
        for (var entry : counter) {
            result.set(entry.getKey(), Math.multiplyExact(entry.getLongValue(), count));
        }
        return result;
    }

    /** The lease owns one checked total per key, independent of the provider's mutable slot counters. */
    private static List<GenericStack> physicalInputs(KeyCounter[] counters) {
        var totals = new KeyCounter();
        for (var counter : counters) {
            for (var entry : counter) {
                long amount = entry.getLongValue();
                if (amount <= 0L) {
                    continue;
                }

                var key = entry.getKey();
                totals.set(key, Math.addExact(totals.get(key), amount));
            }
        }
        return ECOFastPathStacks.copyCounter(totals);
    }
}
