package cn.dancingsnow.neoecoae.mixins.minecraft.client;

import cn.dancingsnow.neoecoae.client.font.EcoAnvilLibBakedGlyph;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ensures vanilla {@link GlyphRenderState} uses linear filtering without lightmap when rendering
 * {@link EcoAnvilLibBakedGlyph.Renderable} SDF glyphs (e.g. inside ECO tooltips).
 */
@Mixin(GlyphRenderState.class)
public abstract class GlyphRenderStateMixin {
    @Shadow
    @Final
    private TextRenderable renderable;

    @Inject(method = "textureSetup", at = @At("HEAD"), cancellable = true)
    private void neoecoae$useSdfTexture(CallbackInfoReturnable<TextureSetup> cir) {
        if (this.renderable instanceof EcoAnvilLibBakedGlyph.Renderable glyph) {
            cir.setReturnValue(TextureSetup.singleTexture(glyph.textureView(), glyph.sampler()));
        }
    }
}
