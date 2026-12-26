package cn.dancingsnow.neoecoae.block.entity.storage;

import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import appeng.api.config.Actionable;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoEnergyCellBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageCasingBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageInterfaceBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageVentBlock;
import cn.dancingsnow.neoecoae.content.storage.StorageStructures;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.Transition;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.TransitionKind;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.world.LevelMultiblockRegistry;
import cn.dancingsnow.neoecoae.multiblock.world.LevelWorldView;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Controller block entity for the variable-length, mirrorable ECO Storage Subsystem (L4 / L6 / L9).
 *
 * <p>Extends {@link AENetworkedBlockEntity} and provides {@link IStorageProvider} directly on the host's
 * internal grid node, linking internally to all formed drives, energy cells, vents, casings, and the
 * sole external {@link EcoStorageInterfaceBlockEntity}.
 */
public final class EcoStorageSystemBlockEntity extends EcoNetworkedBlockEntity implements IStorageProvider {
    private final Supplier<EcoTierSpec> tierSupplier;
    private final MultiblockInstance<BlockState> multiblock;
    private final List<IGridConnection> internalConnections = new ArrayList<>();
    private final MEStorage hostStorageView = new CombinedHostStorage();

    @Persisted(key = "priority")
    @DescSynced
    private int priority = 0;

    private boolean disbanding = false;

    public EcoStorageSystemBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState state,
        Supplier<EcoTierSpec> tierSupplier
    ) {
        super(type, pos, state);
        this.tierSupplier = tierSupplier;
        this.multiblock = new MultiblockInstance<>(StorageStructures.storageSystem(tierSupplier.get()), pos);
        this.getMainNode()
            .setIdlePowerUsage(0.0D)
            .setExposedOnSides(Set.of())
            .setVisualRepresentation(state.getBlock())
            .addService(IStorageProvider.class, this);
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    public Direction frontFacing() {
        return getBlockState().getValue(EcoStorageSystemBlock.FACING);
    }

    public boolean isMultiblockFormed() {
        return multiblock.isFormed();
    }

    public boolean isMirrored() {
        StructureOrientation orientation = multiblock.orientation();
        return orientation != null && orientation.mirrored();
    }

    public int driveCount() {
        return multiblock.isFormed() ? multiblock.positionsWithRole(SlotRole.DRIVE).size() : 0;
    }

    public int energyCellCount() {
        return multiblock.isFormed() ? multiblock.positionsWithRole(SlotRole.ENERGY_CELL).size() : 0;
    }

    public List<EcoDriveBlockEntity> mountedDrives() {
        if (level == null || !multiblock.isFormed()) {
            return List.of();
        }
        StructureOrientation orientation = multiblock.orientation();
        List<BlockPos> positions = new ArrayList<>(multiblock.positionsWithRole(SlotRole.DRIVE));
        if (orientation != null) {
            positions.sort(Comparator
                .comparingInt((BlockPos p) -> Math.abs(orientation.worldToLocal(worldPosition, p).getX()))
                .thenComparingInt(p -> -orientation.worldToLocal(worldPosition, p).getY()));
        }
        List<EcoDriveBlockEntity> drives = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoDriveBlockEntity drive) {
                drives.add(drive);
            }
        }
        return drives;
    }

    public @Nullable EcoStorageInterfaceBlockEntity findInterface() {
        if (level == null || !multiblock.isFormed()) {
            return null;
        }
        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.INTERFACE)) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoStorageInterfaceBlockEntity iface) {
                return iface;
            }
        }
        return null;
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return Set.of();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.NONE;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        if (this.priority != priority) {
            this.priority = priority;
            saveChanges();
            IStorageProvider.requestUpdate(getMainNode());
        }
    }

    /**
     * Effective ME mount priority for a matrix mounted inside this host: {@code hostPriority + cellPriorityOffset},
     * saturated to {@link Integer} bounds to prevent signed overflow.
     */
    public static int effectiveMountPriority(int hostPriority, int cellOffset) {
        return (int) Math.clamp((long) hostPriority + (long) cellOffset, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public EcoStorageMode activeStorageMode() {
        EcoStorageInterfaceBlockEntity iface = findInterface();
        return iface != null ? iface.storageMode() : EcoStorageMode.STORAGE;
    }

    public void onStorageModeChanged() {
        syncControllerBlockState();
        IStorageProvider.requestUpdate(getMainNode());
        refreshDriveLedStates();
    }

    /**
     * Direct priority-ordered view over this host's mounted drives, used by the Storage Interface
     * fast-transfer engine while the drives are unmounted from the ME network in INPUT/OUTPUT mode.
     */
    public MEStorage combinedHostStorage() {
        return hostStorageView;
    }

    @Override
    public void mountInventories(IStorageMounts storageMounts) {
        if (!multiblock.isFormed() || activeStorageMode() != EcoStorageMode.STORAGE) {
            return;
        }
        for (EcoDriveBlockEntity drive : mountedDrives()) {
            EcoStorageCell cell = drive.mountedCell(this);
            if (cell != null) {
                storageMounts.mount(cell, effectiveMountPriority(priority, cell.priority()));
            }
        }
    }

    public void onDriveInventoryChanged() {
        IStorageProvider.requestUpdate(getMainNode());
        updateIdlePowerUsage();
        refreshDriveLedStates();
        EcoStorageInterfaceBlockEntity iface = findInterface();
        if (iface != null) {
            iface.wakeTransferTick();
        }
    }

    public void refreshDriveLedStates() {
        if (level == null || level.isClientSide()) {
            return;
        }
        boolean online = multiblock.isFormed() && getMainNode().isOnline();
        for (EcoDriveBlockEntity drive : mountedDrives()) {
            drive.refreshLedState(this, online);
        }
    }

    @Override
    public void onMainNodeStateChanged(appeng.api.networking.IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        refreshDriveLedStates();
    }

    public void recheckStructure(ServerLevel serverLevel) {
        if (disbanding) {
            return;
        }
        var transition = multiblock.recheck(
            new LevelWorldView(serverLevel),
            LevelMultiblockRegistry.forLevel(serverLevel),
            frontFacing()
        );
        handleTransition(serverLevel, transition);
    }

    public void onMemberChunkUnloaded(BlockPos memberPos) {
        multiblock.onMemberChunkUnloaded(memberPos);
    }

    public void onMemberChunkLoaded(BlockPos memberPos) {
        if (level instanceof ServerLevel serverLevel) {
            var transition = multiblock.onMemberChunkLoaded(
                memberPos,
                new LevelWorldView(serverLevel),
                LevelMultiblockRegistry.forLevel(serverLevel),
                frontFacing()
            );
            handleTransition(serverLevel, transition);
        }
    }

    public void onMemberBroken(BlockPos brokenPos) {
        if (disbanding || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        var transition = multiblock.onMemberBroken(brokenPos, LevelMultiblockRegistry.forLevel(serverLevel));
        handleTransition(serverLevel, transition);
    }

    public void syncControllerBlockState() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        EcoStorageInterfaceBlockEntity iface = findInterface();
        EcoStorageMode mode = iface != null ? iface.storageMode() : EcoStorageMode.STORAGE;
        BlockState current = getBlockState();
        BlockState updated = current
            .setValue(EcoStorageSystemBlock.FORMED, multiblock.isFormed())
            .setValue(EcoStorageSystemBlock.MIRRORED, isMirrored())
            .setValue(EcoStorageSystemBlock.STORAGE_MODE, mode);
        if (!updated.equals(current)) {
            serverLevel.setBlock(worldPosition, updated, Block.UPDATE_ALL);
        }
    }

    public void syncInternalGridLinks() {
        if (!(level instanceof ServerLevel serverLevel) || !multiblock.isFormed()) {
            return;
        }
        IGridNode hostNode = getMainNode().getNode();
        if (hostNode == null) {
            return;
        }
        for (BlockPos memberPos : multiblock.members().keySet()) {
            if (memberPos.equals(worldPosition) || !serverLevel.isLoaded(memberPos)) {
                continue;
            }
            if (!(serverLevel.getBlockEntity(memberPos) instanceof AENetworkedBlockEntity memberBe)) {
                continue;
            }
            IGridNode memberNode = memberBe.getMainNode().getNode();
            if (memberNode == null || hasConnectionBetween(hostNode, memberNode)) {
                continue;
            }
            try {
                internalConnections.add(GridHelper.createConnection(hostNode, memberNode));
            } catch (IllegalStateException ignored) {
                // Already linked by another path.
            }
        }
    }

    private void handleTransition(ServerLevel serverLevel, Transition transition) {
        if (transition.kind() == TransitionKind.UNCHANGED) {
            return;
        }
        switch (transition.kind()) {
            case FORMED, RESUMED, RECONFIGURED -> {
                restoreMembers(serverLevel, transition.removedMembers());
                applyFormedMembers(serverLevel, multiblock.members().keySet());
                syncInternalGridLinks();
                syncControllerBlockState();
                updateIdlePowerUsage();
                IStorageProvider.requestUpdate(getMainNode());
                refreshDriveLedStates();
                EcoStorageInterfaceBlockEntity iface = findInterface();
                if (iface != null) {
                    iface.refreshOnlineState();
                    iface.wakeTransferTick();
                }
            }
            case HIBERNATED -> {
                clearInternalGridLinks();
                IStorageProvider.requestUpdate(getMainNode());
                refreshDriveLedStates();
                EcoStorageInterfaceBlockEntity iface = findInterface();
                if (iface != null) {
                    iface.refreshOnlineState();
                }
            }
            case DISBANDED -> {
                clearInternalGridLinks();
                restoreMembers(serverLevel, transition.removedMembers());
                syncControllerBlockState();
                updateIdlePowerUsage();
                IStorageProvider.requestUpdate(getMainNode());
            }
            case UNCHANGED -> {
            }
        }
    }

    private void applyFormedMembers(ServerLevel serverLevel, Set<BlockPos> members) {
        StructureOrientation orientation = multiblock.orientation();
        Direction front = frontFacing();
        Direction back = front.getOpposite();

        for (BlockPos pos : members) {
            if (pos.equals(worldPosition) || !serverLevel.isLoaded(pos)) {
                continue;
            }
            BlockState state = serverLevel.getBlockState(pos);
            BlockState updated = state;

            if (state.getBlock() instanceof EcoStorageCasingBlock) {
                boolean hideHeadCasing = orientation != null
                    && Math.abs(orientation.worldToLocal(worldPosition, pos).getX()) <= 1;
                updated = state
                    .setValue(EcoStorageCasingBlock.FORMED, true)
                    .setValue(EcoStorageCasingBlock.INVISIBLE, hideHeadCasing);
            } else if (state.getBlock() instanceof EcoStorageInterfaceBlock) {
                updated = state.setValue(EcoStorageInterfaceBlock.FORMED, true);
            } else if (state.getBlock() instanceof EcoDriveBlock) {
                updated = state
                    .setValue(EcoDriveBlock.FORMED, true)
                    .setValue(EcoDriveBlock.FACING, front);
            } else if (state.getBlock() instanceof EcoStorageVentBlock) {
                updated = state
                    .setValue(EcoStorageVentBlock.FORMED, true)
                    .setValue(EcoStorageVentBlock.FACING, back);
            } else if (state.getBlock() instanceof EcoEnergyCellBlock) {
                updated = state
                    .setValue(EcoEnergyCellBlock.FORMED, true)
                    .setValue(EcoEnergyCellBlock.FACING, back);
            }

            if (!updated.equals(state)) {
                serverLevel.setBlock(pos, updated, Block.UPDATE_ALL);
            }

            BlockEntity be = serverLevel.getBlockEntity(pos);
            if (be instanceof StorageMember member) {
                member.bindController(worldPosition);
            }
            if (be instanceof EcoEnergyCellBlockEntity energyCell) {
                energyCell.updateFillLevelState();
            }
        }
    }

    private void restoreMembers(ServerLevel serverLevel, Set<BlockPos> removed) {
        for (BlockPos pos : removed) {
            if (pos.equals(worldPosition) || !serverLevel.isLoaded(pos)) {
                continue;
            }
            BlockState state = serverLevel.getBlockState(pos);
            BlockState restored = state;
            if (state.getBlock() instanceof EcoStorageCasingBlock) {
                restored = state
                    .setValue(EcoStorageCasingBlock.FORMED, false)
                    .setValue(EcoStorageCasingBlock.INVISIBLE, false);
            } else if (state.getBlock() instanceof EcoStorageInterfaceBlock) {
                restored = state.setValue(EcoStorageInterfaceBlock.FORMED, false);
            } else if (state.getBlock() instanceof EcoDriveBlock) {
                restored = state.setValue(EcoDriveBlock.FORMED, false);
            } else if (state.getBlock() instanceof EcoStorageVentBlock) {
                restored = state.setValue(EcoStorageVentBlock.FORMED, false);
            } else if (state.getBlock() instanceof EcoEnergyCellBlock) {
                restored = state.setValue(EcoEnergyCellBlock.FORMED, false);
            }
            if (!restored.equals(state)) {
                serverLevel.setBlock(pos, restored, Block.UPDATE_ALL);
            }
            BlockEntity be = serverLevel.getBlockEntity(pos);
            if (be instanceof StorageMember member) {
                member.bindController(null);
            }
            if (be instanceof EcoDriveBlockEntity drive) {
                drive.invalidateCellCache();
            }
            if (be instanceof EcoEnergyCellBlockEntity energyCell) {
                energyCell.updateFillLevelState();
            }
        }
    }

    private void updateIdlePowerUsage() {
        double drain = 0.0D;
        if (multiblock.isFormed()) {
            drain = tier().componentIdlePower();
            for (EcoDriveBlockEntity drive : mountedDrives()) {
                EcoStorageCell cell = drive.mountedCell(this);
                if (cell != null) {
                    drain += cell.getIdleDrain();
                }
            }
        }
        getMainNode().setIdlePowerUsage(drain);
    }

    private void clearInternalGridLinks() {
        for (IGridConnection conn : internalConnections) {
            conn.destroy();
        }
        internalConnections.clear();
    }

    private static boolean hasConnectionBetween(IGridNode a, IGridNode b) {
        for (IGridConnection conn : a.getConnections()) {
            if (conn.getOtherSide(a) == b) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            recheckStructure(serverLevel);
        }
    }

    @Override
    public void onChunkUnloaded() {
        clearInternalGridLinks();
        multiblock.onMemberChunkUnloaded(worldPosition);
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        disbanding = true;
        clearInternalGridLinks();
        if (level instanceof ServerLevel serverLevel) {
            Set<BlockPos> members = Set.copyOf(multiblock.members().keySet());
            multiblock.onMemberBroken(worldPosition, LevelMultiblockRegistry.forLevel(serverLevel));
            restoreMembers(serverLevel, members);
        }
        super.preRemoveSideEffects(pos, state);
    }

    private record PrioritizedCell(EcoStorageCell cell, int effectivePriority) {
    }

    private final class CombinedHostStorage implements MEStorage {
        private List<PrioritizedCell> snapshotDescending() {
            if (!multiblock.isFormed()) {
                return List.of();
            }
            List<EcoDriveBlockEntity> drives = mountedDrives();
            List<PrioritizedCell> cells = new ArrayList<>(drives.size());
            for (EcoDriveBlockEntity drive : drives) {
                EcoStorageCell cell = drive.mountedCell(EcoStorageSystemBlockEntity.this);
                if (cell != null) {
                    cells.add(new PrioritizedCell(cell, effectiveMountPriority(priority, cell.priority())));
                }
            }
            cells.sort((a, b) -> Integer.compare(b.effectivePriority(), a.effectivePriority()));
            return cells;
        }

        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (amount <= 0L) {
                return 0L;
            }
            List<PrioritizedCell> cells = snapshotDescending();
            long remaining = amount;
            List<EcoStorageCell> secondPass = new ArrayList<>(cells.size());
            int index = 0;
            while (index < cells.size() && remaining > 0L) {
                int groupPriority = cells.get(index).effectivePriority();
                secondPass.clear();
                while (index < cells.size() && cells.get(index).effectivePriority() == groupPriority && remaining > 0L) {
                    EcoStorageCell cell = cells.get(index++).cell();
                    if (cell.isPreferredStorageFor(what, source)) {
                        remaining -= cell.insert(what, remaining, mode, source);
                    } else {
                        secondPass.add(cell);
                    }
                }
                for (EcoStorageCell cell : secondPass) {
                    if (remaining <= 0L) {
                        break;
                    }
                    remaining -= cell.insert(what, remaining, mode, source);
                }
            }
            return amount - remaining;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (amount <= 0L) {
                return 0L;
            }
            List<PrioritizedCell> cells = snapshotDescending();
            long remaining = amount;
            // Extract from lowest priority first, matching AE2's NetworkStorage semantics.
            for (int i = cells.size() - 1; i >= 0 && remaining > 0L; i--) {
                remaining -= cells.get(i).cell().extract(what, remaining, mode, source);
            }
            return amount - remaining;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            for (PrioritizedCell entry : snapshotDescending()) {
                entry.cell().getAvailableStacks(out);
            }
        }

        @Override
        public Component getDescription() {
            return getBlockState().getBlock().getName();
        }
    }
}
