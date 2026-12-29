package cn.dancingsnow.neoecoae.client.font;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.ModList;
import org.jspecify.annotations.Nullable;

/**
 * Pure font-family lookup, preference ranking, and search filtering for ECO's SDF font pipeline
 * and system font picker UI.
 */
public final class EcoFontResolver {
    private static final List<String> NON_REGULAR_STYLE_TOKENS = List.of(
        "bold",
        "italic",
        "oblique",
        "light",
        "thin",
        "medium",
        "heavy",
        "black",
        "narrow",
        "condensed",
        "粗",
        "细",
        "斜",
        "中"
    );

    private static volatile @Nullable List<String> cachedSystemFamilies;

    private EcoFontResolver() {
    }

    /**
     * Returns all installed system font family names sorted case-insensitively.
     * Uses AnvilLib Font's {@code FontManager} when loaded, falling back to AWT {@link GraphicsEnvironment}.
     */
    public static List<String> availableSystemFontFamilies() {
        List<String> cached = cachedSystemFamilies;
        if (cached != null) {
            return cached;
        }
        List<String> discovered;
        if (isAnvilLibFontLoaded()) {
            discovered = EcoAnvilLibFontBridge.availableFontFamilies();
        } else {
            discovered = queryAwtFontFamilies();
        }
        cachedSystemFamilies = discovered;
        return discovered;
    }

    /**
     * Checks whether the given font family/face name can be resolved on this system.
     */
    public static boolean isFontFamilyInstalled(String familyName) {
        if (familyName.isBlank()) {
            return false;
        }
        if (isAnvilLibFontLoaded()) {
            return EcoAnvilLibFontBridge.resolveFont(familyName) != null;
        }
        for (String installed : availableSystemFontFamilies()) {
            if (installed.equalsIgnoreCase(familyName.trim())) {
                return true;
            }
        }
        return false;
    }

    public static boolean isAnvilLibFontLoaded() {
        ModList modList = ModList.get();
        return modList != null && modList.isLoaded("anvillib_font");
    }

    /**
     * Non-blocking check warming the SDF atlas and glyphs for a visible font label.
     * Returns {@code true} only when the label can be drawn immediately without stalling or blinking.
     */
    public static boolean warmAndCheckLabelReady(String familyName, String sampleText) {
        return isAnvilLibFontLoaded() && EcoAnvilLibFontBridge.warmAndCheckLabelReady(familyName, sampleText);
    }

    /**
     * Filters and sorts {@code allFamilies} by case-insensitive substring query, placing prefix
     * matches before non-prefix matches.
     */
    public static List<String> filterFontFamilies(List<String> allFamilies, String query) {
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            return allFamilies;
        }
        String needle = trimmed.toLowerCase(Locale.ROOT);
        List<String> prefixMatches = new ArrayList<>();
        List<String> containsMatches = new ArrayList<>();
        for (String family : allFamilies) {
            String lower = family.toLowerCase(Locale.ROOT);
            if (lower.startsWith(needle)) {
                prefixMatches.add(family);
            } else if (lower.contains(needle)) {
                containsMatches.add(family);
            }
        }
        if (containsMatches.isEmpty()) {
            return prefixMatches;
        }
        prefixMatches.addAll(containsMatches);
        return prefixMatches;
    }

    /**
     * Resolves a configured font family or face name to the best Regular-variant AWT {@link Font}.
     */
    public static @Nullable Font selectBestFont(
        String requestedName,
        Map<String, Font> fontByName,
        Map<String, ? extends Collection<Font>> familyToFonts
    ) {
        String query = requestedName.trim();
        if (query.isEmpty()) {
            return null;
        }

        // 1. Exact face-name match
        Font exact = fontByName.get(query);
        if (exact != null) {
            return exact;
        }

        // 2. Exact family-name match (pick Regular variant)
        Collection<Font> exactFamily = familyToFonts.get(query);
        if (exactFamily != null && !exactFamily.isEmpty()) {
            return pickPreferredVariant(exactFamily);
        }

        // 3. Case-insensitive family-name match in multimap
        for (var entry : familyToFonts.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(query) && !entry.getValue().isEmpty()) {
                return pickPreferredVariant(entry.getValue());
            }
        }

        // 4. Case-insensitive match against AWT Font#getFontName() or Font#getFamily()
        List<Font> fallbackMatches = new ArrayList<>();
        for (Font font : fontByName.values()) {
            if (query.equalsIgnoreCase(font.getFontName())
                || query.equalsIgnoreCase(font.getFamily())
                || query.equalsIgnoreCase(font.getFamily(Locale.ENGLISH))
                || query.equalsIgnoreCase(font.getFontName(Locale.ENGLISH))) {
                fallbackMatches.add(font);
            }
        }
        if (!fallbackMatches.isEmpty()) {
            return pickPreferredVariant(fallbackMatches);
        }

        // 5. Prefix match at word boundaries (e.g. "JetBrains Mono" -> "JetBrains Mono Regular")
        List<Font> prefixMatches = new ArrayList<>();
        for (Font font : fontByName.values()) {
            if (matchesPrefixWord(font.getFontName(), query) || matchesPrefixWord(font.getFamily(), query)) {
                prefixMatches.add(font);
            }
        }
        return prefixMatches.isEmpty() ? null : pickPreferredVariant(prefixMatches);
    }

    private static boolean matchesPrefixWord(@Nullable String candidate, String preferred) {
        if (candidate == null || candidate.length() < preferred.length()) {
            return false;
        }
        if (candidate.equalsIgnoreCase(preferred)) {
            return true;
        }
        if (!candidate.regionMatches(true, 0, preferred, 0, preferred.length())) {
            return false;
        }
        char next = candidate.charAt(preferred.length());
        return next == ' ' || next == '-' || next == '_';
    }

    private static @Nullable Font pickPreferredVariant(Collection<Font> candidates) {
        return candidates.stream()
            .min(
                Comparator.comparingInt(EcoFontResolver::variantRank)
                    .thenComparingInt(font -> font.getFontName().length())
                    .thenComparing(font -> font.getFontName())
            )
            .orElse(null);
    }

    private static int variantRank(Font font) {
        String lowerName = font.getFontName().toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(" regular") || lowerName.endsWith("-regular") || lowerName.contains("常规")) {
            return 0;
        }
        if (font.getStyle() == Font.PLAIN) {
            for (String token : NON_REGULAR_STYLE_TOKENS) {
                if (lowerName.contains(token)) {
                    return 2;
                }
            }
            return 1;
        }
        return 2;
    }

    private static List<String> queryAwtFontFamilies() {
        try {
            String[] names = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            Set<String> unique = new LinkedHashSet<>();
            for (String name : names) {
                if (name != null && !name.isBlank()) {
                    unique.add(name.trim());
                }
            }
            List<String> sorted = new ArrayList<>(unique);
            sorted.sort(String.CASE_INSENSITIVE_ORDER);
            return List.copyOf(sorted);
        } catch (Throwable ignored) {
            return List.of();
        }
    }
}
