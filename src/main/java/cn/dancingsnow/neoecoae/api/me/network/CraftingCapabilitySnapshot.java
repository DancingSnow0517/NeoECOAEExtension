package cn.dancingsnow.neoecoae.api.me.network;

import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingNetworkCluster;
import java.util.List;
import com.y271727uy.computatio.api.math.SafeMath;

/**
 * Authoritative, immutable view of an F-series crafting host or logical exchange network.
 *
 * <p>A physical FX worker is one execution lane. A lane can own one batch at a time; the number of crafts in
 * that batch is described by {@link Capacity}. FT parallel cores are deliberately reported separately and only
 * influence the ordinary progress/overclock model. They are never a second dispatch-capacity ceiling.</p>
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

    public CraftingCapabilitySnapshot {
        physicalFxCount = Math.max(0, physicalFxCount);
        activeFxCount = Math.clamp(activeFxCount, 0, physicalFxCount);
        normalSwitchHosts = Math.max(0, normalSwitchHosts);
        highEnergySwitchHosts = Math.max(0, highEnergySwitchHosts);
        networkMultiplier = Math.max(0, networkMultiplier);
        batchPerFx = java.util.Objects.requireNonNull(batchPerFx, "batchPerFx");
        totalBatchCapacity = java.util.Objects.requireNonNull(totalBatchCapacity, "totalBatchCapacity");
        ftParallelCapacity = Math.max(0L, ftParallelCapacity);
        runningBatchCount = Math.max(0, runningBatchCount);
        theoreticalOverclock = Math.clamp(theoreticalOverclock, 0, MAX_OVERCLOCK);
        effectiveOverclock = Math.clamp(effectiveOverclock, 0, theoreticalOverclock);
        energyUsage = Math.max(0L, energyUsage);
        coolantState = java.util.Objects.requireNonNull(coolantState, "coolantState");
    }

    /** Pure calculator used by both live topology code and unit tests. */
    public static CraftingCapabilitySnapshot calculate(Input input) {
        int physicalFx = Math.max(0, input.physicalFxCount());
        int normalHosts = Math.max(0, input.normalSwitchHosts());
        int highEnergyHosts = Math.max(0, input.highEnergySwitchHosts());
        long multiplierLong = SafeMath.saturatingAdd(
            SafeMath.saturatingMultiply(normalHosts, 2L),
            SafeMath.saturatingMultiply(highEnergyHosts, 8L)
        );
        int multiplier = (int) Math.min(Integer.MAX_VALUE, multiplierLong);
        boolean exchange = normalHosts + highEnergyHosts >= 2 && multiplier > 0;

        boolean virtualEligible = input.virtualTopologyEligible();
        // Unlimited virtual crafting is an explicitly enabled endgame mode: the complete physical
        // topology is necessary but not sufficient.  Both controls must be on so the mode cannot
        // silently bypass the player's overclock/cooling choice.
        boolean virtualMode = virtualEligible && input.overclocked() && input.activeCooling();
        Capacity batchPerFx;
        Capacity totalCapacity;
        long finiteBatchPerFx = exchange
            ? SafeMath.saturatingMultiply(F9_OVERCLOCKED_BATCH_PER_FX, multiplier)
            : input.overclocked()
                ? Math.max(BASE_BATCH_PER_FX, input.standaloneOverclockedBatchPerFx())
                : BASE_BATCH_PER_FX;
        if (virtualMode) {
            batchPerFx = Capacity.unlimitedCapacity();
            totalCapacity = Capacity.unlimitedCapacity();
        } else {
            batchPerFx = Capacity.finite(finiteBatchPerFx);
            totalCapacity = Capacity.finite(SafeMath.saturatingMultiply(physicalFx, finiteBatchPerFx));
        }

        // The exchange multiplier scales FT parallel and the FX batch limit alike, so it never changes the ratio.
        long ftParallel = exchange
            ? SafeMath.saturatingMultiply(Math.max(0L, input.ftParallelCapacity()), multiplier)
            : Math.max(0L, input.ftParallelCapacity());
        int theoretical = calculateOverclock(ftParallel, SafeMath.saturatingMultiply(physicalFx, finiteBatchPerFx));
        int effective = input.overclocked()
            ? (input.activeCooling()
                ? Math.min(theoretical, Math.max(0, input.coolantState().maxSupportedOverclock()))
                : theoretical)
            : 0;
        long energyUsage = virtualMode
            ? NECraftingNetworkCluster.VIRTUAL_CRAFTING_POWER_PER_TICK
            : SafeMath.saturatingMultiply(totalCapacity.finiteValue(), 100L);
        if (input.overclocked() && !input.activeCooling()) {
            energyUsage = SafeMath.saturatingMultiply(energyUsage, Math.max(1L, input.overclockPowerMultiplier()));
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

    /** A logical exchange network: at least two switch hosts with a positive combined multiplier. */
    public boolean exchangeNetwork() {
        return normalSwitchHosts + highEnergySwitchHosts >= 2 && networkMultiplier > 0;
    }

    /**
     * FX batch limit that FT parallel is compared against: the current per-FX batch (base, standalone overclock or
     * exchange x2/x8) times physical FX. Virtual mode keeps its finite exchange limit here; dispatch stays unlimited.
     */
    public long parallelLimit() {
        if (!virtualMode) {
            return totalBatchCapacity.finiteValue();
        }
        return SafeMath.saturatingMultiply(physicalFxCount,
            SafeMath.saturatingMultiply(F9_OVERCLOCKED_BATCH_PER_FX, networkMultiplier));
    }

    /** FT parallel beyond {@link #parallelLimit()}; drives the theoretical overflow overclock. */
    public long overflowCapacity() {
        return calculateOverflow(ftParallelCapacity, parallelLimit());
    }

    /**
     * Overclock that sets crafting progress per tick. Exchange networks (and virtual mode) always finish a batch in
     * one tick; coolant tiers stay gated by {@link #effectiveOverclock()}.
     */
    public int executionOverclock() {
        return virtualMode || exchangeNetwork() ? MAX_OVERCLOCK : effectiveOverclock;
    }

    /** Both arguments are already non-negative: record fields are normalized and callers clamp raw input. */
    private static long calculateOverflow(long ftParallelCapacity, long baseFxCapacity) {
        return Math.max(0L, ftParallelCapacity - baseFxCapacity);
    }

    static int calculateOverclock(long ftParallelCapacity, long baseFxCapacity) {
        long ft = Math.max(0L, ftParallelCapacity);
        long overflow = calculateOverflow(ft, baseFxCapacity);
        if (ft <= 0L || overflow <= 0L) {
            return 0;
        }
        return (int) Math.clamp(Math.round(((double) overflow / (double) ft) / 0.05D), 0L, MAX_OVERCLOCK);
    }

    public static boolean isVirtualTopologyEligible(List<VirtualHost> hosts) {
        if (hosts == null || hosts.size() != 8) {
            return false;
        }
        for (VirtualHost host : hosts) {
            if (host == null || !host.f9() || !host.highEnergySwitch()
                || host.actualFxCount() != host.requiredFxCount()) {
                return false;
            }
        }
        return true;
    }

    public record VirtualHost(
        boolean f9,
        boolean highEnergySwitch,
        int actualFxCount,
        int requiredFxCount
    ) {}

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
    ) {}

    /** Explicit finite/unlimited capacity; unlimited is never encoded as an integer sentinel. */
    public record Capacity(boolean unlimited, long finiteValue) {
        public Capacity {
            finiteValue = Math.max(0L, finiteValue);
            if (unlimited) {
                finiteValue = 0L;
            }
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
