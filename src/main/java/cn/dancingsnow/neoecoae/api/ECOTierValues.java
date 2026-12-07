package cn.dancingsnow.neoecoae.api;

/**
 * Runtime numbers of a built-in {@link ECOTier}. Storage bytes and energy-cell capacity are fixed when their items
 * and block entities are created, so they are not part of this record.
 */
public record ECOTierValues(
    int crafterParallel,
    int overclockedCrafterParallel,
    int cpuAccelerators,
    int cpuThreads,
    long cpuTotalBytes,
    double componentIdlePower
) {
    public ECOTierValues {
        if (crafterParallel < 0 || overclockedCrafterParallel < 0 || cpuAccelerators < 0 || cpuThreads < 0
            || cpuTotalBytes < 0) {
            throw new IllegalArgumentException("Negative tier value: " + crafterParallel + ", "
                + overclockedCrafterParallel + ", " + cpuAccelerators + ", " + cpuThreads + ", " + cpuTotalBytes);
        }
        if (!Double.isFinite(componentIdlePower) || componentIdlePower < 0) {
            throw new IllegalArgumentException("Invalid component idle power: " + componentIdlePower);
        }
    }

    public ECOTierValues withCrafterParallel(int value) {
        return new ECOTierValues(value, overclockedCrafterParallel, cpuAccelerators, cpuThreads, cpuTotalBytes,
            componentIdlePower);
    }

    public ECOTierValues withOverclockedCrafterParallel(int value) {
        return new ECOTierValues(crafterParallel, value, cpuAccelerators, cpuThreads, cpuTotalBytes,
            componentIdlePower);
    }

    public ECOTierValues withCpuAccelerators(int value) {
        return new ECOTierValues(crafterParallel, overclockedCrafterParallel, value, cpuThreads, cpuTotalBytes,
            componentIdlePower);
    }

    public ECOTierValues withCpuThreads(int value) {
        return new ECOTierValues(crafterParallel, overclockedCrafterParallel, cpuAccelerators, value, cpuTotalBytes,
            componentIdlePower);
    }

    public ECOTierValues withCpuTotalBytes(long value) {
        return new ECOTierValues(crafterParallel, overclockedCrafterParallel, cpuAccelerators, cpuThreads, value,
            componentIdlePower);
    }

    public ECOTierValues withComponentIdlePower(double value) {
        return new ECOTierValues(crafterParallel, overclockedCrafterParallel, cpuAccelerators, cpuThreads,
            cpuTotalBytes, value);
    }
}
