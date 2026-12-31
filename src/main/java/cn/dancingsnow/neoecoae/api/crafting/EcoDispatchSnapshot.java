package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Pattern-grouped read-only view of an active crafting dispatch on an ECO CPU, combining
 * CPU-side three-segment plan accounting ({@code completed + inFlight + pending == planned})
 * with aggregated live execution progress across all machines and lanes executing the pattern.
 *
 * @param patternDef         encoded pattern definition key, if available
 * @param primaryOutput      primary output key of the pattern
 * @param unitOutputAmount   output amount produced per single execution of the pattern
 * @param plannedCrafts      total planned executions of this pattern in the current job
 * @param completedCrafts    executions already completed and returned
 * @param inFlightCrafts     executions currently dispatched / in flight
 * @param pendingCrafts      executions still scheduled and not yet dispatched
 * @param inFlightAmount     remaining in-flight output amount for {@code primaryOutput}
 * @param elapsedTicks       ticks elapsed since this pattern was first dispatched
 * @param machineCount       number of active machines/providers currently executing this pattern
 * @param machineSummaryName display summary of the executing machine(s)
 * @param primaryMachinePos  representative machine position (preferring stalled/issue machine)
 * @param primaryMachineIcon representative machine item icon, if available
 * @param summary            aggregated live execution metrics and lane/machine breakdown
 */
public record EcoDispatchSnapshot(
    @Nullable AEItemKey patternDef,
    AEKey primaryOutput,
    long unitOutputAmount,
    long plannedCrafts,
    long completedCrafts,
    long inFlightCrafts,
    long pendingCrafts,
    long inFlightAmount,
    long elapsedTicks,
    int machineCount,
    Component machineSummaryName,
    @Nullable GlobalPos primaryMachinePos,
    @Nullable AEItemKey primaryMachineIcon,
    EcoDispatchSummary summary
) {
    public EcoDispatchSnapshot {
        unitOutputAmount = Math.max(1L, unitOutputAmount);
        completedCrafts = Math.max(0L, completedCrafts);
        inFlightCrafts = Math.max(0L, inFlightCrafts);
        pendingCrafts = Math.max(0L, pendingCrafts);
        plannedCrafts = Math.max(plannedCrafts, completedCrafts + inFlightCrafts + pendingCrafts);
        inFlightAmount = Math.max(0L, inFlightAmount);
        elapsedTicks = Math.max(0L, elapsedTicks);
        machineCount = Math.max(0, machineCount);
    }

    /**
     * Completed executions plus fractional live progress currently advancing inside active lanes.
     */
    public double effectiveCompletedCrafts() {
        double live = Math.min((double) inFlightCrafts, summary.liveEquivalentCrafts());
        return Math.min((double) plannedCrafts, completedCrafts + Math.max(0.0D, live));
    }

    /**
     * Normalized ratio of completed (including live fractional progress) over {@code plannedCrafts}.
     */
    public float completedRatio() {
        if (plannedCrafts <= 0L) {
            return -1.0F;
        }
        return (float) Math.clamp(effectiveCompletedCrafts() / (double) plannedCrafts, 0.0D, 1.0D);
    }

    /**
     * Normalized ratio of total dispatched ({@code completed + inFlight}) over {@code plannedCrafts}.
     */
    public float dispatchedRatio() {
        if (plannedCrafts <= 0L) {
            return 0.0F;
        }
        return (float) Math.clamp((completedCrafts + inFlightCrafts) / (double) plannedCrafts, 0.0D, 1.0D);
    }
}
