package cn.dancingsnow.neoecoae.api.crafting;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Atomic live execution snapshot of one independent progress lane (for example a single-slot
 * machine, one slot of a Mekanism factory, one ECO crafting worker thread, or one adjacent
 * machine attached to an AE2 Pattern Provider).
 *
 * <p>Supports all four execution quadrants cleanly:
 * single/multi-lane &times; single/multi-parallelism ({@code activeBatch} &ge; 1).</p>
 *
 * @param label            optional lane label (e.g. {@code #1}, direction, or machine label)
 * @param state            current execution state of this lane
 * @param progress         normalized progress in {@code [0.0, 1.0]} for the current wave, or
 *                         {@code -1.0F} when indeterminate (e.g. 1-tick throughput machines)
 * @param activeBatch      number of craft executions advancing simultaneously in this lane's
 *                         active progress bar ({@code >= 1})
 * @param parallelCapacity maximum craft executions this lane can process per cycle
 *                         ({@code >= activeBatch})
 * @param queuedCrafts     additional craft executions queued inside this lane behind the active
 *                         wave (excluding {@code activeBatch}), or {@code -1} when unknown
 * @param remainingTicks   estimated ticks remaining for the current wave, or {@code -1} when unknown
 * @param cycleTicks       ticks required for this lane to complete one full parallel cycle
 *                         ({@code > 0}), or {@code -1.0F} when unknown
 * @param detail           optional lane-specific status or diagnostic text
 */
public record EcoProgressLane(
    @Nullable Component label,
    EcoDispatchState state,
    float progress,
    long activeBatch,
    long parallelCapacity,
    long queuedCrafts,
    int remainingTicks,
    float cycleTicks,
    @Nullable Component detail
) {
    public EcoProgressLane {
        state = state != null ? state : EcoDispatchState.UNKNOWN;
        progress = Float.isFinite(progress) && progress >= 0.0F ? Math.clamp(progress, 0.0F, 1.0F) : -1.0F;
        activeBatch = Math.max(1L, activeBatch);
        parallelCapacity = Math.max(activeBatch, parallelCapacity);
        queuedCrafts = queuedCrafts < 0L ? -1L : queuedCrafts;
        remainingTicks = remainingTicks < 0 ? -1 : remainingTicks;
        cycleTicks = Float.isFinite(cycleTicks) && cycleTicks > 0.0F ? cycleTicks : -1.0F;
    }

    public boolean hasDeterminateProgress() {
        return progress >= 0.0F;
    }

    public boolean hasQueuedCrafts() {
        return queuedCrafts >= 0L;
    }

    public boolean hasCycleTicks() {
        return cycleTicks > 0.0F;
    }

    /**
     * Effective parallel throughput of this lane in crafts per tick, or {@code -1.0F} when unknown.
     */
    public float throughputPerTick() {
        return cycleTicks > 0.0F ? (float) (parallelCapacity / (double) cycleTicks) : -1.0F;
    }

    public EcoProgressLane withLabel(@Nullable Component newLabel) {
        return new EcoProgressLane(
            newLabel,
            state,
            progress,
            activeBatch,
            parallelCapacity,
            queuedCrafts,
            remainingTicks,
            cycleTicks,
            detail
        );
    }

    public static EcoProgressLane running(
        @Nullable Component label,
        float progress,
        long activeBatch,
        long parallelCapacity,
        long queuedCrafts,
        int remainingTicks,
        float cycleTicks,
        @Nullable Component detail
    ) {
        return new EcoProgressLane(
            label,
            EcoDispatchState.RUNNING,
            progress,
            activeBatch,
            parallelCapacity,
            queuedCrafts,
            remainingTicks,
            cycleTicks,
            detail
        );
    }

    public static EcoProgressLane runningSingle(
        float progress,
        long queuedCrafts,
        int remainingTicks,
        float cycleTicks,
        @Nullable Component detail
    ) {
        return running(null, progress, 1L, 1L, queuedCrafts, remainingTicks, cycleTicks, detail);
    }

    public static EcoProgressLane queued(
        @Nullable Component label,
        long activeBatch,
        long queuedCrafts,
        @Nullable Component detail
    ) {
        return new EcoProgressLane(
            label,
            EcoDispatchState.QUEUED,
            0.0F,
            activeBatch,
            activeBatch,
            queuedCrafts,
            -1,
            -1.0F,
            detail
        );
    }

    public static EcoProgressLane waitingOutput(
        @Nullable Component label,
        long activeBatch,
        long queuedCrafts,
        @Nullable Component detail
    ) {
        return new EcoProgressLane(
            label,
            EcoDispatchState.WAITING_OUTPUT,
            1.0F,
            activeBatch,
            activeBatch,
            queuedCrafts,
            0,
            -1.0F,
            detail
        );
    }

    public static EcoProgressLane stalled(
        @Nullable Component label,
        float progress,
        long activeBatch,
        long queuedCrafts,
        @Nullable Component detail
    ) {
        return new EcoProgressLane(
            label,
            EcoDispatchState.STALLED,
            progress,
            activeBatch,
            activeBatch,
            queuedCrafts,
            -1,
            -1.0F,
            detail
        );
    }

    public static EcoProgressLane unknown(
        @Nullable Component label,
        long activeBatch,
        @Nullable Component detail
    ) {
        return new EcoProgressLane(
            label,
            EcoDispatchState.UNKNOWN,
            -1.0F,
            activeBatch,
            activeBatch,
            -1L,
            -1,
            -1.0F,
            detail
        );
    }
}
