package cn.dancingsnow.neoecoae.mixins.ldlib2.client;

import cn.dancingsnow.neoecoae.client.font.EcoAnvilLibBakedGlyph;
import com.lowdragmc.lowdraglib2.client.font.LDGlyphRenderState;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LDGlyphRenderState.class)
public abstract class LDGlyphRenderStateMixin {
    @Inject(
        method = "textureSetup(Lnet/minecraft/client/gui/font/TextRenderable;)Lnet/minecraft/client/gui/render/TextureSetup;",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void neoecoae$useSdfTexture(
        TextRenderable renderable,
        CallbackInfoReturnable<TextureSetup> cir
    ) {
        if (renderable instanceof EcoAnvilLibBakedGlyph.Renderable glyph) {
            cir.setReturnValue(TextureSetup.singleTexture(glyph.textureView(), glyph.sampler()));
        }
    }
}
