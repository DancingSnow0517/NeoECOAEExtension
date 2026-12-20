package cn.dancingsnow.neoecoae.mixins.jei.client;

import cn.dancingsnow.neoecoae.integration.jei.WorkstationItemStackRenderer;
import mezz.jei.api.ingredients.IIngredientRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "mezz.jei.common.ingredients.DecoratingIngredientRenderer", remap = false)
public abstract class WorkstationIngredientDecorationsMixin {
    @Shadow @Final private IIngredientRenderer<?> delegate;

    @Inject(method = "renderDecoration", at = @At("HEAD"), cancellable = true)
    private void neoecoae$skipDuplicateItemDecoration(GuiGraphics graphics, @Coerce Object decorator,
                                                      Object ingredient, int x, int y, @Coerce Object context,
                                                      CallbackInfo callback) {
        if (delegate instanceof WorkstationItemStackRenderer
            && decorator.getClass().getName().equals("mezz.jei.library.render.ItemStackDecorator")) {
            callback.cancel();
        }
    }
}
