package cn.dancingsnow.neoecoae.util;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import java.util.function.LongSupplier;

/**
 * Thread-scoped extraction filter that skips unbounded/creative source inventories whose stored
 * amount does not decrease after extraction, preventing infinite loops when importing into an ECO
 * Storage Subsystem while allowing finite disks sharing the same key to drain normally.
 */
public final class EcoCreativeExtractionFilter {
    private static final ThreadLocal<State> ACTIVE = new ThreadLocal<>();

    private EcoCreativeExtractionFilter() {
    }

    public static boolean isActive() {
        return ACTIVE.get() != null;
    }

    public static long extract(MEStorage storage, AEKey key, long amount, IActionSource source) {
        State previous = ACTIVE.get();
        ACTIVE.set(new State());
        try {
            return extractSource(
                storage,
                key,
                Actionable.MODULATE,
                () -> storage.extract(key, amount, Actionable.MODULATE, source)
            );
        } finally {
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
        }
    }

    /**
     * Invoked around each physical mount's {@link MEStorage#extract} inside {@code NetworkStorage}
     * (and directly for standalone test storages) while filtered input is active.
     */
    public static long extractSource(MEStorage storage, AEKey key, Actionable mode, LongSupplier extraction) {
        State state = ACTIVE.get();
        if (state == null || mode != Actionable.MODULATE) {
            return extraction.getAsLong();
        }
        boolean knownInfinite = storage instanceof EcoStorageCell cell && cell.isInfinite();
        if (knownInfinite) {
            state.checkedSources++;
            return 0L;
        }
        long checkedBefore = state.checkedSources;
        ExactAmount before = storedAmount(storage, key);
        long extracted = extraction.getAsLong();
        // Nested NetworkStorage mounts already filtered their own physical sources; do not reclassify aggregate.
        if (state.checkedSources != checkedBefore) {
            return extracted;
        }
        state.checkedSources++;
        if (extracted > 0L && !before.isZero() && before.equals(storedAmount(storage, key))) {
            return 0L;
        }
        return extracted;
    }

    private static ExactAmount storedAmount(MEStorage storage, AEKey key) {
        if (storage instanceof EcoStorageCell cell) {
            return cell.exactAmount(key);
        }
        KeyCounter stacks = new KeyCounter();
        storage.getAvailableStacks(stacks);
        return ExactAmount.of(Math.max(0L, stacks.get(key)));
    }

    private static final class State {
        long checkedSources;
    }
}
