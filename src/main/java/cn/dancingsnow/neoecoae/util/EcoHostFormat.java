package cn.dancingsnow.neoecoae.util;

import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Compact numeric formatting helpers for ECO host dashboards (bytes, types, AE power, percentages,
 * and arbitrary-precision {@link ExactAmount} values).
 */
public final class EcoHostFormat {
    private static final String[] SUFFIXES = {"", "K", "M", "G", "T", "P", "E", "Z", "Y", "R", "Q"};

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

    public static String compactAmount(ExactAmount value) {
        if (value.fitsInLong()) {
            return compactAmount(value.toLongExact());
        }
        String digits = value.toString();
        int len = digits.length();
        int group = Math.min((len - 1) / 3, SUFFIXES.length - 1);
        int intDigits = len - group * 3;
        if (group == SUFFIXES.length - 1 && intDigits > 3) {
            return digits.substring(0, 1) + "." + digits.substring(1, 3) + "e" + (len - 1);
        }
        int take = Math.min(len, intDigits + 2);
        double scaled = Double.parseDouble(digits.substring(0, take)) / Math.pow(10.0D, take - intDigits);
        if (scaled >= 100.0D) {
            return String.format(Locale.ROOT, "%.0f%s", scaled, SUFFIXES[group]);
        }
        if (scaled >= 10.0D) {
            return String.format(Locale.ROOT, "%.1f%s", scaled, SUFFIXES[group]);
        }
        return String.format(Locale.ROOT, "%.2f%s", scaled, SUFFIXES[group]);
    }

    public static String fullNumber(ExactAmount value) {
        if (value.fitsInLong()) {
            return fullNumber(value.toLongExact());
        }
        String digits = value.toString();
        int len = digits.length();
        StringBuilder sb = new StringBuilder(len + (len - 1) / 3);
        int firstGroup = len % 3;
        if (firstGroup == 0) {
            firstGroup = 3;
        }
        sb.append(digits, 0, firstGroup);
        for (int i = firstGroup; i < len; i += 3) {
            sb.append(',').append(digits, i, i + 3);
        }
        return sb.toString();
    }

    public static double shareRatio(ExactAmount part, ExactAmount total) {
        if (part.isZero() || total.isZero()) {
            return 0.0D;
        }
        if (part.compareTo(total) >= 0) {
            return 1.0D;
        }
        if (total.fitsInLong()) {
            return Math.clamp((double) part.toLongExact() / (double) total.toLongExact(), 0.0D, 1.0D);
        }
        // Scale by 1_000_000 using ExactAmount arithmetic to stay exact at any magnitude.
        ExactAmount scaled = part.multiply(1_000_000L).divideFloor(total);
        return Math.clamp(scaled.toLongClamped() / 1_000_000.0D, 0.0D, 1.0D);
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

    public static String compactBinaryBytes(long bytes) {
        if (bytes == Long.MAX_VALUE) {
            return "∞";
        }
        long safe = Math.max(0L, bytes);
        String[] units = {"B", "KB", "MB", "GB", "TB", "PB", "EB"};
        int unitIdx = 0;
        double value = safe;
        while (value >= 1024.0D && unitIdx + 1 < units.length) {
            value /= 1024.0D;
            unitIdx++;
        }
        if (unitIdx == 0) {
            return safe + " B";
        }
        if (value >= 100.0D) {
            return String.format(Locale.ROOT, "%.0f %s", value, units[unitIdx]);
        }
        if (value >= 10.0D) {
            return String.format(Locale.ROOT, "%.1f %s", value, units[unitIdx]);
        }
        return String.format(Locale.ROOT, "%.2f %s", value, units[unitIdx]);
    }
}
