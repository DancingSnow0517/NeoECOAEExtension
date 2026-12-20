package cn.dancingsnow.neoecoae.grid.storage.cell;

import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.KeyCounterSnapshotAccess;
import cn.dancingsnow.neoecoae.grid.storage.listing.SaturatingStackAccumulator;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingDelta;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import java.util.function.Consumer;

/** A private listing owned by one ECO inventory, never by AE2's network or another mod's inventory. */
public final class ECOStorageListingCache {
    private final KeyCounter cached = new KeyCounter();
    private long version = StorageListingVersion.UNKNOWN;
    private Object identity;
    private boolean inUse;
    private boolean removed;

    // A hint, not a content cache. An out-of-date hint still takes a correct native listing.
    private boolean direct = true;
    private long classifiedRevision = -1;

    boolean directOrUnclassified(long keySetRevision) {
        return direct || classifiedRevision != keySetRevision;
    }

    /** For the exact ordinary cell and an empty destination only. Dense steady-state calls use append unchanged. */
    synchronized void appendOrdinary(ECOStorageCell cell, long keySetRevision, KeyCounter out, Consumer<KeyCounter> listing) {
        if (direct) listing.accept(out);
        else append(cell, out, listing);
        if (classifiedRevision != keySetRevision) {
            // Empty caller counters can retain groups from an unrelated previous inventory.
            out.removeEmptySubmaps();
            int keys = cell.getCellItems().size();
            direct = (Object) out instanceof KeyCounterSnapshotAccess groups
                    && (keys == 0 || 2L * groups.neoecoae$primaryMaps().size() > keys);
            classifiedRevision = keySetRevision;
            if (direct) invalidate();
        }
    }

    /** Callers receive native AE2 copies; mutating a terminal's counter cannot change this cache. */
    public synchronized void append(StorageListingVersion source, KeyCounter output, Consumer<KeyCounter> listing) {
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
            if (version != current) {
                if (version == StorageListingVersion.UNKNOWN || !(source instanceof StorageListingDelta delta)
                        || !update(delta, current)) {
                    cached.clear();
                    cached.removeEmptySubmaps();
                    listing.accept(cached);
                    cached.removeZeros();
                }
                version = current;
            }
            identity = currentIdentity;
            // addAll clones AE2's own variant groups when output is empty, keeping our cache private.
            if (output.isEmpty()) output.addAll(cached);
            else SaturatingStackAccumulator.addAll(output, cached);
        } catch (RuntimeException | Error failure) {
            invalidate();
            throw failure;
        } finally {
            inUse = false;
        }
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
        cached.clear();
        cached.removeEmptySubmaps();
    }
}
