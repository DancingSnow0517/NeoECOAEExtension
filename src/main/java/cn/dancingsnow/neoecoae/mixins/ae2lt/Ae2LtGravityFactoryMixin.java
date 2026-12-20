package cn.dancingsnow.neoecoae.mixins.ae2lt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderTarget;
import cn.dancingsnow.neoecoae.integration.ae2_gvt.GravityFactoryDispatch;
import com.llamalad7.mixinextras.sugar.Local;
import com.moakiee.ae2lt.logic.provider.PatternInputAcceptance;
import com.moakiee.ae2lt.logic.provider.PushResult;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Extend the registry's native adapter at its machine boundary. Blocking, routing, power and returns stay native. */
@Pseudo
@Mixin(targets = "com.moakiee.ae2lt.logic.provider.AE2NativeMachineAdapter", remap = false)
public abstract class Ae2LtGravityFactoryMixin {
    @Inject(method = "supportsBatch", at = @At("RETURN"), cancellable = true)
    private void neoecoae$gravityBatch(ServerLevel level, BlockPos pos, Direction face, IPatternDetails pattern,
            CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && GravityFactoryDispatch.supports(ICraftingMachine.of(level, pos, face), pattern)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "pushCopies(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lappeng/api/crafting/IPatternDetails;[Lappeng/api/stacks/KeyCounter;ILcom/moakiee/ae2lt/logic/provider/PatternInputAcceptance;ZLjava/util/Set;Lappeng/api/networking/security/IActionSource;Lappeng/helpers/patternprovider/PatternProviderTarget;)Lcom/moakiee/ae2lt/logic/provider/PushResult;",
            at = @At(value = "INVOKE", target = "Lappeng/api/implementations/blockentities/ICraftingMachine;pushPattern(Lappeng/api/crafting/IPatternDetails;[Lappeng/api/stacks/KeyCounter;Lnet/minecraft/core/Direction;)Z"), cancellable = true)
    private void neoecoae$submitGravityOrder(ServerLevel level, BlockPos pos, Direction face, IPatternDetails pattern,
            KeyCounter[] inputs, int copies, PatternInputAcceptance acceptance, boolean blocking, Set<AEKey> patternInputs,
            IActionSource source, PatternProviderTarget target, CallbackInfoReturnable<PushResult> cir,
            @Local ICraftingMachine machine) {
        if (copies <= 1 || acceptance != PatternInputAcceptance.COMPLETE_BATCH
                || !GravityFactoryDispatch.supports(machine, pattern)) {
            return;
        }
        if (blocking && target != null && target.containsPatternInput(patternInputs)) {
            cir.setReturnValue(PushResult.REJECTED);
            return;
        }
        boolean accepted = GravityFactoryDispatch.push(machine, pattern, inputs, copies, face);
        cir.setReturnValue(accepted ? new PushResult(copies, List.of()) : PushResult.REJECTED);
    }
}
