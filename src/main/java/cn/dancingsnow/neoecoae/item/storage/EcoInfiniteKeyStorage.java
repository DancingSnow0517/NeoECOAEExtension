package cn.dancingsnow.neoecoae.item.storage;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.CellState;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.SequencedSet;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Shared unbounded source/sink {@link EcoStorageCell} backing both fixed-set infinite resource matrices
 * (e.g., Cobblestone / Water / Lava) and player-partitioned Creative Storage Matrices.
 */
public final class EcoInfiniteKeyStorage implements EcoStorageCell {
    private static final long REPORTED_INFINITE_AMOUNT = Integer.MAX_VALUE;

    private final ItemStack stack;
    private final IEcoStorageCellItem cellItem;
    private final SequencedSet<AEKey> suppliedKeys;

    public EcoInfiniteKeyStorage(ItemStack stack, IEcoStorageCellItem cellItem, Set<AEKey> suppliedKeys) {
        this.stack = stack;
        this.cellItem = cellItem;
        this.suppliedKeys = Collections.unmodifiableSequencedSet(new LinkedHashSet<>(suppliedKeys));
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount > 0L && suppliedKeys.contains(what) ? amount : 0L;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount > 0L && suppliedKeys.contains(what) ? amount : 0L;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (AEKey key : suppliedKeys) {
            out.add(key, REPORTED_INFINITE_AMOUNT);
        }
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
        return suppliedKeys.contains(what);
    }

    @Override
    public Component getDescription() {
        return stack.getHoverName();
    }

    @Override
    public CellState getStatus() {
        return suppliedKeys.isEmpty() ? CellState.EMPTY : CellState.NOT_EMPTY;
    }

    @Override
    public double getIdleDrain() {
        return cellItem.idleDrain();
    }

    @Override
    public void persist() {
        // Unbounded source/sink stores no runtime inventory payload.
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
        return 0L;
    }

    @Override
    public long totalBytes() {
        return Long.MAX_VALUE;
    }

    @Override
    public long usedTypes() {
        return suppliedKeys.size();
    }

    @Override
    public long totalTypes() {
        return Math.max(1L, suppliedKeys.size());
    }

    @Override
    public int priority() {
        Integer p = stack.get(NEDataComponents.CELL_PRIORITY.get());
        return p == null ? 0 : p;
    }

    @Override
    public boolean isInfinite() {
        return true;
    }

    @Override
    public ExactAmount exactAmount(AEKey key) {
        return suppliedKeys.contains(key) ? ExactAmount.of(REPORTED_INFINITE_AMOUNT) : ExactAmount.ZERO;
    }

    @Override
    public boolean isInfiniteStorageEligible() {
        return false;
    }
}
