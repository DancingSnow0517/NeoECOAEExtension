package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.stacks.AEKey;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Combined read-only view of a merged {@code (pattern, machine)} crafting dispatch, merging
 * CPU-side dispatch accounting with live BlockEntity execution progress.
 *
 * @param primaryOutput    primary output key of the dispatched pattern
 * @param unitOutputAmount output amount produced per single execution of the pattern
 * @param dispatchedCrafts total craft executions pushed by this CPU to this machine for this pattern
 * @param inFlightAmount   remaining in-flight output amount awaited by this CPU for {@code primaryOutput}
 * @param elapsedTicks     ticks elapsed since the first dispatch of this merged entry
 * @param machineName      display name of the executing machine or subsystem
 * @param machinePos       world position of the executing machine BlockEntity, if known
 * @param progress         live execution progress reported by the machine (or indeterminate fallback)
 */
public record EcoDispatchSnapshot(
    AEKey primaryOutput,
    long unitOutputAmount,
    long dispatchedCrafts,
    long inFlightAmount,
    long elapsedTicks,
    Component machineName,
    @Nullable GlobalPos machinePos,
    EcoDispatchProgress progress
) {
}
