package cn.dancingsnow.neoecoae.mixins.ldlib2.client;

import com.lowdragmc.lowdraglib2.client.font.LDGlyphRenderState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.anvilcraft.lib.v2.font.ALFPipelines;
import dev.anvilcraft.lib.v2.font.sdf.SdfBakedGlyph;
import dev.anvilcraft.lib.v2.rendering.state.LibGuiElementRenderState;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LDGlyphRenderState.class)
public abstract class LDGlyphRenderStateMixin implements LibGuiElementRenderState {
    @Shadow
    @Final
    private GuiPipeline pipeline;

    @Shadow
    @Final
    private GpuTextureView textureView;

    @Inject(
        method = "textureSetup(Lnet/minecraft/client/gui/font/TextRenderable;)Lnet/minecraft/client/gui/render/TextureSetup;",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void neoecoae$useSdfTexture(
        TextRenderable renderable,
        CallbackInfoReturnable<TextureSetup> cir
    ) {
        if (renderable instanceof SdfBakedGlyph.Renderable sdf) {
            cir.setReturnValue(TextureSetup.singleTexture(
                sdf.textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
            ));
        }
    }

    @Override
    public boolean canBatchWith(LibGuiElementRenderState other) {
        if (!((Object) other instanceof LDGlyphRenderState otherState)) {
            return false;
        }
        return (this.pipeline == ALFPipelines.SDF_TEXT_GUI) == (otherState.pipeline() == ALFPipelines.SDF_TEXT_GUI);
    }

    @Override
    public void executeDrawAfterSetPipeline(RenderPass renderPass) {
        if (this.pipeline == ALFPipelines.SDF_TEXT_GUI) {
            renderPass.setUniform(
                "DiffuseSampler",
                this.textureView,
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
            );
        }
    }
}
