package cn.dancingsnow.neoecoae.grid.storage.cell;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import java.util.function.Consumer;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.KeyCounterSnapshotAccess;
import cn.dancingsnow.neoecoae.grid.storage.persistence.StorageAmounts;
import cn.dancingsnow.neoecoae.grid.storage.listing.SaturatingStackAccumulator;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingDelta;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;

/** A private listing owned by one ECO inventory, never by AE2's network or another mod's inventory. */
public final class ECOStorageListingCache {
    private KeyCounter cached;
    private long version = StorageListingVersion.UNKNOWN;
    private Object identity;
    private boolean inUse;
    private boolean removed;
    private StorageAmounts sparseSource;
    private long sparseStructure;

    /** Callers receive native AE2 copies; mutating a terminal's counter cannot change this cache. */
    public synchronized void append(StorageListingVersion source, KeyCounter output, Consumer<KeyCounter> listing) {
        StorageAmounts amounts = source.getClass() == ECOStorageCell.class ? ((ECOStorageCell) source).storageData().amounts() : null;
        // Copying one AE2 variant map per distinct item is slower than the flat authoritative walk.
        // A quantity-only change cannot change that shape. Nonempty outputs already require a merge.
        if (amounts != null && (amounts == sparseSource && amounts.structureRevision() == sparseStructure
                || !output.isEmpty())) {
            listing.accept(output);
            return;
        }
        long current = source.neoecoae$listingVersion();
        if (inUse || current == StorageListingVersion.UNKNOWN) {
            if (!inUse) invalidate();
            listing.accept(output);
            return;
        }
        inUse = true;
        try {
            Object currentIdentity = source.neoecoae$listingIdentity();
            if (currentIdentity != identity) invalidate();
            if (cached == null || version != current) {
                if (cached == null || !(source instanceof StorageListingDelta delta) || !update(delta, current)) {
                    if (amounts != null) {
                        listing.accept(output);
                        if (!preferGrouped(output, amounts)) {
                            invalidate();
                            sparseSource = amounts;
                            sparseStructure = amounts.structureRevision();
                        } else {
                            cached = new KeyCounter();
                            cached.addAll(output);
                            identity = currentIdentity;
                            version = current;
                            sparseSource = null;
                        }
                        return;
                    }
                    cached = new KeyCounter();
                    listing.accept(cached);
                    cached.removeZeros();
                }
                version = current;
            }
            identity = currentIdentity;
            // addAll clones AE2's own variant groups when output is empty, keeping our cache private.
            if (amounts != null && !preferGrouped(cached, amounts)) {
                invalidate();
                sparseSource = amounts;
                sparseStructure = amounts.structureRevision();
                listing.accept(output);
            } else if (output.isEmpty()) output.addAll(cached);
            else SaturatingStackAccumulator.addAll(output, cached);
        } catch (RuntimeException | Error failure) {
            invalidate();
            throw failure;
        } finally {
            inUse = false;
        }
    }

    private static boolean preferGrouped(KeyCounter listed, StorageAmounts amounts) {
        return amounts.size() > 1 && (Object) listed instanceof KeyCounterSnapshotAccess groups
                && 2L * groups.neoecoae$primaryMaps().size() <= amounts.size();
    }

    private boolean update(StorageListingDelta source, long current) {
        removed = false;
        if (!source.neoecoae$visitListingChanges(version, current, this::change)) return false;
        if (removed) cached.removeEmptySubmaps();
        return true;
    }

    private void change(AEKey key, long amount) {
        if (amount <= 0) { cached.remove(key); removed = true; }
        else cached.set(key, amount);
    }

    private void invalidate() {
        version = StorageListingVersion.UNKNOWN;
        identity = null;
        cached = null;
        sparseSource = null;
    }
}
