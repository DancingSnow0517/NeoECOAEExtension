package cn.dancingsnow.neoecoae.util;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * Energy routing priority between AE network power and Forge Energy (FE) on the Large Integrated Working Station.
 * Conversion uses AE2's standard ratio {@code 1 AE = 2 FE}.
 */
public enum WorkstationPowerPriority implements StringRepresentable {
    AE_FIRST("ae_first"),
    FE_FIRST("fe_first"),
    AE_ONLY("ae_only"),
    FE_ONLY("fe_only");

    public static final double FE_PER_AE = 2.0;
    public static final Codec<WorkstationPowerPriority> CODEC = StringRepresentable.fromEnum(WorkstationPowerPriority::values);

    private final String serializedName;

    WorkstationPowerPriority(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public WorkstationPowerPriority next() {
        WorkstationPowerPriority[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public record EnergySplit(double aeCost, int feCost, boolean covered) {
    }

    /**
     * Computes exact AE/FE draw split without floating-point rounding drift.
     * Returns {@code covered = false} when combined allowed sources cannot cover {@code requiredAe}.
     */
    public EnergySplit planDraw(double requiredAe, double availableAe, int availableFe) {
        if (!Double.isFinite(requiredAe) || requiredAe <= 0.0) {
            return new EnergySplit(0.0, 0, true);
        }
        double safeAe = Double.isFinite(availableAe) ? Math.max(0.0, availableAe) : 0.0;
        int safeFe = Math.max(0, availableFe);
        final double eps = 1e-3;

        return switch (this) {
            case AE_ONLY -> safeAe + eps >= requiredAe
                ? new EnergySplit(Math.min(requiredAe, safeAe), 0, true)
                : new EnergySplit(0.0, 0, false);
            case FE_ONLY -> {
                long neededFe = (long) Math.ceil(requiredAe * FE_PER_AE - eps);
                yield neededFe <= safeFe
                    ? new EnergySplit(0.0, (int) neededFe, true)
                    : new EnergySplit(0.0, 0, false);
            }
            case AE_FIRST -> {
                double aeUsed = Math.min(requiredAe, safeAe);
                double remAe = Math.max(0.0, requiredAe - aeUsed);
                if (remAe <= eps) {
                    yield new EnergySplit(aeUsed, 0, true);
                }
                long neededFe = (long) Math.ceil(remAe * FE_PER_AE - eps);
                yield neededFe <= safeFe
                    ? new EnergySplit(aeUsed, (int) neededFe, true)
                    : new EnergySplit(0.0, 0, false);
            }
            case FE_FIRST -> {
                long maxUsefulFe = (long) Math.ceil(requiredAe * FE_PER_AE - eps);
                int feUsed = (int) Math.min(safeFe, maxUsefulFe);
                double coveredAe = feUsed / FE_PER_AE;
                double remAe = Math.max(0.0, requiredAe - coveredAe);
                if (remAe <= eps) {
                    yield new EnergySplit(0.0, feUsed, true);
                }
                yield safeAe + eps >= remAe
                    ? new EnergySplit(Math.min(remAe, safeAe), feUsed, true)
                    : new EnergySplit(0.0, 0, false);
            }
        };
    }
}
