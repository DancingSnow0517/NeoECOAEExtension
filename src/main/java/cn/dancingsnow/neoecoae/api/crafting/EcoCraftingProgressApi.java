package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEKey;
import java.util.List;

/**
 * Public read-only entry point for querying pattern-grouped live crafting progress on an active
 * {@link ICraftingCPU}.
 */
public final class EcoCraftingProgressApi {
    /**
     * Implemented internally by ECO virtual CPUs to expose live pattern-grouped dispatch snapshots.
     */
    public interface DispatchSnapshotSource {
        List<EcoDispatchSnapshot> queryActiveDispatches();
    }

    private EcoCraftingProgressApi() {
    }

    /**
     * Returns all active pattern-grouped dispatch snapshots for {@code cpu}, or an empty list if
     * {@code cpu} has no active tracked dispatches.
     */
    public static List<EcoDispatchSnapshot> getActiveDispatches(ICraftingCPU cpu) {
        if (cpu instanceof DispatchSnapshotSource source) {
            return source.queryActiveDispatches();
        }
        return List.of();
    }

    /**
     * Returns all active pattern-grouped dispatch snapshots whose primary output equals
     * {@code outputKey}.
     */
    public static List<EcoDispatchSnapshot> getDispatchesForKey(ICraftingCPU cpu, AEKey outputKey) {
        List<EcoDispatchSnapshot> all = getActiveDispatches(cpu);
        if (all.isEmpty()) {
            return List.of();
        }
        return all.stream()
            .filter(snapshot -> outputKey.equals(snapshot.primaryOutput()))
            .toList();
    }
}
