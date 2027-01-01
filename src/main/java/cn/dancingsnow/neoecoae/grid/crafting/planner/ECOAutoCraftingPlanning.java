package cn.dancingsnow.neoecoae.grid.crafting.planner;

import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlannerOptions;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import net.minecraft.world.level.Level;

/** Routes AE2 crafting-card requests without changing the service-wide planner. */
public final class ECOAutoCraftingPlanning {
    private ECOAutoCraftingPlanning() {}

    public static Future<ICraftingPlan> begin(ICraftingService service, Level level,
            ICraftingSimulationRequester requester, AEKey what, long amount, CalculationStrategy strategy,
            Supplier<Future<ICraftingPlan>> fallback) {
        var source = requester.getActionSource();
        var node = requester.getGridNode();
        var grid = node == null ? null : node.getGrid();
        if (source == null || node == null || !node.isActive() || grid == null
                || grid.getCraftingService() != service
                || !(service instanceof ECOCraftingNetworkSettings settings)
                || !settings.neoecoae$isFastPlannerEnabled()
                || !settings.neoecoae$hasComputationHost(source)) {
            return fallback.get();
        }
        return ECOPlanningService.begin(level, grid, source, what, amount, strategy, ECOPlannerOptions.from(settings, source));
    }
}
