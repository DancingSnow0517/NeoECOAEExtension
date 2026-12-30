package cn.dancingsnow.neoecoae.client.font;

import dev.anvilcraft.lib.v2.font.AnvilLibFont;
import dev.anvilcraft.lib.v2.font.FontManager;
import dev.anvilcraft.lib.v2.font.FontSpec;
import dev.anvilcraft.lib.v2.font.sdf.SdfGlyphAtlas;
import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    static @Nullable FontSpec resolveFontSpec(String familyName) {
        String query = familyName.trim();
        if (query.isEmpty()) {
            return null;
        }
        Map<String, FontSpec> specs = FontManager.INSTANCE.getFontSpecs();
        FontSpec resolved = EcoFontResolver.selectBestFont(
            query,
            specs,
            FontManager.INSTANCE.getFamilyNames(),
            FontManager.INSTANCE::getFamilyFontNames,
            FontSpec::name,
            spec -> spec.style() == FontSpec.PLAIN
        );
        if (resolved != null) {
            return resolved;
        }
        FontSpec logicalCandidate = new FontSpec(query, FontSpec.PLAIN, FontSpec.DEFAULT.size());
        if (logicalCandidate.logicalFamily() != null) {
            return logicalCandidate;
        }
        // Fallback for locale-aliased system font names (e.g. "Microsoft YaHei" on zh-CN OS).
        List<FontSpec> localeMatches = new ArrayList<>();
        for (FontSpec spec : specs.values()) {
            Font awt = FontSpec.toAwt(spec);
            if (query.equalsIgnoreCase(awt.getFamily(Locale.ENGLISH))
                || query.equalsIgnoreCase(awt.getFontName(Locale.ENGLISH))
                || EcoFontResolver.matchesPrefixWord(awt.getFamily(Locale.ENGLISH), query)
                || EcoFontResolver.matchesPrefixWord(awt.getFontName(Locale.ENGLISH), query)) {
                localeMatches.add(spec);
            }
        }
        return localeMatches.isEmpty()
            ? null
            : EcoFontResolver.pickPreferredVariant(localeMatches, FontSpec::name, spec -> spec.style() == FontSpec.PLAIN);
    }

    /**
     * Non-blocking check that warms the SDF atlas and glyph workers for every displayable character
     * in {@code sampleText}. Returns {@code true} only once the atlas and all glyphs for the label
     * are ready so the UI never blocks the render thread or flashes blank frames.
     */
    static boolean warmAndCheckLabelReady(String familyName, String sampleText) {
        FontSpec resolved = resolveFontSpec(familyName);
        if (resolved == null) {
            return false;
        }
        CompletableFuture<SdfGlyphAtlas> future = SdfGlyphAtlas.forFont(resolved);
        if (!future.isDone() || future.isCompletedExceptionally()) {
            return false;
        }
        SdfGlyphAtlas atlas = future.join();
        Font awtFont = FontSpec.toAwt(resolved);
        boolean allReady = true;
        int i = 0;
        while (i < sampleText.length()) {
            int cp = sampleText.codePointAt(i);
            i += Character.charCount(cp);
            if (cp < 0x20 || Character.isWhitespace(cp) || !awtFont.canDisplay(cp)) {
                continue;
            }
            if (atlas.glyph(cp, ignored -> {}) == null) {
                allReady = false;
            }
        }
        return allReady;
    }

    /**
     * Resolves an ordered fallback chain of {@link FontSpec} instances from the configured family list,
     * always appending AnvilLib Font's global selected font as the terminal fallback.
     */
    static List<FontSpec> resolveChain(List<String> configuredFamilies) {
        List<FontSpec> chain = new ArrayList<>(configuredFamilies.size() + 1);
        Set<String> seenNames = new LinkedHashSet<>();
        for (String family : configuredFamilies) {
            FontSpec resolved = resolveFontSpec(family);
            if (resolved != null && seenNames.add(resolved.name())) {
                chain.add(resolved);
                SdfGlyphAtlas.forFont(resolved);
            }
        }
        FontSpec fallback = AnvilLibFont.getSelectedFontSpec();
        if (seenNames.add(fallback.name())) {
            chain.add(fallback);
        }
        return List.copyOf(chain);
    }
}
