package cn.dancingsnow.neoecoae.block.entity.storage;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEKey;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import cn.dancingsnow.neoecoae.config.NEServerConfig;
import cn.dancingsnow.neoecoae.util.EcoStorageTransferEngine;
import cn.dancingsnow.neoecoae.util.StorageFilterSlots;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Sole ME cable connection point and IO-Port-style fast-transfer port for an ECO Storage Subsystem.
 *
 * <p>Implements {@link IGridTickable} so it sleeps in {@link EcoStorageMode#STORAGE} mode and wakes
 * immediately when switched to {@link EcoStorageMode#INPUT} or {@link EcoStorageMode#OUTPUT}.
 * High-frequency {@code transferredLastTick} is intentionally non-{@code @DescSynced} and synced only
 * while the Storage Interface UI is open.
 */
public final class EcoStorageInterfaceBlockEntity extends EcoNetworkedBlockEntity
    implements StorageMember, IGridTickable {
    private final IActionSource actionSource = IActionSource.ofMachine(this);
    private final EcoStorageTransferEngine transferEngine = new EcoStorageTransferEngine();

    @Persisted(key = "controller_pos")
    @DescSynced
    private @Nullable BlockPos controllerPos;

    @Persisted(key = "storage_mode")
    @DescSynced
    private EcoStorageMode storageMode = EcoStorageMode.STORAGE;

    @Persisted(key = "ignore_creative_input")
    @DescSynced
    private boolean ignoreCreativeInput = true;

    @Persisted(key = "exclude_storage_buses")
    @DescSynced
    private boolean excludeStorageBuses = true;

    @Persisted(key = "filters")
    @DescSynced
    private StorageFilterSlots filters = StorageFilterSlots.EMPTY;

    @DescSynced
    private boolean syncedOnline = false;

    @DescSynced
    private boolean syncedInfiniteReady = false;

    // High-frequency per-tick telemetry: never @DescSynced; read via open-UI S2C binding only.
    private long transferredLastTick = 0L;

    public EcoStorageInterfaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
            .setFlags(GridFlags.REQUIRE_CHANNEL)
            .setIdlePowerUsage(2.0D)
            .setVisualRepresentation(state.getBlock())
            .addService(IGridTickable.class, this);
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    @Override
    public @Nullable BlockPos controllerPos() {
        return controllerPos;
    }

    @Override
    public void bindController(@Nullable BlockPos pos) {
        BlockPos immutable = pos == null ? null : pos.immutable();
        if ((this.controllerPos == null && immutable == null)
            || (this.controllerPos != null && this.controllerPos.equals(immutable))) {
            return;
        }
        this.controllerPos = immutable;
        this.transferEngine.reset();
        this.transferredLastTick = 0L;
        refreshOnlineState();
        saveChanges();
        wakeTransferTick();
    }

    public EcoStorageMode storageMode() {
        return storageMode;
    }

    public void setStorageMode(EcoStorageMode mode) {
        if (this.storageMode == mode) {
            return;
        }
        this.storageMode = mode;
        this.transferEngine.reset();
        this.transferredLastTick = 0L;
        saveChanges();
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.onStorageModeChanged();
        }
        wakeTransferTick();
    }

    public boolean isIgnoringCreativeInput() {
        return ignoreCreativeInput;
    }

    public void toggleIgnoreCreativeInput() {
        this.ignoreCreativeInput = !this.ignoreCreativeInput;
        this.transferEngine.reset();
        saveChanges();
        wakeTransferTick();
    }

    public boolean isExcludingStorageBuses() {
        return excludeStorageBuses;
    }

    public void toggleExcludeStorageBuses() {
        this.excludeStorageBuses = !this.excludeStorageBuses;
        this.transferEngine.reset();
        saveChanges();
        wakeTransferTick();
    }

    public StorageFilterSlots filters() {
        return filters;
    }

    public void setFilterSlot(int slot, @Nullable AEKey key) {
        StorageFilterSlots updated = this.filters.withSlot(slot, key);
        if (!updated.equals(this.filters)) {
            this.filters = updated;
            this.transferEngine.reset();
            saveChanges();
            wakeTransferTick();
        }
    }

    public long transferredLastTick() {
        return transferredLastTick;
    }

    public boolean isTargetOnline() {
        if (level != null && level.isClientSide()) {
            return syncedOnline;
        }
        EcoStorageSystemBlockEntity host = findController();
        return host != null && host.isMultiblockFormed() && getMainNode().isOnline();
    }

    public void refreshOnlineState() {
        if (level == null || level.isClientSide()) {
            return;
        }
        boolean online = isTargetOnline();
        EcoStorageSystemBlockEntity host = findController();
        boolean infiniteReady = host != null && host.isMultiblockFormed() && host.isInfiniteModeActive();
        if (this.syncedOnline != online || this.syncedInfiniteReady != infiniteReady) {
            this.syncedOnline = online;
            this.syncedInfiniteReady = infiniteReady;
            markForUpdate();
        }
    }

    /**
     * Reports whether the bound Storage Subsystem Host currently has an active L9 Infinite Storage Domain.
     */
    public boolean isInfiniteTransferAvailable() {
        if (level != null && level.isClientSide()) {
            return syncedInfiniteReady;
        }
        EcoStorageSystemBlockEntity host = findController();
        return host != null && host.isMultiblockFormed() && host.isInfiniteModeActive();
    }

    public void wakeTransferTick() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    public @Nullable EcoStorageSystemBlockEntity findController() {
        if (controllerPos == null || level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        if (level.getBlockEntity(controllerPos) instanceof EcoStorageSystemBlockEntity host) {
            return host;
        }
        return null;
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 20, storageMode == EcoStorageMode.STORAGE);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (storageMode == EcoStorageMode.STORAGE) {
            transferredLastTick = 0L;
            return TickRateModulation.SLEEP;
        }
        if (!node.isOnline() || !(level instanceof ServerLevel serverLevel)) {
            transferredLastTick = 0L;
            return TickRateModulation.SLEEP;
        }
        EcoStorageSystemBlockEntity host = findController();
        if (host == null || !host.isMultiblockFormed()) {
            transferredLastTick = 0L;
            return TickRateModulation.SLEEP;
        }
        IGrid grid = node.getGrid();
        boolean fillHost = storageMode == EcoStorageMode.INPUT;
        long moved = transferEngine.transfer(
            grid,
            host.combinedHostStorage(),
            fillHost,
            ignoreCreativeInput,
            excludeStorageBuses,
            actionSource,
            filters,
            serverLevel.getGameTime(),
            NEServerConfig.storageOutputTransferIntervalTicks(),
            NEServerConfig.storageOutputFlushThreshold()
        );
        transferredLastTick = moved;
        if (moved > 0L) {
            host.refreshDriveLedStates();
            return TickRateModulation.URGENT;
        }
        return TickRateModulation.SLOWER;
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        refreshOnlineState();
        if (storageMode != EcoStorageMode.STORAGE) {
            wakeTransferTick();
        }
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            EcoStorageSystemBlockEntity host = findController();
            if (host != null) {
                host.onMemberChunkLoaded(worldPosition);
                host.syncInternalGridLinks();
            } else {
                EcoStorageSystemBlock.tryFormAround(serverLevel, worldPosition);
            }
            refreshOnlineState();
            if (storageMode != EcoStorageMode.STORAGE) {
                wakeTransferTick();
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberChunkUnloaded(worldPosition);
        }
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberBroken(pos);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
