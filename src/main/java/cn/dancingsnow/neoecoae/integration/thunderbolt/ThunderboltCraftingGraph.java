package cn.dancingsnow.neoecoae.integration.thunderbolt;

import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.planning.ECOCraftingGraphPlan;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshotFactory;
import com.moakiee.ae2lt.crafting.big.BigCraftingPlan;
import com.moakiee.thunderbolt.api.crafting.CraftingPlanningEngines;
import com.moakiee.thunderbolt.core.crafting.algorithm.CraftingAlgorithmCalculationStatus;
import com.moakiee.thunderbolt.core.crafting.big.BigExecutionProgram;
import com.moakiee.thunderbolt.core.crafting.planner.CraftPattern;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.concurrent.Future;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

public final class ThunderboltCraftingGraph {
    private ThunderboltCraftingGraph() {}

    public static CraftingGraphSnapshot snapshot(ICraftingPlan plan, @Nullable Future<ICraftingPlan> job,
            @Nullable ICraftingService crafting) {
        if (job == null) return CraftingGraphSnapshot.EMPTY;
        var selected = CraftingAlgorithmCalculationStatus.selected(job);
        if (selected == null || !selected.getNamespace().equals("thunderbolt")
                || selected.equals(CraftingPlanningEngines.VANILLA_ID)
                || selected.equals(CraftingPlanningEngines.ALL_FAILED_ID)) return CraftingGraphSnapshot.EMPTY;
        if (ModList.get().isLoaded("ae2lt") && plan instanceof BigCraftingPlan bigPlan) return exact(bigPlan);
        return plan.patternTimes().isEmpty() ? CraftingGraphSnapshot.EMPTY
            : CraftingGraphSnapshotFactory.fromPlan(plan, crafting);
    }

    private static CraftingGraphSnapshot exact(BigCraftingPlan plan) {
        var exact = plan.exact();
        if (exact == null || exact.program() == null) return CraftingGraphSnapshot.EMPTY;
        var program = exact.program();
        var firings = new LinkedHashMap<CraftPattern<AEKey>, BigInteger>();
        for (var block : program.blocks()) {
            for (var step : block.steps()) {
                firings.merge(step.recipe(), step.copies().multiply(block.repetitions()), BigInteger::add);
            }
        }
        if (firings.isEmpty()) return CraftingGraphSnapshot.EMPTY;
        var steps = firings.entrySet().stream().map(entry -> {
            var pattern = entry.getKey();
            var arcs = BigExecutionProgram.arcs(pattern);
            var inputs = arcs.required();
            var outputs = new LinkedHashMap<>(inputs);
            arcs.delta().forEach((key, change) -> outputs.merge(key, change, BigInteger::add));
            outputs.values().removeIf(amount -> amount.signum() == 0);
            return new ECOCraftingGraphPlan.Step(pattern.output().getDisplayName().getString(), entry.getValue(),
                inputs, outputs);
        }).toList();
        var stored = new LinkedHashMap<AEKey, BigInteger>();
        program.required().forEach((key, amount) -> stored.put(key,
            amount.subtract(exact.missing().getOrDefault(key, BigInteger.ZERO)).max(BigInteger.ZERO)));
        return new ECOCraftingGraphPlan(plan.target(), plan.amount(), steps, stored, exact.missing()).snapshot();
    }
}
