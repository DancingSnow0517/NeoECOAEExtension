package cn.dancingsnow.neoecoae.mixins.compat.jei;

import cn.dancingsnow.neoecoae.integration.jei.WorkstationItemStackRenderer;
import mezz.jei.api.ingredients.IIngredientRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
public abstract class DecoratingIngredientRendererMixin {
    @Shadow
    @Final
    private IIngredientRenderer<?> delegate;

    @Inject(
            method = "renderDecoration(Lnet/minecraft/client/gui/GuiGraphicsExtractor;"
                    + "Lmezz/jei/api/ingredients/rendering/IIngredientDecorator;Ljava/lang/Object;II"
                    + "Lmezz/jei/api/ingredients/rendering/IIngredientRenderContext;)V",
            at = @At("HEAD"), cancellable = true, require = 0
    )
    private void neoecoae$skipDuplicateWorkstationDecoration(
            GuiGraphicsExtractor graphics,
            @Coerce Object decorator,
            Object ingredient,
            int x,
            int y,
            @Coerce Object context,
            CallbackInfo ci
    ) {
        if (delegate instanceof WorkstationItemStackRenderer
                && decorator.getClass().getName().equals("mezz.jei.library.render.ItemStackDecorator")) {
            // ECO already draws vanilla decorations and supplies its own count.
            ci.cancel();
        }
    }
}
