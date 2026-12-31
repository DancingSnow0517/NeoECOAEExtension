package cn.dancingsnow.neoecoae.api.crafting;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Aggregated live execution summary across all machines and lanes currently executing a pattern.
 *
 * @param state                   overall execution state (remains {@link EcoDispatchState#RUNNING}
 *                                when at least one lane is running, even if other lanes are stalled)
 * @param liveEquivalentCrafts    sum of {@code progress * activeBatch} across all determinate
 *                                active lanes, representing fractional in-flight completion
 * @param throughputPerTick       total parallel throughput across all running lanes in crafts per
 *                                tick, or {@code -1.0F} when unknown
 * @param activeLanes             total active/matching lanes across all participating machines
 * @param runningLanes            number of lanes currently {@link EcoDispatchState#RUNNING}
 * @param stalledLanes            number of lanes currently {@link EcoDispatchState#STALLED}
 * @param waitingOutputLanes      number of lanes currently {@link EcoDispatchState#WAITING_OUTPUT}
 * @param totalLaneCapacity       total lane capacity across participating machines/targets
 *                                ({@code 0} when unknown)
 * @param activeBatchCrafts       total craft executions advancing simultaneously across active lanes
 * @param estimatedRemainingTicks estimated remaining ticks for this pattern's remaining work, or
 *                                {@code -1} when unknown
 * @param detail                  optional summary diagnostic/status detail
 * @param lanes                   collapsed lane/machine breakdown for tooltip display (capped)
 */
public record EcoDispatchSummary(
    EcoDispatchState state,
    float liveEquivalentCrafts,
    float throughputPerTick,
    int activeLanes,
    int runningLanes,
    int stalledLanes,
    int waitingOutputLanes,
    int totalLaneCapacity,
    long activeBatchCrafts,
    int estimatedRemainingTicks,
    @Nullable Component detail,
    List<EcoProgressLane> lanes
) {
    public EcoDispatchSummary {
        state = state != null ? state : EcoDispatchState.UNKNOWN;
        liveEquivalentCrafts = Float.isFinite(liveEquivalentCrafts) && liveEquivalentCrafts > 0.0F
            ? liveEquivalentCrafts
            : 0.0F;
        throughputPerTick = Float.isFinite(throughputPerTick) && throughputPerTick > 0.0F
            ? throughputPerTick
            : -1.0F;
        activeLanes = Math.max(0, activeLanes);
        runningLanes = Math.max(0, runningLanes);
        stalledLanes = Math.max(0, stalledLanes);
        waitingOutputLanes = Math.max(0, waitingOutputLanes);
        totalLaneCapacity = Math.max(0, totalLaneCapacity);
        activeBatchCrafts = Math.max(0L, activeBatchCrafts);
        estimatedRemainingTicks = estimatedRemainingTicks < 0 ? -1 : estimatedRemainingTicks;
        lanes = List.copyOf(lanes);
    }

    public int issueLanes() {
        return stalledLanes + waitingOutputLanes;
    }

    public boolean hasPartialIssue() {
        return state == EcoDispatchState.RUNNING && issueLanes() > 0;
    }

    public boolean hasThroughput() {
        return throughputPerTick > 0.0F;
    }

    public static EcoDispatchSummary indeterminate(@Nullable Component detail) {
        return new EcoDispatchSummary(
            EcoDispatchState.UNKNOWN,
            0.0F,
            -1.0F,
            0,
            0,
            0,
            0,
            0,
            0L,
            -1,
            detail,
            List.of()
        );
    }
}
