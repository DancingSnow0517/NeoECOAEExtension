package cn.dancingsnow.neoecoae.client.font;

import dev.anvilcraft.lib.v2.font.AnvilLibFont;
import dev.anvilcraft.lib.v2.font.FontManager;
import dev.anvilcraft.lib.v2.font.sdf.SdfGlyphAtlas;
import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;

/**
 * Isolated bridge touching {@code dev.anvilcraft.lib.v2.font.*}, only loaded when
 * {@code anvillib_font} is present.
 */
final class EcoAnvilLibFontBridge {
    private EcoAnvilLibFontBridge() {
    }

    static List<String> availableFontFamilies() {
        Set<String> unique = new LinkedHashSet<>();
        for (String family : FontManager.INSTANCE.getFamilyNames()) {
            if (family != null && !family.isBlank()) {
                unique.add(family.trim());
            }
        }
        List<String> sorted = new ArrayList<>(unique);
        sorted.sort(String.CASE_INSENSITIVE_ORDER);
        return List.copyOf(sorted);
    }

    static @Nullable Font resolveFont(String familyName) {
        return EcoFontResolver.selectBestFont(
            familyName,
            FontManager.INSTANCE.getFontByName(),
            FontManager.INSTANCE.getFontMultimap().asMap()
        );
    }

    /**
     * Non-blocking check that warms the SDF atlas and glyph workers for every displayable character
     * in {@code sampleText}. Returns {@code true} only once the atlas and all glyphs for the label
     * are ready so the UI never blocks the render thread or flashes blank frames.
     */
    static boolean warmAndCheckLabelReady(String familyName, String sampleText) {
        Font resolved = resolveFont(familyName);
        if (resolved == null) {
            return false;
        }
        CompletableFuture<SdfGlyphAtlas> future = SdfGlyphAtlas.getOrCreate(resolved);
        if (!future.isDone() || future.isCompletedExceptionally()) {
            return false;
        }
        SdfGlyphAtlas atlas = future.join();
        boolean allReady = true;
        int i = 0;
        while (i < sampleText.length()) {
            int cp = sampleText.codePointAt(i);
            i += Character.charCount(cp);
            if (cp < 0x20 || Character.isWhitespace(cp) || !resolved.canDisplay(cp)) {
                continue;
            }
            if (atlas.glyph(cp, ignored -> {}) == null) {
                allReady = false;
            }
        }
        return allReady;
    }

    /**
     * Resolves an ordered fallback chain of AWT {@link Font} instances from the configured family list,
     * always appending AnvilLib Font's global selected font as the terminal fallback.
     */
    static List<Font> resolveChain(List<String> configuredFamilies) {
        List<Font> chain = new ArrayList<>(configuredFamilies.size() + 1);
        Set<String> seenNames = new LinkedHashSet<>();
        for (String family : configuredFamilies) {
            Font resolved = resolveFont(family);
            if (resolved != null && seenNames.add(resolved.getFontName())) {
                chain.add(resolved);
                SdfGlyphAtlas.getOrCreate(resolved);
            }
        }
        Font fallback = AnvilLibFont.getSelectFont();
        if (seenNames.add(fallback.getFontName())) {
            chain.add(fallback);
        }
        return List.copyOf(chain);
    }
}
