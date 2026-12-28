package cn.dancingsnow.neoecoae.mixins.minecraft.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Unique
    private static final Identifier NEOECOAE_ANVILLIB_SDF_TEXT =
        Identifier.fromNamespaceAndPath("anvillib_font", "sdf_text");

    @ModifyExpressionValue(method = "executeDraw", at = @At(value = "CONSTANT", args = "stringValue=Sampler0"))
    private String neoecoae$bindAnvilLibSampler(String sampler, @Local RenderPipeline pipeline) {
        return NEOECOAE_ANVILLIB_SDF_TEXT.equals(pipeline.getLocation()) ? "DiffuseSampler" : sampler;
    }
}
