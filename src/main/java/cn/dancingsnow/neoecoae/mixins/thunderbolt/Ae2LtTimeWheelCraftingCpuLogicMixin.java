package cn.dancingsnow.neoecoae.mixins.thunderbolt;

import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCancellationBridge;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtJobDispatch;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuSupport;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.execution.CraftingSubmitResult;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Publishes terminal decisions from AE2LT's independent time-wheel CPU to ECO workers and workstations. */
@Pseudo
@Mixin(targets = "com.moakiee.ae2lt.crafting.timewheel.Ae2LtTimeWheelCraftingCpuLogic", remap = false)
public abstract class Ae2LtTimeWheelCraftingCpuLogicMixin {
    @Inject(method = "trySubmitJob", at = @At("HEAD"), cancellable = true)
    private void neoecoae$requireCompatiblePlan(IGrid grid, ICraftingPlan plan, IActionSource source,
            ICraftingRequester requester, CallbackInfoReturnable<ICraftingSubmitResult> cir) {
        if (!ECOExternalCpuSupport.supportsPlan(plan)) {
            cir.setReturnValue(CraftingSubmitResult.NO_CPU_FOUND);
        }
    }

    @WrapOperation(method = "tryPushPattern", at = @At(value = "INVOKE",
        target = "Lappeng/api/networking/crafting/ICraftingProvider;pushPattern(Lappeng/api/crafting/IPatternDetails;[Lappeng/api/stacks/KeyCounter;)Z"))
    private boolean neoecoae$preserveJobOnReleasedEngine(ICraftingProvider provider, IPatternDetails pattern,
            KeyCounter[] inputs, Operation<Boolean> ordinary) {
        return ECOAe2LtJobDispatch.push(this, provider, pattern, inputs, () -> ordinary.call(provider, pattern, inputs));
    }

    @ModifyExpressionValue(method = "trySubmitJob", at = @At(value = "INVOKE",
        target = "Ljava/util/UUID;randomUUID()Ljava/util/UUID;"), remap = false, require = 0)
    private UUID neoecoae$trackNewJob(UUID jobId) {
        ECOAe2LtCancellationBridge.start(this, jobId);
        return jobId;
    }

    @Inject(method = "finishJob", at = @At("HEAD"))
    private void neoecoae$recoverCancelledWorkers(boolean success, CallbackInfo ci) {
        if (success) {
            ECOAe2LtCancellationBridge.complete(this);
        } else {
            ECOAe2LtCancellationBridge.cancel(this);
        }
    }
}
