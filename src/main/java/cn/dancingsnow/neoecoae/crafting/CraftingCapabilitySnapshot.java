package cn.dancingsnow.neoecoae.crafting;

import java.util.List;
import java.util.Objects;

/**
 * Authoritative immutable capability & overclock snapshot for an ECO Crafting Subsystem host or
 * pooled logical exchange network.
 *
 * <p>A physical FX worker is one execution lane holding one active batch at a time; batch size is
 * described by {@link Capacity}. FT parallel cores drive the overflow overclock model and never act
 * as a second dispatch-capacity cap.</p>
 */
public record CraftingCapabilitySnapshot(
    int physicalFxCount,
    int activeFxCount,
    int normalSwitchHosts,
    int highEnergySwitchHosts,
    int networkMultiplier,
    Capacity batchPerFx,
    Capacity totalBatchCapacity,
    long ftParallelCapacity,
    int runningBatchCount,
    int theoreticalOverclock,
    int effectiveOverclock,
    boolean virtualEligible,
    boolean virtualMode,
    long energyUsage,
    CoolantState coolantState
) {
    public static final long BASE_BATCH_PER_FX = 32L;
    public static final long F9_OVERCLOCKED_BATCH_PER_FX = 512L;
    public static final int MAX_OVERCLOCK = 9;
    public static final int MAX_PROGRESS = 100;
    public static final long VIRTUAL_CRAFTING_POWER_PER_TICK = 10_000_000L;

    public CraftingCapabilitySnapshot {
        physicalFxCount = Math.max(0, physicalFxCount);
        activeFxCount = Math.clamp(activeFxCount, 0, physicalFxCount);
        normalSwitchHosts = Math.max(0, normalSwitchHosts);
        highEnergySwitchHosts = Math.max(0, highEnergySwitchHosts);
        networkMultiplier = Math.max(0, networkMultiplier);
        batchPerFx = Objects.requireNonNull(batchPerFx, "batchPerFx");
        totalBatchCapacity = Objects.requireNonNull(totalBatchCapacity, "totalBatchCapacity");
        ftParallelCapacity = Math.max(0L, ftParallelCapacity);
        runningBatchCount = Math.max(0, runningBatchCount);
        theoreticalOverclock = Math.clamp(theoreticalOverclock, 0, MAX_OVERCLOCK);
        effectiveOverclock = Math.clamp(effectiveOverclock, 0, theoreticalOverclock);
        energyUsage = Math.max(0L, energyUsage);
        coolantState = Objects.requireNonNull(coolantState, "coolantState");
    }

    public static CraftingCapabilitySnapshot calculate(Input input) {
        int physicalFx = Math.max(0, input.physicalFxCount());
        int normalHosts = Math.max(0, input.normalSwitchHosts());
        int highEnergyHosts = Math.max(0, input.highEnergySwitchHosts());
        long multiplierLong = saturatingAdd(
            saturatingMultiply(normalHosts, 2L),
            saturatingMultiply(highEnergyHosts, 8L)
        );
        int multiplier = (int) Math.min(Integer.MAX_VALUE, multiplierLong);
        boolean exchange = normalHosts + highEnergyHosts >= 2 && multiplier > 0;

        boolean virtualEligible = input.virtualTopologyEligible();
        boolean virtualMode = virtualEligible && input.overclocked() && input.activeCooling();

        long finiteBatchPerFx = exchange
            ? saturatingMultiply(F9_OVERCLOCKED_BATCH_PER_FX, multiplier)
            : input.overclocked()
                ? Math.max(BASE_BATCH_PER_FX, input.standaloneOverclockedBatchPerFx())
                : BASE_BATCH_PER_FX;

        Capacity batchPerFx = virtualMode ? Capacity.unlimitedCapacity() : Capacity.finite(finiteBatchPerFx);
        Capacity totalCapacity = virtualMode
            ? Capacity.unlimitedCapacity()
            : Capacity.finite(saturatingMultiply(physicalFx, finiteBatchPerFx));

        long ftParallel = exchange
            ? saturatingMultiply(Math.max(0L, input.ftParallelCapacity()), multiplier)
            : Math.max(0L, input.ftParallelCapacity());
        int theoretical = calculateOverclock(ftParallel, saturatingMultiply(physicalFx, finiteBatchPerFx));
        int effective = input.overclocked()
            ? (input.activeCooling()
                ? Math.min(theoretical, Math.max(0, input.coolantState().maxSupportedOverclock()))
                : theoretical)
            : 0;

        long energyUsage = virtualMode
            ? VIRTUAL_CRAFTING_POWER_PER_TICK
            : saturatingMultiply(totalCapacity.finiteValue(), 100L);
        if (!virtualMode && input.overclocked() && !input.activeCooling()) {
            energyUsage = saturatingMultiply(energyUsage, Math.max(1L, input.overclockPowerMultiplier()));
        }

        return new CraftingCapabilitySnapshot(
            physicalFx,
            input.activeFxCount(),
            normalHosts,
            highEnergyHosts,
            multiplier,
            batchPerFx,
            totalCapacity,
            ftParallel,
            input.runningBatchCount(),
            theoretical,
            effective,
            virtualEligible,
            virtualMode,
            energyUsage,
            input.coolantState()
        );
    }

    public boolean exchangeNetwork() {
        return normalSwitchHosts + highEnergySwitchHosts >= 2 && networkMultiplier > 0;
    }

    public long parallelLimit() {
        if (!virtualMode) {
            return totalBatchCapacity.finiteValue();
        }
        return saturatingMultiply(
            physicalFxCount,
            saturatingMultiply(F9_OVERCLOCKED_BATCH_PER_FX, networkMultiplier)
        );
    }

    public long overflowCapacity() {
        return Math.max(0L, ftParallelCapacity - parallelLimit());
    }

    public int executionOverclock() {
        return virtualMode || exchangeNetwork() ? MAX_OVERCLOCK : effectiveOverclock;
    }

    public static int calculateOverclock(long ftParallelCapacity, long baseFxCapacity) {
        long ft = Math.max(0L, ftParallelCapacity);
        long overflow = Math.max(0L, ft - Math.max(0L, baseFxCapacity));
        if (ft <= 0L || overflow <= 0L) {
            return 0;
        }
        return (int) Math.clamp(Math.round(((double) overflow / (double) ft) / 0.05D), 0L, MAX_OVERCLOCK);
    }

    public static int progressPerTick(int overclockTimes) {
        return Math.clamp(10 + Math.max(0, overclockTimes) * 10, 10, MAX_PROGRESS);
    }

    public static int recipeTimeTicks(int overclockTimes) {
        return (int) Math.ceil(10.0D / (Math.clamp(overclockTimes, 0, MAX_OVERCLOCK) + 1));
    }

    public static boolean isVirtualTopologyEligible(List<VirtualHost> hosts) {
        if (hosts.size() != EcoCraftingFrequency.HOST_LIMIT) {
            return false;
        }
        for (VirtualHost host : hosts) {
            if (!host.supportsVirtualCrafting()
                || !host.highEnergySwitch()
                || host.actualFxCount() <= 0
                || host.actualFxCount() != host.requiredFxCount()) {
                return false;
            }
        }
        return true;
    }

    public static long saturatingAdd(long a, long b) {
        long sum = a + b;
        if (((a ^ sum) & (b ^ sum)) < 0L) {
            return a >= 0L ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        return sum;
    }

    public static long saturatingMultiply(long a, long b) {
        if (a == 0L || b == 0L) {
            return 0L;
        }
        long result = a * b;
        if (result / a != b) {
            return ((a ^ b) >= 0L) ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        return result;
    }

    public record VirtualHost(
        boolean supportsVirtualCrafting,
        boolean highEnergySwitch,
        int actualFxCount,
        int requiredFxCount
    ) {
    }

    public record Input(
        int physicalFxCount,
        int activeFxCount,
        int normalSwitchHosts,
        int highEnergySwitchHosts,
        long standaloneOverclockedBatchPerFx,
        long ftParallelCapacity,
        int runningBatchCount,
        boolean overclocked,
        boolean activeCooling,
        int overclockPowerMultiplier,
        boolean virtualTopologyEligible,
        CoolantState coolantState
    ) {
    }

    public record Capacity(boolean unlimited, long finiteValue) {
        public Capacity {
            finiteValue = unlimited ? 0L : Math.max(0L, finiteValue);
        }

        public static Capacity finite(long value) {
            return new Capacity(false, value);
        }

        public static Capacity unlimitedCapacity() {
            return new Capacity(true, 0L);
        }
    }

    public record CoolantState(
        boolean activeCooling,
        long amount,
        long capacity,
        int maxSupportedOverclock
    ) {
        public CoolantState {
            amount = Math.max(0L, amount);
            capacity = Math.max(0L, capacity);
            maxSupportedOverclock = Math.max(-1, maxSupportedOverclock);
        }
    }
}
