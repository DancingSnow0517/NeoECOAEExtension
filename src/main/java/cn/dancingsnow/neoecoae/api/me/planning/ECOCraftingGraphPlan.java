package cn.dancingsnow.neoecoae.api.me.planning;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshotFactory;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;

public record ECOCraftingGraphPlan(AEKey output, BigInteger requested, List<Step> steps,
        Map<AEKey, BigInteger> stored, Map<AEKey, BigInteger> missing) {
    public ECOCraftingGraphPlan {
        steps = List.copyOf(steps);
        stored = Map.copyOf(stored);
        missing = Map.copyOf(missing);
    }

    public CraftingGraphSnapshot snapshot() {
        return CraftingGraphSnapshotFactory.fromExecution(this);
    }

    public record Step(String name, BigInteger firings, Map<AEKey, BigInteger> inputs,
            Map<AEKey, BigInteger> outputs) {
        public Step {
            inputs = Map.copyOf(inputs);
            outputs = Map.copyOf(outputs);
        }
    }
}
