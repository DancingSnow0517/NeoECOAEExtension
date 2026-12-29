package cn.dancingsnow.neoecoae.client.font;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import cn.dancingsnow.neoecoae.config.NEClientConfig;
import java.awt.Font;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EcoFontResolverTest {
    @Test
    void filterFontFamiliesRanksPrefixMatchesBeforeContainsMatches() {
        List<String> all = List.of(
            "Arial",
            "Cascadia Mono",
            "HarmonyOS Sans SC",
            "JetBrains Mono",
            "Microsoft YaHei",
            "MonoLisa"
        );

        assertEquals(all, EcoFontResolver.filterFontFamilies(all, "   "));
        assertEquals(
            List.of("MonoLisa", "Cascadia Mono", "JetBrains Mono"),
            EcoFontResolver.filterFontFamilies(all, "mono")
        );
        assertEquals(
            List.of("HarmonyOS Sans SC"),
            EcoFontResolver.filterFontFamilies(all, "HARMONY")
        );
    }

    @Test
    void selectBestFontResolvesFamilyAndPrefersRegularVariant() {
        Font bold = new Font("Dialog", Font.BOLD, 12);
        Font plain = new Font("Dialog", Font.PLAIN, 12);
        Map<String, Font> byName = Map.of(
            "TestMono Bold", bold,
            "TestMono Regular", plain
        );
        Map<String, List<Font>> byFamily = Map.of(
            "TestMono", List.of(bold, plain)
        );

        assertEquals(plain, EcoFontResolver.selectBestFont("TestMono Regular", byName, byFamily));
        assertEquals(plain, EcoFontResolver.selectBestFont("TestMono", byName, byFamily));
        assertEquals(plain, EcoFontResolver.selectBestFont("testmono", byName, byFamily));
        assertNotNull(EcoFontResolver.selectBestFont("  testmono  ", byName, byFamily));
        assertNull(EcoFontResolver.selectBestFont("NonExistentFontFamily", byName, byFamily));
    }

    @Test
    void sanitizeFontFamiliesTrimsDeduplicatesAndDropsBlanks() {
        assertEquals(
            List.of("JetBrains Mono", "HarmonyOS Sans SC"),
            NEClientConfig.sanitizeFontFamilies(List.of("  JetBrains Mono ", "", "   ", "HarmonyOS Sans SC", "JetBrains Mono"))
        );
        assertEquals(List.of(), NEClientConfig.sanitizeFontFamilies(List.of(" ", "")));
    }
}
