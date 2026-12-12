package cn.dancingsnow.neoecoae.integration.thunderbolt;

import appeng.api.networking.IGrid;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.integration.Integration;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlannerOptions;
import cn.dancingsnow.neoecoae.crafting.execution.ECOExternalCpuSupport;
import cn.dancingsnow.neoecoae.crafting.planner.ECOCraftingPlannerService;
import cn.dancingsnow.neoecoae.crafting.planner.ECOPlannerInventory;
import cn.dancingsnow.neoecoae.crafting.planner.ECOCancellation;
import cn.dancingsnow.neoecoae.crafting.planner.solve.PlannerInventorySnapshot;
import com.moakiee.thunderbolt.api.crafting.CraftingPlanningEngine;
import com.moakiee.thunderbolt.api.crafting.CraftingPlanningEngines;
import com.moakiee.thunderbolt.api.crafting.PlanningAttempt;
import com.moakiee.thunderbolt.api.crafting.PlanningAttemptContext;
import com.moakiee.thunderbolt.api.crafting.PlanningEngineSession;
import com.moakiee.thunderbolt.api.crafting.PlanningExitException;
import com.moakiee.thunderbolt.api.crafting.PlanningRequest;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

@Integration("thunderbolt")
public final class ECOThunderboltPlanningEngine implements CraftingPlanningEngine {
    private static final Identifier ID = NeoECOAE.id("planner");

    private record Captured(PlannerInventorySnapshot inventory, ECOPlannerOptions options) {}

    public void apply() {
        NeoECOAE.MOD_BUS.addListener((FMLCommonSetupEvent event) ->
            event.enqueueWork(() -> {
                CraftingPlanningEngines.register(this, 800, false);
                ECOThunderboltRegisteredProvider.register();
            }));
    }

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public Component getName() {
        return Component.translatableWithFallback("algorithm.neoecoae.planner", "ECO");
    }

    @Override
    public boolean check(IGrid grid, PlanningRequest request) {
        var node = request.requester().getGridNode();
        return request.requestedAmount() > 0 && node != null && node.getGrid() == grid;
    }

    @Override
    public Object capture(IGrid grid, PlanningRequest request) {
        var options = ECOPlannerOptions.from(request.craftingService() instanceof ECOCraftingNetworkSettings settings
            ? settings : null);
        return new Captured(ECOPlannerInventory.capture(grid), options);
    }

    @Override
    public @Nullable PlanningEngineSession createSession(PlanningRequest request, @Nullable Object capturedInput,
            PlanningAttemptContext context) {
        if (!(capturedInput instanceof Captured captured)) return null;
        var options = captured.options();
        var session = ECOCraftingPlannerService.INSTANCE.createSession(request.craftingService(), request.output(),
            captured.inventory(), options.cyclePlanningEnabled(), options.ignorePatternSubstitutions(),
            options.fuzzyPlanningItemIds());
        return (amount, simulate, attemptContext) -> {
            try {
                var result = session.planAe2(amount, simulate, ECOCancellation.firstSolution(attemptContext::checkpoint));
                attemptContext.checkpoint();
                var plan = result.plan();
                if (plan == null || result.shouldUseNativeFallback()) return PlanningAttempt.DECLINE;
                if (plan.simulation()) {
                    return simulate ? PlanningAttempt.handled(plan) : PlanningAttempt.infeasible(plan);
                }
                return ECOExternalCpuSupport.supportsPlan(plan) ? PlanningAttempt.handled(plan) : PlanningAttempt.DECLINE;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new PlanningExitException("ECO planning candidate interrupted");
            }
        };
    }
}
