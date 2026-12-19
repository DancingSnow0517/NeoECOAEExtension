package cn.dancingsnow.neoecoae.grid.storage.listing;

import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCallbacks;

/**
 * Optional change marker for a mounted inventory. Equal versions guarantee an identical
 * {@code getAvailableStacks} result, so AE2's network cache may reuse the previous listing.
 */
public interface StorageListingVersion {
    /** The listing may have changed; the inventory must be listed again. */
    long UNKNOWN = Long.MIN_VALUE;

    static long current(MEStorage storage) {
        return storage instanceof StorageListingVersion versioned
                ? versioned.neoecoae$listingVersion()
                : ECOAe2LtCallbacks.listingRevision(storage);
    }

    long neoecoae$listingVersion();

    /** A changed view identity is a full-list barrier, even if the underlying content version is unchanged. */
    default Object neoecoae$listingIdentity() { return this; }
}
