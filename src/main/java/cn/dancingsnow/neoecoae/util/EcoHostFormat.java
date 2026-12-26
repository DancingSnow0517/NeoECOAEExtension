package cn.dancingsnow.neoecoae.util;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Compact numeric formatting helpers for ECO host dashboards (bytes, types, AE power, percentages).
 */
public final class EcoHostFormat {
    private static final String[] SUFFIXES = {"", "K", "M", "G", "T", "P", "E"};

    private EcoHostFormat() {
    }

    public static String compactAmount(long value) {
        if (value < 0L) {
            return "∞";
        }
        if (value < 1_000L) {
            return Long.toString(value);
        }
        double scaled = value;
        int unit = 0;
        while (scaled >= 1_000.0D && unit < SUFFIXES.length - 1) {
            scaled /= 1_000.0D;
            unit++;
        }
        if (scaled >= 100.0D) {
            return String.format(Locale.ROOT, "%.0f%s", scaled, SUFFIXES[unit]);
        }
        if (scaled >= 10.0D) {
            return String.format(Locale.ROOT, "%.1f%s", scaled, SUFFIXES[unit]);
        }
        return String.format(Locale.ROOT, "%.2f%s", scaled, SUFFIXES[unit]);
    }

    public static String fullNumber(long value) {
        if (value < 0L) {
            return "∞";
        }
        return NumberFormat.getIntegerInstance(Locale.ROOT).format(value);
    }

    public static String percent(double ratio) {
        double clamped = Double.isFinite(ratio) ? Math.clamp(ratio, 0.0D, 1.0D) : 0.0D;
        return String.format(Locale.ROOT, "%.1f%%", clamped * 100.0D);
    }

    public static float usageRatio(long used, long total) {
        if (total <= 0L) {
            return 0.0F;
        }
        return (float) Math.clamp((double) used / (double) total, 0.0D, 1.0D);
    }

    public static String signedOffset(int offset) {
        return offset > 0 ? "+" + offset : Integer.toString(offset);
    }
}
