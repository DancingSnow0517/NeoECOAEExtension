package cn.dancingsnow.neoecoae.item.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EcoStorageCellTest {
    private static final EcoTierSpec L4 = new EcoTierSpec(
        1, 24, 32, 4, 4, 64, 4, 1L << 26, 1L << 24, 10_000_000L, 16.0D, Set.of()
    );
    private static final EcoTierSpec L6 = new EcoTierSpec(
        2, 72, 96, 8, 8, 192, 16, 1L << 28, 1L << 26, 100_000_000L, 16.0D, Set.of()
    );
    private static final EcoTierSpec L9 = new EcoTierSpec(
        3, 256, 384, 16, 16, 576, 64, 1L << 30, 1L << 28, 1_000_000_000L, 16.0D, EnumSet.allOf(EcoFeature.class)
    );

    @Test
    void higherTierHostAcceptsLowerTierCellsAndEnergyCells() {
        assertTrue(L9.supportsComponentTier(L4));
        assertTrue(L9.supportsComponentTier(L6));
        assertTrue(L9.supportsComponentTier(L9));
        assertTrue(L6.supportsComponentTier(L4));
        assertTrue(L6.supportsComponentTier(L6));
        assertFalse(L6.supportsComponentTier(L9));
        assertFalse(L4.supportsComponentTier(L6));
        assertFalse(L4.supportsComponentTier(L9));
    }

    @Test
    void storageTierCapacitiesMatch16M64M256M() {
        assertEquals(16L * 1024L * 1024L, L4.storageTotalBytes());
        assertEquals(64L * 1024L * 1024L, L6.storageTotalBytes());
        assertEquals(256L * 1024L * 1024L, L9.storageTotalBytes());
        assertTrue(L9.supportsFeature(EcoFeature.INFINITE_STORAGE));
        assertFalse(L6.supportsFeature(EcoFeature.INFINITE_STORAGE));
    }

    @Test
    void hostPriorityPlusCellOffsetSaturatesSafely() {
        assertEquals(110, EcoStorageSystemBlockEntity.effectiveMountPriority(100, 10));
        assertEquals(95, EcoStorageSystemBlockEntity.effectiveMountPriority(100, -5));
        assertEquals(Integer.MAX_VALUE, EcoStorageSystemBlockEntity.effectiveMountPriority(Integer.MAX_VALUE, 100));
        assertEquals(Integer.MIN_VALUE, EcoStorageSystemBlockEntity.effectiveMountPriority(Integer.MIN_VALUE, -100));
    }
}
