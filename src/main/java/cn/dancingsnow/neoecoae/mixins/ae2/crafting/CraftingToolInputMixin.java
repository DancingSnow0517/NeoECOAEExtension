package cn.dancingsnow.neoecoae.mixins.ae2.crafting;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.crafting.pattern.AECraftingPattern;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "appeng.crafting.pattern.AECraftingPattern$Input", remap = false)
public abstract class CraftingToolInputMixin {
    @Shadow @Final private int slot;
    @Shadow @Final private AECraftingPattern this$0;

    @ModifyReturnValue(method = "isValid", at = @At("RETURN"))
    private boolean neoecoae$allowContinuedTool(boolean valid, AEKey key, Level level) {
        return valid
                || !this$0.canSubstitute()
                        && key instanceof AEItemKey item
                        && item.toStack(1).isDamageableItem()
                        && this$0.isItemValid(slot, item, level);
    }
}
