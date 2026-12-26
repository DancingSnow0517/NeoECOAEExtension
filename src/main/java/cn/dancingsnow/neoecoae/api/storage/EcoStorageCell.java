package cn.dancingsnow.neoecoae.api.storage;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.StorageCell;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;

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
     * Exact stored amount for {@code key}, returning {@link ExactAmount#INFINITE} for unbounded sources.
     */
    default ExactAmount exactAmount(AEKey key) {
        KeyCounter stacks = new KeyCounter();
        getAvailableStacks(stacks);
        return ExactAmount.of(Math.max(0L, stacks.get(key)));
    }

    /**
     * Whether this cell can satisfy the L9 Infinite Storage Domain's 12-empty-L9-matrix requirement.
     * Unbounded/creative cells always return {@code false}.
     */
    default boolean isInfiniteStorageEligible() {
        return !isInfinite() && usedBytes() == 0L && usedTypes() == 0L;
    }
}
