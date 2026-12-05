package cn.dancingsnow.neoecoae.grid.storage.infinite.persist;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.ECOTier;
import cn.dancingsnow.neoecoae.grid.storage.StorageByteAccounting;
import cn.dancingsnow.neoecoae.grid.storage.StoragePerformance;
import cn.dancingsnow.neoecoae.grid.storage.persistence.StorageTotal;

import java.math.BigInteger;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageEngine;
import cn.dancingsnow.neoecoae.grid.storage.infinite.HugeAmount;

/**
 * Server-thread facade: primitive quantities, incremental statistics. Changes stay in memory and reach disk through
 * the vanilla SavedData cycle, like every other world-owned inventory.
 */
public final class SavedDataInfiniteStorageEngine implements ECOInfiniteStorageEngine {
    private final ECOInfiniteStorageData data;
    private final Map<AEKeyType, MutableTypeStats> typeStats = new HashMap<>();
    private List<TypeStats> snapshot = List.of();
    private boolean statisticsDirty = true;
    private AEKeyType lastType;
    private MutableTypeStats lastStats;
    private final Set<UUID> pendingTransfers = new java.util.HashSet<>();

    public void beginTransfer(UUID transaction) { pendingTransfers.add(transaction); }
    public void endTransfer(UUID transaction) { pendingTransfers.remove(transaction); }
    public boolean flush() { return data.flush(); }
    public boolean initializing() { return data.initializing; }
    public boolean hasOutstandingEscrows() { return !data.outstandingEscrows.isEmpty(); }
    public Set<UUID> escrowSources() { return Set.copyOf(data.outstandingEscrows); }
    public boolean prepareEscrow(UUID source) {
        if (data.outstandingEscrows.add(source)) data.setDirty();
        return flush();
    }
    public boolean finishEscrow(UUID source) {
        if (data.outstandingEscrows.remove(source)) data.setDirty();
        return flush();
    }
    public void beginInitialization() { data.initializing = true; data.setDirty(); }
    public boolean finishInitialization() {
        data.initializing = false;
        data.setDirty();
        if (flush()) return true;
        beginInitialization();
        return false;
    }

    public UUID ownerToken() { return data.ownerToken(); }
    public boolean noteLegacyRoster(Set<UUID> sources, boolean malformed) { return data.noteLegacyRoster(sources, malformed); }
    public Set<UUID> legacyMigrationSources() { return data.legacyMigrationSources(); }
    public boolean legacyRosterMalformed() { return data.legacyRosterMalformed(); }
    public boolean legacySourceSettled(UUID source) { return data.legacySourceSettled(source); }
    public Set<AEKey> legacyRestoreKeys() { return data.legacyRestoreKeys(); }
    public Set<AEKey> legacyLedgerKeys() {
        Set<AEKey> keys = new java.util.HashSet<>();
        data.amounts.forEach((key, amount) -> keys.add(key));
        return keys;
    }
    public boolean legacyMemberSettled(UUID id) { return data.legacyMemberSettled(id); }
    public boolean settleLegacy(Set<UUID> sources, Set<AEKey> restored, Map<AEKey, BigInteger> overlaps, Set<UUID> members) {
        if (!pendingTransfers.isEmpty()) return false;
        boolean settled = data.settleLegacy(sources, restored, overlaps, members);
        typeStats.clear();
        lastStats = null;
        lastType = null;
        data.amounts.forEach((key, amount) -> {
            MutableTypeStats stats = typeStats.computeIfAbsent(key.getType(), ignored -> new MutableTypeStats());
            stats.types++;
            stats.total.add(amount);
        });
        statisticsDirty = true;
        return settled;
    }

    public boolean persistOwnerToken(UUID token) {
        UUID previous = data.ownerToken();
        data.setOwnerToken(token);
        if (flush()) return true;
        data.setOwnerToken(previous);
        return false;
    }

    public boolean rollbackOwnerToken(UUID token) {
        data.setOwnerToken(token);
        return flush();
    }

    public boolean hasPendingTransfers() { return !pendingTransfers.isEmpty(); }

    public Set<UUID> pendingRestoreTargets() { return data.pendingRestoreTargets(); }

    public boolean hasBlockedRestore() { return data.hasBlockedRestore(); }
    public boolean imported2042() { return data.imported2042(); }
    public net.minecraft.nbt.CompoundTag receipt2042(UUID id) { return data.receipt2042(id); }
    public void blockLegacyRestore() { data.blockLegacyRestore(); }
    public long contentRevision() { return data.contentRevision(); }
    public long durableRevision() { return data.durableRevision(); }
    public boolean importOnce(UUID transaction, cn.dancingsnow.neoecoae.grid.storage.persistence.StorageAmounts contents) {
        return importOnce(transaction, contents, Map.of());
    }
    public boolean importOnce(UUID transaction, cn.dancingsnow.neoecoae.grid.storage.persistence.StorageAmounts contents,
            Map<AEKey, Set<UUID>> compatibility) {
        if (data.hasMigrationReceipt(transaction)) return true;
        if (!canImport(contents)) return false;
        contents.forEach((key, amount) -> {
            Set<UUID> aliases = compatibility.get(key);
            if (aliases != null && aliases.stream().anyMatch(data::hasMigrationReceipt)) return;
            if (amount.isBig()) change(key, amount.toBigInteger());
            else insertAmount(key, amount.toLongSaturated());
        });
        data.addMigrationReceipt(transaction);
        return true;
    }

    public boolean canImport(cn.dancingsnow.neoecoae.grid.storage.persistence.StorageAmounts contents) {
        if (!data.canMigrate()) return false;
        for (var entry : it.unimi.dsi.fastutil.objects.Object2LongMaps.fastIterable(contents.visibleAmounts())) {
            if (entry.getKey() == null || entry.getLongValue() <= 0 || !data.canWrite(entry.getKey())) return false;
        }
        return true;
    }

    /** Distinct recently changed keys an incremental network listing can catch up on. */
    public static final int LISTING_CHANGE_LOG_CAPACITY = 4096;

    public SavedDataInfiniteStorageEngine(ECOInfiniteStorageData data) {
        this.data = data;
        data.amounts.enableChangeLog(LISTING_CHANGE_LOG_CAPACITY);
        data.amounts.forEach((key, amount) -> {
            MutableTypeStats stats = typeStats.computeIfAbsent(key.getType(), ignored -> new MutableTypeStats());
            stats.types++;
            stats.total.add(amount);
        });
    }

    @Override
    public long insert(AEKey key, long amount, Actionable mode) {
        StoragePerformance.count(StoragePerformance.Counter.DOMAIN_INSERT);
        StoragePerformance.count(mode == Actionable.SIMULATE ? StoragePerformance.Counter.SIMULATE : StoragePerformance.Counter.MODULATE);
        if (key == null || amount <= 0 || !data.canWrite(key)) return 0;
        if (mode == Actionable.MODULATE) insertAmount(key, amount);
        return amount;
    }

    @Override
    public BigInteger insert(AEKey key, BigInteger amount, Actionable mode) {
        if (key == null || amount == null || amount.signum() <= 0 || !data.canWrite(key)) return BigInteger.ZERO;
        if (amount.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) <= 0) {
            if (mode == Actionable.MODULATE) insertAmount(key, amount.longValueExact());
            return amount;
        }
        if (mode == Actionable.MODULATE) change(key, amount);
        return amount;
    }

    @Override
    public long insertOnce(UUID transaction, AEKey key, long amount) {
        if (key == null || amount <= 0 || !data.canMigrate()) return 0;
        if (transaction == null) return insert(key, amount, Actionable.MODULATE);
        if (data.hasMigrationReceipt(transaction)) return amount;
        if (!data.canWrite(key)) return 0;
        insertAmount(key, amount);
        // Quantity and receipt share an atomic snapshot; a sealed source can safely retry after a restart.
        data.addMigrationReceipt(transaction);
        return amount;
    }

    @Override
    public long insertOnce(Set<UUID> transactions, AEKey key, long amount) {
        if (key == null || amount <= 0 || !data.canMigrate()) return 0;
        if (transactions == null || transactions.isEmpty()) return insert(key, amount, Actionable.MODULATE);
        if (transactions.stream().anyMatch(data::hasMigrationReceipt)) return amount;
        if (!data.canWrite(key)) return 0;
        insertAmount(key, amount);
        data.addMigrationReceipts(transactions);
        return amount;
    }

    @Override
    public long extract(AEKey key, long amount, Actionable mode) {
        StoragePerformance.count(StoragePerformance.Counter.DOMAIN_EXTRACT);
        StoragePerformance.count(mode == Actionable.SIMULATE ? StoragePerformance.Counter.SIMULATE : StoragePerformance.Counter.MODULATE);
        if (key == null || amount <= 0 || !data.canRead(key)) return 0;
        long current = data.amounts.visible(key);
        long extracted = Math.min(amount, current);
        if (mode == Actionable.SIMULATE || extracted == 0) return extracted;
        // canRead(key) already checked the restore lock; only the global write state remains.
        if (!data.canWrite()) return 0;
        MutableTypeStats stats = statsFor(key.getType());
        long remaining = data.amounts.subtractAndGetRemaining(key, extracted);
        stats.total.subtract(extracted);
        if (remaining == 0) {
            if (--stats.types == 0) removeStats(key.getType());
            data.keyPresenceChanged();
        } else data.setDirty(true);
        statisticsDirty = true;
        return extracted;
    }

    @Override public BigInteger extract(AEKey key, BigInteger amount, Actionable mode) {
        if (key == null || amount == null || amount.signum() <= 0 || !data.canRead(key)) return BigInteger.ZERO;
        if (amount.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) <= 0)
            return BigInteger.valueOf(extract(key, amount.longValueExact(), mode));
        HugeAmount available = data.getAmount(key), taken = available.min(HugeAmount.of(amount));
        if (taken.isZero() || mode == Actionable.SIMULATE) return taken.toBigInteger();
        if (!data.canWrite()) return BigInteger.ZERO;
        data.amounts.set(key, available.subtract(taken));
        MutableTypeStats stats = statsFor(key.getType()); stats.total.subtract(taken);
        if (available.equals(taken) && --stats.types == 0) removeStats(key.getType());
        data.setDirty(); statisticsDirty = true; return taken.toBigInteger();
    }

    private MutableTypeStats statsFor(AEKeyType type) {
        if (type != lastType || lastStats == null) {
            lastType = type;
            lastStats = typeStats.computeIfAbsent(type, ignored -> new MutableTypeStats());
        }
        return lastStats;
    }

    private void removeStats(AEKeyType type) {
        typeStats.remove(type);
        if (lastType == type) lastStats = null;
    }

    private void insertAmount(AEKey key, long amount) {
        MutableTypeStats stats = statsFor(key.getType());
        long current = data.amounts.addAndGetPrevious(key, amount);
        stats.total.add(amount);
        if (current == 0) {
            stats.types++;
            data.keyPresenceChanged();
        } else data.setDirty(true);
        statisticsDirty = true;
    }

    private void change(AEKey key, BigInteger amount) {
        MutableTypeStats stats = statsFor(key.getType());
        boolean wasEmpty = data.amounts.visible(key) == 0;
        data.add(key, amount);
        stats.total.add(amount);
        if (wasEmpty) {
            stats.types++;
            data.setDirty();
        }
        statisticsDirty = true;
    }

    @Override
    public HugeAmount getAmount(AEKey key) {
        return data.canRead(key) ? data.getAmount(key) : HugeAmount.ZERO;
    }

    public BigInteger exactAmount(AEKey key) {
        return key != null && data.canRead(key) ? data.amounts.exact(key) : BigInteger.ZERO;
    }

    @Override
    public boolean contains(AEKey key) {
        return key != null && data.canRead(key) && data.amounts.visible(key) > 0;
    }

    @Override
    public boolean canUseMountedStorage() { return pendingTransfers.isEmpty() && data.canUseMountedStorage(); }

    @Override
    public void visitExactAmounts(java.util.function.BiConsumer<AEKey, BigInteger> visitor) {
        if (!data.canRead()) return;
        if (!data.hasPendingRestore()) data.amounts.visitExact(visitor);
        else data.amounts.visitExact((key, amount) -> {
            if (data.canRead(key)) visitor.accept(key, amount);
        });
    }

    public void visitAmounts(java.util.function.ObjLongConsumer<AEKey> ordinary,
            java.util.function.BiConsumer<AEKey, BigInteger> wide) {
        if (!data.canRead()) return;
        if (!data.hasPendingRestore()) data.amounts.visitAmounts(ordinary, wide);
        else data.amounts.visitAmounts((key, amount) -> {
            if (data.canRead(key)) ordinary.accept(key, amount);
        }, (key, amount) -> {
            if (data.canRead(key)) wide.accept(key, amount);
        });
    }

    public void visitOverflowAmounts(java.util.function.BiConsumer<AEKey, BigInteger> visitor) {
        if (!data.canRead()) return;
        if (!data.hasPendingRestore()) data.amounts.visitOverflow(visitor);
        else data.amounts.visitOverflow((key, amount) -> {
            if (data.canRead(key)) visitor.accept(key, amount);
        });
    }

    public BigInteger overflowAmount(AEKey key) {
        return key != null && data.canRead(key) ? data.amounts.overflowAmount(key) : null;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        if (!data.canRead()) return;
        boolean empty = out.isEmpty();
        if (!data.hasPendingRestore()) {
            if (empty) data.amounts.visitVisible(out::set);
            else data.amounts.visitVisible((key, amount) -> addVisible(out, key, amount));
            return;
        }
        data.amounts.visitVisible((key, amount) -> {
            if (data.canRead(key)) {
                if (empty) out.set(key, amount);
                else addVisible(out, key, amount);
            }
        });
    }

    public static void addVisible(KeyCounter out, AEKey key, long amount) {
        long existing = out.get(key);
        long headroom = existing > 0 ? Long.MAX_VALUE - existing : Long.MAX_VALUE;
        if (headroom > 0) out.add(key, Math.min(amount, headroom));
    }

    @Override
    public BigInteger usedBytes() {
        PlannerAmount used = PlannerAmount.ZERO;
        for (TypeStats stats : getTypeStats()) {
            used = used.add(StorageByteAccounting.usedBytesQuantity(stats.storedTypes(), stats.storedAmount().quantity(),
                    stats.keyType().getAmountPerByte(), 1L << (12 + ECOTier.L9.getTier())));
        }
        return used.toBigInteger();
    }

    @Override
    public Collection<TypeStats> getTypeStats() {
        if (statisticsDirty) {
            snapshot = typeStats.entrySet().stream()
                    .map(e -> new TypeStats(e.getKey(), e.getValue().types, e.getValue().total.snapshot())).toList();
            statisticsDirty = false;
        }
        return snapshot;
    }

    @Override
    public boolean isEmpty() {
        return data.isEmpty();
    }

    @Override
    public boolean isHealthy() {
        return data.canWrite();
    }

    @Override
    public ECOInfiniteStorageData.DomainStatus status() {
        return data.status();
    }

    @Override
    public boolean canExitOrRestore() {
        return data.canExitOrRestore();
    }

    @Override
    public MigrationBlock migrationBlock() {
        return data.migrationBlock();
    }

    @Override
    public boolean hasHugeStacks() {
        return data.amounts.hasOverflow();
    }

    @Override
    public boolean hasMigrationReceipt(UUID transaction) {
        return data.hasMigrationReceipt(transaction);
    }

    @Override
    public long revision() {
        return data.revision();
    }

    @Override
    public long listingVersion() {
        return data.listingVersion();
    }

    @Override
    public boolean visitListingChanges(long since, long current, java.util.function.ObjLongConsumer<AEKey> visitor) {
        if (current != data.listingVersion()) return false;
        // Same visibility rule and saturated long projection as getAvailableStacks.
        return data.visitListingChangesSince(since,
            key -> visitor.accept(key, data.canRead(key) ? data.amounts.visible(key) : 0L));
    }

    @Override
    public CommitResult commit() {
        data.setDirty();
        return new CommitResult(data.canWrite(), data.revision(), data.lastFailureReason());
    }

    public List<String> failures() {
        return data.failures();
    }

    public String persistenceSummary() {
        return "SavedData revision: " + data.contentRevision() + "; durable: " + data.durableRevision()
            + "; unsaved changes: " + data.isDirty() + "; snapshots: " + data.savedSnapshots()
            + "; last save ns: " + data.lastSaveNanos() + "; max save ns: " + data.maximumSaveNanos();
    }

    @Override
    public boolean reserveRestore(AEKey key, UUID transaction, Set<UUID> targets) {
        return reserveRestores(Map.of(key, transaction), targets, Map.of(key, Map.of()));
    }

    @Override
    public boolean reserveRestores(Map<AEKey, UUID> transactions, Set<UUID> targets,
                                   Map<AEKey, Map<UUID, RestoreTargetAmounts>> plans) {
        if (!data.canExitOrRestore()) return false;
        for (var entry : transactions.entrySet()) {
            if (!data.canReserveRestore(entry.getKey(), entry.getValue(), targets, plans.getOrDefault(entry.getKey(), Map.of())))
                return false;
        }
        for (var entry : transactions.entrySet()) {
            if (!data.reserveRestore(entry.getKey(), entry.getValue(), targets, plans.getOrDefault(entry.getKey(), Map.of())))
                return false;
        }
        return commit().successful();
    }

    @Override
    public Set<UUID> restoreTargetIds(AEKey key) {
        return data.restoreTargetIds(key);
    }

    @Override
    public UUID restoreTransaction(AEKey key) {
        return data.restoreTransaction(key);
    }

    @Override
    public Map<UUID, RestoreTargetAmounts> restorePlan(AEKey key) {
        return data.restorePlan(key);
    }

    @Override
    public boolean hasPendingRestore() {
        return data.hasPendingRestore();
    }

    @Override
    public void failRestore(AEKey key, String reason) {
        data.failRestore(key, reason);
        commit();
    }

    @Override
    public boolean finishRestore(AEKey key, UUID transaction) {
        return finishRestores(Map.of(key, transaction));
    }

    @Override
    public boolean finishRestores(Map<AEKey, UUID> transactions) {
        for (var entry : transactions.entrySet()) {
            if (!data.canFinishRestore(entry.getKey(), entry.getValue())) return false;
        }
        for (var entry : transactions.entrySet()) {
            HugeAmount previous = data.getAmount(entry.getKey());
            if (!data.finishRestore(entry.getKey(), entry.getValue())) return false;
            HugeAmount remaining = data.getAmount(entry.getKey());
            MutableTypeStats stats = typeStats.get(entry.getKey().getType());
            if (stats != null) {
                stats.total.subtract(previous.subtract(remaining));
                if (remaining.isZero() && --stats.types == 0) removeStats(entry.getKey().getType());
            }
        }
        statisticsDirty = true;
        return commit().successful();
    }

    @Override
    public HugeAmount getRestoreAmount(AEKey key) {
        return data.getAmount(key);
    }

    @Override
    public void getRestoreStacks(KeyCounter out) {
        if (data.canExitOrRestore()) data.amounts.visitVisible((key, amount) -> addVisible(out, key, amount));
    }

    private static final class MutableTypeStats {
        private long types;
        private final StorageTotal total = new StorageTotal();
    }
}
