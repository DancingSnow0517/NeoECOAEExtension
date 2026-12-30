package cn.dancingsnow.neoecoae.client.font;

import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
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
            return EcoAnvilLibFontBridge.resolveFontSpec(familyName) != null;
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
     * Resolves a configured font family or face name to the best Regular-variant entry.
     */
    public static <T> @Nullable T selectBestFont(
        String requestedName,
        Map<String, T> fontByName,
        Collection<String> familyNames,
        Function<String, ? extends Collection<String>> familyFontNames,
        Function<T, String> fontName,
        Predicate<T> isPlain
    ) {
        String query = requestedName.trim();
        if (query.isEmpty()) {
            return null;
        }

        // 1. Exact face-name match
        T exact = fontByName.get(query);
        if (exact != null) {
            return exact;
        }

        // 2. Exact family-name match (pick Regular variant)
        List<T> exactFamily = collectNamed(familyFontNames.apply(query), fontByName);
        if (!exactFamily.isEmpty()) {
            return pickPreferredVariant(exactFamily, fontName, isPlain);
        }

        // 3. Case-insensitive family-name match
        for (String family : familyNames) {
            if (family.equalsIgnoreCase(query)) {
                List<T> matched = collectNamed(familyFontNames.apply(family), fontByName);
                if (!matched.isEmpty()) {
                    return pickPreferredVariant(matched, fontName, isPlain);
                }
            }
        }

        // 4. Case-insensitive face-name match
        List<T> fallbackMatches = new ArrayList<>();
        for (var entry : fontByName.entrySet()) {
            T font = entry.getValue();
            if (query.equalsIgnoreCase(entry.getKey()) || query.equalsIgnoreCase(fontName.apply(font))) {
                fallbackMatches.add(font);
            }
        }
        if (!fallbackMatches.isEmpty()) {
            return pickPreferredVariant(fallbackMatches, fontName, isPlain);
        }

        // 5. Prefix match at word boundaries (e.g. "JetBrains Mono" -> "JetBrains Mono Regular")
        List<T> prefixMatches = new ArrayList<>();
        for (var entry : fontByName.entrySet()) {
            T font = entry.getValue();
            if (matchesPrefixWord(entry.getKey(), query) || matchesPrefixWord(fontName.apply(font), query)) {
                prefixMatches.add(font);
            }
        }
        for (String family : familyNames) {
            if (matchesPrefixWord(family, query)) {
                prefixMatches.addAll(collectNamed(familyFontNames.apply(family), fontByName));
            }
        }
        return prefixMatches.isEmpty() ? null : pickPreferredVariant(prefixMatches, fontName, isPlain);
    }

    static <T> @Nullable T pickPreferredVariant(
        Collection<T> candidates,
        Function<T, String> fontName,
        Predicate<T> isPlain
    ) {
        return candidates.stream()
            .min(
                Comparator.comparingInt((T font) -> variantRank(fontName.apply(font), isPlain.test(font)))
                    .thenComparingInt(font -> fontName.apply(font).length())
                    .thenComparing(fontName)
            )
            .orElse(null);
    }

    private static <T> List<T> collectNamed(@Nullable Collection<String> names, Map<String, T> fontByName) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        List<T> resolved = new ArrayList<>(names.size());
        for (String name : names) {
            T font = fontByName.get(name);
            if (font != null) {
                resolved.add(font);
            }
        }
        return resolved;
    }

    static boolean matchesPrefixWord(@Nullable String candidate, String preferred) {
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

    private static int variantRank(String name, boolean plain) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(" regular") || lowerName.endsWith("-regular") || lowerName.contains("常规")) {
            return 0;
        }
        if (plain) {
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
