package cn.dancingsnow.neoecoae.api.tier;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Pure server-side specification of an ECO hardware tier (e.g. L4, L6, L9).
 *
 * <p>Registered in the native game registry {@code neoecoae:eco_tier}. Client visuals such as
 * panel atlases and tier glyphs belong exclusively in the client theme layer.
 */
public record EcoTierSpec(
    int level,
    int crafterParallel,
    int overclockedCrafterParallel,
    int overclockedQueueMultiplier,
    int overclockedPowerMultiplier,
    int cpuAccelerators,
    int cpuThreads,
    long cpuTotalBytes,
    long storageTotalBytes,
    long powerStorageSize,
    double componentIdlePower,
    Set<EcoFeature> features
) implements Comparable<EcoTierSpec> {

    public EcoTierSpec {
        if (level < 1) {
            throw new IllegalArgumentException("level must be >= 1: " + level);
        }
        if (crafterParallel < 1 || overclockedCrafterParallel < crafterParallel) {
            throw new IllegalArgumentException("Invalid crafter parallel values: " + crafterParallel + " / " + overclockedCrafterParallel);
        }
        if (overclockedQueueMultiplier < 1 || overclockedPowerMultiplier < 1) {
            throw new IllegalArgumentException("Overclock multipliers must be >= 1");
        }
        if (cpuAccelerators < 1 || cpuThreads < 1) {
            throw new IllegalArgumentException("CPU accelerators and threads must be >= 1");
        }
        if (cpuTotalBytes < 1L || storageTotalBytes < 1L || powerStorageSize < 1L) {
            throw new IllegalArgumentException("Byte and power capacities must be >= 1");
        }
        if (!Double.isFinite(componentIdlePower) || componentIdlePower < 0.0D) {
            throw new IllegalArgumentException("componentIdlePower must be finite and >= 0: " + componentIdlePower);
        }
        Objects.requireNonNull(features, "features");
        features = features.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(features));
    }

    public boolean supportsFeature(EcoFeature feature) {
        return features.contains(Objects.requireNonNull(feature, "feature"));
    }

    /**
     * Higher-tier hosts accept equal or lower-tier components; lower-tier hosts reject higher-tier ones.
     */
    public boolean supportsComponentTier(EcoTierSpec componentTier) {
        Objects.requireNonNull(componentTier, "componentTier");
        return this.level >= componentTier.level;
    }

    @Override
    public int compareTo(EcoTierSpec other) {
        return Integer.compare(this.level, other.level);
    }
}
