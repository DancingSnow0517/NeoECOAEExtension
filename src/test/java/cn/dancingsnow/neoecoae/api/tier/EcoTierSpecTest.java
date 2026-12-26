package cn.dancingsnow.neoecoae.api.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.content.NETiers;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EcoTierSpecTest {
    @Test
    void builtInTiersAreRegisteredInNativeGameRegistry() {
        assertTrue(NERegistries.ECO_TIER.containsKey(NeoECOAE.id("l4")));
        assertTrue(NERegistries.ECO_TIER.containsKey(NeoECOAE.id("l6")));
        assertTrue(NERegistries.ECO_TIER.containsKey(NeoECOAE.id("l9")));

        EcoTierSpec l4 = NETiers.L4.get();
        EcoTierSpec l6 = NETiers.L6.get();
        EcoTierSpec l9 = NETiers.L9.get();

        assertEquals(l4, NERegistries.ECO_TIER.getValue(NeoECOAE.id("l4")));
        assertEquals(l6, NERegistries.ECO_TIER.getValue(NeoECOAE.id("l6")));
        assertEquals(l9, NERegistries.ECO_TIER.getValue(NeoECOAE.id("l9")));

        assertTrue(l4.compareTo(l6) < 0);
        assertTrue(l6.compareTo(l9) < 0);
        assertTrue(l9.supportsComponentTier(l4));
        assertTrue(l9.supportsComponentTier(l6));
        assertFalse(l4.supportsComponentTier(l6));

        assertFalse(NETiers.L4.supportsFeature(EcoFeature.NETWORK_SWITCH));
        assertFalse(NETiers.L6.supportsFeature(EcoFeature.INFINITE_STORAGE));
        assertTrue(NETiers.L9.supportsFeature(EcoFeature.NETWORK_SWITCH));
        assertTrue(NETiers.L9.supportsFeature(EcoFeature.VIRTUAL_CRAFTING));
        assertTrue(NETiers.L9.supportsFeature(EcoFeature.INFINITE_STORAGE));
        assertTrue(NETiers.L9.supportsComponentTier(NETiers.L4));
        assertFalse(NETiers.L4.supportsComponentTier(NETiers.L9));
    }

    @Test
    void validatesInvariants() {
        assertThrows(IllegalArgumentException.class, () -> new EcoTierSpec(
            0, 24, 32, 4, 4, 64, 4, 1L, 1L, 1L, 16.0D, Set.of()
        ));
        assertThrows(IllegalArgumentException.class, () -> new EcoTierSpec(
            1, 32, 16, 4, 4, 64, 4, 1L, 1L, 1L, 16.0D, Set.of()
        ));
        assertThrows(IllegalArgumentException.class, () -> new EcoTierSpec(
            1, 24, 32, 4, 4, 64, 4, 1L, 1L, 1L, Double.NaN, Set.of()
        ));
    }
}
