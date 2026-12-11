package cn.dancingsnow.neoecoae.mixins.extendedae.plus;

import appeng.api.stacks.AEItemKey;
import appeng.crafting.pattern.AECraftingPattern;
import cn.dancingsnow.neoecoae.integration.extendedaeplus.ECOExtendedAEPlusMatrixBridge;
import org.jetbrains.annotations.Nullable;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import cn.dancingsnow.neoecoae.grid.crafting.pattern.CraftingToolUse;
import com.extendedae_plus.util.crafting.StrictMolecularAssemblerPattern;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Map;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = StrictMolecularAssemblerPattern.class, remap = false)
public abstract class StrictToolSlotMixin implements ECOExtendedAEPlusMatrixBridge.StrictAssembler {
    @Shadow @Final private IMolecularAssemblerSupportedPattern delegate;
    @Shadow @Final private Map<Integer, AEItemKey> strictSlotInputs;

    @Override
    public @Nullable AECraftingPattern neoecoae$craftingDelegate() {
        return delegate instanceof AECraftingPattern base ? base : null;
    }

    @ModifyReturnValue(method = "isItemValid", at = @At("RETURN"))
    private boolean neoecoae$toolSlot(boolean valid, int slot, AEItemKey actual, Level level) {
        if (valid || actual == null) return valid;
        var expected = strictSlotInputs.get(slot);
        for (var input : ((IMolecularAssemblerSupportedPattern) (Object) this).getInputs()) {
            var choices = input.getPossibleInputs();
            if (choices.length > 0
                    && choices[0].what().equals(expected)
                    && CraftingToolUse.returnsTool(input, expected)
                    && input.isValid(actual, level))
                return delegate.isItemValid(slot, actual, level);
        }
        return false;
    }
}
