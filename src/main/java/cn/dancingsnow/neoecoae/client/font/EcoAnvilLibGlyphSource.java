package cn.dancingsnow.neoecoae.client.font;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import dev.anvilcraft.lib.v2.font.AnvilLibFont;
import dev.anvilcraft.lib.v2.font.FontSpec;
import dev.anvilcraft.lib.v2.font.sdf.SdfTextMetrics;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * {@link GlyphSource} backed by an ordered AnvilLib Font SDF fallback chain driven by
 * {@link NEClientConfig#uiFontFamilies()} (falling back to AnvilLib Font's global font),
 * cached per code point and invalidated automatically on config changes.
 */
public final class EcoAnvilLibGlyphSource implements GlyphSource {
    public static final Identifier ID = NeoECOAE.id("anvillib");

    private record FontMetricsEntry(FontSpec spec, Font awtFont, SdfTextMetrics metrics) {
    }

    private final int lineHeight;
    private final Supplier<List<String>> familiesSupplier;
    private final Int2ObjectOpenHashMap<EcoAnvilLibBakedGlyph> glyphs = new Int2ObjectOpenHashMap<>();
    private List<String> cachedFamilies = List.of();
    private @Nullable String cachedFallbackFont;
    private List<FontMetricsEntry> resolvedChain = List.of();

    public EcoAnvilLibGlyphSource(int lineHeight) {
        this(lineHeight, NEClientConfig::uiFontFamilies);
    }

    public EcoAnvilLibGlyphSource(int lineHeight, Supplier<List<String>> familiesSupplier) {
        this.lineHeight = lineHeight;
        this.familiesSupplier = familiesSupplier;
    }

    @Override
    public BakedGlyph getGlyph(int codePoint) {
        ensureChainCurrent();
        return this.glyphs.computeIfAbsent(codePoint, cp -> new EcoAnvilLibBakedGlyph(selectMetricsFor(cp), cp));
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

    private void ensureChainCurrent() {
        List<String> configured = this.familiesSupplier.get();
        String fallbackName = AnvilLibFont.CONFIG.getFont();
        if (!this.resolvedChain.isEmpty()
            && Objects.equals(fallbackName, this.cachedFallbackFont)
            && this.cachedFamilies.equals(configured)) {
            return;
        }
        List<FontSpec> specs = EcoAnvilLibFontBridge.resolveChain(configured);
        List<FontMetricsEntry> entries = new ArrayList<>(specs.size());
        for (FontSpec spec : specs) {
            entries.add(new FontMetricsEntry(spec, FontSpec.toAwt(spec), SdfTextMetrics.forFont(spec, this.lineHeight)));
        }
        this.resolvedChain = List.copyOf(entries);
        this.cachedFamilies = List.copyOf(configured);
        this.cachedFallbackFont = fallbackName;
        this.glyphs.clear();
    }

    private SdfTextMetrics selectMetricsFor(int codePoint) {
        FontMetricsEntry primary = this.resolvedChain.getFirst();
        if (this.resolvedChain.size() == 1 || codePoint < 0x20 || Character.isWhitespace(codePoint)) {
            return primary.metrics();
        }
        for (FontMetricsEntry entry : this.resolvedChain) {
            if (entry.awtFont().canDisplay(codePoint)) {
                return entry.metrics();
            }
        }
        return primary.metrics();
    }
}
