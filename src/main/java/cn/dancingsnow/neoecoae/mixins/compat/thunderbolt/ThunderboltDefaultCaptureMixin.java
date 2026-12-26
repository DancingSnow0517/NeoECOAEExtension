package cn.dancingsnow.neoecoae.mixins.compat.thunderbolt;

import appeng.api.networking.IGrid;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOThunderboltPlanningBridge;
import com.moakiee.thunderbolt.api.crafting.CraftingPlanningEngine;
import com.moakiee.thunderbolt.api.crafting.PlanningRequest;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Only engines inheriting the interface default need a concrete capture method. */
@Pseudo
@Mixin(targets = {
        "com.moakiee.thunderbolt.core.crafting.planner.ThunderboltV2PlanningEngine",
        "com.moakiee.thunderbolt.core.crafting.planner.CpSatPlanningEngine"
}, remap = false)
public abstract class ThunderboltDefaultCaptureMixin implements CraftingPlanningEngine {
    @Override
    public @Nullable Object capture(IGrid grid, PlanningRequest request) {
        var engineInput = CraftingPlanningEngine.super.capture(grid, request);
        return ECOThunderboltPlanningBridge.capture(request, engineInput);
    }
}
