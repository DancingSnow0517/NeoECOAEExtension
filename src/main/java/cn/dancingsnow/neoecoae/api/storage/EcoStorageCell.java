package cn.dancingsnow.neoecoae.api.storage;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.StorageCell;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runtime view of an ECO storage matrix mounted in an ECO Drive.
 */
public interface EcoStorageCell extends StorageCell {
    EcoTierSpec tier();

    EcoCellType cellType();

    long usedBytes();

    long totalBytes();

    long usedTypes();

    long totalTypes();

    int priority();

    boolean isInfinite();

    /**
     * Exact byte consumption (arbitrary precision for unbounded-capacity cells such as Digital Singularity).
     */
    default ExactAmount exactUsedBytes() {
        return ExactAmount.of(Math.max(0L, usedBytes()));
    }

    /**
     * Whether this real stored-inventory cell has unbounded byte capacity (distinct from
     * {@link #isInfinite()}, which denotes an infinite resource source).
     */
    default boolean isUnboundedCapacity() {
        return false;
    }

    /**
     * Exact stored amount for {@code key}, returning {@link ExactAmount#ZERO} when absent.
     */
    default ExactAmount exactAmount(AEKey key) {
        KeyCounter stacks = new KeyCounter();
        getAvailableStacks(stacks);
        return ExactAmount.of(Math.max(0L, stacks.get(key)));
    }

    /**
     * Exact stored entries with arbitrary-precision quantities.
     */
    default Map<AEKey, ExactAmount> exactEntries() {
        KeyCounter stacks = new KeyCounter();
        getAvailableStacks(stacks);
        if (stacks.isEmpty()) {
            return Map.of();
        }
        Map<AEKey, ExactAmount> entries = new LinkedHashMap<>();
        for (var entry : stacks) {
            if (entry.getLongValue() > 0L) {
                entries.put(entry.getKey(), ExactAmount.of(entry.getLongValue()));
            }
        }
        return Map.copyOf(entries);
    }

    /**
     * Ordered whitelist partition keys configured via the Cell Workbench (empty when unpartitioned
     * or when an Inverter Card turns the partition into a blacklist).
     */
    default List<AEKey> partitionedKeys() {
        return List.of();
    }

    /**
     * Whether this cell can satisfy the L9 Infinite Storage Domain's 12-empty-L9-matrix requirement.
     * Unbounded/creative cells always return {@code false}.
     */
    default boolean isInfiniteStorageEligible() {
        return !isInfinite() && !isUnboundedCapacity() && usedBytes() == 0L && usedTypes() == 0L;
    }
}
