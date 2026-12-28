package cn.dancingsnow.neoecoae.blocks.entity;

import org.jetbrains.annotations.Nullable;

/** Immutable per-batch overclock settings for the large integrated workstation. */
public record LargeWorkstationOverclock(int coolingTier, int maxParallelism, int energyMultiplier) {
    public static final int BASE_PARALLELISM = 256;
    public static final LargeWorkstationOverclock NORMAL = new LargeWorkstationOverclock(0, BASE_PARALLELISM, 1);

    private static final LargeWorkstationOverclock TIER_2 = new LargeWorkstationOverclock(2, 16_384, 1);
    private static final LargeWorkstationOverclock TIER_6 = new LargeWorkstationOverclock(6, 65_536, 1);
    private static final LargeWorkstationOverclock TIER_9 = new LargeWorkstationOverclock(9, 262_144, 1);
    private static final LargeWorkstationOverclock[] DESCENDING_TIERS = {TIER_9, TIER_6, TIER_2};

    public static LargeWorkstationOverclock forTemperature(boolean overclocked, double temperature) {
        if (!overclocked) {
            return NORMAL;
        }
        for (var profile : DESCENDING_TIERS) {
            if (profile.isTemperatureReady(temperature)) {
                return profile;
            }
        }
        return NORMAL;
    }

    /** Legacy coolant mode has no temperature or selected-tier requirement. */
    public static LargeWorkstationOverclock forCoolant(boolean overclocked, boolean activeCooling, int coolingTier) {
        if (!overclocked || !activeCooling) {
            return NORMAL;
        }
        LargeWorkstationOverclock profile = forCoolingTier(coolingTier);
        return profile == null ? NORMAL : profile;
    }

    @Nullable
    public static LargeWorkstationOverclock forCoolantCapability(int maxOverclock) {
        return forCoolingTier(maxOverclock);
    }

    @Nullable
    public static LargeWorkstationOverclock forCoolingTier(int coolingTier) {
        if (coolingTier <= 0) {
            return null;
        }
        return switch (coolingTier) {
            case 2 -> TIER_2;
            case 6 -> TIER_6;
            case 9 -> TIER_9;
            default -> {
                int parallelism = (int) interpolate(
                        coolingTier, BASE_PARALLELISM,
                        TIER_2.maxParallelism, TIER_6.maxParallelism, TIER_9.maxParallelism
                );
                yield new LargeWorkstationOverclock(coolingTier, parallelism, 1);
            }
        };
    }

    /** Legacy recipes only declare a tier. Interpolate between the original anchors and cap the default at tier 9. */
    static double interpolate(int tier, double base, double low, double medium, double high) {
        if (tier <= 0) {
            return base;
        }
        if (tier < 2) {
            return (base + low) / 2;
        }
        if (tier < 6) {
            return low + (medium - low) * (tier - 2) / 4;
        }
        if (tier < 9) {
            return medium + (high - medium) * (tier - 6) / 3;
        }
        return high;
    }

    LargeWorkstationOverclock withParallelism(int parallelism) {
        if (parallelism == 0 || parallelism == maxParallelism) {
            return this;
        }
        return new LargeWorkstationOverclock(coolingTier, parallelism, energyMultiplier);
    }

    @Nullable
    public static LargeWorkstationOverclock fromPersisted(int coolingTier, int energyMultiplier) {
        if (coolingTier == 0 && energyMultiplier == 1) {
            return NORMAL;
        }
        LargeWorkstationOverclock profile = forCoolingTier(coolingTier);
        int legacyMultiplier = switch (coolingTier) {
            case 2 -> 8;
            case 6 -> 32;
            case 9 -> 64;
            default -> -1;
        };
        if (energyMultiplier == 1 || legacyMultiplier > 0 && energyMultiplier == legacyMultiplier) {
            return profile;
        }
        return null;
    }

    /** Kelvin threshold: 20 / 50 / 80 °C above the idle floor. */
    public double minimumTemperature() {
        double above = interpolate(coolingTier, 0, 20, 50, 80);
        return LargeWorkstationThermal.MIN_TEMPERATURE + above;
    }

    public boolean isTemperatureReady(double temperature) {
        return Double.isFinite(temperature) && temperature >= minimumTemperature()
                && temperature < LargeWorkstationThermal.overheatTemperature();
    }

    /** The next tier a manual preheat run stops at. */
    public static int nextPreheatTier(double temperature) {
        if (temperature < TIER_2.minimumTemperature()) {
            return 2;
        }
        return temperature < TIER_6.minimumTemperature() ? 6 : 9;
    }

    public boolean isOverclocked() {
        return coolingTier > 0;
    }

    public boolean acceptsCraftCount(long craftCount) {
        return craftCount > 0 && craftCount <= maxParallelism;
    }
}
