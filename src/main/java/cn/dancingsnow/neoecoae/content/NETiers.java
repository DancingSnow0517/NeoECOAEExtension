package cn.dancingsnow.neoecoae.content;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.registration.EcoTierEntry;
import java.util.EnumSet;

/**
 * Built-in L4 / L6 / L9 tier definitions registered into {@code neoecoae:eco_tier} via {@link NERegistrum}.
 */
public final class NETiers {
    public static final EcoTierEntry L4 = REGISTRUM.ecoTier("l4", 1)
        .crafterParallel(24, 32)
        .overclockMultiplier(4, 4)
        .cpuAccelerators(64)
        .cpuThreads(4)
        .cpuTotalBytes(1L << 26)
        .storageTotalBytes(1L << 24)
        .powerStorageSize(10_000_000L)
        .componentIdlePower(16.0D)
        .register();

    public static final EcoTierEntry L6 = REGISTRUM.ecoTier("l6", 2)
        .crafterParallel(72, 96)
        .overclockMultiplier(8, 8)
        .cpuAccelerators(192)
        .cpuThreads(16)
        .cpuTotalBytes(1L << 28)
        .storageTotalBytes(1L << 26)
        .powerStorageSize(100_000_000L)
        .componentIdlePower(16.0D)
        .register();

    public static final EcoTierEntry L9 = REGISTRUM.ecoTier("l9", 3)
        .crafterParallel(256, 384)
        .overclockMultiplier(16, 16)
        .cpuAccelerators(576)
        .cpuThreads(64)
        .cpuTotalBytes(1L << 30)
        .storageTotalBytes(1L << 28)
        .powerStorageSize(1_000_000_000L)
        .componentIdlePower(16.0D)
        .features(EnumSet.allOf(EcoFeature.class))
        .register();

    private NETiers() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }
}
