package cn.dancingsnow.neoecoae.mixins.extendedae.plus;

import cn.dancingsnow.neoecoae.integration.extendedaeplus.EAEPSuperMatrixWork;
import com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixBlockEntity;
import com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixCluster;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = SuperAssemblerMatrixCluster.class, remap = false)
public abstract class SuperMatrixClusterMixin implements EAEPSuperMatrixWork.Pending {
    @Shadow private SuperAssemblerMatrixBlockEntity core;
    @Override @Invoker("hasPendingWork") public abstract boolean neoecoae$hasPendingWork();

    @Override
    @Invoker("computeConcurrentExecutions")
    public abstract long neoecoae$concurrentWork();

    @WrapOperation(
            method = "tickFallbackThreads",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/extendedae_plus/content/matrix/supermatrix/SuperAssemblerMatrixCluster;finishVirtualThread(Lcom/extendedae_plus/content/matrix/supermatrix/SuperAssemblerMatrixCluster$VirtualThreadTask;)V"))
    private void neoecoae$finishToolBatch(
            SuperAssemblerMatrixCluster cluster,
            @Coerce Object task,
            Operation<Void> original,
            @Share("holdToolThread") LocalBooleanRef hold) {
        if (((EAEPSuperMatrixWork.ToolThread) task).neoecoae$completion() == null) {
            hold.set(false);
            original.call(cluster, task);
        } else {
            hold.set(!EAEPSuperMatrixWork.finishToolBatch(cluster, task));
        }
    }

    @WrapOperation(
            method = "tickFallbackThreads",
            at = @At(value = "INVOKE", target = "Ljava/util/Iterator;remove()V"))
    private void neoecoae$removeDeliveredThread(
            java.util.Iterator<?> tasks,
            Operation<Void> original,
            @Share("holdToolThread") LocalBooleanRef hold) {
        if (!hold.get()) original.call(tasks);
    }

    @ModifyReturnValue(method = "isBusy", at = @At("RETURN"))
    private boolean neoecoae$holdUnavailableWork(boolean busy) {
        return busy || core != null && ((EAEPSuperMatrixWork.Owner) core).neoecoae$hasParkedWork();
    }

    @Inject(method = {"pushPattern", "tickBatch", "tickFallbackThreads", "flushOutputBuffer"}, at = @At("RETURN"))
    private void neoecoae$workChanged(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) EAEPSuperMatrixWork.markDirty(core);
    }

    @Inject(method = "cancelWork", at = @At("RETURN"))
    private void neoecoae$workCleared(CallbackInfo ci) {
        EAEPSuperMatrixWork.markDirty(core);
    }
}
