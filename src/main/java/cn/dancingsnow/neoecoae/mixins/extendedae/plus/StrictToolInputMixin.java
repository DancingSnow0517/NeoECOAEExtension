package cn.dancingsnow.neoecoae.mixins.extendedae.plus;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.grid.crafting.pattern.CraftingToolUse;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(
        targets = "com.extendedae_plus.util.crafting.StrictMolecularAssemblerPattern$StrictInput",
        remap = false)
public abstract class StrictToolInputMixin {
    @Shadow @Final private IPatternDetails.IInput delegate;
    @Shadow @Final private GenericStack[] primaryOnly;
    @Unique private volatile GenericStack[] neoecoae$choices;
    @Unique private boolean neoecoae$tool;

    @ModifyReturnValue(method = "getPossibleInputs", at = @At("RETURN"))
    private GenericStack[] neoecoae$toolChoices(GenericStack[] original) {
        return neoecoae$allowedChoices(original);
    }

    @Unique
    private GenericStack[] neoecoae$allowedChoices(GenericStack[] original) {
        if (neoecoae$choices == null) {
            neoecoae$tool =
                    original.length > 0
                            && CraftingToolUse.returnsTool(delegate, original[0].what());
            neoecoae$choices =
                    neoecoae$tool
                            ? java.util.Arrays.stream(delegate.getPossibleInputs())
                                    .filter(
                                            c ->
                                                    c.what().equals(original[0].what())
                                                            || CraftingToolUse.returnsTool(
                                                                    delegate, c.what()))
                                    .toArray(GenericStack[]::new)
                            : original;
        }
        return neoecoae$choices;
    }

    @ModifyReturnValue(method = "isValid", at = @At("RETURN"))
    private boolean neoecoae$toolState(boolean valid, AEKey actual, Level level) {
        if (valid) return true;
        var choices = neoecoae$allowedChoices(primaryOnly);
        return neoecoae$tool
                && CraftingToolUse.member(choices, actual)
                && delegate.isValid(actual, level);
    }
}
