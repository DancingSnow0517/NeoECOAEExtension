package cn.dancingsnow.neoecoae.grid.storage.persistence;

import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageDomains;
import cn.dancingsnow.neoecoae.grid.storage.infinite.persist.SavedDataInfiniteStorageEngine;
import java.nio.file.Files;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;

/** Durable source seal -> destination receipt -> source retirement. Recovery runs before mounting a source. */
public final class StorageTransferCoordinator {
    public enum Phase { PREPARED, SOURCE_SEALED, DESTINATION_SAVED, SOURCE_SAVED, COMPLETED }
    private StorageTransferCoordinator() {}

    public static StorageTransferData journal(ECOStorageRepository.Session session, UUID source, boolean create) {
        String key = "neoecoae_transfers/" + source;
        var path = session.directory().resolve(key + ".dat");
        var data = session.storage().get(tag -> StorageTransferData.load(tag, source), key);
        if (data == null && (create || Files.exists(path) || Files.exists(path.resolveSibling(path.getFileName() + ".bak")))) {
            data = new StorageTransferData(source);
            if (Files.exists(path) || Files.exists(path.resolveSibling(path.getFileName() + ".bak")))
                data.unavailable("Unreadable transfer record; source remains locked");
            session.storage().set(key, data);
        }
        if (data != null) { data.bind(path); session.track(data); }
        return data;
    }

    public static boolean transfer(ECOStorageRepository.Session session, ECOCellSavedData source,
                                   UUID domain, SavedDataInfiniteStorageEngine target, UUID transaction) {
        return transfer(session, source, domain, target, transaction, phase -> {});
    }

    public static boolean transfer(ECOStorageRepository.Session session, ECOCellSavedData source,
            UUID domain, SavedDataInfiniteStorageEngine target, UUID transaction,
            java.util.Map<appeng.api.stacks.AEKey, java.util.Set<UUID>> compatibility) {
        return transfer(session, source, domain, target, transaction, phase -> {}, compatibility);
    }

    static boolean transfer(ECOStorageRepository.Session session, ECOCellSavedData source,
                            UUID domain, SavedDataInfiniteStorageEngine target, UUID transaction, Consumer<Phase> observer) {
        return transfer(session, source, domain, target, transaction, observer, java.util.Map.of());
    }
    static boolean transfer(ECOStorageRepository.Session session, ECOCellSavedData source,
            UUID domain, SavedDataInfiniteStorageEngine target, UUID transaction, Consumer<Phase> observer,
            java.util.Map<appeng.api.stacks.AEKey, java.util.Set<UUID>> compatibility) {
        return transfer(session, source, domain, target, transaction, observer, compatibility, false);
    }

    public static boolean hasInstalledTransfer(ECOStorageRepository.Session session, UUID cell, UUID domain, UUID transaction) {
        var record = journal(session, cell, false);
        return record != null && record.readable() && record.escrow() && domain.equals(record.domain())
            && (transaction == null ? !record.completed() : transaction.equals(record.transaction()));
    }

    public static boolean migrateInstalled(ECOStorageRepository.Session session, ECOCellSavedData source,
            UUID domain, SavedDataInfiniteStorageEngine target, UUID sealedTransaction) {
        var record = journal(session, source.id(), false);
        if (record != null && (!record.readable() || !record.completed() && !domain.equals(record.domain()))) return false;
        if ((record == null || record.completed() && !record.transaction().equals(sealedTransaction))
            && !target.canImport(source.amounts())) return false;
        UUID transaction = sealedTransaction != null ? sealedTransaction
            : record != null && !record.completed() ? record.transaction() : UUID.randomUUID();
        return transfer(session, source, domain, target, transaction, phase -> {}, java.util.Map.of(), true);
    }

    public static boolean resumeRetiredEscrow(ECOStorageRepository.Session session, UUID sourceId,
            UUID domain, SavedDataInfiniteStorageEngine target) {
        var record = journal(session, sourceId, false);
        if (record == null || !record.readable() || !record.escrow() || !domain.equals(record.domain())) return false;
        if (record.completed()) return target.hasMigrationReceipt(record.transaction()) && target.finishEscrow(sourceId);
        String key = "neoecoae_cells/" + sourceId;
        var source = session.storage().get(tag -> ECOCellSavedData.load(tag, sourceId), key);
        if (source == null || !source.canTransferContents() || !source.amounts().isEmpty()) return false;
        var seal = source.metadata();
        if (!seal.hasUUID("neoecoae_migration_id") || !record.transaction().equals(seal.getUUID("neoecoae_migration_id"))
            || !seal.hasUUID("neoecoae_migration_domain") || !domain.equals(seal.getUUID("neoecoae_migration_domain"))) return false;
        source.bind(session.directory().resolve(key + ".dat"));
        session.track(source);
        return transfer(session, source, domain, target, record.transaction());
    }

    private static boolean transfer(ECOStorageRepository.Session session, ECOCellSavedData source,
            UUID domain, SavedDataInfiniteStorageEngine target, UUID transaction, Consumer<Phase> observer,
            java.util.Map<appeng.api.stacks.AEKey, java.util.Set<UUID>> compatibility, boolean escrow) {
        if (!source.canTransferContents() || !target.isHealthy()) return false;
        StorageTransferData journal = journal(session, source.id(), true);
        if (!journal.readable()) throw new IllegalStateException("Unreadable ECO transfer journal");
        if (transaction.equals(journal.transaction())) {
            if (!domain.equals(journal.domain())) throw new IllegalStateException("ECO transfer domain changed");
            if (journal.completed()) {
                if (journal.escrow() && !target.hasMigrationReceipt(transaction)) return false;
                boolean saved = journal.flush() && source.flush() && target.flush();
                if (saved) target.endTransfer(transaction);
                return saved;
            }
        } else {
            if (!source.flush()) return false;
            if (source.legacyMigration() && compatibility.isEmpty())
                throw new IllegalStateException("Legacy migration needs its original per-key receipts");
            journal.prepare(transaction, domain, source, compatibility);
            journal.escrow(escrow);
        }
        // An earlier failed prepare must be flushed again before exposing any destination amounts.
        if (!journal.flush()) return false;
        observer.accept(Phase.PREPARED);
        ECOCellSavedData baseline = ECOCellSavedData.load(journal.sourceSnapshot(), source.id());
        if (!baseline.canTransferContents()) throw new IllegalStateException("Invalid sealed ECO transfer inventory");
        if (journal.escrow()) return importEscrow(source, target, journal, baseline, observer);
        CompoundTag metadata = source.metadata();
        boolean retired = metadata.getBoolean("neoecoae_infinite_member")
            && metadata.hasUUID("neoecoae_infinite_domain") && domain.equals(metadata.getUUID("neoecoae_infinite_domain"))
            && source.amounts().isEmpty();
        if (!retired && !source.amounts().sameContents(baseline.amounts()))
            throw new IllegalStateException("Sealed ECO source differs from its transfer snapshot");
        if (retired && !target.hasMigrationReceipt(transaction))
            throw new IllegalStateException("Retired ECO source has no durable destination receipt");
        target.beginTransfer(transaction);
        if (!retired) {
            metadata.putUUID("neoecoae_migration_id", transaction);
            metadata.putUUID("neoecoae_migration_domain", domain);
            source.metadata(metadata);
            if (!source.flush()) return false;
            observer.accept(Phase.SOURCE_SEALED);
            var aliases = journal.compatibilityReceipts();
            if (baseline.legacyMigration() && aliases.size() != baseline.amounts().size())
                throw new IllegalStateException("Incomplete legacy migration receipts; source remains sealed");
            if (!target.importOnce(transaction, baseline.amounts(), aliases) || !target.flush()) return false;
            observer.accept(Phase.DESTINATION_SAVED);
            source.amounts().clear();
            source.legacyMigration(false);
            source.clearLegacy2042();
            metadata.putBoolean("neoecoae_infinite_member", true);
            metadata.putUUID("neoecoae_infinite_domain", domain);
            metadata.putUUID("neoecoae_member_identity", transaction);
            metadata.remove("neoecoae_migration_id"); metadata.remove("neoecoae_migration_domain");
            source.metadata(metadata);
            if (!source.flush()) return false;
        }
        observer.accept(Phase.SOURCE_SAVED);
        if (!target.flush() || !source.flush()) return false;
        journal.complete();
        if (!journal.flush()) return false;
        target.endTransfer(transaction);
        observer.accept(Phase.COMPLETED);
        return true;
    }

    private static boolean importEscrow(ECOCellSavedData source, SavedDataInfiniteStorageEngine target,
            StorageTransferData journal, ECOCellSavedData baseline, Consumer<Phase> observer) {
        UUID transaction = journal.transaction();
        CompoundTag metadata = source.metadata();
        boolean retired = metadata.hasUUID("neoecoae_migration_id")
            && transaction.equals(metadata.getUUID("neoecoae_migration_id")) && source.amounts().isEmpty();
        if (!retired && !source.amounts().sameContents(baseline.amounts()))
            throw new IllegalStateException("ECO source differs from its durable transfer snapshot");
        if (!target.hasMigrationReceipt(transaction) && !target.canImport(baseline.amounts())) return false;
        if (!target.hasMigrationReceipt(transaction) && !target.prepareEscrow(source.id())) return false;
        if (!retired) {
            metadata.putUUID("neoecoae_migration_id", transaction);
            metadata.putUUID("neoecoae_migration_domain", journal.domain());
            source.metadata(metadata);
            source.amounts().clear();
        }
        if (!source.flush()) return false;
        observer.accept(Phase.SOURCE_SEALED);
        if (!target.importOnce(transaction, baseline.amounts()) || !target.finishEscrow(source.id())) return false;
        observer.accept(Phase.DESTINATION_SAVED);
        journal.completeEscrow(source.durableRevision());
        if (!journal.flush()) return false;
        observer.accept(Phase.COMPLETED);
        return true;
    }

    public static void recover(ECOStorageRepository.Session session, ECOCellSavedData source) {
        StorageTransferData journal = journal(session, source.id(), false);
        if (journal == null) return;
        if (!journal.readable()) {
            source.unavailable("Pending ECO transfer requires recovery before mounting"); return;
        }
        if (journal.completed()) {
            if (journal.escrow() && source.durableRevision() < journal.retiredSourceRevision())
                source.unavailable("Source snapshot predates its durable escrow retirement");
            return;
        }
        if (session.server() == null) return;
        var server = session.server();
        try {
            var target = ECOInfiniteStorageDomains.acquireExisting(server.overworld(), journal.domain());
            if (!(target instanceof SavedDataInfiniteStorageEngine saved)
                || !transfer(session, source, journal.domain(), saved, journal.transaction())) {
                if (journal.escrow()) retainEscrowSeal(source, journal);
                else source.unavailable("ECO transfer recovery did not complete; original records retained");
            }
        } catch (RuntimeException failure) {
            if (journal.escrow()) retainEscrowSeal(source, journal);
            else source.unavailable("ECO transfer recovery failed; original records retained: " + failure);
            org.slf4j.LoggerFactory.getLogger(StorageTransferCoordinator.class).error("Cannot recover ECO disk {}", source.id(), failure);
        } finally { ECOInfiniteStorageDomains.release(server, journal.domain()); }
    }

    private static void retainEscrowSeal(ECOCellSavedData source, StorageTransferData journal) {
        var sealed = source.metadata();
        if (!sealed.hasUUID("neoecoae_migration_id")) {
            sealed.putUUID("neoecoae_migration_id", journal.transaction());
            sealed.putUUID("neoecoae_migration_domain", journal.domain());
            source.metadata(sealed);
        }
    }
}
