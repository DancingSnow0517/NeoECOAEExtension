package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEKey;
import java.util.List;

/**
 * Public read-only entry point for querying merged per-dispatch crafting progress on an active
 * {@link ICraftingCPU}.
 */
public final class EcoCraftingProgressApi {
    /**
     * Implemented internally by ECO virtual CPUs to expose live dispatch snapshots.
     */
    public interface DispatchSnapshotSource {
        List<EcoDispatchSnapshot> queryActiveDispatches();
    }

    private EcoCraftingProgressApi() {
    }

    /**
     * Returns all active merged {@code (pattern, machine)} dispatch snapshots for {@code cpu}, or
     * an empty list if {@code cpu} has no active tracked dispatches.
     */
    public static List<EcoDispatchSnapshot> getActiveDispatches(ICraftingCPU cpu) {
        if (cpu instanceof DispatchSnapshotSource source) {
            return source.queryActiveDispatches();
        }
        return List.of();
    }

    /**
     * Returns all active merged dispatch snapshots whose primary output equals {@code outputKey}.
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
