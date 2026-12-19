package cn.dancingsnow.neoecoae.blocks.entity.storage;

import cn.dancingsnow.neoecoae.api.power.ECOPowerRole;

import appeng.api.networking.IGridNodeListener;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ISaveProvider;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.gui.storage.StoragePriority;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IECOCellWorkbenchDrive;
import cn.dancingsnow.neoecoae.blocks.storage.ECODriveBlock;
import cn.dancingsnow.neoecoae.storage.infinite.ECOInfiniteStorageMember;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster;
import cn.dancingsnow.neoecoae.storage.DeferredCellPersistence;
import cn.dancingsnow.neoecoae.storage.ECOCellMutationBatch;
import cn.dancingsnow.neoecoae.util.CellHostItemHandler;
import cn.dancingsnow.neoecoae.util.ICellHost;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.LazyManaged;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.RequireRerender;
import com.lowdragmc.lowdraglib2.syncdata.holder.blockentity.ISyncPersistRPCBlockEntity;
import com.lowdragmc.lowdraglib2.syncdata.storage.FieldManagedStorage;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class ECODriveBlockEntity extends cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity<cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster, ECODriveBlockEntity>
    implements ISyncPersistRPCBlockEntity, IStorageProvider, ICellHost, ISaveProvider, DeferredCellPersistence,
        IECOCellWorkbenchDrive {
    private boolean infiniteCandidate;
    private boolean qualificationDirty = true;
    private boolean legacyCellPending;
    private boolean chunkUnloaded = true;

    @Getter
    private final FieldManagedStorage syncStorage = new FieldManagedStorage(this);

    @Getter
    private final CellHostItemHandler itemHandler = new CellHostItemHandler(this);

    @Persisted
    @LazyManaged
    private ItemStack cellStack = ItemStack.EMPTY;

    // Publish a replacement rather than letting LDLib inspect the live inventory from its worker thread.
    @DescSynced
    @RequireRerender
    private volatile ItemStack renderedCell = ItemStack.EMPTY;
    @Getter
    @DescSynced
    private volatile boolean infiniteMember;

    // UI requests identify this installation, independently of mutable or transient item components.
    // Recreated on load; no persistent disk data or save migration is needed.
    @Getter
    private UUID cellInteractionId = UUID.randomUUID();

    @Getter
    @DescSynced
    private boolean mounted = false;
    @Getter
    @DescSynced
    private boolean online = false;
    @Getter
    @DescSynced
    private CellState cellState = CellState.ABSENT;
    // At most one persistence notification is pending per drive.
    private final java.util.concurrent.atomic.AtomicBoolean persistenceNotifyQueued =
            new java.util.concurrent.atomic.AtomicBoolean();
    @Nullable
    private ItemStack cachedCellStack;
    @Nullable
    private IECOStorageCell cachedCellInventory;

    public ECODriveBlockEntity(
        BlockEntityType<ECODriveBlockEntity> type,
        BlockPos pos,
        BlockState blockState
    ) {
        super(type, pos, blockState, cn.dancingsnow.neoecoae.multiblock.calculator.NEStorageClusterCalculator::new);
        getMainNode().addService(IStorageProvider.class, this);
    }

    /**
     * The installed cell. Server-side, contents whose component write was deferred to the end of the tick are
     * written first, so callers always see current components and may copy or move the stack.
     */
    @Override
    @Nullable
    public ItemStack getCellStack() {
        if (level != null && level.isClientSide()) return renderedCell.isEmpty() ? null : renderedCell;
        flushPendingCellWrites();
        return cellStack == null || cellStack.isEmpty() ? null : cellStack;
    }

    private void updateRenderedCell() {
        var item = cellStack == null || cellStack.isEmpty() ? null : cellStack.getItem();
        if (item == null) renderedCell = ItemStack.EMPTY;
        else if (renderedCell.isEmpty() || !renderedCell.is(item)) renderedCell = new ItemStack(item);
    }

    @Override
    public void setChanged() {
        if (level instanceof ServerLevel serverLevel && serverLevel.getServer().isSameThread()) {
            updateRenderedCell();
        }
        super.setChanged();
    }

    void setInfiniteOccupied(boolean occupied) {
        if (infiniteMember == occupied) return;
        infiniteMember = occupied;
        markForUpdate();
    }

    void invalidateInfiniteQualification() { qualificationDirty = true; }

    boolean refreshInfiniteQualification(ECOStorageSystemBlockEntity host) {
        if (getStorageController() != host || !(isInstalledStorageAvailable() || hasLoadedBuiltInCell(host))) return false;
        if (!qualificationDirty) return infiniteCandidate;
        qualificationDirty = false;
        try {
            infiniteCandidate = !legacyCellPending
                    && ECOStorageCells.isEmptyInfiniteCandidate(cellStack, this, host.getTier(), cachedCellInventory);
        } catch (RuntimeException failure) {
            infiniteCandidate = false;
            host.storageFaults().report("disk qualification " + worldPosition, failure.toString(), host.getLevel().getGameTime(), failure);
        }
        return infiniteCandidate;
    }

    private boolean hasLoadedBuiltInCell(ECOStorageSystemBlockEntity host) {
        if (isRemoved() || !(host.getLevel() instanceof ServerLevel server) || (level != null && level != server)
                || !host.getMainNode().isReady() || cellStack == null || cellStack.isEmpty()
                || canExtractCell() || getBuiltInCellForDisplay() != cellStack) return false;
        BlockPos hostPos = host.getBlockPos();
        var chunk = server.getChunkSource().getChunkNow(hostPos.getX() >> 4, hostPos.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(hostPos) == host;
    }

    private void infiniteCellContentsChanged() {
        var controller = getStorageController();
        if (controller == null || !controller.getTier().supportsFeature(cn.dancingsnow.neoecoae.api.capability.ECOFeature.INFINITE_STORAGE_HOST)
                || !isInstalledStorageAvailable()) return;
        boolean wasCandidate = infiniteCandidate;
        qualificationDirty = true;
        if (wasCandidate != refreshInfiniteQualification(controller)) controller.invalidateInfiniteMembers();
    }

    /** Writes cell contents deferred to the end of the tick; required before the stack is read, saved or moved. */
    public void flushPendingCellWrites() {
        if (level != null && !level.isClientSide()) {
            ECOCellMutationBatch.flushDeferred(this);
        }
    }

    @Override
    public boolean neoecoae$canDeferCellPersistence() {
        if (!(level instanceof ServerLevel serverLevel) || serverLevel.getServer() == null || isRemoved()) {
            return false;
        }
        return !isServerStopping() && serverLevel.getServer().isSameThread();
    }

    @Override
    public void neoecoae$onCellContentsChanged(cn.dancingsnow.neoecoae.storage.ECOStorageCell cell) {
        if (cell != cachedCellInventory || !neoecoae$canDeferCellPersistence()) return;
        var controller = getStorageController();
        infiniteCellContentsChanged();
        if (controller != null) controller.storageInterfaceTransfer().cellContentsChanged(cell);
    }

    @Override
    public void setCellStack(@Nullable ItemStack cellStack) {
        if (!canExtractCell()) {
            return;
        }
        if (cellStack != null && (cellStack.isEmpty() || !isItemValid(cellStack))) return;
        // The outgoing stack must carry every accepted transfer before it leaves this drive.
        flushPendingCellWrites();
        ECOStorageSystemBlockEntity controller = getStorageController();
        upgradeLegacyCell();
        ECOStorageCells.releaseCellInventory(this.cellStack, this);
        this.cellStack = cellStack == null ? ItemStack.EMPTY : cellStack;
        legacyCellPending = false;
        cellInteractionId = UUID.randomUUID();
        invalidateCellInventoryCache();
        ECOStorageCells.onCellInstalled(this.cellStack, this);
        upgradeLegacyCell();
        if (getLevel() != null && !isServerStopping()) {
            BlockState state = getBlockState();
            BlockState newState = state.setValue(ECODriveBlock.HAS_CELL, !this.cellStack.isEmpty());
            if (newState != state) {
                getLevel().setBlockAndUpdate(getBlockPos(), newState);
            }
        }
        updateState();
        if (controller != null) controller.driveConfigurationChanged(this);
        setChanged();
        if (controller != null) controller.refreshStorageConfiguration();
    }

    @Nullable
    public ItemStack getInstalledCellStack() {
        return cellStack;
    }

    boolean isInstalledStorageAvailable() {
        return !chunkUnloaded && !isRemoved() && level instanceof ServerLevel server
                && server.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4) != null;
    }

    private void onTransferAvailabilityChanged() {
        if (!(level instanceof ServerLevel)) return;
        var controller = getStorageController();
        if (controller != null) controller.driveStorageAvailabilityChanged();
    }

    public boolean replaceCellFromHostMenu(@Nullable ItemStack expected, @Nullable ItemStack replacement) {
        if (!isInstalledStorageAvailable() || cellStack != (expected == null ? ItemStack.EMPTY : expected) || expected == replacement) return false;
        try {
            if (expected != null && !expected.isEmpty()) {
                flushPendingCellWrites();
                var inventory = getCellInventory();
                if (inventory != null) inventory.persist();
            }
            setCellStack(replacement);
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Failed to update the storage disk at {}", getBlockPos(), failure);
        }
        return cellStack == (replacement == null ? ItemStack.EMPTY : replacement);
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        ECOStorageSystemBlockEntity controller = getStorageController();
        if (controller != null && !controller.canInsertStorageCell(stack)) return false;
        return ECOStorageCells.isCellHandled(stack);
    }

    @Override
    public boolean canExtractCell() {
        return getCellExtractionBlockReason() == CellExtractionBlockReason.NONE;
    }

    @Override
    @Nullable
    public Component getCellExtractionBlockReasonText() {
        CellExtractionBlockReason reason = getCellExtractionBlockReason();
        return reason == CellExtractionBlockReason.NONE ? null : Component.translatable(reason.translationKey());
    }

    /** Shared by manual interaction and automation; querying this never releases ownership. */
    public CellExtractionBlockReason getCellExtractionBlockReason() {
        return CellExtractionBlockReason.NONE;
    }

    public enum CellExtractionBlockReason {
        NONE(""),
        @Deprecated INFINITE_MIGRATION("gui.neoecoae.storage.cell.extraction_denied"),
        @Deprecated INFINITE_MEMBER("gui.neoecoae.storage.cell.extraction_denied");

        private final String translationKey;

        CellExtractionBlockReason(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public boolean isLockedByInfiniteMode() { return false; }

    private void updateState() {
        if (isServerStopping()) {
            return;
        }
        updateCellState();
        double power = 256;
        if (cluster instanceof NEStorageCluster storageCluster && storageCluster.getController() != null) {
            IECOTier mainTier = storageCluster.getController().getTier();
            IECOStorageCell cellInventory = getCellInventory();
            if (cellInventory != null && mainTier.compareTo(cellInventory.getTier()) >= 0) {
                power += cellInventory.getIdleDrain();
            }
        }
        applyIdlePower(ECOPowerRole.STORAGE_DRIVE, 256, power - 256);
        IStorageProvider.requestUpdate(getMainNode());
    }

    @Override
    public void scheduleRenderUpdate() {
        markForClientUpdate();
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        flushPendingCellWrites();
        if (cellStack != null && !cellStack.isEmpty()) {
            upgradeLegacyCell();
            drops.add(cellStack);
        }
    }

    @Nullable
    public IECOStorageCell getCellInventory() {
        if (cellStack == null || cellStack.isEmpty()) {
            invalidateCellInventoryCache();
            return null;
        }
        if (legacyCellPending || infiniteMember && cachedCellStack != cellStack) return null;
        return loadCellInventory();
    }

    @Nullable
    public IECOStorageCell loadCellInventory() {
        if (cellStack == null || cellStack.isEmpty()) return null;
        if (cachedCellStack != cellStack) {
            cachedCellStack = cellStack;
            cachedCellInventory = ECOStorageCells.getCellInventory(cellStack, this);
        }
        return cachedCellInventory;
    }

    private void invalidateCellInventoryCache() {
        cachedCellStack = null;
        cachedCellInventory = null;
        qualificationDirty = true;
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloaded = true;
        onTransferAvailabilityChanged();
        flushPendingCellWrites();
        ECOStorageCells.releaseCellInventory(cellStack, this);
        invalidateCellInventoryCache();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        chunkUnloaded = true;
        onTransferAvailabilityChanged();
        flushPendingCellWrites();
        ECOStorageCells.releaseCellInventory(cellStack, this);
        invalidateCellInventoryCache();
        super.setRemoved();
    }

    @Override
    public void saveAdditional(net.minecraft.world.level.storage.ValueOutput data) {
        // Chunk saves serialize the cell stack; deferred contents must be in its components first.
        flushPendingCellWrites();
        super.saveAdditional(data);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        flushPendingCellWrites();
        updateRenderedCell();
        return super.getUpdateTag(registries);
    }

    @Override
    public void mountInventories(IStorageMounts storageMounts) {
        var controller = getStorageController();
        if (controller != null && isInstalledStorageAvailable() && !infiniteMember && !legacyCellPending
                && !controller.isStorageInterfaceTransferMode()) {
            IECOStorageCell inventory = getCellInventory();
            if (inventory != null && controller.getTier().compareTo(inventory.getTier()) >= 0) {
                int priority = StoragePriority.mountPriority(
                    controller.getStoragePriority(), getConfiguredCellPriority());
                storageMounts.mount(inventory, priority);
                mounted = true;
                updateCellState();
                return;
            }
        }
        mounted = false;
        updateCellState();
    }

    @Override
    public void updateCluster(@Nullable NEStorageCluster next) {
        var previous = getStorageController();
        qualificationDirty = true;
        super.updateCluster(next);
        var current = getStorageController();
        if (previous != null && previous != current) previous.driveStorageAvailabilityChanged();
        if (current != null) current.driveStorageAvailabilityChanged();
    }

    @Override
    public void onReady() {
        chunkUnloaded = false;
        ECOStorageCells.onCellInstalled(cellStack, this);
        upgradeLegacyCell();
        super.onReady();
        onTransferAvailabilityChanged();
        updateState();
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        if (isServerStopping()) {
            return;
        }
        super.onMainNodeStateChanged(reason);
        online = getMainNode().isOnline();
        setChanged();
    }

    @Override
    public void notifyPersistence() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        var server = serverLevel.getServer();
        // Shutdown still saves dirty chunks. Never submit the server thread's own final write to a stopped executor.
        if (server.isSameThread()) {
            CellState previous = cellState;
            if (!server.isStopped()) updateCellState();
            serverLevel.blockEntityChanged(getBlockPos());
            if (!server.isStopped() && previous != cellState) markForUpdate();
            return;
        }
        if (server.isStopped() || !persistenceNotifyQueued.compareAndSet(false, true)) return;
        try {
            server.executeIfPossible(() -> {
                persistenceNotifyQueued.set(false);
                notifyPersistence();
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            persistenceNotifyQueued.set(false);
        }
    }

    private void updateCellState() {
        if (level == null || level.isClientSide()) {
            return;
        }
        IECOStorageCell cellInventory = getCellInventory();
        cellState = cellInventory == null ? CellState.ABSENT : cellInventory.getStatus();
    }

    @Nullable
    public ECOStorageSystemBlockEntity getStorageController() {
        return cluster instanceof NEStorageCluster storageCluster ? storageCluster.getController() : null;
    }

    @Override
    public int getConfiguredCellPriority() {
        return cellStack == null ? 0 : cn.dancingsnow.neoecoae.storage.ECOStorageCellSettings.priority(cellStack);
    }

    @Override
    public void setConfiguredCellPriority(int priority) {
        if (cellStack == null || !cn.dancingsnow.neoecoae.storage.ECOStorageCellSettings.canConfigure(cellStack)) return;
        if (getCellInventory() instanceof cn.dancingsnow.neoecoae.storage.bulk.ECOBulkStorageCell bulk) {
            bulk.setConfiguredStoragePriority(priority);
        } else {
            cn.dancingsnow.neoecoae.storage.ECOStorageCellSettings.setPriority(cellStack, priority);
        }
        onCellConfigurationChanged();
        var controller = getStorageController();
        if (controller != null) controller.refreshStorageConfiguration();
    }

    /** Flush balances before replacing the handler that cached the old partition and upgrade settings. */
    public void reloadCellConfiguration() {
        if (level == null || level.isClientSide()) return;
        flushPendingCellWrites();
        if (cachedCellInventory != null) cachedCellInventory.persist();
        ECOStorageCells.releaseCellInventory(cellStack, this);
        invalidateCellInventoryCache();
        onCellConfigurationChanged();
        var controller = getStorageController();
        if (controller != null) controller.refreshStorageConfiguration();
    }

    /** Persists an in-place CellConfig mutation and refreshes this drive's AE2 storage mount. */
    public void onCellConfigurationChanged() {
        if (level == null || level.isClientSide()) {
            return;
        }
        qualificationDirty = true;
        var host = getStorageController();
        if (host != null) host.driveConfigurationChanged(this);
        updateCellState();
        setChanged();
        markForUpdate();
        IStorageProvider.requestUpdate(getMainNode());
        if (host != null) host.invalidateInfiniteMembers();
    }

    @Override
    public void saveChanges() {
        if (cachedCellInventory != null) cachedCellInventory.persist();
        infiniteCellContentsChanged();
        notifyPersistence();
    }

    boolean legacyCellPending() { return legacyCellPending; }

    void upgradeLegacyCell() {
        if (!(level instanceof ServerLevel server) || !server.getServer().isSameThread() || cellStack == null) return;
        var controller = getStorageController();
        boolean pending = ECOInfiniteStorageMember.prepareCell(server, this, cellStack,
                controller == null ? null : controller.infiniteDomainId());
        if (pending != legacyCellPending) {
            legacyCellPending = pending;
            qualificationDirty = true;
            setChanged();
        }
    }
}
