package cn.dancingsnow.neoecoae.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import org.junit.jupiter.api.Test;

class EcoHostFormatTest {
    @Test
    void formatsItemCountsWithSiUnitsAndScientificFallback() {
        assertEquals("0", EcoHostFormat.formatWithUnits(ExactAmount.ZERO));
        assertEquals("64", EcoHostFormat.formatWithUnits(ExactAmount.of(64L)));
        assertEquals("1.5K", EcoHostFormat.formatWithUnits(ExactAmount.of(1_500L)));
        assertEquals("12.56M", EcoHostFormat.formatWithUnits(ExactAmount.of(12_560_000L)));
        assertEquals("4.23T", EcoHostFormat.formatWithUnits(ExactAmount.of(4_230_000_000_000L)));
        assertEquals("1Q", EcoHostFormat.formatWithUnits(ExactAmount.parseDecimal("1000000000000000000000000000000")));
        assertEquals(
            "1.23e+36",
            EcoHostFormat.formatWithUnits(ExactAmount.parseDecimal("1234000000000000000000000000000000000"))
        );
    }

    @Test
    void formatsFluidMillibucketsWithBucketUnitsAndScientificFallback() {
        assertEquals("0 mB", EcoHostFormat.formatFluidWithUnits(ExactAmount.ZERO));
        assertEquals("500 mB", EcoHostFormat.formatFluidWithUnits(ExactAmount.of(500L)));
        assertEquals("1 B", EcoHostFormat.formatFluidWithUnits(ExactAmount.of(1_000L)));
        assertEquals("1.5 B", EcoHostFormat.formatFluidWithUnits(ExactAmount.of(1_500L)));
        assertEquals("12.56 KB", EcoHostFormat.formatFluidWithUnits(ExactAmount.of(12_560_000L)));
        assertEquals("1.25 MB", EcoHostFormat.formatFluidWithUnits(ExactAmount.of(1_250_000_000L)));
        assertEquals(
            "1.23e+33 B",
            EcoHostFormat.formatFluidWithUnits(ExactAmount.parseDecimal("1234000000000000000000000000000000000"))
        );
    }
}
