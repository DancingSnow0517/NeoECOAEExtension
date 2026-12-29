package cn.dancingsnow.neoecoae.api.crafting;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Live execution progress reported by a BlockEntity or crafting provider for a specific pattern.
 *
 * @param state          current execution state
 * @param progress       normalized progress in {@code [0.0, 1.0]}, or {@code < 0} when indeterminate
 * @param activeLanes    number of active parallel worker lanes/slots processing this pattern ({@code >= 0})
 * @param remainingTicks estimated remaining ticks for the active wave, or {@code < 0} when unknown
 * @param statusDetail   optional human-readable detail (e.g. missing coolant, output blocked, overclock)
 */
public record EcoDispatchProgress(
    EcoDispatchState state,
    float progress,
    int activeLanes,
    int remainingTicks,
    @Nullable Component statusDetail
) {
    public EcoDispatchProgress {
        progress = Float.isFinite(progress) && progress >= 0.0F ? Math.clamp(progress, 0.0F, 1.0F) : -1.0F;
        activeLanes = Math.max(0, activeLanes);
        remainingTicks = remainingTicks < 0 ? -1 : remainingTicks;
    }

    public boolean hasDeterminateProgress() {
        return progress >= 0.0F;
    }

    public static EcoDispatchProgress running(
        float progress,
        int activeLanes,
        int remainingTicks,
        @Nullable Component statusDetail
    ) {
        return new EcoDispatchProgress(EcoDispatchState.RUNNING, progress, activeLanes, remainingTicks, statusDetail);
    }

    public static EcoDispatchProgress queued(int activeLanes, @Nullable Component statusDetail) {
        return new EcoDispatchProgress(EcoDispatchState.QUEUED, 0.0F, activeLanes, -1, statusDetail);
    }

    public static EcoDispatchProgress waitingOutput(int activeLanes, @Nullable Component statusDetail) {
        return new EcoDispatchProgress(EcoDispatchState.WAITING_OUTPUT, 1.0F, activeLanes, 0, statusDetail);
    }

    public static EcoDispatchProgress stalled(
        float progress,
        int activeLanes,
        @Nullable Component statusDetail
    ) {
        return new EcoDispatchProgress(EcoDispatchState.STALLED, progress, activeLanes, -1, statusDetail);
    }

    public static EcoDispatchProgress indeterminate(@Nullable Component statusDetail) {
        return new EcoDispatchProgress(EcoDispatchState.UNKNOWN, -1.0F, 0, -1, statusDetail);
    }
}
