package cn.dancingsnow.neoecoae.item.storage;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.ids.AEComponents;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.CellState;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.core.definitions.AEItems;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * DataComponent-backed standard ECO storage matrix inventory ({@code AEComponents.STORAGE_CELL_INV}).
 * Supports partition allowlist/inverter, fuzzy matching, void overflow card, equal distribution card,
 * per-cell priority, and overflow-safe byte/type accounting.
 */
public final class EcoStandardCellInventory implements EcoStorageCell {
    private final ItemStack stack;
    private final IEcoStorageCellItem cellItem;
    private final @Nullable Runnable onChanged;
    private final Object2LongLinkedOpenHashMap<AEKey> stored = new Object2LongLinkedOpenHashMap<>();
    private final Set<AEKey> partitionKeys;
    private final boolean hasPartition;
    private final boolean inverted;
    private final boolean hasVoid;
    private final boolean hasFuzzy;
    private final boolean hasEqualDistribution;
    private final FuzzyMode fuzzyMode;
    private final KeyedEcoCellType cellType;
    private final AEKeyType keyType;
    private final int maxTypes;
    private final long totalBytes;
    private final int bytesPerType;
    private final int amountPerByte;

    private long storedItemCount = 0L;
    private boolean dirty = false;

    public EcoStandardCellInventory(ItemStack stack, IEcoStorageCellItem cellItem, @Nullable Runnable onChanged) {
        this.stack = stack;
        this.cellItem = cellItem;
        this.onChanged = onChanged;
        this.cellType = KeyedEcoCellType.require(cellItem.cellType());
        this.keyType = this.cellType.keyType();
        this.totalBytes = cellItem.totalBytes();
        this.bytesPerType = cellItem.bytesPerType();
        this.maxTypes = this.cellType.maxTypes();
        this.amountPerByte = Math.max(1, this.keyType.getAmountPerByte());

        IUpgradeInventory upgrades = cellItem.getUpgrades(stack);
        this.inverted = upgrades.isInstalled(AEItems.INVERTER_CARD);
        this.hasVoid = upgrades.isInstalled(AEItems.VOID_CARD);
        this.hasFuzzy = upgrades.isInstalled(AEItems.FUZZY_CARD);
        this.hasEqualDistribution = upgrades.isInstalled(AEItems.EQUAL_DISTRIBUTION_CARD);
        this.fuzzyMode = cellItem.getFuzzyMode(stack);

        ConfigInventory config = cellItem.getConfigInventory(stack);
        this.partitionKeys = Set.copyOf(config.keySet());
        this.hasPartition = !this.partitionKeys.isEmpty();

        List<GenericStack> saved = stack.get(AEComponents.STORAGE_CELL_INV);
        if (saved != null) {
            for (GenericStack entry : saved) {
                if (entry != null && entry.amount() > 0L && entry.what().getType() == keyType) {
                    long prev = stored.getLong(entry.what());
                    long merged = saturatingAdd(prev, entry.amount());
                    stored.put(entry.what(), merged);
                    storedItemCount = saturatingAdd(storedItemCount, merged - prev);
                }
            }
        }
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (amount <= 0L || what.getType() != keyType) {
            return 0L;
        }
        if (!cellItem.isKeyAllowed(stack, what) || !matchesPartition(what)) {
            return 0L;
        }

        long current = stored.getLong(what);
        boolean isNewType = current == 0L;
        if (isNewType && stored.size() >= maxTypes) {
            return hasVoid && !isNewType ? amount : 0L;
        }

        long remainingCount = remainingItemCountForType(what, current, isNewType);
        if (remainingCount <= 0L) {
            return hasVoid && (!isNewType || hasPartition) ? amount : 0L;
        }

        long accepted = Math.min(amount, remainingCount);
        if (mode == Actionable.MODULATE && accepted > 0L) {
            stored.put(what, current + accepted);
            storedItemCount = saturatingAdd(storedItemCount, accepted);
            markDirty();
        }
        if (hasVoid && accepted < amount && (!isNewType || hasPartition)) {
            return amount;
        }
        return accepted;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (amount <= 0L || what.getType() != keyType) {
            return 0L;
        }
        long current = stored.getLong(what);
        if (current <= 0L) {
            return 0L;
        }
        long extracted = Math.min(amount, current);
        if (mode == Actionable.MODULATE) {
            long remaining = current - extracted;
            if (remaining <= 0L) {
                stored.removeLong(what);
            } else {
                stored.put(what, remaining);
            }
            storedItemCount = Math.max(0L, storedItemCount - extracted);
            markDirty();
        }
        return extracted;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (Object2LongMap.Entry<AEKey> entry : stored.object2LongEntrySet()) {
            long count = entry.getLongValue();
            if (count > 0L) {
                out.add(entry.getKey(), count);
            }
        }
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
        if (what.getType() != keyType) {
            return false;
        }
        return (hasPartition && !inverted && matchesPartition(what)) || stored.containsKey(what);
    }

    @Override
    public Component getDescription() {
        return stack.getHoverName();
    }

    /**
     * Allocation-free {@link CellState} inspection directly from {@link AEComponents#STORAGE_CELL_INV}
     * for per-frame item LED tinting.
     */
    public static CellState inspectStatus(ItemStack stack, IEcoStorageCellItem cellItem) {
        List<GenericStack> saved = stack.get(AEComponents.STORAGE_CELL_INV);
        if (saved == null || saved.isEmpty()) {
            return CellState.EMPTY;
        }
        int typeCount = 0;
        long storedItemCount = 0L;
        KeyedEcoCellType keyedType = KeyedEcoCellType.require(cellItem.cellType());
        AEKeyType expected = keyedType.keyType();
        for (GenericStack entry : saved) {
            if (entry != null && entry.amount() > 0L && entry.what().getType() == expected) {
                typeCount++;
                storedItemCount = saturatingAdd(storedItemCount, entry.amount());
            }
        }
        if (typeCount == 0) {
            return CellState.EMPTY;
        }
        long totalBytes = cellItem.totalBytes();
        int amountPerByte = Math.max(1, expected.getAmountPerByte());
        long typeBytes = (long) typeCount * cellItem.bytesPerType();
        long itemBytes = Math.ceilDiv(storedItemCount, amountPerByte);
        if (saturatingAdd(typeBytes, itemBytes) >= totalBytes) {
            return CellState.FULL;
        }
        if (typeCount >= keyedType.maxTypes()) {
            return CellState.TYPES_FULL;
        }
        return CellState.NOT_EMPTY;
    }

    @Override
    public CellState getStatus() {
        if (stored.isEmpty()) {
            return CellState.EMPTY;
        }
        if (usedBytes() >= totalBytes) {
            return CellState.FULL;
        }
        if (stored.size() >= maxTypes) {
            return CellState.TYPES_FULL;
        }
        return CellState.NOT_EMPTY;
    }

    @Override
    public double getIdleDrain() {
        return cellItem.idleDrain();
    }

    @Override
    public void persist() {
        if (!dirty) {
            return;
        }
        dirty = false;
        if (stored.isEmpty()) {
            stack.remove(AEComponents.STORAGE_CELL_INV);
        } else {
            List<GenericStack> out = new ArrayList<>(stored.size());
            for (Object2LongMap.Entry<AEKey> entry : stored.object2LongEntrySet()) {
                if (entry.getLongValue() > 0L) {
                    out.add(new GenericStack(entry.getKey(), entry.getLongValue()));
                }
            }
            stack.set(AEComponents.STORAGE_CELL_INV, out);
        }
    }

    @Override
    public EcoTierSpec tier() {
        return cellItem.tier();
    }

    @Override
    public EcoCellType cellType() {
        return cellItem.cellType();
    }

    @Override
    public long usedBytes() {
        if (stored.isEmpty()) {
            return 0L;
        }
        long typeBytes = (long) stored.size() * bytesPerType;
        long itemBytes = Math.ceilDiv(storedItemCount, amountPerByte);
        return Math.min(totalBytes, saturatingAdd(typeBytes, itemBytes));
    }

    @Override
    public long totalBytes() {
        return totalBytes;
    }

    @Override
    public long usedTypes() {
        return stored.size();
    }

    @Override
    public long totalTypes() {
        return maxTypes;
    }

    @Override
    public int priority() {
        Integer p = stack.get(NEDataComponents.CELL_PRIORITY.get());
        return p == null ? 0 : p;
    }

    @Override
    public boolean isInfinite() {
        return false;
    }

    @Override
    public ExactAmount exactAmount(AEKey key) {
        return ExactAmount.of(Math.max(0L, stored.getLong(key)));
    }

    private boolean matchesPartition(AEKey what) {
        if (!hasPartition) {
            return true;
        }
        boolean matched = false;
        if (hasFuzzy) {
            for (AEKey filter : partitionKeys) {
                if (what.fuzzyEquals(filter, fuzzyMode)) {
                    matched = true;
                    break;
                }
            }
        } else {
            matched = partitionKeys.contains(what);
        }
        return inverted ? !matched : matched;
    }

    private long remainingItemCountForType(AEKey what, long currentOfType, boolean isNewType) {
        long typeOverhead = (long) (stored.size() + (isNewType ? 1 : 0)) * bytesPerType;
        long freeItemBytes = totalBytes - typeOverhead;
        if (freeItemBytes <= 0L) {
            return 0L;
        }
        long totalAllowedItems = saturatingMultiply(freeItemBytes, amountPerByte);
        long freeItems = Math.max(0L, totalAllowedItems - storedItemCount);
        if (hasEqualDistribution) {
            int slots = hasPartition && !inverted ? Math.min(maxTypes, partitionKeys.size()) : maxTypes;
            long perTypeBytes = Math.max(1L, (totalBytes - (long) slots * bytesPerType) / Math.max(1, slots));
            long perTypeLimit = saturatingMultiply(perTypeBytes, amountPerByte);
            freeItems = Math.min(freeItems, Math.max(0L, perTypeLimit - currentOfType));
        }
        long maxAddForLong = Long.MAX_VALUE - currentOfType;
        return Math.min(freeItems, maxAddForLong);
    }

    private void markDirty() {
        dirty = true;
        if (onChanged != null) {
            onChanged.run();
        } else {
            persist();
        }
    }

    private static long saturatingAdd(long a, long b) {
        long r = a + b;
        return r < 0L ? Long.MAX_VALUE : r;
    }

    private static long saturatingMultiply(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }
}
