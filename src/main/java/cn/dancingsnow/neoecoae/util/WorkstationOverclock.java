package cn.dancingsnow.neoecoae.util;

import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import org.jspecify.annotations.Nullable;

/**
 * Immutable parallelism tier table for the Large Integrated Working Station (256 / 16,384 / 65,536 / 262,144).
 */
public record WorkstationOverclock(int coolingTier, int maxParallelism) {
    public static final int BASE_PARALLELISM = 256;
    public static final WorkstationOverclock NORMAL = new WorkstationOverclock(0, BASE_PARALLELISM);
    public static final WorkstationOverclock TIER_2 = new WorkstationOverclock(2, 16_384);
    public static final WorkstationOverclock TIER_6 = new WorkstationOverclock(6, 65_536);
    public static final WorkstationOverclock TIER_9 = new WorkstationOverclock(9, 262_144);

    private static final WorkstationOverclock[] DESCENDING = {TIER_9, TIER_6, TIER_2};

    public static WorkstationOverclock forTemperature(
        boolean overclocked,
        double temperatureKelvin,
        ThermalDifficulty difficulty
    ) {
        if (!overclocked) {
            return NORMAL;
        }
        for (WorkstationOverclock tier : DESCENDING) {
            if (tier.isTemperatureReady(temperatureKelvin, difficulty)) {
                return tier;
            }
        }
        return NORMAL;
    }

    /** Coolant mode ({@link ThermalDifficulty#NONE}): coolant tier alone determines parallel capacity. */
    public static WorkstationOverclock forCoolant(boolean overclocked, boolean activeCooling, int coolantTier) {
        if (!overclocked || !activeCooling) {
            return NORMAL;
        }
        WorkstationOverclock profile = forCoolingTier(coolantTier);
        return profile == null ? NORMAL : profile;
    }

    public static @Nullable WorkstationOverclock forCoolingTier(int coolingTier) {
        return switch (coolingTier) {
            case 2 -> TIER_2;
            case 6 -> TIER_6;
            case 9 -> TIER_9;
            default -> null;
        };
    }

    /** Minimum Kelvin threshold above 0 °C idle floor: 20 °C / 50 °C / 80 °C. */
    public double minimumTemperature() {
        double delta = switch (coolingTier) {
            case 2 -> 20.0;
            case 6 -> 50.0;
            case 9 -> 80.0;
            default -> 0.0;
        };
        return WorkstationThermal.MIN_TEMPERATURE + delta;
    }

    public boolean isTemperatureReady(double temperatureKelvin, ThermalDifficulty difficulty) {
        return Double.isFinite(temperatureKelvin)
            && temperatureKelvin >= minimumTemperature()
            && temperatureKelvin < WorkstationThermal.overheatTemperature(difficulty);
    }

    public static int nextPreheatTier(double temperatureKelvin) {
        if (temperatureKelvin < TIER_2.minimumTemperature()) {
            return 2;
        }
        return temperatureKelvin < TIER_6.minimumTemperature() ? 6 : 9;
    }

    public int effectiveParallelism(int parallelPenaltyStep) {
        if (!isOverclocked() || parallelPenaltyStep <= 0) {
            return maxParallelism;
        }
        return Math.max(1, (int) Math.round(maxParallelism * WorkstationThermal.parallelMultiplier(parallelPenaltyStep)));
    }

    public boolean isOverclocked() {
        return coolingTier > 0;
    }
}
