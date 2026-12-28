package cn.dancingsnow.neoecoae.client.font;

import com.lowdragmc.lowdraglib2.client.font.LDTextRenderable;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.anvilcraft.lib.v2.font.ALFPipelines;
import dev.anvilcraft.lib.v2.font.sdf.SdfAtlasTexture;
import dev.anvilcraft.lib.v2.font.sdf.SdfTextLayout;
import dev.anvilcraft.lib.v2.font.sdf.SdfTextLayout.GlyphQuad;
import dev.anvilcraft.lib.v2.font.sdf.SdfTextMetrics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/**
 * {@link BakedGlyph} bridging AnvilLib Font's SDF glyph atlases into LDLib2's font pipeline
 * so ECO UI labels render sharply at any arbitrary font size.
 */
@SuppressWarnings("UnstableApiUsage")
public final class EcoAnvilLibBakedGlyph implements BakedGlyph, GlyphInfo {
    private static final Style BOLD = Style.EMPTY.withBold(true);

    private final SdfTextMetrics metrics;
    private final int codePoint;
    private final String text;
    private final float advance;
    private float boldAdvance = Float.NaN;

    EcoAnvilLibBakedGlyph(SdfTextMetrics metrics, int codePoint) {
        this.metrics = metrics;
        this.codePoint = codePoint;
        this.text = Character.toString(codePoint);
        this.advance = measure(Style.EMPTY);
    }

    private float measure(Style style) {
        var atlas = this.metrics.atlas(style);
        return atlas.advance(this.codePoint) * this.metrics.scale(atlas);
    }

    @Override
    public GlyphInfo info() {
        return this;
    }

    @Override
    public float getAdvance() {
        return this.advance;
    }

    @Override
    public float getAdvance(boolean bold) {
        if (!bold) {
            return this.advance;
        }
        if (Float.isNaN(this.boldAdvance)) {
            this.boldAdvance = measure(BOLD);
        }
        return this.boldAdvance;
    }

    @Override
    public float getBoldOffset() {
        return 0.0F;
    }

    @Override
    public TextRenderable.@Nullable Styled createGlyph(
        float x, float y, int color, int shadowColor, Style style, float boldOffset, float shadowOffset
    ) {
        var atlas = this.metrics.atlas(style);
        var entry = atlas.glyph(this.codePoint, ignored -> {});
        if (entry == null || entry.width() <= 0) {
            return null;
        }

        var texture = SdfAtlasTexture.uploadPage(atlas, entry.pageIndex());
        var layout = SdfTextLayout.fromAtlas(atlas, this.text, 0, 0, this.metrics.scale(atlas));
        if (layout.pages().isEmpty() || layout.pages().getFirst().quads().isEmpty()) {
            return null;
        }
        var view = Minecraft.getInstance().getTextureManager().getTexture(texture).textureView();
        return new Renderable(
            layout.pages().getFirst().quads().getFirst(),
            texture,
            view,
            x,
            y,
            getAdvance(style.isBold()),
            color,
            shadowColor,
            shadowOffset,
            style
        );
    }

    public record Renderable(
        GlyphQuad quad,
        Identifier texture,
        GpuTextureView textureView,
        float x,
        float y,
        float advance,
        int color,
        int shadowColor,
        float shadowOffset,
        Style style
    ) implements TextRenderable.Styled, LDTextRenderable {
        @Override
        public float left() {
            return this.x + this.quad.x0();
        }

        @Override
        public float right() {
            return this.x + this.quad.x1() + shadowExtent();
        }

        @Override
        public float top() {
            return this.y + this.quad.y0();
        }

        @Override
        public float bottom() {
            return this.y + this.quad.y1() + shadowExtent();
        }

        @Override
        public float activeRight() {
            return this.x + this.advance;
        }

        private float shadowExtent() {
            return this.shadowColor != 0 ? this.shadowOffset : 0.0F;
        }

        @Override
        public GuiPipeline guiPipeline() {
            return ALFPipelines.SDF_TEXT_GUI;
        }

        @Override
        public GpuSampler sampler() {
            return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }

        @Override
        public RenderType renderType(Font.DisplayMode mode) {
            return GlyphRenderTypes.createForGrayscaleTexture(this.texture).select(mode);
        }

        @Override
        public void render(Matrix4fc pose, VertexConsumer vertices, int light, boolean flat) {
            if (this.shadowColor != 0) {
                emit(pose, vertices, this.x + this.shadowOffset, this.y + this.shadowOffset, 0.0F, this.shadowColor, light, flat);
            }
            emit(pose, vertices, this.x, this.y, !flat && this.shadowColor != 0 ? Font.SHADOW_DEPTH : 0.0F, this.color, light, flat);
        }

        private void emit(Matrix4fc pose, VertexConsumer out, float x, float y, float depth, int color, int light, boolean flat) {
            vertex(pose, out, x + this.quad.x0(), y + this.quad.y0(), depth, this.quad.u0(), this.quad.v0(), color, light, flat);
            vertex(pose, out, x + this.quad.x0(), y + this.quad.y1(), depth, this.quad.u0(), this.quad.v1(), color, light, flat);
            vertex(pose, out, x + this.quad.x1(), y + this.quad.y1(), depth, this.quad.u1(), this.quad.v1(), color, light, flat);
            vertex(pose, out, x + this.quad.x1(), y + this.quad.y0(), depth, this.quad.u1(), this.quad.v0(), color, light, flat);
        }

        private static void vertex(
            Matrix4fc pose, VertexConsumer out, float x, float y, float z, float u, float v, int color, int light, boolean flat
        ) {
            var vertex = out.addVertex(pose, x, y, z).setColor(color).setUv(u, v);
            if (!flat) {
                vertex.setLight(light);
            }
        }
    }
}
