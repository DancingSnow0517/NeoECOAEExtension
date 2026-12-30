package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Reusable finite-type, arbitrary-precision ({@link ExactAmount}) storage cell backed by
 * {@link NEDataComponents#UNBOUNDED_CELL_CONTENTS}.
 *
 * <p>Quantity per stored key is unbounded (surviving past {@link Long#MAX_VALUE} with zero
 * {@link java.math.BigInteger} allocation on the fast path), while distinct types remain bounded by
 * {@link EcoCellType#maxTypes()}. This is real stored inventory, never an infinite resource source.</p>
 */
public final class EcoUnboundedStorageCell implements EcoStorageCell {
    private final ItemStack stack;
    private final IEcoStorageCellItem cellItem;
    private final @Nullable Runnable onChanged;
    private final Map<AEKey, ExactAmount> stored = new LinkedHashMap<>();
    private final Set<AEKey> partitionKeys;
    private final List<AEKey> orderedPartitionKeys;
    private final boolean hasPartition;
    private final boolean inverted;
    private final boolean hasVoid;
    private final boolean hasFuzzy;
    private final FuzzyMode fuzzyMode;
    private final KeyedEcoCellType cellType;
    private final AEKeyType keyType;
    private final int maxTypes;
    private final int amountPerByte;

    private boolean dirty = false;

    public EcoUnboundedStorageCell(ItemStack stack, IEcoStorageCellItem cellItem, @Nullable Runnable onChanged) {
        this.stack = stack;
        this.cellItem = cellItem;
        this.onChanged = onChanged;
        this.cellType = KeyedEcoCellType.require(cellItem.cellType());
        this.keyType = this.cellType.keyType();
        this.maxTypes = this.cellType.maxTypes();
        this.amountPerByte = Math.max(1, this.keyType.getAmountPerByte());

        IUpgradeInventory upgrades = cellItem.getUpgrades(stack);
        this.inverted = upgrades.isInstalled(AEItems.INVERTER_CARD);
        this.hasVoid = upgrades.isInstalled(AEItems.VOID_CARD);
        this.hasFuzzy = upgrades.isInstalled(AEItems.FUZZY_CARD);
        this.fuzzyMode = cellItem.getFuzzyMode(stack);

        ConfigInventory config = cellItem.getConfigInventory(stack);
        LinkedHashSet<AEKey> ordered = new LinkedHashSet<>();
        AEKeyType expectedType = this.keyType;
        for (int i = 0; i < config.size(); i++) {
            AEKey key = config.getKey(i);
            if (key != null && key.getType() == expectedType) {
                ordered.add(key);
            }
        }
        this.orderedPartitionKeys = List.copyOf(ordered);
        this.partitionKeys = Set.copyOf(ordered);
        this.hasPartition = !this.partitionKeys.isEmpty();

        EcoUnboundedCellContents saved = stack.get(NEDataComponents.UNBOUNDED_CELL_CONTENTS.get());
        if (saved != null) {
            for (EcoUnboundedCellContents.Entry entry : saved.entries()) {
                if (entry.key().getType() == expectedType && entry.amount().isPositive()) {
                    stored.merge(entry.key(), entry.amount(), ExactAmount::add);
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
        boolean existing = stored.containsKey(what);
        if (!existing && stored.size() >= maxTypes) {
            return hasVoid && hasPartition ? amount : 0L;
        }
        if (mode == Actionable.MODULATE) {
            stored.merge(what, ExactAmount.of(amount), ExactAmount::add);
            markDirty();
        }
        return amount;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (amount <= 0L || what.getType() != keyType) {
            return 0L;
        }
        ExactAmount current = stored.get(what);
        if (current == null || current.isZero()) {
            return 0L;
        }
        long extracted = Math.min(current.toLongClamped(), amount);
        if (mode == Actionable.MODULATE && extracted > 0L) {
            ExactAmount remaining = current.subtract(extracted);
            if (remaining.isZero()) {
                stored.remove(what);
            } else {
                stored.put(what, remaining);
            }
            markDirty();
        }
        return extracted;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (Map.Entry<AEKey, ExactAmount> entry : stored.entrySet()) {
            long visible = entry.getValue().toLongClamped();
            if (visible > 0L) {
                long existing = out.get(entry.getKey());
                long merged = existing + visible;
                out.set(entry.getKey(), merged < 0L ? Long.MAX_VALUE : merged);
            }
        }
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
        if (what.getType() != keyType || !cellItem.isKeyAllowed(stack, what)) {
            return false;
        }
        return (hasPartition && !inverted && matchesPartition(what)) || stored.containsKey(what);
    }

    @Override
    public boolean canFitInsideCell() {
        return stored.isEmpty();
    }

    @Override
    public Component getDescription() {
        return stack.getHoverName();
    }

    public static CellState inspectStatus(ItemStack stack, IEcoStorageCellItem cellItem) {
        EcoUnboundedCellContents saved = stack.get(NEDataComponents.UNBOUNDED_CELL_CONTENTS.get());
        if (saved == null || saved.isEmpty()) {
            return CellState.EMPTY;
        }
        int typeCount = 0;
        KeyedEcoCellType keyedType = KeyedEcoCellType.require(cellItem.cellType());
        AEKeyType expected = keyedType.keyType();
        for (EcoUnboundedCellContents.Entry entry : saved.entries()) {
            if (entry.key().getType() == expected && entry.amount().isPositive()) {
                typeCount++;
            }
        }
        if (typeCount == 0) {
            return CellState.EMPTY;
        }
        return typeCount >= keyedType.maxTypes() ? CellState.TYPES_FULL : CellState.NOT_EMPTY;
    }

    @Override
    public CellState getStatus() {
        if (stored.isEmpty()) {
            return CellState.EMPTY;
        }
        return stored.size() >= maxTypes ? CellState.TYPES_FULL : CellState.NOT_EMPTY;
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
            stack.remove(NEDataComponents.UNBOUNDED_CELL_CONTENTS.get());
        } else {
            List<EcoUnboundedCellContents.Entry> list = new ArrayList<>(stored.size());
            for (Map.Entry<AEKey, ExactAmount> entry : stored.entrySet()) {
                if (entry.getValue().isPositive()) {
                    list.add(new EcoUnboundedCellContents.Entry(entry.getKey(), entry.getValue()));
                }
            }
            if (list.isEmpty()) {
                stack.remove(NEDataComponents.UNBOUNDED_CELL_CONTENTS.get());
            } else {
                stack.set(NEDataComponents.UNBOUNDED_CELL_CONTENTS.get(), new EcoUnboundedCellContents(list));
            }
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
    public ExactAmount exactUsedBytes() {
        if (stored.isEmpty()) {
            return ExactAmount.ZERO;
        }
        ExactAmount totalUnits = ExactAmount.ZERO;
        for (ExactAmount amount : stored.values()) {
            totalUnits = totalUnits.add(amount);
        }
        return totalUnits.divideCeil(ExactAmount.of(amountPerByte));
    }

    @Override
    public long usedBytes() {
        return exactUsedBytes().toLongClamped();
    }

    @Override
    public long totalBytes() {
        return Long.MAX_VALUE;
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
    public boolean isUnboundedCapacity() {
        return true;
    }

    @Override
    public boolean isInfiniteStorageEligible() {
        return false;
    }

    @Override
    public ExactAmount exactAmount(AEKey key) {
        return stored.getOrDefault(key, ExactAmount.ZERO);
    }

    @Override
    public Map<AEKey, ExactAmount> exactEntries() {
        return Map.copyOf(stored);
    }

    @Override
    public List<AEKey> partitionedKeys() {
        return inverted ? List.of() : orderedPartitionKeys;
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

    private void markDirty() {
        dirty = true;
        if (onChanged != null) {
            onChanged.run();
        } else {
            persist();
        }
    }
}
