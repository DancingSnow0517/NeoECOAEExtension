package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.crafting.IPatternDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Capability / interface implemented by BlockEntities (or AE2 crafting providers) that can report
 * live per-lane execution progress for patterns currently queued or running inside them.
 *
 * <p>Because BlockEntities naturally hold their own live progress, energy, coolant, and slot state,
 * implementations require zero dispatch-ID bookkeeping or extra NBT persistence. Pattern-level
 * grouping, three-segment accounting, ETA calculation, and lane collapsing are handled uniformly
 * on the CPU side.</p>
 *
 * @see EcoCraftingCapabilities#CRAFTING_PROGRESS
 */
public interface IEcoCraftingProgressProvider {
    /**
     * Queries the current live per-lane execution progress of {@code pattern} on this machine or
     * subsystem, or returns {@code null} when this machine is not currently executing or queuing
     * {@code pattern}.
     */
    @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern);

    /**
     * Total execution lane capacity of this machine (even when currently idle on a queried pattern),
     * used when aggregating multiple adjacent machines behind one Pattern Provider.
     */
    default int laneCapacity() {
        return 1;
    }

    /**
     * Optional display name for this machine or multiblock subsystem. When {@code null}, callers
     * fall back to the BlockEntity's block name or pattern container group name.
     */
    default @Nullable Component craftingMachineName() {
        return null;
    }

    /**
     * Optional icon item representing this machine or multiblock subsystem. When {@code null},
     * callers fall back to the executing BlockEntity's block item.
     */
    default @Nullable ItemStack craftingMachineIcon() {
        return null;
    }

    /**
     * Optional canonical key used to identify the same logical machine or shared multiblock /
     * frequency network (for example, multiple ECO Pattern Buses sharing one ECO Crafting
     * Controller or Logical Network). When {@code null}, the BlockEntity's {@code GlobalPos} or
     * provider instance identity is used.
     */
    default @Nullable Object craftingMachineKey() {
        return null;
    }
}
