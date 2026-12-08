package cn.dancingsnow.neoecoae.integration.ae2omnicells;

import static cn.dancingsnow.neoecoae.crafting.amount.NEMath.saturatingAdd;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.StorageCell;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.api.storage.ECOCellType;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageMigrationCell;
import cn.dancingsnow.neoecoae.storage.StorageByteAccounting;
import cn.dancingsnow.neoecoae.integration.ae2omnicells.item.ECOUniversalStorageCellItem;
import com.wintercogs.ae2omnicells.common.me.IAEUniversalCell;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
public final class ECOUniversalStorageCell implements IECOStorageMigrationCell {
    private final StorageCell delegate;
    private final ItemStack stack;
    private final ECOUniversalStorageCellItem item;

    public ECOUniversalStorageCell(StorageCell delegate, ItemStack stack, ECOUniversalStorageCellItem item) {
        this.delegate = delegate;
        this.stack = stack;
        this.item = item;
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
        return delegate.canFitInsideCell();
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
        return delegate.extract(what, amount, mode, source);
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        delegate.getAvailableStacks(out);
    }

    @Override
    public void getMigrationStacks(KeyCounter out) { delegate.getAvailableStacks(out); }

    @Override
    public long getMigrationAmount(AEKey key) {
        return delegate.extract(key, Long.MAX_VALUE, Actionable.SIMULATE, IActionSource.empty());
    }

    @Override
    public boolean canVerifyLegacyContents(net.minecraft.server.level.ServerLevel level) {
        var id = stack.get(com.wintercogs.ae2omnicells.common.init.OCDataComponents.CELL_UUID.get());
        if (id == null) return false;
        var data = com.wintercogs.ae2omnicells.common.me.AEUniversalCellData.getCellDataByUUID(id);
        return data != null && hasCompleteSnapshot(data, data.toTag(level.registryAccess()));
    }

    static boolean hasCompleteSnapshot(com.wintercogs.ae2omnicells.common.me.AEUniversalCellData data,
            net.minecraft.nbt.CompoundTag encoded) {
        return encoded.get("inventory") instanceof net.minecraft.nbt.CompoundTag inventory
                && inventory.get("error_entries") instanceof net.minecraft.nbt.ListTag errors && errors.isEmpty()
                && inventory.get("entries") instanceof net.minecraft.nbt.ListTag entries
                && entries.size() == data.getOriginalStorage().size();
    }

    @Override
    public void persistMigrationContents(net.minecraft.server.level.ServerLevel level) {
        delegate.persist();
        var id = stack.get(com.wintercogs.ae2omnicells.common.init.OCDataComponents.CELL_UUID.get());
        if (id == null) throw new IllegalStateException("Universal source has no storage UUID");
        var data = com.wintercogs.ae2omnicells.common.me.AEUniversalCellData.getCellDataByUUID(id);
        if (data == null) throw new IllegalStateException("Universal source data is unavailable");
        var target = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
            .resolve("data/ae_universal_cell_data").resolve(id + ".dat");
        if (!data.isDirty() && java.nio.file.Files.isRegularFile(target)) return;
        var encoded = data.toTag(level.registryAccess());
        // Omni's serializer skips keys whose codec throws. A transfer must never accept that partial snapshot.
        if (!hasCompleteSnapshot(data, encoded)) throw new IllegalStateException("Incomplete universal cell snapshot");
        var root = new net.minecraft.nbt.CompoundTag();
        root.put("data", encoded);
        net.minecraft.nbt.NbtUtils.addCurrentDataVersion(root);
        try {
            java.nio.file.Files.createDirectories(target.getParent());
            var temp = target.resolveSibling(target.getFileName() + ".transfer.temp");
            net.minecraft.nbt.NbtIo.writeCompressed(root, temp);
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
