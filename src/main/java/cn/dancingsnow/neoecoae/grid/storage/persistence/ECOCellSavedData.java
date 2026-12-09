package cn.dancingsnow.neoecoae.grid.storage.persistence;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.grid.storage.infinite.HugeAmount;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** The authoritative state of one finite disk, including its membership and transfer receipts. */
public final class ECOCellSavedData extends StorageSavedData {
    private final UUID id;
    private final StorageAmounts amounts = new StorageAmounts();
    private final List<CompoundTag> unresolved = new ArrayList<>();
    private final List<CompoundTag> missing = new ArrayList<>();
    private final Map<AEKey, CompoundTag> encodedKeys = new HashMap<>();
    private CompoundTag metadata = new CompoundTag();
    private String unavailable;
    private boolean legacyMigration;
    private boolean legacy2042;
    private boolean legacy2042Pending;
    private boolean legacy2042Archived;
    private String legacy2042Failure;
    private String inlineProof;

    public ECOCellSavedData(UUID id) {
        this.id = id;
        amounts.enableChangeLog(StorageAmounts.CHANGE_LOG_CAPACITY);
    }
    public UUID id() { return id; }
    public boolean legacyMigration() { return legacyMigration; }
    public boolean legacy2042() { return legacy2042; }
    public void clearLegacy2042() { if (legacy2042) { legacy2042 = false; setDirty(); } }
    boolean legacy2042Pending() { return legacy2042Pending; }
    boolean legacy2042Archived() { return legacy2042Archived; }
    boolean legacy2042Decodable() { return canRead() && unresolved.isEmpty(); }
    void prepareLegacy2042(CompoundTag metadata) {
        if (!legacy2042Archived) { metadata(metadata); legacy2042Archived = true; setDirty(); }
    }
    void finishLegacy2042() { legacy2042Pending = false; legacy2042Failure = null; }
    void failLegacy2042(String message) { legacy2042Failure = message; }
    public void legacyMigration(boolean value) { if (legacyMigration != value) { legacyMigration = value; setDirty(); } }
    public StorageAmounts amounts() { return amounts; }
    public CompoundTag encodedKey(AEKey key) { return encodedKeys.getOrDefault(key, key.toTagGeneric()).copy(); }
    public boolean canRead() { return unavailable == null && unresolved.isEmpty(); }
    public boolean canMutate() { return canRead() && !legacy2042Pending
        && !metadata.contains(Legacy2042Storage.RESTORE_BARRIER); }
    public boolean hasMissingEntries() { return !missing.isEmpty(); }
    public int missingEntryCount() { return missing.size(); }
    public List<String> missingEntryIds() {
        return missing.stream().map(Legacy2042Storage::registrationDescription).distinct().sorted().toList();
    }
    public boolean canTransferContents() { return canMutate() && !hasMissingEntries(); }
    public String failure() { return unavailable != null ? unavailable : !unresolved.isEmpty()
        ? "Unresolved storage entries retained: " + unresolved.size() : legacy2042Pending
        ? "20.4.2 import is not durable; original data retained: " + legacy2042Failure
        : metadata.contains(Legacy2042Storage.RESTORE_BARRIER)
        ? "Interrupted 20.4.2 restore requires reconciliation; inventory retained" : writeFailure(); }
    public CompoundTag metadata() { return metadata.copy(); }
    public void metadata(CompoundTag value) {
        if (!metadata.equals(value)) { metadata = value.copy(); setDirty(); }
    }
    public void unavailable(String reason) { unavailable = reason; }
    @Override protected boolean canSaveSnapshot() { return canRead() && (!legacy2042Pending || legacy2042Archived); }

    public static ECOCellSavedData load(CompoundTag tag, UUID id) {
        ECOCellSavedData data = new ECOCellSavedData(id);
        if (Legacy2042Storage.isCell(tag)) {
            try { tag = Legacy2042Storage.cell(tag, id); data.legacy2042Pending = true; }
            catch (RuntimeException invalid) { data.unavailable("Invalid 20.4.2 cell; original retained: " + invalid); return data; }
        }
        data.loadPersistence(tag);
        data.legacy2042 = tag.getBoolean(Legacy2042Storage.ORIGIN);
        data.legacyMigration = tag.getBoolean("legacyMigration");
        data.inlineProof = tag.contains("legacyInlineProof", Tag.TAG_STRING) ? tag.getString("legacyInlineProof") : null;
        if (tag.getInt("format") < 1 || tag.getInt("format") > 2 || !tag.hasUUID("id") || !id.equals(tag.getUUID("id"))
            || !tag.contains("entries", Tag.TAG_LIST)) {
            data.unavailable("Invalid ECO disk format or identity; original file retained");
            return data;
        }
        ListTag entries = (ListTag) tag.get("entries");
        if (!entries.isEmpty() && entries.getElementType() != Tag.TAG_COMPOUND) {
            data.unavailable("Malformed ECO disk inventory; original file retained"); return data;
        }
        if (tag.contains("metadata") && !tag.contains("metadata", Tag.TAG_COMPOUND)) {
            data.unavailable("Malformed ECO disk metadata; original file retained"); return data;
        }
        data.metadata = tag.getCompound("metadata").copy();
        data.readEntries(entries);
        return data;
    }

    private void readEntries(ListTag entries) {
        var seen = new java.util.HashSet<CompoundTag>();
        for (Tag raw : entries) {
            CompoundTag entry = (CompoundTag) raw;
            try {
                CompoundTag encodedKey = entry.getCompound("key");
                if (encodedKey.isEmpty() || !seen.add(encodedKey)) throw new IllegalArgumentException("Missing or duplicate storage key");
                HugeAmount amount;
                if (entry.contains("amount", Tag.TAG_LONG)) amount = HugeAmount.of(entry.getLong("amount"));
                else {
                    CompoundTag encodedAmount = entry.getCompound("amount");
                    if (encodedAmount.size() != 1 || !encodedAmount.contains("long", Tag.TAG_LONG)
                        && !encodedAmount.contains("big", Tag.TAG_STRING))
                        throw new IllegalArgumentException("Invalid exact disk amount");
                    amount = HugeAmount.read(encodedAmount);
                }
                if (amount.isZero()) throw new IllegalArgumentException("Stored amounts must be positive");
                if (Legacy2042Storage.missingRegistration(encodedKey)) {
                    if (entry.size() != 2) throw new IllegalArgumentException("Unknown disk entry has unexpected metadata");
                    missing.add(entry.copy());
                    continue;
                }
                AEKey key = ECOKeyFactory.fromTagGeneric(encodedKey);
                if (!Legacy2042Storage.resolved(key) || amounts.visible(key) != 0) throw new IllegalArgumentException("Unknown or duplicate key");
                amounts.set(key, amount);
                encodedKeys.put(key, encodedKey.copy());
            } catch (RuntimeException invalid) { unresolved.add(entry.copy()); }
        }
    }

    void importLegacyInline(CompoundTag root) {
        ListTag entries = new ListTag();
        for (Tag raw : Legacy2042Storage.compounds(root, Legacy2042Storage.CONTENTS)) {
            CompoundTag key = ((CompoundTag) raw).copy();
            if (!key.contains("#", Tag.TAG_LONG)) throw new IllegalArgumentException("Invalid inline storage amount");
            CompoundTag entry = new CompoundTag();
            entry.putLong("amount", key.getLong("#"));
            key.remove("#");
            entry.put("key", key);
            entries.add(entry);
        }
        readEntries(entries);
        inlineProof = inlineFingerprint(root);
        legacyMigration = root.hasUUID("neoecoae_migration_id");
        legacy2042 = true;
        legacy2042Pending = true;
    }

    boolean matchesLegacyInline(CompoundTag root) {
        if (inlineProof != null) return inlineProof.equals(inlineFingerprint(root));
        if (!legacy2042Pending || !canRead()) return false;
        var inline = new ECOCellSavedData(id);
        inline.importLegacyInline(root);
        return inline.canRead() && !hasMissingEntries() && !inline.hasMissingEntries()
            && amounts.sameContents(inline.amounts) && encodedKeys.equals(inline.encodedKeys);
    }

    void proveLegacyInline(CompoundTag root) { inlineProof = inlineFingerprint(root); }

    boolean isUninitializedLegacyFile() {
        return legacy2042Pending && inlineProof == null && canRead() && !hasMissingEntries()
            && amounts.isEmpty() && contentRevision() == 0;
    }

    private static String inlineFingerprint(CompoundTag root) {
        CompoundTag source = new CompoundTag();
        source.put(Legacy2042Storage.CONTENTS, root.get(Legacy2042Storage.CONTENTS));
        return Legacy2042Transfers.keyFingerprint(source);
    }
    public void importLegacy(List<GenericStack> contents) {
        if (!amounts.isEmpty()) throw new IllegalStateException("Import requires an empty disk");
        for (GenericStack stack : contents) {
            amounts.add(stack.what(), stack.amount());
        }
        setDirty();
    }
    @Override public CompoundTag save(CompoundTag tag) {
        if (!canRead()) throw new IllegalStateException(unavailable);
        tag.putInt("format", 2);
        tag.putUUID("id", id);
        if (legacy2042) tag.putBoolean(Legacy2042Storage.ORIGIN, true);
        if (legacyMigration) tag.putBoolean("legacyMigration", true);
        if (inlineProof != null) tag.putString("legacyInlineProof", inlineProof);
        ListTag entries = new ListTag();
        encodedKeys.keySet().removeIf(key -> amounts.visible(key) == 0);
        amounts.forEach((key, amount) -> {
            CompoundTag entry = new CompoundTag();
            long keyStarted = cn.dancingsnow.neoecoae.grid.storage.StoragePerformance.start();
            entry.put("key", encodedKeys.computeIfAbsent(key, AEKey::toTagGeneric).copy());
            cn.dancingsnow.neoecoae.grid.storage.StoragePerformance.end(
                cn.dancingsnow.neoecoae.grid.storage.StoragePerformance.Phase.KEY_ENCODING, keyStarted);
            entry.put("amount", amount.write());
            entries.add(entry);
        });
        unresolved.forEach(entry -> entries.add(entry.copy()));
        missing.forEach(entry -> entries.add(entry.copy()));
        tag.put("entries", entries);
        tag.put("metadata", metadata.copy());
        return tag;
    }
    /** A bounded preview; serializing a tooltip never walks the entire disk. */
    public ListTag preview() {
        ListTag result = new ListTag();
        var iterator = amounts.visibleAmounts().object2LongEntrySet().iterator();
        while (iterator.hasNext() && result.size() < 5) {
            var entry = iterator.next();
            result.add(GenericStack.writeTag(new GenericStack(entry.getKey(), entry.getLongValue())));
        }
        return result;
    }
}
