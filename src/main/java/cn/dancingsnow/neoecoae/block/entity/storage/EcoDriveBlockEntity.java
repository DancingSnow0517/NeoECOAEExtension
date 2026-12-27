package cn.dancingsnow.neoecoae.block.entity.storage;

import appeng.api.storage.cells.CellState;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.RequireRerender;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Single-bay ECO Drive block entity holding one {@link IEcoStorageCellItem} storage matrix
 * backed by a NeoForge {@link ItemStackResourceHandler} managed by LDLib2 ({@code @Persisted} & {@code @DescSynced})
 * and exposed via {@code Capabilities.Item.BLOCK}.
 */
public final class EcoDriveBlockEntity extends StorageMemberBlockEntity {
    private ItemStack cellStack = ItemStack.EMPTY;

    @Persisted(key = "cell")
    @DescSynced
    @RequireRerender
    private final DriveCellHandler cellHandler = new DriveCellHandler();

    @DescSynced
    private CellState syncedCellState = CellState.ABSENT;

    @DescSynced
    private boolean syncedOnline = false;

    @DescSynced
    private boolean syncedInfiniteMember = false;

    private @Nullable EcoStorageCell cachedCell;

    public EcoDriveBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public ItemStackResourceHandler cellHandler() {
        return cellHandler;
    }

    public ItemStack cellStack() {
        persistCachedCell();
        return cellStack;
    }

    public CellState syncedCellState() {
        return syncedCellState;
    }

    public boolean syncedOnline() {
        return syncedOnline;
    }

    public boolean isInfiniteMember() {
        return syncedInfiniteMember;
    }

    public void setInfiniteMember(boolean member) {
        if (this.syncedInfiniteMember != member) {
            this.syncedInfiniteMember = member;
            markForUpdate();
        }
    }

    /**
     * Returns {@code true} when this drive currently holds an empty standard L9 storage matrix eligible
     * to serve as one of the 12 required members of an L9 Infinite Storage Domain.
     */
    public boolean isEmptyInfiniteCandidate(EcoStorageSystemBlockEntity host) {
        if (!host.supportsInfiniteStorage()) {
            return false;
        }
        if (cellStack.isEmpty() || !(cellStack.getItem() instanceof IEcoStorageCellItem cellItem)) {
            return false;
        }
        if (!cellItem.isInfiniteStorageEligible() || !cellItem.tier().supportsFeature(EcoFeature.INFINITE_STORAGE)) {
            return false;
        }
        EcoStorageCell cell = mountedCell(host);
        return cell != null && cell.usedTypes() == 0L && cell.usedBytes() == 0L;
    }

    public boolean isMounted() {
        return controllerPos() != null;
    }

    /**
     * Updates the low-frequency client-synced LED fields only when online or fill state changes.
     */
    public void refreshLedState(@Nullable EcoStorageSystemBlockEntity host, boolean online) {
        if (level == null || level.isClientSide()) {
            return;
        }
        CellState nextState = CellState.ABSENT;
        if (host != null) {
            EcoStorageCell cell = mountedCell(host);
            if (cell != null) {
                nextState = cell.getStatus();
            }
        }
        boolean nextOnline = host != null && online;
        if (this.syncedCellState != nextState || this.syncedOnline != nextOnline) {
            this.syncedCellState = nextState;
            this.syncedOnline = nextOnline;
            markForUpdate();
        }
    }

    @Override
    public void bindController(@Nullable BlockPos pos) {
        super.bindController(pos);
        if (pos == null) {
            setInfiniteMember(false);
            refreshLedState(null, false);
        }
    }

    public boolean canInsertCell(ItemStack stack) {
        return cellStack.isEmpty()
            && !stack.isEmpty()
            && isCompatibleCellResource(ItemResource.of(stack));
    }

    public void setCellStack(ItemStack next) {
        persistCachedCell();
        cellStack = next.isEmpty() ? ItemStack.EMPTY : next.copyWithCount(1);
        onCellSlotChanged();
    }

    /**
     * Opens or returns the active {@link EcoStorageCell} if a compatible matrix is installed for {@code host}.
     */
    public @Nullable EcoStorageCell mountedCell(EcoStorageSystemBlockEntity host) {
        if (cellStack.isEmpty() || !(cellStack.getItem() instanceof IEcoStorageCellItem cellItem)) {
            cachedCell = null;
            return null;
        }
        if (!host.tier().supportsComponentTier(cellItem.tier())) {
            cachedCell = null;
            return null;
        }
        if (cachedCell == null) {
            cachedCell = cellItem.openCell(cellStack, this::onCellMutated);
        }
        return cachedCell;
    }

    public void invalidateCellCache() {
        persistCachedCell();
        cachedCell = null;
    }

    public int cellPriorityOffset() {
        if (cellStack.isEmpty()) {
            return 0;
        }
        Integer offset = cellStack.get(NEDataComponents.CELL_PRIORITY.get());
        return offset == null ? 0 : offset;
    }

    public boolean setCellPriorityOffset(int priorityOffset) {
        if (cellStack.isEmpty() || !(cellStack.getItem() instanceof IEcoStorageCellItem)) {
            return false;
        }
        int current = cellPriorityOffset();
        if (current == priorityOffset) {
            return false;
        }
        persistCachedCell();
        cellStack.set(NEDataComponents.CELL_PRIORITY.get(), priorityOffset);
        reloadCellConfiguration();
        return true;
    }

    /**
     * Rebuilds the mounted cell inventory view after partition, fuzzy mode, upgrade, or priority edits.
     */
    public void reloadCellConfiguration() {
        persistCachedCell();
        cachedCell = null;
        saveChanges();
        markForUpdate();
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.onDriveInventoryChanged();
        }
    }

    private void persistCachedCell() {
        if (cachedCell != null) {
            cachedCell.persist();
        }
    }

    private void onCellMutated() {
        persistCachedCell();
        saveChanges();
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.refreshInfiniteStorageMode();
            refreshLedState(host, host.isMultiblockFormed() && host.getMainNode().isOnline());
        }
    }

    private boolean isCompatibleCellResource(ItemResource resource) {
        if (resource.isEmpty() || !(resource.getItem() instanceof IEcoStorageCellItem cellItem)) {
            return false;
        }
        EcoStorageSystemBlockEntity host = findController();
        return host == null || host.tier().supportsComponentTier(cellItem.tier());
    }

    private void syncHasCellState() {
        if (level == null || level.isClientSide() || isRemoved()) {
            return;
        }
        BlockState current = level.getBlockState(worldPosition);
        boolean has = !cellStack.isEmpty();
        if (current.getBlock() instanceof EcoDriveBlock
            && current.hasProperty(EcoDriveBlock.HAS_CELL)
            && current.getValue(EcoDriveBlock.HAS_CELL) != has) {
            level.setBlock(worldPosition, current.setValue(EcoDriveBlock.HAS_CELL, has), Block.UPDATE_ALL);
        }
    }

    private void onCellSlotChanged() {
        cachedCell = null;
        syncHasCellState();
        saveChanges();
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.onDriveInventoryChanged();
        } else {
            refreshLedState(null, false);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        invalidateCellCache();
        if (level != null && !level.isClientSide() && !cellStack.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, cellStack.copy());
            cellStack = ItemStack.EMPTY;
        }
        super.preRemoveSideEffects(pos, state);
    }

    private final class DriveCellHandler extends ItemStackResourceHandler {
        @Override
        protected ItemStack getStack() {
            return cellStack;
        }

        @Override
        protected void setStack(ItemStack stack) {
            cellStack = stack;
        }

        @Override
        public void serialize(ValueOutput output) {
            persistCachedCell();
            super.serialize(output);
        }

        @Override
        public void deserialize(ValueInput input) {
            cachedCell = null;
            super.deserialize(input);
        }

        @Override
        protected boolean isValid(ItemResource resource) {
            return isCompatibleCellResource(resource);
        }

        @Override
        protected int getCapacity(ItemResource resource) {
            return 1;
        }

        @Override
        public ItemResource getResource(int index) {
            persistCachedCell();
            return super.getResource(index);
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            persistCachedCell();
            return super.extract(index, resource, amount, transaction);
        }

        @Override
        protected void onRootCommit(ItemStack originalState) {
            onCellSlotChanged();
        }
    }
}
