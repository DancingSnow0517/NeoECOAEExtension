package cn.dancingsnow.neoecoae.client.font;

import cn.dancingsnow.neoecoae.NeoECOAE;
import dev.anvilcraft.lib.v2.font.AnvilLibFont;
import dev.anvilcraft.lib.v2.font.sdf.SdfTextMetrics;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Objects;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * {@link GlyphSource} backed by AnvilLib Font's currently selected SDF font, cached per code point
 * and invalidated automatically when the user switches fonts in AnvilLib Font config.
 */
public final class EcoAnvilLibGlyphSource implements GlyphSource {
    public static final Identifier ID = NeoECOAE.id("anvillib");

    private final int lineHeight;
    private final Int2ObjectOpenHashMap<EcoAnvilLibBakedGlyph> glyphs = new Int2ObjectOpenHashMap<>();
    private @Nullable String fontName;
    private @Nullable SdfTextMetrics metrics;

    public EcoAnvilLibGlyphSource(int lineHeight) {
        this.lineHeight = lineHeight;
    }

    @Override
    public BakedGlyph getGlyph(int codePoint) {
        String name = AnvilLibFont.CONFIG.getFont();
        SdfTextMetrics current = this.metrics;
        if (current == null || !Objects.equals(name, this.fontName)) {
            current = new SdfTextMetrics(AnvilLibFont.getSelectFont(), this.lineHeight);
            this.metrics = current;
            this.fontName = name;
            this.glyphs.clear();
        }
        SdfTextMetrics selected = current;
        return this.glyphs.computeIfAbsent(codePoint, cp -> new EcoAnvilLibBakedGlyph(selected, cp));
    }

    @Override
    public BakedGlyph getRandomGlyph(RandomSource random, int targetWidth) {
        int start = random.nextInt(94);
        BakedGlyph closest = getGlyph('!');
        int distance = Integer.MAX_VALUE;
        for (int i = 0; i < 94; ++i) {
            BakedGlyph candidate = getGlyph('!' + (start + i) % 94);
            int delta = Math.abs(Mth.ceil(candidate.info().getAdvance()) - targetWidth);
            if (delta == 0) {
                return candidate;
            }
            if (delta < distance) {
                closest = candidate;
                distance = delta;
            }
        }
        return closest;
    }
}
