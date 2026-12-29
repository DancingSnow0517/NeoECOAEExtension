package cn.dancingsnow.neoecoae.client.font;

import com.lowdragmc.lowdraglib2.client.font.LDFontManager;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import org.jspecify.annotations.Nullable;

/**
 * Cached AnvilLib SDF {@link Font} instances dedicated to ECO UI tooltips so standard text tooltips
 * and rich {@code EcoTooltip} cards render with crisp vector typography matching ECO panels.
 */
public final class EcoTooltipFont {
    private static final Identifier UNIFORM_FONT = Identifier.withDefaultNamespace("uniform");

    private static final boolean ANVILLIB_FONT_LOADED = ModList.get().isLoaded("anvillib_font");

    private static @Nullable Font defaultFont;
    private static @Nullable Font headerFont;
    private static @Nullable Font bodyFont;
    private static @Nullable Font smallFont;

    private EcoTooltipFont() {
    }

    /**
     * 8pt SDF font used by standard multi-line text tooltips inside ECO UIs.
     */
    public static Font defaultTooltip() {
        if (!ANVILLIB_FONT_LOADED) {
            return Minecraft.getInstance().font;
        }
        Font font = defaultFont;
        if (font == null) {
            font = createSdfFont(8);
            defaultFont = font;
        }
        return font;
    }

    /**
     * 8pt SDF font for {@code EcoTooltip} header titles.
     */
    public static Font header() {
        if (!ANVILLIB_FONT_LOADED) {
            return Minecraft.getInstance().font;
        }
        Font font = headerFont;
        if (font == null) {
            font = createSdfFont(8);
            headerFont = font;
        }
        return font;
    }

    /**
     * 7pt SDF font for {@code EcoTooltip} key-value rows and body text.
     */
    public static Font body() {
        if (!ANVILLIB_FONT_LOADED) {
            return Minecraft.getInstance().font;
        }
        Font font = bodyFont;
        if (font == null) {
            font = createSdfFont(7);
            bodyFont = font;
        }
        return font;
    }

    /**
     * 6pt SDF font for {@code EcoTooltip} status pill badges and footer hints.
     */
    public static Font small() {
        if (!ANVILLIB_FONT_LOADED) {
            return Minecraft.getInstance().font;
        }
        Font font = smallFont;
        if (font == null) {
            font = createSdfFont(6);
            smallFont = font;
        }
        return font;
    }

    /**
     * Creates a live-updating SDF {@link Font} driven by an arbitrary draft font-family list supplier
     * (used by the client config font-family picker for real-time preview).
     */
    public static Font createPreviewFont(int lineHeight, Supplier<List<String>> familiesSupplier) {
        if (!ANVILLIB_FONT_LOADED) {
            return Minecraft.getInstance().font;
        }
        return createSdfFont(new EcoAnvilLibGlyphSource(lineHeight, familiesSupplier));
    }

    private static Font createSdfFont(int lineHeight) {
        return createSdfFont(new EcoAnvilLibGlyphSource(lineHeight));
    }

    private static Font createSdfFont(EcoAnvilLibGlyphSource sdfSource) {
        return new Font(new Font.Provider() {
            @Override
            public GlyphSource glyphs(FontDescription description) {
                if (description instanceof FontDescription.Resource(Identifier id)
                    && !FontDescription.DEFAULT.equals(description)
                    && !UNIFORM_FONT.equals(id)
                    && !EcoAnvilLibGlyphSource.ID.equals(id)) {
                    return LDFontManager.INSTANCE.glyphs(description);
                }
                return sdfSource;
            }

            @Override
            public EffectGlyph effect() {
                return LDFontManager.INSTANCE.effect();
            }
        });
    }
}
