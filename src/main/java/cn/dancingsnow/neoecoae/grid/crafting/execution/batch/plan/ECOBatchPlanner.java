package cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan;

import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOPatternIdentity;

/** Pure batch planner: it only reduces observed limits and never touches inventory, energy, or task state. */
public final class ECOBatchPlanner {
    public ECOBatchPlan plan(ECOPatternIdentity identity, ECOBatchLimits limits, ECOBatchMode mode) {
        long count = limits.minimum();
        if (mode == ECOBatchMode.SINGLE) {
            count = Math.min(1L, count);
        }

        return count > 0L ? new ECOBatchPlan(identity, count, mode, limits) : null;
    }
}
