package cn.dancingsnow.neoecoae.client.font;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import cn.dancingsnow.neoecoae.config.NEClientConfig;
import dev.anvilcraft.lib.v2.font.FontSpec;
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
        FontSpec bold = new FontSpec("TestMono Bold", FontSpec.BOLD, 12);
        FontSpec plain = new FontSpec("TestMono Regular", FontSpec.PLAIN, 12);
        Map<String, FontSpec> byName = Map.of(
            "TestMono Bold", bold,
            "TestMono Regular", plain
        );
        Map<String, List<String>> familyMembers = Map.of(
            "TestMono", List.of("TestMono Bold", "TestMono Regular")
        );

        assertEquals(
            plain,
            EcoFontResolver.selectBestFont(
                "TestMono Regular", byName, familyMembers.keySet(), familyMembers::get, FontSpec::name, s -> s.style() == FontSpec.PLAIN
            )
        );
        assertEquals(
            plain,
            EcoFontResolver.selectBestFont(
                "TestMono", byName, familyMembers.keySet(), familyMembers::get, FontSpec::name, s -> s.style() == FontSpec.PLAIN
            )
        );
        assertEquals(
            plain,
            EcoFontResolver.selectBestFont(
                "testmono", byName, familyMembers.keySet(), familyMembers::get, FontSpec::name, s -> s.style() == FontSpec.PLAIN
            )
        );
        assertNotNull(
            EcoFontResolver.selectBestFont(
                "  testmono  ", byName, familyMembers.keySet(), familyMembers::get, FontSpec::name, s -> s.style() == FontSpec.PLAIN
            )
        );
        assertNull(
            EcoFontResolver.selectBestFont(
                "NonExistentFontFamily", byName, familyMembers.keySet(), familyMembers::get, FontSpec::name, s -> s.style() == FontSpec.PLAIN
            )
        );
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
