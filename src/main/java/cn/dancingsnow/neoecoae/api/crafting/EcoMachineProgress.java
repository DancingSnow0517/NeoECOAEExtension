package cn.dancingsnow.neoecoae.api.crafting;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Raw live execution report returned by an {@link IEcoCraftingProgressProvider} for a single
 * pattern. Providers report their honest per-lane state without manually averaging progress or
 * collapsing partial stalls; CPU-side aggregation computes pattern-level totals, ETA, and lane
 * summaries uniformly.
 *
 * @param totalLaneCapacity  total execution lane capacity of this machine (e.g. {@code 1} for a
 *                           single-slot machine, {@code 9} for an Ultimate Factory, worker count
 *                           for an ECO Crafting System, or {@code 0} when unknown)
 * @param sharedQueuedCrafts additional craft executions queued in a machine-wide shared buffer
 *                           outside individual lanes ({@code >= 0})
 * @param lanes              non-empty list of active or diagnostic lanes matching the queried
 *                           pattern
 * @param detail             optional machine-wide status detail (e.g. overclock tier, virtual mode,
 *                           overheated)
 */
public record EcoMachineProgress(
    int totalLaneCapacity,
    long sharedQueuedCrafts,
    List<EcoProgressLane> lanes,
    @Nullable Component detail
) {
    public EcoMachineProgress {
        lanes = List.copyOf(lanes);
        totalLaneCapacity = Math.max(lanes.size(), Math.max(0, totalLaneCapacity));
        sharedQueuedCrafts = Math.max(0L, sharedQueuedCrafts);
    }

    public boolean isEmpty() {
        return lanes.isEmpty();
    }

    public static EcoMachineProgress single(EcoProgressLane lane) {
        return new EcoMachineProgress(1, 0L, List.of(lane), null);
    }

    public static EcoMachineProgress single(EcoProgressLane lane, @Nullable Component detail) {
        return new EcoMachineProgress(1, 0L, List.of(lane), detail);
    }

    public static EcoMachineProgress multi(
        int totalLaneCapacity,
        long sharedQueuedCrafts,
        List<EcoProgressLane> lanes,
        @Nullable Component detail
    ) {
        return new EcoMachineProgress(totalLaneCapacity, sharedQueuedCrafts, lanes, detail);
    }
}
