package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.crafting.IPatternDetails;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Capability / interface implemented by BlockEntities (or AE2 crafting providers) that can report
 * live execution progress for patterns currently queued or running inside them.
 *
 * <p>Because BlockEntities naturally hold their own live progress, coolant, energy, and output
 * buffer state, implementations require zero extra dispatch-ID bookkeeping or NBT persistence.
 * Dispatches of the same {@code (pattern, machine)} are merged automatically on the CPU side.</p>
 *
 * @see EcoCraftingCapabilities#CRAFTING_PROGRESS
 */
public interface IEcoCraftingProgressProvider {
    /**
     * Queries the current live execution progress of {@code pattern} on this machine or subsystem,
     * or returns {@code null} when this machine is not currently executing or queuing {@code pattern}.
     */
    @Nullable EcoDispatchProgress queryPatternProgress(IPatternDetails pattern);

    /**
     * Optional display name for this machine or multiblock subsystem. When {@code null}, callers
     * fall back to the BlockEntity's block name or pattern container group name.
     */
    default @Nullable Component craftingMachineName() {
        return null;
    }

    /**
     * Optional canonical key used to merge dispatches targeting the same logical machine or shared
     * multiblock/frequency network (for example, multiple ECO Pattern Buses sharing one ECO Crafting
     * Controller or Logical Network). When {@code null}, the BlockEntity's {@code GlobalPos} or
     * provider instance identity is used.
     */
    default @Nullable Object craftingMachineKey() {
        return null;
    }
}
