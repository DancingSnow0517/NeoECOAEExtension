package cn.dancingsnow.neoecoae.mixins.ae2_gvt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import cn.dancingsnow.neoecoae.integration.ae2_gvt.GravityFactoryDispatch;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Do not add a recipe-cache entry for each transient batch size. The subsequent runs check still uses the full order. */
@Pseudo
@Mixin(targets = "com.lumina.ae2_gvt.blockentities.GravityFactoryBlockEntity", remap = false)
public abstract class GravityFactoryPatternMixin implements GravityFactoryDispatch.WholeOrderMachine {
    @ModifyArg(method = "pushPattern", at = @At(value = "INVOKE", target = "Lcom/lumina/ae2_gvt/recipes/PatternMatch;candidates(Lnet/minecraft/world/level/Level;Ljava/util/List;)Ljava/util/List;"), index = 1)
    private List<GenericStack> neoecoae$lookupEncodedOutputs(List<GenericStack> outputs, @Local(argsOnly = true) IPatternDetails pattern) {
        return pattern instanceof ECOProcessingExecutionPattern scaled ? scaled.providerLookupPattern().getOutputs() : outputs;
    }
}
