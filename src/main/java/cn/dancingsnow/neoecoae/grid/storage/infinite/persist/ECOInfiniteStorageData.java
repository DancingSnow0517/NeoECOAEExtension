package cn.dancingsnow.neoecoae.grid.storage.infinite.persist;

import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.platform.nbt.NEAtomicNbtFile;

import java.io.File;
import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.LoggerFactory;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageEngine;
import cn.dancingsnow.neoecoae.grid.storage.infinite.HugeAmount;

/**
 * World-owned inventory and transfer receipts, saved together in one atomic snapshot by the vanilla
 * {@link net.minecraft.world.level.storage.DimensionDataStorage} cycle (autosave, {@code /save-all}, shutdown).
 */
public final class ECOInfiniteStorageData extends cn.dancingsnow.neoecoae.grid.storage.persistence.StorageSavedData {
    public static final int CURRENT_VERSION = 5;

    public enum DomainStatus {HEALTHY, DEGRADED, RECOVERY_READ_ONLY, UNAVAILABLE}

    interface KeyCodec {
        CompoundTag encode(AEKey key);

        AEKey decode(CompoundTag tag);
    }

    private record Restore(UUID transaction, Set<UUID> targets, String failure,
                           Map<UUID, ECOInfiniteStorageEngine.RestoreTargetAmounts> plan) {
    }

    final InfiniteStorageAmounts amounts = new InfiniteStorageAmounts();
    private final List<CompoundTag> rawEntries = new ArrayList<>();
    private final List<CompoundTag> missingEntries = new ArrayList<>();
    private final Set<UUID> migrationReceipts = new HashSet<>();
    private final Map<AEKey, Restore> restores = new HashMap<>();
    private CompoundTag unresolvedMetadata = new CompoundTag();
    private boolean unreadable;
    private boolean incompleteLegacy;
    private boolean mountedStorageAvailable = true;
    private String failure;
    // A failed snapshot stays dirty and is retried by the next vanilla save.
    private long revision;
    // Visibility changes that are not quantity changes; see listingVersion().
    private long listingChanges;
    // listingVersion() at the latest structural change; incremental readers must have listed at or after it.
    private long listingBarrier;
    // Last sequence of the retired write-ahead journal already folded into this snapshot.
    private long journalSequence;
    private KeyCodec codec;
    private UUID domainIdentity;
    private UUID ownerToken;
    private final Set<UUID> legacyMigrationSources = new HashSet<>();
    boolean initializing;
    final Set<UUID> outstandingEscrows = new HashSet<>();
    private final Set<UUID> settledLegacySources = new HashSet<>();
    private final Set<UUID> settledLegacyMembers = new HashSet<>();
    private boolean legacyRosterMalformed;
    private CompoundTag legacy2042 = new CompoundTag();
    private ListTag legacy2042Receipts = new ListTag();
    private final Map<UUID, CompoundTag> legacy2042ReceiptIndex = new HashMap<>();
    private boolean legacy2042RestoreBlocked;
    private final Map<AEKey, CompoundTag> encodedKeys = new HashMap<>();

    public static ECOInfiniteStorageData createNew() {
        return new ECOInfiniteStorageData();
    }

    /**
     * Vanilla load path. The deserializer runs only when {@code dataFile} was read successfully; if vanilla failed to
     * read an existing file, the constructor fallback leaves the domain unreadable so that file is never overwritten.
     */
    public record LoadFactory(java.util.function.Supplier<ECOInfiniteStorageData> constructor,
                              java.util.function.Function<CompoundTag, ECOInfiniteStorageData> deserializer) {}

    public static LoadFactory factory(Path dataFile,
                                                                    java.util.function.Supplier<ECOInfiniteStorageData> fresh) {
        return new LoadFactory(() -> {
            if (Files.exists(dataFile) || Files.exists(dataFile.resolveSibling(dataFile.getFileName() + ".bak"))) {
                ECOInfiniteStorageData data = createNew();
                data.markUnreadable("Cannot read authoritative domain snapshot " + dataFile.getFileName()
                        + "; original file retained");
                return data;
            }
            return fresh.get();
        }, tag -> {
            ECOInfiniteStorageData data = load(tag);
            if (data.canSaveSnapshot()) {
                try {
                    // Upgrade worlds written by the old write-ahead journal; the next save folds it in.
                    replayJournal(data, dataFile);
                } catch (IOException | RuntimeException e) {
                    data = createNew();
                    data.markUnreadable("Cannot replay legacy domain journal; original files retained: " + e);
                }
            }
            return data;
        });
    }

    public static ECOInfiniteStorageData load(CompoundTag tag) {
        return load(tag, null);
    }

    static ECOInfiniteStorageData load(CompoundTag tag, KeyCodec codec) {
        ECOInfiniteStorageData data = createNew();
        data.codec = codec;
        data.loadPersistence(tag);
        data.initializing = tag.getBoolean("initializing");
        if (tag.contains("ownerToken")) {
            if (!tag.hasUUID("ownerToken")) { data.markUnreadable("Invalid infinite domain owner token"); return data; }
            data.ownerToken = tag.getUUID("ownerToken");
        }
        try {
            readLegacyIds(tag, "legacyMigrationSources", data.legacyMigrationSources);
            readLegacyIds(tag, "outstandingEscrows", data.outstandingEscrows);
            readLegacyIds(tag, "settledLegacySources", data.settledLegacySources);
            readLegacyIds(tag, "settledLegacyMembers", data.settledLegacyMembers);
            data.legacyRosterMalformed = tag.getBoolean("legacyRosterMalformed");
        } catch (RuntimeException invalid) { data.legacyRosterMalformed = true; }
        data.legacy2042RestoreBlocked = tag.getBoolean("legacy2042RestoreBlocked");
        data.legacy2042 = tag.getCompound(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.ORIGIN).copy();
        if (tag.contains(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.RECEIPTS)) {
            try {
                data.legacy2042Receipts = cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage
                    .compounds(tag, cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.RECEIPTS).copy();
                for (Tag raw : data.legacy2042Receipts) {
                    CompoundTag receipt = (CompoundTag) raw;
                    if (!receipt.hasUUID("id") || data.legacy2042ReceiptIndex.putIfAbsent(receipt.getUUID("id"), receipt) != null
                        || receipt.contains("contents_sha256") && (!receipt.contains("contents_sha256", Tag.TAG_STRING)
                            || !receipt.getString("contents_sha256").matches("[0-9a-f]{64}")))
                        throw new IllegalArgumentException("Invalid 20.4.2 receipt proof");
                }
            } catch (RuntimeException invalid) { data.markUnreadable("Invalid 20.4.2 receipt metadata"); return data; }
        }
        if (tag.contains("domainIdentity")) {
            if (!tag.hasUUID("domainIdentity")) { data.markUnreadable("Invalid domain identity"); return data; }
            data.domainIdentity = tag.getUUID("domainIdentity");
        }
        int version = tag.getInt("version");
        if (version < 1 || version > CURRENT_VERSION || tag.getBoolean("journal")) {
            data.markUnreadable("Unsupported or unresolved infinite storage format: " + version);
            return data;
        }
        if (!validList(tag, "entries", Tag.TAG_COMPOUND)) {
            data.markUnreadable("Missing or invalid inventory entries");
            return data;
        }
        data.unresolvedMetadata = tag.getCompound("unresolvedMetadata").copy();
        data.journalSequence = tag.getLong("journalSequence");
        var seen = new HashSet<CompoundTag>();
        for (Tag raw : tag.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            try {
                CompoundTag amountTag = entry.getCompound("amount");
                if (amountTag.size() != 1 || !amountTag.contains("big", Tag.TAG_STRING)
                        && !amountTag.contains("long", Tag.TAG_LONG))
                    throw new IllegalArgumentException("Invalid amount");
                HugeAmount amount = HugeAmount.read(amountTag);
                CompoundTag encodedKey = entry.getCompound("key");
                if (encodedKey.isEmpty() || !seen.add(encodedKey)) throw new IllegalArgumentException("Missing or duplicate domain key");
                boolean missing = codec == null
                    && cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.missingRegistration(encodedKey);
                if (missing && entry.size() == 2 && !amount.isZero()) {
                    data.missingEntries.add(entry.copy());
                    continue;
                }
                if (missing) throw new IllegalArgumentException("Undecodable domain entry has transfer metadata or invalid amount");
                AEKey key = codec == null ? ECOKeyFactory.fromTagGeneric(encodedKey) : codec.decode(encodedKey);
                if (!cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.resolved(key))
                    throw new IllegalArgumentException("Unknown key");
                Restore restore = null;
                if (entry.contains("restore")) {
                    if (!entry.hasUUID("restore")) throw new IllegalArgumentException("Invalid restore transaction");
                    Set<UUID> targets = new HashSet<>();
                    if (entry.contains("restoreTargets")) {
                        if (!validList(entry, "restoreTargets", Tag.TAG_INT_ARRAY))
                            throw new IllegalArgumentException("Invalid restore targets");
                        for (Tag target : entry.getList("restoreTargets", Tag.TAG_INT_ARRAY))
                            targets.add(NbtUtils.loadUUID(target));
                    }
                    Map<UUID, ECOInfiniteStorageEngine.RestoreTargetAmounts> plan = new HashMap<>();
                    if (entry.contains("restorePlan")) {
                        if (!validList(entry, "restorePlan", Tag.TAG_COMPOUND))
                            throw new IllegalArgumentException("Invalid restore plan");
                        for (Tag value : entry.getList("restorePlan", Tag.TAG_COMPOUND)) {
                            CompoundTag target = (CompoundTag) value;
                            if (!target.hasUUID("target") || !validExactAmount(target, "before")
                                    || !validExactAmount(target, "after") || !validExactAmount(target, "transferred")) {
                                throw new IllegalArgumentException("Incomplete restore target");
                            }
                            if (plan.put(target.getUUID("target"), new ECOInfiniteStorageEngine.RestoreTargetAmounts(
                                    readExactAmount(target, "before"), readExactAmount(target, "after"), readExactAmount(target, "transferred"))) != null) {
                                throw new IllegalArgumentException("Duplicate restore target");
                            }
                        }
                    }
                    if (!validRestorePlan(amount, targets, plan))
                        throw new IllegalArgumentException("Incomplete restore allocation");
                    restore = new Restore(entry.getUUID("restore"), targets, entry.getString("restoreFailure"), plan);
                }
                if (amount.isZero() && restore != null) throw new IllegalArgumentException("Empty reserved entry");
                if (data.encodedKeys.putIfAbsent(key, encodedKey.copy()) != null)
                    throw new IllegalArgumentException("Duplicate decoded domain key");
                // Decode all metadata before changing the authoritative quantity.
                data.amounts.set(key, data.amounts.get(key).add(amount));
                if (restore != null) data.restores.put(key, restore);
            } catch (RuntimeException e) {
                data.rawEntries.add(entry.copy());
            }
        }
        if (tag.contains("migrations") && !validList(tag, "migrations", Tag.TAG_INT_ARRAY)) {
            data.unresolvedMetadata.put("migrations", tag.get("migrations").copy());
        } else {
            ListTag invalid = new ListTag();
            for (Tag receipt : tag.getList("migrations", Tag.TAG_INT_ARRAY)) {
                try {
                    data.migrationReceipts.add(NbtUtils.loadUUID(receipt));
                } catch (RuntimeException e) {
                    invalid.add(receipt.copy());
                }
            }
            if (!invalid.isEmpty()) data.unresolvedMetadata.put("migrations", invalid);
        }
        data.refreshMountedStorageAvailability();
        return data;
    }

    private static boolean validExactAmount(CompoundTag tag, String name) {
        if (tag.contains(name, Tag.TAG_LONG)) return true;
        CompoundTag amount = tag.getCompound(name);
        return amount.contains("long", Tag.TAG_LONG) || amount.contains("big", Tag.TAG_STRING);
    }
    private static BigInteger readExactAmount(CompoundTag tag, String name) {
        return tag.contains(name, Tag.TAG_LONG) ? BigInteger.valueOf(tag.getLong(name)) : HugeAmount.read(tag.getCompound(name)).toBigInteger();
    }
    private static void writeExactAmount(CompoundTag tag, String name, BigInteger amount) {
        if (amount.bitLength() < 64) tag.putLong(name, amount.longValueExact()); else tag.put(name, HugeAmount.of(amount).write());
    }

    private static boolean validList(CompoundTag tag, String name, int type) {
        return tag.get(name) instanceof ListTag list && (list.isEmpty() || list.getElementType() == type);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (unreadable || incompleteLegacy) throw new IllegalStateException("Refusing to save an incomplete domain");
        tag.putInt("version", CURRENT_VERSION);
        if (initializing) tag.putBoolean("initializing", true);
        writeLegacyIds(tag, "legacyMigrationSources", legacyMigrationSources);
        writeLegacyIds(tag, "outstandingEscrows", outstandingEscrows);
        writeLegacyIds(tag, "settledLegacySources", settledLegacySources);
        writeLegacyIds(tag, "settledLegacyMembers", settledLegacyMembers);
        if (legacyRosterMalformed) tag.putBoolean("legacyRosterMalformed", true);
        if (legacy2042RestoreBlocked) tag.putBoolean("legacy2042RestoreBlocked", true);
        if (!legacy2042.isEmpty()) {
            tag.put(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.ORIGIN, legacy2042.copy());
            tag.put(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.RECEIPTS, legacy2042Receipts.copy());
        }
        if (domainIdentity != null) tag.putUUID("domainIdentity", domainIdentity);
        if (ownerToken != null) tag.putUUID("ownerToken", ownerToken);
        encodedKeys.keySet().removeIf(key -> amounts.visible(key) == 0);
        ListTag entries = new ListTag();
        amounts.forEach((key, amount) -> {
            CompoundTag entry = new CompoundTag();
            long keyStarted = cn.dancingsnow.neoecoae.grid.storage.StoragePerformance.start();
            entry.put("key", encodedKeys.computeIfAbsent(key, k -> codec == null ? k.toTagGeneric() : codec.encode(k)).copy());
            cn.dancingsnow.neoecoae.grid.storage.StoragePerformance.end(
                cn.dancingsnow.neoecoae.grid.storage.StoragePerformance.Phase.KEY_ENCODING, keyStarted);
            entry.put("amount", amount.write());
            Restore restore = restores.get(key);
            if (restore != null) {
                entry.putUUID("restore", restore.transaction());
                ListTag targets = new ListTag();
                restore.targets().forEach(id -> targets.add(NbtUtils.createUUID(id)));
                entry.put("restoreTargets", targets);
                ListTag plan = new ListTag();
                restore.plan().forEach((id, amounts) -> {
                    CompoundTag target = new CompoundTag();
                    target.putUUID("target", id);
                    writeExactAmount(target, "before", amounts.beforeExact());
                    writeExactAmount(target, "after", amounts.afterExact());
                    writeExactAmount(target, "transferred", amounts.transferredExact());
                    plan.add(target);
                });
                entry.put("restorePlan", plan);
                if (!restore.failure().isEmpty()) entry.putString("restoreFailure", restore.failure());
            }
            entries.add(entry);
        });
        rawEntries.forEach(entry -> entries.add(entry.copy()));
        missingEntries.forEach(entry -> entries.add(entry.copy()));
        tag.put("entries", entries);
        ListTag receipts = new ListTag();
        migrationReceipts.forEach(id -> receipts.add(NbtUtils.createUUID(id)));
        tag.put("migrations", receipts);
        if (!unresolvedMetadata.isEmpty()) tag.put("unresolvedMetadata", unresolvedMetadata.copy());
        tag.putLong("journalSequence", journalSequence);
        return tag;
    }

    @Override protected boolean canSaveSnapshot() {
        return !unreadable && !incompleteLegacy && rawEntries.isEmpty() && unresolvedMetadata.isEmpty();
    }

    public boolean imported2042() { return !legacy2042.isEmpty(); }

    public void blockLegacyRestore() {
        if (!legacy2042RestoreBlocked) {
            legacy2042RestoreBlocked = true;
            refreshMountedStorageAvailability();
            if (canSaveSnapshot()) setDirty();
        }
        flush();
    }

    public CompoundTag receipt2042(UUID id) {
        CompoundTag receipt = legacy2042ReceiptIndex.get(id);
        return receipt == null ? null : receipt.copy();
    }

    @Override protected void snapshotSaved() throws IOException {
        Files.deleteIfExists(journalPath(dataFile()));
    }

    /** Structural change: also advances {@link #revision()} so revision-keyed caches refresh. */
    @Override
    public void setDirty() {
        revision++;
        // Restore reservations and similar structural changes hide or reveal keys.
        listingStructureChanged();
        refreshMountedStorageAvailability();
        super.setDirty();
    }

    /**
     * A key appeared or disappeared through an ordinary quantity change. Revision-keyed caches refresh as for
     * {@link #setDirty()}, but the listing change is fully described by the quantity table, so incremental
     * listings remain valid.
     */
    void keyPresenceChanged() {
        revision++;
        refreshMountedStorageAvailability();
        super.setDirty();
    }

    private void listingStructureChanged() {
        listingChanges++;
        listingBarrier = listingVersion();
    }

    /**
     * Visits every key whose listed amount may differ from the listing taken at {@code version}. Returns false,
     * visiting nothing, after a structural change or when the bounded change log no longer covers that version.
     */
    boolean visitListingChangesSince(long version, java.util.function.Consumer<AEKey> visitor) {
        if (unreadable || version < listingBarrier || version > listingVersion()) return false;
        return amounts.visitChangedSince(version - listingChanges, visitor);
    }

    private void refreshMountedStorageAvailability() {
        mountedStorageAvailable = canWrite() && restores.isEmpty() && legacyMigrationSources.isEmpty() && !legacyRosterMalformed;
    }

    boolean canUseMountedStorage() { return mountedStorageAvailable && writeFailure() == null; }

    private static void readLegacyIds(CompoundTag tag, String name, Set<UUID> out) {
        if (!tag.contains(name)) return;
        if (!validList(tag, name, Tag.TAG_INT_ARRAY)) throw new IllegalArgumentException("Invalid " + name);
        for (Tag value : tag.getList(name, Tag.TAG_INT_ARRAY)) out.add(net.minecraft.nbt.NbtUtils.loadUUID(value));
    }

    private static void writeLegacyIds(CompoundTag tag, String name, Set<UUID> ids) {
        ListTag values = new ListTag();
        ids.forEach(id -> values.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
        tag.put(name, values);
    }

    boolean noteLegacyRoster(Set<UUID> sources, boolean malformed) {
        if (!canRead()) return false;
        boolean changed = false;
        for (UUID id : sources) if (!settledLegacySources.contains(id)) changed |= legacyMigrationSources.add(id);
        if (malformed && !legacyRosterMalformed) { legacyRosterMalformed = true; changed = true; }
        if (changed) setDirty();
        return !changed || flush();
    }

    Set<UUID> legacyMigrationSources() { return Set.copyOf(legacyMigrationSources); }
    boolean legacyRosterMalformed() { return legacyRosterMalformed; }
    boolean legacySourceSettled(UUID source) { return settledLegacySources.contains(source); }

    Set<AEKey> legacyRestoreKeys() { return Set.copyOf(restores.keySet()); }

    boolean legacyMemberSettled(UUID id) { return settledLegacyMembers.contains(id); }

    boolean settleLegacy(Set<UUID> sources, Set<AEKey> restored, Map<AEKey, BigInteger> overlaps, Set<UUID> members) {
        if (!canExitOrRestore() || legacyRosterMalformed || !legacyMigrationSources.containsAll(sources)
                || !restores.keySet().containsAll(restored) || hasBlockedRestore()) return false;
        for (var entry : overlaps.entrySet()) {
            if (entry.getValue().signum() < 0 || entry.getValue().compareTo(amounts.exact(entry.getKey())) > 0) return false;
        }
        overlaps.forEach((key, amount) -> amounts.set(key, amounts.get(key).subtract(HugeAmount.of(amount))));
        legacyMigrationSources.removeAll(sources);
        settledLegacySources.addAll(sources);
        restored.forEach(restores::remove);
        settledLegacyMembers.addAll(members);
        setDirty();
        return flush();
    }

    public long revision() {
        return revision;
    }

    /** Advances whenever the visible listing may change. Both counters only grow, so equal sums mean no change. */
    public long listingVersion() {
        return amounts.contentRevision() + listingChanges;
    }

    public String lastFailureReason() {
        String write = writeFailure();
        return write != null ? write : failure;
    }

    public HugeAmount getAmount(AEKey key) {
        return amounts.get(key);
    }

    public boolean isEmpty() {
        return !unreadable && !incompleteLegacy && amounts.isEmpty() && rawEntries.isEmpty() && missingEntries.isEmpty() && restores.isEmpty();
    }

    public boolean canRead() {
        return !unreadable;
    }

    public void bindDomain(UUID identity) {
        if (domainIdentity != null && !domainIdentity.equals(identity)) {
            markUnreadable("Infinite domain identity differs from its SavedData name");
        } else if (domainIdentity == null && canSaveSnapshot()) { domainIdentity = identity; setDirty(); }
    }

    public boolean canRead(AEKey key) {
        return canRead() && (restores.isEmpty() || !restores.containsKey(key));
    }

    UUID ownerToken() { return ownerToken; }

    void setOwnerToken(UUID token) {
        ownerToken = token;
        setDirty();
    }

    public boolean canWrite() {
        return !unreadable && !incompleteLegacy && !legacy2042RestoreBlocked && rawEntries.isEmpty() && unresolvedMetadata.isEmpty();
    }

    public boolean canWrite(AEKey key) {
        return canWrite() && (restores.isEmpty() || !restores.containsKey(key));
    }

    public boolean canExitOrRestore() {
        // Leaving infinite mode relies on the next snapshot landing; wait until a failed write has recovered.
        return canPublishMigration() && missingEntries.isEmpty();
    }

    public boolean canPublishMigration() {
        return canWrite() && writeFailure() == null;
    }

    public boolean canMigrate() {
        return canExitOrRestore();
    }

    /** The specific reason {@link #canMigrate()} is false, or {@code null} when it is true. */
    public ECOInfiniteStorageEngine.MigrationBlock migrationBlock() {
        if (unreadable) return new ECOInfiniteStorageEngine.MigrationBlock("unreadable", failure);
        if (incompleteLegacy) return new ECOInfiniteStorageEngine.MigrationBlock("read_only", failure);
        if (legacy2042RestoreBlocked) return new ECOInfiniteStorageEngine.MigrationBlock("read_only",
            "Interrupted 20.4.2 restore requires reconciliation");
        String write = writeFailure();
        if (write != null) return new ECOInfiniteStorageEngine.MigrationBlock("write_failed", write);
        if (!rawEntries.isEmpty()) return new ECOInfiniteStorageEngine.MigrationBlock("undecodable",
            Integer.toString(rawEntries.size()));
        if (!missingEntries.isEmpty()) return new ECOInfiniteStorageEngine.MigrationBlock("undecodable",
            Integer.toString(missingEntries.size()));
        if (!unresolvedMetadata.isEmpty()) return new ECOInfiniteStorageEngine.MigrationBlock("unresolved_metadata", "");
        return null;
    }

    // Quantity changes only mark the snapshot due; they leave revision() alone so hot FE/item transfers don't
    // invalidate revision-keyed caches every operation. Callers bump the revision for structural changes.
    void add(AEKey key, long amount) {
        amounts.add(key, amount);
        setDirty(true);
    }

    void add(AEKey key, BigInteger amount) {
        amounts.add(key, amount);
        setDirty(true);
    }

    void subtract(AEKey key, long amount) {
        amounts.subtract(key, amount);
        setDirty(true);
    }

    public boolean hasMigrationReceipt(UUID transaction) {
        return migrationReceipts.contains(transaction);
    }

    public void addMigrationReceipt(UUID transaction) {
        if (migrationReceipts.add(transaction)) setDirty();
    }

    public void addMigrationReceipts(Set<UUID> transactions) {
        boolean changed = false;
        for (UUID transaction : transactions) {
            if (transaction != null) changed |= migrationReceipts.add(transaction);
        }
        if (changed) setDirty();
    }

    static void replayJournal(ECOInfiniteStorageData data, Path snapshot)
            throws IOException {
        Path path = journalPath(snapshot.toAbsolutePath());
        if (!Files.isRegularFile(path)) return;
        try (DataInputStream input = new DataInputStream(Files.newInputStream(path))) {
            while (true) {
                int length;
                try {
                    length = input.readInt();
                } catch (EOFException end) {
                    break;
                }
                if (length <= 0 || length > 16 * 1024 * 1024) {
                    throw new IOException("Invalid infinite-domain journal record length " + length);
                }
                byte[] payload = input.readNBytes(length);
                // An interrupted buffered FE batch can leave an unacknowledged tail.
                if (payload.length != length) break;
                CompoundTag record;
                try (DataInputStream recordInput = new DataInputStream(new ByteArrayInputStream(payload))) {
                    record = NbtIo.read(recordInput, new NbtAccounter(16L * 1024 * 1024));
                }
                long sequence = record.getLong("sequence");
                if (sequence <= data.journalSequence) continue;
                if (sequence != data.journalSequence + 1L) {
                    throw new IOException("Non-contiguous infinite-domain journal sequence " + sequence);
                }
                AEKey key = data.codec == null
                        ? ECOKeyFactory.fromTagGeneric(record.getCompound("key"))
                        : data.codec.decode(record.getCompound("key"));
                long amount = record.getLong("amount");
                if (key == null || amount <= 0L) throw new IOException("Invalid infinite-domain journal change");
                if (record.getBoolean("added")) {
                    data.amounts.add(key, amount);
                } else {
                    if (data.amounts.get(key).compareTo(HugeAmount.of(amount)) < 0) {
                        throw new IOException("Infinite-domain journal extraction exceeds snapshot amount");
                    }
                    data.amounts.subtract(key, amount);
                }
                data.journalSequence = sequence;
                data.setDirty();
            }
        }
    }

    private static Path journalPath(Path snapshot) {
        return snapshot.resolveSibling(snapshot.getFileName() + ".journal");
    }

    public DomainStatus status() {
        if (unreadable) return DomainStatus.UNAVAILABLE;
        if (incompleteLegacy || legacy2042RestoreBlocked) return DomainStatus.RECOVERY_READ_ONLY;
        if (writeFailure() != null || !rawEntries.isEmpty() || !missingEntries.isEmpty() || !unresolvedMetadata.isEmpty()
                || restores.values().stream().anyMatch(r -> !r.failure().isEmpty())) return DomainStatus.DEGRADED;
        return DomainStatus.HEALTHY;
    }

    public List<String> failures() {
        List<String> result = new ArrayList<>();
        String write = writeFailure();
        if (write != null) result.add("Last snapshot write failed, retrying on next save: " + write);
        if (failure != null) result.add(failure);
        if (legacy2042RestoreBlocked) result.add("Interrupted 20.4.2 restore requires reconciliation; original inventories retained");
        if (!rawEntries.isEmpty()) result.add("Unresolved entries retained: " + rawEntries.size());
        if (!missingEntries.isEmpty()) result.add("Missing registrations retained: " + missingEntries.size() + " "
            + missingEntries.stream().map(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage::registrationDescription)
                .distinct().sorted().limit(20).toList());
        if (!unresolvedMetadata.isEmpty()) result.add("Unresolved transfer metadata retained");
        restores.values().stream().map(Restore::failure).filter(s -> !s.isEmpty()).forEach(result::add);
        return result;
    }

    public void markUnreadable(String reason) {
        unreadable = true;
        listingStructureChanged();
        refreshMountedStorageAvailability();
        failure = reason;
    }

    public void markIncompleteLegacy(List<String> failures) {
        incompleteLegacy = true;
        listingStructureChanged();
        refreshMountedStorageAvailability();
        failure = String.join("; ", failures);
    }

    public boolean reserveRestore(AEKey key, UUID transaction, Set<UUID> targets,
                                  Map<UUID, ECOInfiniteStorageEngine.RestoreTargetAmounts> plan) {
        if (!canReserveRestore(key, transaction, targets, plan)) return false;
        Restore existing = restores.get(key);
        if (existing != null) {
            if (!existing.plan().isEmpty()) return true;
            // Old reservations have no target quantities. Upgrade them before touching any target.
        }
        restores.put(key, new Restore(transaction, targets, "", plan));
        setDirty();
        return true;
    }

    public boolean canReserveRestore(AEKey key, UUID transaction, Set<UUID> targets,
                                     Map<UUID, ECOInfiniteStorageEngine.RestoreTargetAmounts> plan) {
        if (!canWrite() || amounts.visible(key) == 0 || !validRestorePlan(getAmount(key), targets, plan)) return false;
        Restore existing = restores.get(key);
        return existing == null || (existing.failure().isEmpty() && existing.transaction().equals(transaction)
                && targets.containsAll(existing.targets()) && (existing.plan().isEmpty() || existing.plan().equals(plan)));
    }

    private static boolean validRestorePlan(HugeAmount amount, Set<UUID> targets,
                                            Map<UUID, ECOInfiniteStorageEngine.RestoreTargetAmounts> plan) {
        if (plan.isEmpty()) return true; // v1/v2 reservation, upgraded before the next target mutation
        if (!targets.containsAll(plan.keySet())) return false;
        HugeAmount allocated = HugeAmount.ZERO;
        for (var target : plan.values()) allocated = allocated.add(HugeAmount.of(target.transferredExact()));
        return allocated.equals(amount);
    }

    public Set<UUID> restoreTargetIds(AEKey key) {
        Restore restore = restores.get(key);
        return restore == null ? Set.of() : restore.targets();
    }

    public UUID restoreTransaction(AEKey key) {
        Restore restore = restores.get(key);
        return restore == null ? null : restore.transaction();
    }

    public boolean hasPendingRestore() {
        return !restores.isEmpty();
    }

    public void failRestore(AEKey key, String reason) {
        Restore restore = restores.get(key);
        if (restore != null) {
            restores.put(key, new Restore(restore.transaction(), restore.targets(), reason, restore.plan()));
            setDirty();
        }
    }

    public Map<UUID, ECOInfiniteStorageEngine.RestoreTargetAmounts> restorePlan(AEKey key) {
        Restore restore = restores.get(key);
        return restore == null ? Map.of() : restore.plan();
    }

    public boolean finishRestore(AEKey key, UUID transaction) {
        if (!canFinishRestore(key, transaction)) return false;
        Restore restore = restores.get(key);
        HugeAmount transferred = HugeAmount.ZERO;
        for (var target : restore.plan().values()) transferred = transferred.add(HugeAmount.of(target.transferredExact()));
        HugeAmount remaining = amounts.get(key).subtract(transferred);
        amounts.set(key, remaining);
        restores.remove(key);
        setDirty();
        return true;
    }

    public boolean canFinishRestore(AEKey key, UUID transaction) {
        Restore restore = restores.get(key);
        return canWrite() && restore != null && restore.failure().isEmpty() && restore.transaction().equals(transaction);
    }

    Set<UUID> pendingRestoreTargets() {
        Set<UUID> targets = new HashSet<>();
        restores.values().forEach(restore -> targets.addAll(restore.targets()));
        return targets;
    }

    boolean hasBlockedRestore() {
        return restores.values().stream().anyMatch(restore -> !restore.failure().isEmpty() || restore.plan().isEmpty());
    }
}
