package cn.dancingsnow.neoecoae.integration.ae2omnicells;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.StorageCell;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.api.storage.ECOCellType;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageTransfer;
import cn.dancingsnow.neoecoae.grid.storage.persistence.ECOStorageRepository;
import cn.dancingsnow.neoecoae.grid.storage.persistence.StorageTransferCoordinator;
import cn.dancingsnow.neoecoae.grid.storage.persistence.StorageTransferData;
import java.util.UUID;
import net.minecraftforge.server.ServerLifecycleHooks;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageMember;
import cn.dancingsnow.neoecoae.grid.storage.StorageByteAccounting;
import cn.dancingsnow.neoecoae.integration.ae2omnicells.item.ECOUniversalStorageCellItem;
import com.wintercogs.ae2omnicells.common.me.IAEUniversalCell;
import com.wintercogs.ae2omnicells.common.me.AEUniversalCellData;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECODriveBlockEntity;
import appeng.api.storage.cells.ISaveProvider;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class ECOUniversalStorageCell implements ECOInfiniteStorageTransfer.ExternalCell {
    private final StorageCell delegate;
    private final ItemStack stack;
    private final ECOUniversalStorageCellItem item;
    private final boolean sealed;
    private StorageTransferData journal;
    private final ECODriveBlockEntity drive;
    private final AEUniversalCellData data;
    private Boolean readable;

    public ECOUniversalStorageCell(StorageCell delegate, ItemStack stack, ECOUniversalStorageCellItem item) {
        this(delegate, stack, item, null);
    }

    ECOUniversalStorageCell(StorageCell delegate, ItemStack stack, ECOUniversalStorageCellItem item, ISaveProvider host) {
        this.drive = host instanceof ECODriveBlockEntity owner ? owner : null;
        var id = ECOUniversalCellHandler.getStorageId(stack);
        this.data = id == null ? null : AEUniversalCellData.getCellDataByUUID(id);
        this.delegate = delegate;
        this.stack = stack;
        this.item = item;
        // Sealed state changes replace CUSTOM_DATA and trigger a storage-provider refresh.
        // Cache it for the lifetime of this mounted cell so hot ME operations do not parse NBT.
        this.sealed = ECOInfiniteStorageMember.isSealed(stack);
        journal = lookupJournal(false);
    }

    private boolean blocked() {
        return sealed || transferLocked() || drive != null && drive.isLockedByInfiniteMode();
    }

    @Override
    public boolean isInfiniteStorageEligible() {
        if (data == null) return false;
        // Omni keeps unresolved entries outside the live inventory until the next load.
        if (readable == null) {
            var inventory = data.save(new net.minecraft.nbt.CompoundTag()).getCompound("inventory");
            readable = inventory.getList("error_entries", net.minecraft.nbt.Tag.TAG_COMPOUND).isEmpty()
                && inventory.getList("entries", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == data.getOriginalStorage().size();
        }
        return readable;
    }

    @Override
    public boolean migrationInventoryEmpty() {
        return data != null && data.getOriginalStorage().isEmpty();
    }

    private StorageTransferData lookupJournal(boolean create) {
        var server = ServerLifecycleHooks.getCurrentServer();
        var id = ECOUniversalCellHandler.getStorageId(stack);
        if (server == null || id == null || !server.isSameThread()) return null;
        UUID source = UUID.nameUUIDFromBytes(("ae2omnicells:" + id).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return StorageTransferCoordinator.journal(ECOStorageRepository.session(server), source, create);
    }

    @Override
    public StorageTransferData transferJournal(boolean create) {
        if (journal == null && create) journal = lookupJournal(true);
        return journal;
    }

    @Override
    public IECOTier getTier() {
        return item.getTier();
    }

    @Override
    public ECOCellType getCellType() {
        return item.getCellType();
    }

    @Override
    public long getStoredItemTypes() {
        return IAEUniversalCell.getUsedTypes(stack);
    }

    @Override
    public long getTotalItemTypes() {
        return Math.max(0, item.getTotalTypes());
    }

    @Override
    public boolean hasInfiniteTypeCapacity() {
        return item.getTotalTypes() < 0;
    }

    @Override
    public long getUsedBytes() {
        return IAEUniversalCell.getUsedBytes(stack);
    }

    @Override
    public long getTotalBytes() {
        return item.getECOStorageTotalBytes();
    }

    @Override
    public CellState getStatus() {
        return delegate.getStatus();
    }

    @Override
    public double getIdleDrain() {
        return delegate.getIdleDrain();
    }

    @Override
    public boolean canFitInsideCell() {
        return !blocked() && delegate.getAvailableStacks().isEmpty() && delegate.canFitInsideCell();
    }

    @Override
    public void persist() {
        delegate.persist();
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
        return delegate.isPreferredStorageFor(what, source);
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (blocked()) return 0L;
        return delegate.insert(what, amount, mode, source);
    }

    @Override
    public long insertForMigration(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (amount <= 0L) return 0L;
        // Migration must not mistake Omni's void-card overflow for physically stored data.
        // Capping the request from a one-time migration snapshot keeps that path lossless.
        long amountPerByte = Math.max(1L, what.getType().getAmountPerByte());
        StorageSnapshot current = snapshot();
        long capacityBound = calculateRemainingAmount(
            getTotalBytes(), current.usedBytes(), current.bucketSums().get(amountPerByte), amountPerByte);
        return delegate.insert(what, Math.min(amount, capacityBound), mode, source);
    }

    /**
     * Computes restore capacity against a caller-owned snapshot. The copied ItemStack used for a restore target may
     * still point at OmniCells' SavedData, so using {@code MODULATE} here would write into the live matrix during the
     * preflight and the real restore would write the same amount again.
     */
    @Override
    public long simulateInsertForMigration(
        AEKey what,
        long amount,
        KeyCounter simulatedContents,
        long simulatedTypes,
        long simulatedAmount
    ) {
        if (amount <= 0L || simulatedContents == null) {
            return 0L;
        }

        StorageSnapshot current = snapshot(simulatedContents);
        long currentAmount = simulatedContents.get(what);
        if (currentAmount <= 0L && item.getTotalTypes() > 0
            && current.storedTypes() >= item.getTotalTypes()) {
            return 0L;
        }
        // Preserve partition and nested-cell rules enforced by the actual OmniCells delegate. This is a read-only
        // probe and does not touch the caller-owned snapshot or the backing SavedData.
        if (delegate.insert(what, 1L, Actionable.SIMULATE, IActionSource.empty()) <= 0L) {
            return 0L;
        }

        long amountPerByte = Math.max(1L, what.getType().getAmountPerByte());
        long capacity = calculateRemainingAmount(
            getTotalBytes(), current.usedBytes(), current.bucketSums().get(amountPerByte), amountPerByte);
        return Math.min(amount, capacity);
    }

    @Override
    public long getUsedBytesForMigration(KeyCounter simulatedContents) {
        return simulatedContents == null ? 0L : snapshot(simulatedContents).usedBytes();
    }

    static long calculateUsedBytes(Long2LongMap bucketSums) {
        long usedBytes = 0L;
        for (Long2LongMap.Entry entry : bucketSums.long2LongEntrySet()) {
            long amountPerByte = Math.max(1L, entry.getLongKey());
            long amount = Math.max(0L, entry.getLongValue());
            usedBytes = saturatingAdd(usedBytes, ceilDivide(amount, amountPerByte));
        }
        return usedBytes;
    }

    static long calculateRemainingAmount(long totalBytes, long usedBytes, long targetBucketAmount, long amountPerByte) {
        return StorageByteAccounting.remainingInsertAmount(
            totalBytes, usedBytes, targetBucketAmount, amountPerByte);
    }

    private static long ceilDivide(long dividend, long divisor) {
        if (dividend <= 0L) {
            return 0L;
        }
        long quotient = dividend / divisor;
        return dividend % divisor == 0L ? quotient : saturatingAdd(quotient, 1L);
    }

    private static long saturatingAdd(long left, long right) {
        if (right > 0L && left > Long.MAX_VALUE - right) {
            return Long.MAX_VALUE;
        }
        return left + right;
    }

    private StorageSnapshot snapshot() {
        KeyCounter available = new KeyCounter();
        delegate.getAvailableStacks(available);
        return snapshot(available);
    }

    private static StorageSnapshot snapshot(KeyCounter available) {
        Long2LongOpenHashMap bucketSums = new Long2LongOpenHashMap();
        bucketSums.defaultReturnValue(0L);
        long storedTypes = 0L;
        for (var entry : available) {
            long amount = entry.getLongValue();
            if (amount <= 0L) {
                continue;
            }
            storedTypes = saturatingAdd(storedTypes, 1L);
            long amountPerByte = Math.max(1L, entry.getKey().getType().getAmountPerByte());
            bucketSums.put(amountPerByte, saturatingAdd(bucketSums.get(amountPerByte), amount));
        }
        return new StorageSnapshot(bucketSums, storedTypes, calculateUsedBytes(bucketSums));
    }

    private record StorageSnapshot(
        Long2LongOpenHashMap bucketSums,
        long storedTypes,
        long usedBytes
    ) {}

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (blocked()) return 0L;
        return delegate.extract(what, amount, mode, source);
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        if (blocked()) return;
        delegate.getAvailableStacks(out);
    }

    @Override
    public void getMigrationStacks(KeyCounter out) { delegate.getAvailableStacks(out); }

    @Override
    public long getMigrationAmount(AEKey key) {
        return delegate.extract(key, Long.MAX_VALUE, Actionable.SIMULATE, IActionSource.empty());
    }

    @Override
    public void persistMigrationContents(net.minecraft.server.level.ServerLevel level) {
        delegate.persist();
        var id = ECOUniversalCellHandler.getStorageId(stack);
        if (id == null) throw new IllegalStateException("Universal source has no storage UUID");
        if (data == null || data != AEUniversalCellData.getCellDataByUUID(id)) throw new IllegalStateException("Universal source data is unavailable");
        var target = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
            .resolve("data/ae_universal_cell_data").resolve(id + ".dat");
        if (!data.isDirty() && java.nio.file.Files.isRegularFile(target)) return;
        var encoded = data.save(new net.minecraft.nbt.CompoundTag());
        // Omni's serializer skips keys whose codec throws. A transfer must never accept that partial snapshot.
        if (encoded.getCompound("inventory").getList("entries", net.minecraft.nbt.Tag.TAG_COMPOUND).size()
                != data.getOriginalStorage().size()) throw new IllegalStateException("Incomplete universal cell snapshot");
        var root = new net.minecraft.nbt.CompoundTag();
        root.put("data", encoded);
        net.minecraft.nbt.NbtUtils.addCurrentDataVersion(root);
        try {
            java.nio.file.Files.createDirectories(target.getParent());
            var temp = target.resolveSibling(target.getFileName() + ".transfer.temp");
            net.minecraft.nbt.NbtIo.writeCompressed(root, temp.toFile());
            try (var channel = java.nio.channels.FileChannel.open(temp, java.nio.file.StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            java.nio.file.Files.move(temp, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            data.setDirty(false);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot persist universal transfer contents", e);
        }
    }

    @Override
    public void clearMigrationStacks() {
        KeyCounter contents = new KeyCounter();
        delegate.getAvailableStacks(contents);
        for (var entry : contents) {
            long extracted = delegate.extract(entry.getKey(), entry.getLongValue(), Actionable.MODULATE, IActionSource.empty());
            if (extracted != entry.getLongValue()) throw new IllegalStateException("Incomplete universal cell migration cleanup");
        }
        delegate.persist();
    }

    @Override
    public Component getDescription() {
        return delegate.getDescription();
    }
}
