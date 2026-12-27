package cn.dancingsnow.neoecoae.crafting.display.format;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Formats CPU storage without relying on AE2's four-entry byte unit table. */
public final class NEByteFormatter {
    private static final long KIB = 1L << 10;
    private static final long MIB = 1L << 20;
    private static final long GIB = 1L << 30;
    private static final long TIB = 1L << 40;
    private static final long PIB = 1L << 50;
    private static final long EIB = 1L << 60;

    private static final long[] UNIT_SIZES = {1L, KIB, MIB, GIB, TIB, PIB, EIB};
    private static final String[] UNIT_NAMES = {"B", "KB", "MB", "GB", "TB", "PB", "EB"};

    private NEByteFormatter() {
    }

    /**
     * Formats a non-negative byte amount using the largest available binary unit.
     * The value is rounded like AE2's amount formatter and saturates at EB.
     */
    public static String format(long bytes) {
        int unitIndex = unitIndex(bytes);
        return DisplayNumbers.grouped(scaledBytes(bytes, unitIndex)) + " " + UNIT_NAMES[unitIndex];
    }

    private static int unitIndex(long bytes) {
        int unitIndex = 0;
        while (unitIndex + 1 < UNIT_SIZES.length && bytes >= UNIT_SIZES[unitIndex + 1]) {
            unitIndex++;
        }
        return unitIndex;
    }

    private static BigDecimal scaledBytes(long bytes, int unitIndex) {
        return BigDecimal.valueOf(Math.max(0L, bytes))
                .divide(BigDecimal.valueOf(UNIT_SIZES[unitIndex]), 3, RoundingMode.HALF_UP)
                .stripTrailingZeros();
    }

    /** Most precise first. Only the narrowest CPU sidebar cells need a single-letter unit. */
    public static String[] cpuStorageCandidates(long bytes) {
        int index = unitIndex(bytes);
        var value = scaledBytes(bytes, index);
        String unit = UNIT_NAMES[index];
        String rounded = value.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        String integer = value.setScale(0, RoundingMode.HALF_UP).toPlainString();
        return new String[] {
                DisplayNumbers.grouped(value) + " " + unit, rounded + " " + unit, rounded + unit,
                integer + unit, integer + unit.charAt(0)
        };
    }

    /**
     * Uses a complete byte unit for both ordinary and extended CPU capacities.
     */
    public static String formatCpuStorage(long storage) {
        return format(storage);
    }

    /**
     * Formats the co-processor count using AE2's decimal unit conventions without exposing a
     * potentially very large raw integer in the confirmation screen.
     */
    public static String formatCpuCoProcessors(long coProcessors) {
        return DisplayNumbers.compact(Math.max(0L, coProcessors));
    }
}
