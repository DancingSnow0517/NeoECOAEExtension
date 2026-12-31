package cn.dancingsnow.neoecoae.util;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AmountFormat;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Compact numeric formatting helpers for ECO host dashboards (bytes, types, AE power, percentages,
 * and arbitrary-precision {@link ExactAmount} values).
 */
public final class EcoHostFormat {
    private static final String[] SUFFIXES = {"", "K", "M", "G", "T", "P", "E", "Z", "Y", "R", "Q"};
    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1_000L);
    private static final Style UNIT_NUMBER_STYLE = Style.EMPTY.withColor(0x886EFF);
    private static final Style UNIT_SUFFIX_STYLE = Style.EMPTY.withColor(0xEE82EE);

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

    public static String compactBinaryBytesTight(long bytes) {
        return compactBinaryBytes(bytes).replace(" ", "");
    }

    public static String formatSlot(AEKey key, long amount) {
        return key.formatAmount(amount, AmountFormat.SLOT);
    }

    public static String formatFull(AEKey key, long amount) {
        return key.formatAmount(amount, AmountFormat.FULL);
    }

    /**
     * Formats an arbitrary-precision item/generic count with SI units up to Quetta ({@code Q}),
     * switching to scientific notation ({@code 1.23e+33}) beyond {@code 10^33}.
     */
    public static String formatWithUnits(ExactAmount value) {
        String decimal = value.toString();
        if (decimal.length() > SUFFIXES.length * 3) {
            return formatScientific(decimal);
        }
        int unitIndex = 0;
        BigDecimal scaled = new BigDecimal(decimal);
        while (scaled.compareTo(THOUSAND) >= 0 && unitIndex < SUFFIXES.length) {
            scaled = scaled.divide(THOUSAND, 3, RoundingMode.HALF_DOWN);
            unitIndex++;
        }
        if (unitIndex >= SUFFIXES.length) {
            return formatScientific(decimal);
        }
        return formatUpToTwoDecimals(scaled) + SUFFIXES[unitIndex];
    }

    /**
     * Formats an arbitrary-precision fluid volume (in millibuckets) with fluid units:
     * {@code mB} below 1 Bucket, then {@code B, KB, MB, GB, ..., QB} or scientific {@code 1.23e+33 B}.
     */
    public static String formatFluidWithUnits(ExactAmount millibuckets) {
        String decimal = millibuckets.toString();
        if (decimal.length() <= 3) {
            return decimal + " mB";
        }
        int bucketDigits = decimal.length() - 3;
        if (bucketDigits > SUFFIXES.length * 3) {
            return formatScientificFromMillibuckets(decimal) + " B";
        }
        BigDecimal buckets = new BigDecimal(decimal).divide(THOUSAND, 3, RoundingMode.HALF_DOWN);
        int unitIndex = 0;
        while (buckets.compareTo(THOUSAND) >= 0 && unitIndex < SUFFIXES.length) {
            buckets = buckets.divide(THOUSAND, 3, RoundingMode.HALF_DOWN);
            unitIndex++;
        }
        if (unitIndex >= SUFFIXES.length) {
            return formatScientificFromMillibuckets(decimal) + " B";
        }
        return formatUpToTwoDecimals(buckets) + " " + SUFFIXES[unitIndex] + "B";
    }

    /**
     * Returns {@code true} for bucket-based {@link AEKeyType}s (1,000 mB = 1 B), including both
     * AE2 Fluids and Applied Mekanistics Chemicals.
     */
    public static boolean isMillibucketUnit(AEKeyType type) {
        return AEKeyType.fluids().equals(type)
            || (type.getAmountPerUnit() == 1_000 && "B".equals(type.getUnitSymbol()));
    }

    /**
     * Formats a stored {@link AEKey} quantity as a styled {@link Component} with colored digits
     * ({@code #886EFF}) and unit suffix ({@code #EE82EE}).
     */
    public static MutableComponent formattedAmountComponent(AEKey key, ExactAmount value) {
        if (isMillibucketUnit(key.getType())) {
            return styleFluidUnitText(formatFluidWithUnits(value));
        }
        return styleUnitText(formatWithUnits(value));
    }

    private static MutableComponent styleUnitText(String text) {
        int expIdx = text.indexOf("e+");
        if (expIdx > 0) {
            return Component.literal(text.substring(0, expIdx)).withStyle(UNIT_NUMBER_STYLE)
                .append(Component.literal("e+").withStyle(UNIT_SUFFIX_STYLE))
                .append(Component.literal(text.substring(expIdx + 2)).withStyle(UNIT_NUMBER_STYLE));
        }
        if (!text.isEmpty() && Character.isLetter(text.charAt(text.length() - 1))) {
            return Component.literal(text.substring(0, text.length() - 1)).withStyle(UNIT_NUMBER_STYLE)
                .append(Component.literal(text.substring(text.length() - 1)).withStyle(UNIT_SUFFIX_STYLE));
        }
        return Component.literal(text).withStyle(UNIT_NUMBER_STYLE);
    }

    private static MutableComponent styleFluidUnitText(String text) {
        int spaceIdx = text.lastIndexOf(' ');
        if (spaceIdx > 0) {
            MutableComponent numPart = styleUnitText(text.substring(0, spaceIdx));
            return numPart.append(Component.literal(" " + text.substring(spaceIdx + 1)).withStyle(UNIT_SUFFIX_STYLE));
        }
        return styleUnitText(text);
    }

    private static String formatUpToTwoDecimals(BigDecimal value) {
        DecimalFormat df = new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        df.setRoundingMode(RoundingMode.HALF_DOWN);
        return df.format(value);
    }

    private static String formatScientificFromMillibuckets(String millibucketDigits) {
        int exponent = millibucketDigits.length() - 4;
        return formatScientificWithExponent(millibucketDigits, exponent);
    }

    private static String formatScientific(String decimal) {
        return formatScientificWithExponent(decimal, decimal.length() - 1);
    }

    private static String formatScientificWithExponent(String decimal, int exponent) {
        char[] sig = {
            decimal.charAt(0),
            decimal.length() > 1 ? decimal.charAt(1) : '0',
            decimal.length() > 2 ? decimal.charAt(2) : '0'
        };
        if (decimal.length() > 3 && decimal.charAt(3) >= '5') {
            for (int i = sig.length - 1; i >= 0; i--) {
                if (sig[i] != '9') {
                    sig[i]++;
                    break;
                }
                sig[i] = '0';
                if (i == 0) {
                    sig[0] = '1';
                    exponent++;
                }
            }
        }
        return sig[0] + "." + sig[1] + sig[2] + "e+" + exponent;
    }
}
