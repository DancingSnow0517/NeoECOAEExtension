package cn.dancingsnow.neoecoae.mixins.compat.thunderbolt;

import appeng.api.networking.IGrid;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOThunderboltPlanningBridge;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.moakiee.thunderbolt.api.crafting.PlanningRequest;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {
        "com.moakiee.thunderbolt.core.crafting.planner.ThunderboltPlanningEngine",
        "com.moakiee.thunderbolt.core.crafting.planner.ThunderboltV2PlanningEngine"
}, remap = false)
public abstract class ThunderboltPlanningCaptureMixin {
    @ModifyReturnValue(method = "capture", at = @At("RETURN"))
    private @Nullable Object neoecoae$captureComponents(
            @Nullable Object engineInput,
            IGrid grid,
            PlanningRequest request
    ) {
        return ECOThunderboltPlanningBridge.capture(request, engineInput);
    }
}
