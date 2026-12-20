package cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize;

import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchMode;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchPlan;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.Level;

/** Converts one pure plan into one disposable physical dispatch attempt. */
public final class ECOBatchMaterializer {
    /** Verified stateful totals are already calculated; never multiply reusable tools again. */
    public ECOBatchInputLease materializePrepared(ListCraftingInventory inventory, List<GenericStack> inputs,
            java.util.Map<appeng.api.stacks.AEKey, java.math.BigInteger> exactInputs) {
        return materializePreparedQuantities(inventory, inputs, ECOExactInventory.fromBigIntegers(exactInputs));
    }

    public ECOBatchInputLease materializePreparedQuantities(ListCraftingInventory inventory, List<GenericStack> inputs,
            java.util.Map<appeng.api.stacks.AEKey, PlannerAmount> exactInputs) {
        return exactInputs.isEmpty() ? ECOBatchInputLease.acquire(inventory, inputs)
                : ECOBatchInputLease.acquireExactQuantities(
                        (cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory) inventory, exactInputs);
    }

    public ECOBatchMaterialized materialize(ECOBatchPlan plan, KeyCounter[] perCraftInputs,
            KeyCounter perCraftOutputs, KeyCounter perCraftRemainders, ListCraftingInventory inventory, Level level) {
        if (plan.mode() == ECOBatchMode.STATEFUL_FAST_PATH) {
            throw new IllegalArgumentException("Stateful batches require verified prepared totals");
        }
        long count = plan.craftCount();
        KeyCounter[] inputs = scaleCounters(perCraftInputs, count);
        KeyCounter outputs = scaleCounter(perCraftOutputs, count);
        KeyCounter remainders = scaleCounter(perCraftRemainders, count);
        // Aggregate equal keys across slots before debiting; each key has one physical owner.
        List<GenericStack> physicalInputs = ECOBatchCraftingHelper.multiply(flatten(inputs), 1L);
        ECOBatchInputLease lease = ECOBatchInputLease.acquire(inventory, physicalInputs);
        if (lease == null) return null;
        try {
            var view = new ECOLinearBatchExecutionView(plan.identity().originalPattern(), count,
                    perCraftInputs, perCraftOutputs, perCraftRemainders, level);
            return new ECOBatchMaterialized(plan.identity(), count, inputs, outputs, remainders, lease, view);
        } catch (RuntimeException failure) {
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

    private static List<GenericStack> flatten(KeyCounter[] counters) {
        List<GenericStack> result = new ArrayList<>();
        for (KeyCounter counter : counters) result.addAll(ECOFastPathStacks.copyCounter(counter));
        return result;
    }
}
