package cn.dancingsnow.neoecoae.mixins.compat.thunderbolt;

import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOThunderboltPlanningBridge.Captured;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moakiee.thunderbolt.api.crafting.PlanningAttemptContext;
import com.moakiee.thunderbolt.api.crafting.PlanningEngineSession;
import com.moakiee.thunderbolt.api.crafting.PlanningRequest;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {
        "com.moakiee.thunderbolt.core.crafting.planner.ThunderboltPlanningEngine",
        "com.moakiee.thunderbolt.core.crafting.planner.ThunderboltV2PlanningEngine",
        "com.moakiee.thunderbolt.core.crafting.planner.CpSatPlanningEngine"
}, remap = false)
public abstract class ThunderboltPlanningEngineMixin {
    @WrapMethod(method = "createSession")
    private @Nullable PlanningEngineSession neoecoae$useCapturedComponents(
            PlanningRequest request,
            @Nullable Object capturedInput,
            PlanningAttemptContext context,
            Operation<PlanningEngineSession> original
    ) {
        if (!(capturedInput instanceof Captured captured)) {
            return original.call(request, capturedInput, context);
        }

        // The original object carries both AE2LT's loop fallback and V3's native CPU decision.
        return original.call(captured.adapt(request), captured.engineInput(), context);
    }
}
