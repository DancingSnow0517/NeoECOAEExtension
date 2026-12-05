package cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize;

import appeng.api.stacks.GenericStack;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import java.util.List;
import java.math.BigInteger;
import java.util.Map;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchInputScaling;

/** One-shot ownership lease for the physical inputs of one current batch. */
public final class ECOBatchInputLease {
    private final ListCraftingInventory inventory;
    private final List<GenericStack> inputs;
    private final Map<AEKey, PlannerAmount> exactInputs;
    private boolean settled;

    private ECOBatchInputLease(ListCraftingInventory inventory, List<GenericStack> inputs) {
        this.inventory = inventory;
        this.inputs = inputs;
        this.exactInputs = Map.of();
    }

    private ECOBatchInputLease(ECOExactInventory inventory, Map<AEKey, PlannerAmount> inputs) {
        this.inventory = inventory;
        this.inputs = List.of();
        this.exactInputs = inputs;
    }

    public static ECOBatchInputLease acquire(ListCraftingInventory inventory, List<GenericStack> inputs) {
        return ECOBatchCraftingHelper.extractExact(inventory, inputs) ? new ECOBatchInputLease(inventory, inputs) : null;
    }

    public static ECOBatchInputLease acquireExact(ECOExactInventory inventory, Map<AEKey, BigInteger> inputs) {
        return acquireExactQuantities(inventory, ECOExactInventory.fromBigIntegers(inputs));
    }

    public static ECOBatchInputLease acquireExactQuantities(ECOExactInventory inventory, Map<AEKey, PlannerAmount> inputs) {
        return inventory.debitQuantities(inputs) ? new ECOBatchInputLease(inventory, inputs) : null;
    }

    /** Only a linear batch may refund a proportional, explicitly rejected suffix. */
    public void commitLinear(long accepted, long offered) {
        commitScaled(accepted, offered, ECOBatchInputScaling.LINEAR);
    }

    /** An accepted prefix retains configuration inputs once, even when its materials are partially refunded. */
    public void commitScaled(long accepted, long offered, ECOBatchInputScaling scaling) {
        if (settled) throw new IllegalStateException("Batch input lease already settled");
        if (offered <= 0 || accepted < 0 || accepted > offered || !exactInputs.isEmpty()) {
            throw new IllegalArgumentException("Invalid linear batch settlement");
        }
        var refund = new java.util.ArrayList<GenericStack>();
        for (var input : inputs) {
            long supplied = scaling.multiplier(input.what(), offered);
            long retained = scaling.multiplier(input.what(), accepted);
            if (input.amount() % supplied != 0) throw new IllegalArgumentException("Invalid scaled batch inputs");
            long amount = Math.multiplyExact(input.amount() / supplied, supplied - retained);
            if (amount > 0) refund.add(new GenericStack(input.what(), amount));
        }
        settled = true;
        ECOBatchCraftingHelper.insertAll(inventory, refund);
    }

    public void commit() {
        if (settled) throw new IllegalStateException("Batch input lease already settled");
        settled = true;
    }

    public void transferOwnership() {
        commit();
    }

    public void rollback() {
        if (!settled) {
            settled = true;
            if (exactInputs.isEmpty()) ECOBatchCraftingHelper.insertAll(inventory, inputs);
            else ((ECOExactInventory) inventory).restoreQuantities(exactInputs);
        }
    }
}
