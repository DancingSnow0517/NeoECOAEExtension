package cn.dancingsnow.neoecoae.block.entity.storage;

import appeng.api.storage.cells.CellState;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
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
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Single-bay ECO Drive block entity holding one {@link IEcoStorageCellItem} storage matrix
 * backed by a NeoForge {@link ItemStacksResourceHandler} managed by LDLib2 ({@code @Persisted} & {@code @DescSynced})
 * and exposed via {@code Capabilities.Item.BLOCK}.
 */
public final class EcoDriveBlockEntity extends StorageMemberBlockEntity {
    @Persisted(key = "cell")
    @DescSynced
    @RequireRerender
    private final DriveCellHandler cellHandler = new DriveCellHandler();

    @DescSynced
    private CellState syncedCellState = CellState.ABSENT;

    @DescSynced
    private boolean syncedOnline = false;

    private @Nullable EcoStorageCell cachedCell;

    public EcoDriveBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public ItemStacksResourceHandler cellHandler() {
        return cellHandler;
    }

    public ItemStack cellStack() {
        persistCachedCell();
        return cellHandler.liveStack();
    }

    public CellState syncedCellState() {
        return syncedCellState;
    }

    public boolean syncedOnline() {
        return syncedOnline;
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
            refreshLedState(null, false);
        }
    }

    public boolean canInsertCell(ItemStack stack) {
        return cellHandler.liveStack().isEmpty()
            && !stack.isEmpty()
            && isCompatibleCellResource(ItemResource.of(stack));
    }

    public void setCellStack(ItemStack next) {
        persistCachedCell();
        cachedCell = null;
        if (next.isEmpty()) {
            cellHandler.set(0, ItemResource.EMPTY, 0);
        } else {
            cellHandler.set(0, ItemResource.of(next), 1);
        }
    }

    /**
     * Opens or returns the active {@link EcoStorageCell} if a compatible matrix is installed for {@code host}.
     */
    public @Nullable EcoStorageCell mountedCell(EcoStorageSystemBlockEntity host) {
        ItemStack stack = cellHandler.liveStack();
        if (stack.isEmpty() || !(stack.getItem() instanceof IEcoStorageCellItem cellItem)) {
            cachedCell = null;
            return null;
        }
        if (!host.tier().supportsComponentTier(cellItem.tier())) {
            cachedCell = null;
            return null;
        }
        if (cachedCell == null) {
            cachedCell = cellItem.openCell(stack, this::onCellMutated);
        }
        return cachedCell;
    }

    public void invalidateCellCache() {
        persistCachedCell();
        cachedCell = null;
    }

    public int cellPriorityOffset() {
        ItemStack stack = cellHandler.liveStack();
        if (stack.isEmpty()) {
            return 0;
        }
        Integer offset = stack.get(NEDataComponents.CELL_PRIORITY.get());
        return offset == null ? 0 : offset;
    }

    public boolean setCellPriorityOffset(int priorityOffset) {
        ItemStack stack = cellHandler.liveStack();
        if (stack.isEmpty() || !(stack.getItem() instanceof IEcoStorageCellItem)) {
            return false;
        }
        int current = cellPriorityOffset();
        if (current == priorityOffset) {
            return false;
        }
        persistCachedCell();
        stack.set(NEDataComponents.CELL_PRIORITY.get(), priorityOffset);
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
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState current = getBlockState();
        boolean has = !cellHandler.liveStack().isEmpty();
        if (current.hasProperty(EcoDriveBlock.HAS_CELL) && current.getValue(EcoDriveBlock.HAS_CELL) != has) {
            level.setBlock(worldPosition, current.setValue(EcoDriveBlock.HAS_CELL, has), Block.UPDATE_ALL);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        invalidateCellCache();
        ItemStack stack = cellHandler.liveStack();
        if (level != null && !level.isClientSide() && !stack.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack.copy());
            cellHandler.set(0, ItemResource.EMPTY, 0);
        }
        super.preRemoveSideEffects(pos, state);
    }

    private final class DriveCellHandler extends ItemStacksResourceHandler {
        private DriveCellHandler() {
            super(1);
        }

        private ItemStack liveStack() {
            return stacks.isEmpty() ? ItemStack.EMPTY : stacks.getFirst();
        }

        private void clearSilently() {
            if (!stacks.isEmpty()) {
                stacks.set(0, ItemStack.EMPTY);
            }
        }

        @Override
        public void serialize(ValueOutput output) {
            persistCachedCell();
            super.serialize(output);
        }

        @Override
        public void deserialize(ValueInput input) {
            cachedCell = null;
            clearSilently();
            super.deserialize(input);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return index == 0 && isCompatibleCellResource(resource);
        }

        @Override
        protected int getCapacity(int index, ItemResource resource) {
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
        protected void onContentsChanged(int index, ItemStack previousContents) {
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
    }
}
