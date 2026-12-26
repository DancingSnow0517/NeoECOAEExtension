package cn.dancingsnow.neoecoae.util;

import appeng.api.storage.MEStorage;
import java.util.function.LongSupplier;

/**
 * Thread-scoped guard excluding AE2 ME Storage Bus inventories solely during an active ECO
 * Storage Interface transfer pass (including nested subnetworks).
 */
public final class StorageBusTransferFilter {
    private static final ThreadLocal<Boolean> ACTIVE = new ThreadLocal<>();

    private StorageBusTransferFilter() {
    }

    /** Marker implemented via Mixin on AE2's {@code StorageBusPart$StorageBusInventory}. */
    public interface StorageBusInventory {
    }

    public static boolean isActive() {
        return Boolean.TRUE.equals(ACTIVE.get());
    }

    public static boolean excludes(MEStorage storage) {
        return storage instanceof StorageBusInventory && isActive();
    }

    public static long runScoped(boolean excludeStorageBuses, LongSupplier action) {
        Boolean previous = ACTIVE.get();
        if (excludeStorageBuses) {
            ACTIVE.set(Boolean.TRUE);
        }
        try {
            return action.getAsLong();
        } finally {
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
        }
    }
}
