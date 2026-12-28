package cn.dancingsnow.neoecoae.mixins.ldlib2.client;

import cn.dancingsnow.neoecoae.client.font.EcoTooltipFont;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import com.llamalad7.mixinextras.sugar.Local;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Applies ECO's SDF tooltip font to every {@link HoverTooltips} attached to an {@link EcoModularUI}
 * instance unless an explicit font override was supplied.
 */
@Mixin(ModularUIClientAccess.class)
public abstract class ModularUIClientAccessMixin {
    @ModifyVariable(method = "setHoverTooltip", at = @At("HEAD"), argsOnly = true)
    private static @Nullable HoverTooltips neoecoae$applyEcoTooltipTheme(
        @Nullable HoverTooltips tooltips,
        @Local(argsOnly = true) @Nullable ModularUI modularUI
    ) {
        if (!EcoModularUI.isEcoUI(modularUI) || tooltips == null || tooltips.tooltips().isEmpty()) {
            return tooltips;
        }
        return tooltips.tooltipFont() == null
            ? tooltips.font(EcoTooltipFont.defaultTooltip())
            : tooltips;
    }
}
