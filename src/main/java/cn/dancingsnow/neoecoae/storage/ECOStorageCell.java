package cn.dancingsnow.neoecoae.storage;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.config.Actionable;
import appeng.api.config.IncludeExclude;
import appeng.api.ids.AEComponents;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.StorageCells;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.core.definitions.AEItems;
import appeng.util.ConfigInventory;
import appeng.util.prioritylist.IPartitionList;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.api.storage.ECOCellType;
import cn.dancingsnow.neoecoae.api.storage.IBasicECOCellItem;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageMigrationCell;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import cn.dancingsnow.neoecoae.crafting.amount.NEMath;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import lombok.Getter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ECOStorageCell implements IECOStorageMigrationCell, StorageListingDelta {
    private static final Logger LOGGER = LoggerFactory.getLogger(NeoECOAE.MOD_ID);

    @Nullable
    private final ISaveProvider container;
    private final IBasicECOCellItem cellType;
    @Getter
    private final AEKeyType keyType;
    // 过滤器
    @Getter
    private final IPartitionList partitionList;
    @Getter
    private final IncludeExclude partitionListMode;
    private final boolean hasVoidUpgrade;

    /** Protected so specialised cells (for example the infinite resource cell) can read the cell stack. */
    protected final ItemStack cellStack;

    private final int maxItemTypes;
    private int storedItems;
    @Getter
    private long storedItemCount;
    private Object2LongMap<AEKey> storedAmounts;
    private long contentRevision;
    private long keySetRevision;
    private StorageChangeLog changes;
    private Object listingIdentity = new Object();
    private final ECOStorageListingCache listing = new ECOStorageListingCache();

    public long contentRevision() { return contentRevision; }

    @Override
    public long neoecoae$listingVersion() {
        // Subclasses whose listing depends on other state must opt in by overriding this.
        if (getClass() != ECOStorageCell.class) return UNKNOWN;
        // A cell with no incremental readers pays no journal allocation or per-IO journal maintenance.
        if (changes == null) {
            changes = new StorageChangeLog();
            changes.barrier(contentRevision);
        }
        return contentListingVersion();
    }

    @Override public Object neoecoae$listingIdentity() { return listingIdentity; }

    @Override public boolean neoecoae$visitListingChanges(long since, long current,
            java.util.function.Consumer<AEKey> visitor) {
        return getClass() == ECOStorageCell.class && changes != null && current == contentListingVersion()
            && changes.visit(since, current, visitor);
    }

    @Override public boolean neoecoae$visitListingChanges(long since, long current,
            java.util.function.ObjLongConsumer<AEKey> visitor) {
        return neoecoae$visitListingChanges(since, current,
            (java.util.function.Consumer<AEKey>) key -> visitor.accept(key, getCellItems().getLong(key)));
    }

    @Override public long neoecoae$listedAmount(AEKey key) {
        if (getClass() == ECOStorageCell.class) return contentListingVersion() < 0 ? 0 : getCellItems().getLong(key);
        // Inherited scalar queries must still honor a specialised cell's own listing and amount representation.
        var out = new KeyCounter();
        getAvailableStacks(out);
        return out.get(key);
    }

    /** For listings derived only from contents changed through {@link #saveChanges} or {@link #markContentChanged}. */
    protected final long contentListingVersion() {
        return contentRevision;
    }

    @Override
    public int getStoragePriority() { return ECOStorageCellSettings.priority(cellStack); }
    private boolean isPersisted = true;
    @Getter
    private final IECOTier tier;

    public ECOStorageCell(ItemStack cellStack, @Nullable ISaveProvider container) {
        this.container = container;
        this.cellStack = cellStack;

        if (cellStack.getItem() instanceof IBasicECOCellItem c) {
            keyType = c.getKeyType();
            maxItemTypes = c.getTotalTypes();
            var storedStacks = getStoredStacks();
            this.storedItems = (int) storedStacks.stream().filter(stack -> stack.amount() > 0L).count();
            this.storedItemCount = storedStacks.stream().filter(stack -> stack.amount() > 0L)
                .mapToLong(GenericStack::amount).reduce(0L, NEMath::saturatingAdd);
            this.storedAmounts = null;
            this.cellType = c;
            this.tier = c.getTier();

            // 根据已安装的升级和配置的过滤器更新分区列表和模式。
            var builder = IPartitionList.builder();

            var upgrades = getUpgradesInventory();
            var config = getConfigInventory();

            boolean hasInverter = upgrades.isInstalled(AEItems.INVERTER_CARD);
            boolean isFuzzy = upgrades.isInstalled(AEItems.FUZZY_CARD);
            if (isFuzzy) {
                builder.fuzzyMode(c.getFuzzyMode(cellStack));
            }

            builder.addAll(config.keySet());

            partitionListMode = (hasInverter ? IncludeExclude.BLACKLIST : IncludeExclude.WHITELIST);
            partitionList = builder.build();

            this.hasVoidUpgrade = upgrades.isInstalled(AEItems.VOID_CARD);
        } else {
            throw new IllegalArgumentException("itemStack must be an ECOStorageCellItem");
        }
    }

    @Override
    public CellState getStatus() {
        if (this.getStoredItemTypes() == 0) {
            return CellState.EMPTY;
        }
        if (this.canHoldNewItem()) {
            return CellState.NOT_EMPTY;
        }
        if (this.getRemainingItemCount() > 0) {
            return CellState.TYPES_FULL;
        }
        return CellState.FULL;
    }

    public long getRemainingItemCount() {
        return NEMath.saturatingAdd(
            NEMath.saturatingMultiply(getFreeBytes(), Math.max(1L, keyType.getAmountPerByte())),
            getUnusedItemCount());
    }

    public long getFreeBytes() {
        return Math.max(0L, this.getTotalBytes() - this.getUsedBytes());
    }

    public int getUnusedItemCount() {
        int amountPerByte = Math.max(1, keyType.getAmountPerByte());
        final int div = (int) (this.getStoredItemCount() % amountPerByte);

        if (div == 0) {
            return 0;
        }

        return amountPerByte - div;
    }

    public int getBytesPerType() {
        return this.cellType.getBytesPerType();
    }

    public long getUsedBytes() {
        long storedAmount = Math.max(0L, getStoredItemCount());
        long amountPerByte = Math.max(1L, keyType.getAmountPerByte());
        long bytesForItems = ceilDivide(storedAmount, amountPerByte);
        return NEMath.saturatingAdd(
            NEMath.saturatingMultiply(getStoredItemTypes(), getBytesPerType()), bytesForItems);
    }

    public long getTotalBytes() {
        return cellType.getBytes();
    }

    public long getTotalItemTypes() {
        return this.maxItemTypes;
    }

    public long getRemainingItemTypes() {
        var basedOnStorage = this.getFreeBytes() / this.getBytesPerType();
        var baseOnTotal = this.getTotalItemTypes() - this.getStoredItemTypes();
        return Math.min(basedOnStorage, baseOnTotal);
    }

    private boolean canHoldNewItem() {
        final long bytesFree = this.getFreeBytes();
        return (bytesFree > this.getBytesPerType()
                || bytesFree == this.getBytesPerType() && this.getUnusedItemCount() > 0)
                && this.getRemainingItemTypes() > 0;
    }

    public long getStoredItemTypes() {
        return storedItems;
    }

    private List<GenericStack> getStoredStacks() {
        return cellStack.getOrDefault(AEComponents.STORAGE_CELL_INV, List.of());
    }

    public static boolean canStoreKeyInsideStorageCell(AEKey what) {
        if (what instanceof AEItemKey itemKey) {
            // Only probed, never mutated: skip the per-insert ItemStack copy.
            var cellInv = StorageCells.getCellInventory(itemKey.getReadOnlyStack(), null);
            return cellInv == null || cellInv.canFitInsideCell();
        }
        return true;
    }

    protected Object2LongMap<AEKey> getCellItems() {
        if (this.storedAmounts == null) {
            this.storedAmounts = new Object2LongOpenHashMap<>(maxItemTypes);
            this.loadCellItems();
        }

        return this.storedAmounts;
    }

    private void loadCellItems() {
        var stacks = getStoredStacks();
        for (var stack : stacks) {
            if (stack.what() != null && stack.amount() > 0L) {
                storedAmounts.put(stack.what(), NEMath.saturatingAdd(
                    storedAmounts.getLong(stack.what()), stack.amount()));
            }
        }
        storedItems = storedAmounts.size();
        storedItemCount = storedAmounts.values().longStream().reduce(0L, NEMath::saturatingAdd);
    }

    @Override
    public double getIdleDrain() {
        return cellType.getIdleDrain();
    }

    @Override

    public void persist() {
        if (this.isPersisted) {
            return;
        }

        var itemCount = 0L;
        var stacks = new ArrayList<GenericStack>(storedAmounts.size());

        for (var entry : this.storedAmounts.object2LongEntrySet()) {
            long amount = entry.getLongValue();
            itemCount = NEMath.saturatingAdd(itemCount, amount);

            if (amount > 0) {
                stacks.add(new GenericStack(entry.getKey(), amount));
            }
        }

        if (stacks.isEmpty()) {
            cellStack.remove(AEComponents.STORAGE_CELL_INV);
        } else {
            cellStack.set(AEComponents.STORAGE_CELL_INV, stacks);
        }

        int actualTypes = this.storedAmounts.size();
        if (actualTypes > this.maxItemTypes) {
            LOGGER.warn(
                    "ECO storage cell contains more types than allowed: actual={} max={} stack={}",
                    actualTypes,
                    this.maxItemTypes,
                    cellStack);
        }
        this.storedItems = actualTypes;

        this.storedItemCount = itemCount;
        this.isPersisted = true;
    }

    protected void saveChanges() {
        saveChanges(null);
    }

    private void saveKeyChange(AEKey key) {
        // Preserve specialised cells' virtual save hooks; their listing semantics require explicit opt-in.
        if (getClass() == ECOStorageCell.class) saveChanges(key);
        else saveChanges();
    }

    private void advanceContentRevision() {
        if (contentRevision == Long.MAX_VALUE) {
            contentRevision = 0;
            listingIdentity = new Object();
            if (changes != null) changes.barrier(0);
        } else contentRevision++;
    }

    private void saveChanges(@Nullable AEKey key) {
        advanceContentRevision();
        if (changes != null) {
            if (key == null) changes.barrier(contentRevision);
            else changes.record(key, contentRevision);
        }
        this.isPersisted = false;
        if (this.container instanceof DeferredCellPersistence host) host.neoecoae$onCellContentsChanged(this);
        if (ECOCellMutationBatch.defer(this)) return;
        if (this.container instanceof DeferredCellPersistence host && host.neoecoae$canDeferCellPersistence()) {
            // Frequent transfers outside a controller tick write the component once, at the end of the server tick.
            ECOCellMutationBatch.deferToTickEnd(this, this.container);
            return;
        }
        flushBatchedChanges();
    }

    void flushBatchedChanges() {
        // The host only marks its block entity dirty; it does not serialize this
        // transient inventory instance back into the cell stack for us.
        this.persist();
        if (this.container != null) {
            this.container.saveChanges();
        }
    }

    /** Specialized cells may accept multiple channels with the same amount-per-byte accounting. */
    protected boolean acceptsKey(AEKey key) {
        return keyType.contains(key);
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (getClass() != ECOStorageCell.class) what = ECOKeyFactory.canonicalize(what);
        if (amount == 0 || !acceptsKey(what)) {
            return 0;
        }

        if (!this.partitionList.matchesFilter(what, this.partitionListMode)) {
            return 0;
        }

        if (this.cellType.isBlackListed(cellStack, what)) {
            return 0;
        }

        // 执行常规插入逻辑，然后对返回值应用虚空升级效果。
        long inserted = innerInsert(what, amount, mode);

        // 当虚空卡用于（已满的）未格式化元件时，确保不会虚空掉元件未存储且无法存储的物品。
        if (partitionList.isEmpty() && hasVoidUpgrade && !canHoldNewItem()) {
            return getCellItems().containsKey(what) ? amount : inserted;
        }

        return hasVoidUpgrade ? amount : inserted;
    }

    /** Inserts for a lossless migration without applying the void upgrade's reported acceptance. */
    public long insertForMigration(AEKey what, long amount, Actionable mode) {
        if (getClass() != ECOStorageCell.class) what = ECOKeyFactory.canonicalize(what);
        if (amount <= 0 || !acceptsKey(what)) {
            return 0;
        }
        if (!partitionList.matchesFilter(what, partitionListMode) || cellType.isBlackListed(cellStack, what)) {
            return 0;
        }
        return innerInsert(what, amount, mode);
    }

    /** Marks an in-memory mutation from a specialised cell implementation. */
    protected final void markContentChanged() {
        advanceContentRevision();
        if (changes != null) changes.barrier(contentRevision);
    }

    /** Joins the current controller mutation batch, if one is active. */
    protected final boolean deferMutationBatch() {
        return ECOCellMutationBatch.defer(this);
    }

    @Override
    public long insertForMigration(AEKey what, long amount, Actionable mode, IActionSource source) {
        what = ECOKeyFactory.canonicalize(what);
        return insertForMigration(what, amount, mode);
    }

    /**
     * Computes migration capacity against a caller-owned inventory snapshot. A restore preflight must not mutate a
     * real cell because some cell implementations back copied ItemStacks with world-level storage.
     */
    public long simulateInsertForMigration(AEKey what, long amount, KeyCounter simulatedContents) {
        if (simulatedContents == null) return 0L;

        long currentAmount = simulatedContents.get(what);
        long storedTypes = 0L;
        long storedItemCount = 0L;
        for (Object2LongMap.Entry<AEKey> entry : simulatedContents) {
            if (entry.getLongValue() > 0L) {
                storedTypes = NEMath.saturatingAdd(storedTypes, 1L);
                storedItemCount = NEMath.saturatingAdd(storedItemCount, entry.getLongValue());
            }
        }

        return simulateInsertForMigration(what, amount, currentAmount, storedTypes, storedItemCount);
    }

    public long simulateInsertForMigration(AEKey what, long amount, long currentAmount, long storedTypes, long storedItemCount) {
        if (amount <= 0L || !acceptsKey(what) || !partitionList.matchesFilter(what, partitionListMode)
            || cellType.isBlackListed(cellStack, what)) return 0L;

        // A key already present in the simulated contents was accepted when it was inserted.
        // Avoid probing nested-cell handlers again during migration preflight.
        if (currentAmount <= 0L && !canStoreKeyInsideStorageCell(what)) return 0L;

        long amountPerByte = Math.max(1L, keyType.getAmountPerByte());
        long unusedItemCount = storedItemCount % amountPerByte == 0L
            ? 0L
            : amountPerByte - storedItemCount % amountPerByte;
        long bytesForItems = ceilDivide(storedItemCount, amountPerByte);
        long typeBytes = NEMath.saturatingMultiply(storedTypes, getBytesPerType());
        long usedBytes = NEMath.saturatingAdd(typeBytes, bytesForItems);
        long freeBytes = Math.max(0L, getTotalBytes() - usedBytes);
        long remainingItemCount = NEMath.saturatingAdd(
            NEMath.saturatingMultiply(freeBytes, amountPerByte), unusedItemCount);
        long remainingTypes = Math.min(
            getTotalItemTypes() - Math.min(getTotalItemTypes(), storedTypes),
            getBytesPerType() <= 0 ? 0L : freeBytes / getBytesPerType());

        if (currentAmount <= 0L) {
            boolean canHoldNewType = (freeBytes > getBytesPerType()
                || freeBytes == getBytesPerType() && unusedItemCount > 0L)
                && remainingTypes > 0L;
            if (!canHoldNewType) {
                return 0L;
            }
            remainingItemCount = Math.max(
                0L,
                remainingItemCount - NEMath.saturatingMultiply(getBytesPerType(), amountPerByte));
        }

        return Math.min(amount, remainingItemCount);
    }

    @Override
    public long simulateInsertForMigration(
        AEKey what,
        long amount,
        KeyCounter simulatedContents,
        long simulatedTypes,
        long simulatedAmount
    ) {
        return simulateInsertForMigration(
            what, amount, simulatedContents.get(what), simulatedTypes, simulatedAmount);
    }

    @Override
    public long getUsedBytesForMigration(KeyCounter simulatedContents) {
        if (simulatedContents == null) {
            return 0L;
        }
        long storedTypes = 0L;
        long storedItemCount = 0L;
        for (Object2LongMap.Entry<AEKey> entry : simulatedContents) {
            if (entry.getLongValue() > 0L) {
                storedTypes = NEMath.saturatingAdd(storedTypes, 1L);
                storedItemCount = NEMath.saturatingAdd(storedItemCount, entry.getLongValue());
            }
        }
        long amountPerByte = Math.max(1L, keyType.getAmountPerByte());
        long unusedItemCount = storedItemCount % amountPerByte == 0L
            ? 0L
            : amountPerByte - storedItemCount % amountPerByte;
        long bytesForItems = ceilDivide(storedItemCount, amountPerByte);
        return NEMath.saturatingAdd(
            NEMath.saturatingMultiply(storedTypes, getBytesPerType()), bytesForItems);
    }

    private static long ceilDivide(long amount, long divisor) {
        long quotient = amount / divisor;
        return amount % divisor == 0L ? quotient : quotient + 1L;
    }

    private long innerInsert(AEKey what, long amount, Actionable mode) {
        var currentAmount = this.getCellItems().getLong(what);
        long remainingItemCount = this.getRemainingItemCount();

        if (currentAmount <= 0) {
            if (!canStoreKeyInsideStorageCell(what)) {
                return 0;
            }
            if (!canHoldNewItem()) {
                // 无更多类型空间。
                return 0;
            }

            remainingItemCount = Math.max(0L, remainingItemCount
                - NEMath.saturatingMultiply(this.getBytesPerType(), keyType.getAmountPerByte()));
            if (remainingItemCount <= 0) {
                return 0;
            }
        }

        remainingItemCount = Math.max(0, Math.min(Long.MAX_VALUE - currentAmount, remainingItemCount));

        if (amount > remainingItemCount) {
            amount = remainingItemCount;
        }
        if (amount <= 0) {
            return 0;
        }

        if (mode == Actionable.MODULATE) {
            long newAmount = currentAmount + amount;
            if (currentAmount <= 0 && getClass() == ECOStorageCell.class) what = ECOKeyFactory.canonicalize(what);
            getCellItems().put(what, newAmount);
            if (currentAmount <= 0) {
                storedItems++;
                keySetRevision++;
            }
            storedItemCount = NEMath.saturatingAdd(storedItemCount, amount);
            this.saveKeyChange(what);
        }

        return amount;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (getClass() != ECOStorageCell.class) what = ECOKeyFactory.canonicalize(what);
        if (amount <= 0L) return 0L;
        var currentAmount = getCellItems().getLong(what);
        if (currentAmount > 0) {
            if (amount >= currentAmount) {
                if (mode == Actionable.MODULATE) {
                    getCellItems().remove(what, currentAmount);
                    storedItems = Math.max(0, storedItems - 1);
                    keySetRevision++;
                    storedItemCount = Math.max(0, storedItemCount - currentAmount);
                    this.saveKeyChange(what);
                }

                return currentAmount;
            } else {
                if (mode == Actionable.MODULATE) {
                    getCellItems().put(what, currentAmount - amount);
                    storedItemCount = Math.max(0, storedItemCount - amount);
                    this.saveKeyChange(what);
                }

                return amount;
            }
        }

        return 0;
    }

    @Override
    public boolean canFitInsideCell() {
        return getAvailableStacks().isEmpty();
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        if (getClass() == ECOStorageCell.class && listing.directOrUnclassified(keySetRevision) && out.isEmpty()) {
            listing.appendOrdinary(this, keySetRevision, out, this::getMigrationStacks);
        } else {
            // Nonempty destinations need saturating addition; specialised cells own their projection.
            listing.append(this, out, this::getMigrationStacks);
        }
    }

    @Override
    public boolean isEmptyForInfiniteStorage() {
        return getCellItems().isEmpty() && (!isPersisted || getStoredStacks().isEmpty());
    }

    @Override
    public boolean canVerifyLegacyContents(net.minecraft.server.level.ServerLevel level) {
        // Reconciliation reads the flushed, original stack, not a normalized or saturated approximation.
        var stored = getStoredStacks();
        if (!isPersisted || stored.size() != getCellItems().size()) return false;
        return stored.stream().allMatch(entry -> entry != null && entry.what() != null && entry.amount() > 0
                && getMigrationAmount(entry.what()) == entry.amount());
    }

    @Override
    public void getMigrationStacks(KeyCounter out) {
        for (var entry : Object2LongMaps.fastIterable(this.getCellItems())) {
            out.add(entry.getKey(), entry.getLongValue());
        }
    }

    @Override
    public java.util.Iterator<Object2LongMap.Entry<AEKey>> migrationEntries() {
        return getCellItems().object2LongEntrySet().iterator();
    }

    @Override
    public long getMigrationAmount(AEKey key) { return getCellItems().getLong(key); }

    @Override
    public Component getDescription() {
        return cellStack.getHoverName();
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
        boolean used = !this.getCellItems().isEmpty() && this.insert(what, 1, Actionable.SIMULATE, source) == 1;
        boolean sameItem = this.extract(what, 1, Actionable.SIMULATE, source) > 0;
        return used || sameItem;
    }

    @Override
    public ECOCellType getCellType() {
        return ((ECOStorageCellItem) cellStack.getItem()).getCellType();
    }

    public IUpgradeInventory getUpgradesInventory() {
        return ((ECOStorageCellItem) cellStack.getItem()).getUpgrades(cellStack);
    }

    public ConfigInventory getConfigInventory() {
        return ((ECOStorageCellItem) cellStack.getItem()).getConfigInventory(cellStack);
    }

    public void clearAllStoredStacks() {
        getCellItems().clear();
        keySetRevision++;
        storedItems = 0;
        storedItemCount = 0;
        saveChanges();
    }

    @Override
    public void clearMigrationStacks() {
        clearAllStoredStacks();
    }

}
