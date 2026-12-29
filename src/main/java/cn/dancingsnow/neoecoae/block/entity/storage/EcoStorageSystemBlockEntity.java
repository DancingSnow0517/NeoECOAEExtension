package cn.dancingsnow.neoecoae.block.entity.storage;

import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import appeng.api.config.Actionable;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoEnergyCellBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageCasingBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageInterfaceBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageVentBlock;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.content.storage.StorageStructures;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.Transition;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.TransitionKind;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.world.LevelMultiblockRegistry;
import cn.dancingsnow.neoecoae.multiblock.world.LevelWorldView;
import cn.dancingsnow.neoecoae.multiblock.world.MultiblockGridLinks;
import cn.dancingsnow.neoecoae.storage.infinite.EcoInfiniteStorageData;
import cn.dancingsnow.neoecoae.storage.infinite.EcoInfiniteStorageDomains;
import cn.dancingsnow.neoecoae.storage.infinite.EcoInfiniteStorageView;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DropSaved;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;
import org.jspecify.annotations.Nullable;

/**
 * Controller block entity for the variable-length, mirrorable ECO Storage Subsystem (L4 / L6 / L9).
 *
 * <p>Extends {@link AENetworkedBlockEntity} and provides {@link IStorageProvider} directly on the host's
 * internal grid node, linking internally to all formed drives, energy cells, vents, casings, and the
 * sole external {@link EcoStorageInterfaceBlockEntity}.
 */
public final class EcoStorageSystemBlockEntity extends EcoNetworkedBlockEntity implements IStorageProvider {
    public static final int INFINITE_COMPONENT_REQUIRED = 64;
    public static final int INFINITE_REQUIRED_DISKS = 12;

    private final Supplier<EcoTierSpec> tierSupplier;
    private final MultiblockInstance<BlockState> multiblock;
    private final MEStorage hostStorageView = new CombinedHostStorage();

    @Persisted(key = "priority")
    @DescSynced
    private int priority = 0;

    /**
     * Number of repeatable storage slices formed (low-frequency topology integer synced only on structure transitions).
     * Combined with {@code FORMED}, {@code FACING}, and {@code MIRRORED}, allows both server and client to resolve
     * every mounted {@link EcoDriveBlockEntity} and {@link EcoEnergyCellBlockEntity} deterministically.
     */
    @DescSynced
    private int syncedRepeats = 0;

    @Persisted(key = "infinite_domain_id")
    @DropSaved
    @DescSynced
    private @Nullable UUID infiniteDomainId;

    @Persisted(key = "infinite_claim_token")
    @DropSaved
    private @Nullable UUID infiniteClaimToken;

    @DescSynced
    private boolean infiniteModeActive = false;

    @DescSynced
    private int infiniteMissingDisks = 0;

    private @Nullable EcoInfiniteStorageData activeInfiniteData;
    private @Nullable MEStorage activeInfiniteView;
    private long infiniteGeneration = 0L;

    private ItemStack infiniteComponents = ItemStack.EMPTY;

    @Persisted(key = "infinite_components")
    @DescSynced
    private final ItemStackResourceHandler infiniteComponentSlot = new ItemStackResourceHandler() {
        @Override
        protected ItemStack getStack() {
            return infiniteComponents;
        }

        @Override
        protected void setStack(ItemStack stack) {
            infiniteComponents = stack;
        }

        @Override
        protected boolean isValid(ItemResource resource) {
            return !resource.isEmpty()
                && tierSupplier.get().supportsFeature(EcoFeature.INFINITE_STORAGE)
                && resource.getItem() == StorageContent.ECO_INFINITE_CELL_COMPONENT.get();
        }

        @Override
        protected int getCapacity(ItemResource resource) {
            return INFINITE_COMPONENT_REQUIRED;
        }

        @Override
        protected void onRootCommit(ItemStack originalState) {
            if (disbanding) {
                return;
            }
            saveChanges();
            markForUpdate();
            refreshInfiniteStorageMode();
        }
    };

    private boolean disbanding = false;

    public record InfiniteChannelStats(Identifier channelId, long storedTypes, ExactAmount usedBytes) {
        public static final Codec<InfiniteChannelStats> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("c").forGetter(InfiniteChannelStats::channelId),
            Codec.LONG.fieldOf("t").forGetter(InfiniteChannelStats::storedTypes),
            ExactAmount.CODEC.fieldOf("b").forGetter(InfiniteChannelStats::usedBytes)
        ).apply(i, InfiniteChannelStats::new));
    }

    /**
     * Open-UI-only telemetry snapshot of this Storage Subsystem's own energy cells, idle drain,
     * and (when L9 Infinite Storage Mode is active) exact domain byte/type usage per channel.
     */
    public record HostSnapshot(
        double storedEnergy,
        double maxEnergy,
        double idleDrain,
        boolean infiniteActive,
        ExactAmount infiniteUsedBytes,
        List<InfiniteChannelStats> infiniteChannels
    ) {
        public static final HostSnapshot EMPTY = new HostSnapshot(0.0D, 0.0D, 0.0D, false, ExactAmount.ZERO, List.of());

        public static final Codec<HostSnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("s").forGetter(HostSnapshot::storedEnergy),
            Codec.DOUBLE.fieldOf("m").forGetter(HostSnapshot::maxEnergy),
            Codec.DOUBLE.fieldOf("d").forGetter(HostSnapshot::idleDrain),
            Codec.BOOL.optionalFieldOf("i", false).forGetter(HostSnapshot::infiniteActive),
            ExactAmount.CODEC.optionalFieldOf("ib", ExactAmount.ZERO).forGetter(HostSnapshot::infiniteUsedBytes),
            InfiniteChannelStats.CODEC.listOf().optionalFieldOf("ic", List.of()).forGetter(HostSnapshot::infiniteChannels)
        ).apply(i, HostSnapshot::new));
    }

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
        if (level != null && level.isClientSide()) {
            BlockState state = getBlockState();
            return state.hasProperty(EcoStorageSystemBlock.FORMED) && state.getValue(EcoStorageSystemBlock.FORMED);
        }
        return multiblock.isFormed();
    }

    public boolean isMirrored() {
        if (level != null && level.isClientSide()) {
            BlockState state = getBlockState();
            return state.hasProperty(EcoStorageSystemBlock.MIRRORED) && state.getValue(EcoStorageSystemBlock.MIRRORED);
        }
        StructureOrientation orientation = multiblock.orientation();
        return orientation != null && orientation.mirrored();
    }

    public int driveCount() {
        if (level != null && level.isClientSide()) {
            return isMultiblockFormed() ? syncedRepeats * 3 : 0;
        }
        return multiblock.isFormed() ? multiblock.positionsWithRole(SlotRole.DRIVE).size() : 0;
    }

    public int energyCellCount() {
        if (level != null && level.isClientSide()) {
            return isMultiblockFormed() ? syncedRepeats * 2 : 0;
        }
        return multiblock.isFormed() ? multiblock.positionsWithRole(SlotRole.ENERGY_CELL).size() : 0;
    }

    public List<EcoDriveBlockEntity> mountedDrives() {
        if (level == null || !isMultiblockFormed()) {
            return List.of();
        }
        if (level.isClientSide()) {
            if (syncedRepeats <= 0) {
                return List.of();
            }
            StructureOrientation orientation = StructureOrientation.of(frontFacing(), isMirrored());
            List<EcoDriveBlockEntity> drives = new ArrayList<>(syncedRepeats * 3);
            for (int i = 0; i < syncedRepeats; i++) {
                int localX = -2 - i;
                for (int y = 1; y >= -1; y--) {
                    BlockPos pos = orientation.localToWorld(worldPosition, new BlockPos(localX, y, 0));
                    if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoDriveBlockEntity drive) {
                        drives.add(drive);
                    }
                }
            }
            return drives;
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

    public List<EcoEnergyCellBlockEntity> mountedEnergyCells() {
        if (level == null || !isMultiblockFormed()) {
            return List.of();
        }
        if (level.isClientSide()) {
            if (syncedRepeats <= 0) {
                return List.of();
            }
            StructureOrientation orientation = StructureOrientation.of(frontFacing(), isMirrored());
            List<EcoEnergyCellBlockEntity> cells = new ArrayList<>(syncedRepeats * 2);
            for (int i = 0; i < syncedRepeats; i++) {
                int localX = -2 - i;
                for (int y : new int[]{1, -1}) {
                    BlockPos pos = orientation.localToWorld(worldPosition, new BlockPos(localX, y, 1));
                    if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoEnergyCellBlockEntity cell) {
                        cells.add(cell);
                    }
                }
            }
            return cells;
        }
        List<EcoEnergyCellBlockEntity> cells = new ArrayList<>();
        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.ENERGY_CELL)) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoEnergyCellBlockEntity cell) {
                cells.add(cell);
            }
        }
        return cells;
    }

    public @Nullable EcoStorageInterfaceBlockEntity findInterface() {
        if (level == null || !isMultiblockFormed()) {
            return null;
        }
        if (level.isClientSide()) {
            StructureOrientation orientation = StructureOrientation.of(frontFacing(), isMirrored());
            BlockPos pos = orientation.localToWorld(worldPosition, new BlockPos(1, 0, 1));
            return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoStorageInterfaceBlockEntity iface
                ? iface
                : null;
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
            markForUpdate();
            IStorageProvider.requestUpdate(getMainNode());
        }
    }

    public void changePriority(int delta) {
        int next = (int) Math.clamp((long) this.priority + (long) delta, Integer.MIN_VALUE, Integer.MAX_VALUE);
        setPriority(next);
    }

    public ItemStackResourceHandler infiniteComponentSlot() {
        return infiniteComponentSlot;
    }

    public boolean supportsInfiniteStorage() {
        return tier().supportsFeature(EcoFeature.INFINITE_STORAGE);
    }

    public boolean hasRequiredInfiniteComponents() {
        return supportsInfiniteStorage()
            && infiniteComponentSlot.getAmountAsLong(0) >= INFINITE_COMPONENT_REQUIRED
            && infiniteComponentSlot.getResource(0).getItem() == StorageContent.ECO_INFINITE_CELL_COMPONENT.get();
    }

    public boolean isInfiniteModeActive() {
        return infiniteModeActive;
    }

    public int infiniteMissingDisks() {
        return infiniteMissingDisks;
    }

    public @Nullable UUID infiniteDomainId() {
        return infiniteDomainId;
    }

    public @Nullable EcoInfiniteStorageData activeInfiniteData() {
        return infiniteModeActive ? activeInfiniteData : null;
    }

    /**
     * Evaluates L9 Infinite Storage Mode qualification:
     * formed L9 host + 64 {@code ECO_INFINITE_CELL_COMPONENT} + at least 12 empty standard L9 matrices.
     * Creates or verifies the world-owned {@link EcoInfiniteStorageData} domain on activation, and exits
     * cleanly without losing any persisted domain contents if any requirement is no longer met.
     */
    public void refreshInfiniteStorageMode() {
        if (!(level instanceof ServerLevel serverLevel) || disbanding || isRemoved()) {
            return;
        }
        List<EcoDriveBlockEntity> drives = multiblock.isFormed() ? mountedDrives() : List.of();
        if (!supportsInfiniteStorage()) {
            publishInfiniteState(drives, Set.of(), false, 0);
            return;
        }

        Set<EcoDriveBlockEntity> candidates = new HashSet<>();
        if (multiblock.isFormed()) {
            for (EcoDriveBlockEntity drive : drives) {
                if (drive.isEmptyInfiniteCandidate(this)) {
                    candidates.add(drive);
                }
            }
        }
        int missing = multiblock.isFormed() ? Math.max(0, INFINITE_REQUIRED_DISKS - candidates.size()) : 0;
        boolean eligible = multiblock.isFormed()
            && hasRequiredInfiniteComponents()
            && candidates.size() >= INFINITE_REQUIRED_DISKS;

        if (eligible && activeInfiniteData == null) {
            ensureInfiniteDomainMounted(serverLevel);
        }

        boolean nextActive = eligible && activeInfiniteData != null;
        publishInfiniteState(drives, nextActive ? candidates : Set.of(), nextActive, missing);
    }

    private void ensureInfiniteDomainMounted(ServerLevel serverLevel) {
        MinecraftServer server = serverLevel.getServer();
        GlobalPos hostLocation = GlobalPos.of(serverLevel.dimension(), worldPosition);
        UUID boundAtLocation = EcoInfiniteStorageDomains.claims(server).domainAt(hostLocation);
        UUID savedId = infiniteDomainId;
        if (boundAtLocation != null && !boundAtLocation.equals(savedId)) {
            savedId = boundAtLocation;
            infiniteDomainId = boundAtLocation;
            saveChanges();
        }
        if (savedId != null) {
            EcoInfiniteStorageDomains.MountedDomain opened = EcoInfiniteStorageDomains.openAndVerify(
                server,
                savedId,
                infiniteClaimToken,
                hostLocation
            );
            if (opened != null) {
                activeInfiniteData = opened.data();
                if (!Objects.equals(opened.domainId(), infiniteDomainId)
                    || !Objects.equals(opened.claimToken(), infiniteClaimToken)) {
                    infiniteDomainId = opened.domainId();
                    infiniteClaimToken = opened.claimToken();
                    saveChanges();
                    markForUpdate();
                }
            }
        } else {
            EcoInfiniteStorageDomains.MountedDomain created = EcoInfiniteStorageDomains.createAndBind(server, hostLocation);
            if (created != null) {
                activeInfiniteData = created.data();
                infiniteDomainId = created.domainId();
                infiniteClaimToken = created.claimToken();
                saveChanges();
                markForUpdate();
            }
        }
    }

    private void publishInfiniteState(
        List<EcoDriveBlockEntity> drives,
        Set<EcoDriveBlockEntity> members,
        boolean nextActive,
        int nextMissing
    ) {
        boolean membershipChanged = false;
        for (EcoDriveBlockEntity drive : drives) {
            boolean shouldBeMember = members.contains(drive);
            if (drive.isInfiniteMember() != shouldBeMember) {
                drive.setInfiniteMember(shouldBeMember);
                membershipChanged = true;
            }
        }
        boolean activeChanged = this.infiniteModeActive != nextActive;
        boolean missingChanged = this.infiniteMissingDisks != nextMissing;
        if (!activeChanged && !missingChanged && !membershipChanged) {
            return;
        }
        if (activeChanged) {
            infiniteGeneration++;
            this.infiniteModeActive = nextActive;
            if (nextActive && activeInfiniteData != null) {
                final EcoInfiniteStorageData boundData = activeInfiniteData;
                final long issuedGen = infiniteGeneration;
                this.activeInfiniteView = new EcoInfiniteStorageView(
                    boundData,
                    getBlockState().getBlock().getName(),
                    () -> !disbanding
                        && !isRemoved()
                        && infiniteModeActive
                        && activeInfiniteData == boundData
                        && infiniteGeneration == issuedGen
                        && multiblock.isFormed()
                        && hasRequiredInfiniteComponents()
                );
            } else {
                this.activeInfiniteView = null;
            }
        }
        this.infiniteMissingDisks = nextMissing;
        IStorageProvider.requestUpdate(getMainNode());
        updateIdlePowerUsage();
        refreshDriveLedStates();
        markForUpdate();
        EcoStorageInterfaceBlockEntity iface = findInterface();
        if (iface != null) {
            iface.refreshOnlineState();
            iface.wakeTransferTick();
        }
    }

    private static Identifier resolveChannelId(AEKeyType keyType) {
        for (var entry : NERegistries.ECO_CELL_TYPE.entrySet()) {
            EcoCellType cellType = entry.getValue();
            if (cellType.keyType().equals(keyType)) {
                return entry.getKey().identifier();
            }
        }
        return keyType.getId();
    }

    public @Nullable EcoDriveBlockEntity findMountedDrive(BlockPos drivePos) {
        for (EcoDriveBlockEntity drive : mountedDrives()) {
            if (drive.getBlockPos().equals(drivePos)) {
                return drive;
            }
        }
        return null;
    }

    public int getCellPriorityOffset(BlockPos drivePos) {
        EcoDriveBlockEntity drive = findMountedDrive(drivePos);
        return drive == null ? 0 : drive.cellPriorityOffset();
    }

    public boolean setCellPriorityOffset(BlockPos drivePos, int priorityOffset) {
        EcoDriveBlockEntity drive = findMountedDrive(drivePos);
        return drive != null && drive.setCellPriorityOffset(priorityOffset);
    }

    public boolean changeCellPriorityOffset(BlockPos drivePos, int delta) {
        EcoDriveBlockEntity drive = findMountedDrive(drivePos);
        if (drive == null) {
            return false;
        }
        int next = (int) Math.clamp((long) drive.cellPriorityOffset() + (long) delta, Integer.MIN_VALUE, Integer.MAX_VALUE);
        return drive.setCellPriorityOffset(next);
    }

    /**
     * Computes live energy storage strictly from this Storage Subsystem's own {@link EcoEnergyCellBlockEntity}
     * members, idle power usage, and (when L9 Infinite Storage Mode is active) exact domain channel stats.
     */
    public HostSnapshot snapshotHost() {
        if (!isMultiblockFormed()) {
            return HostSnapshot.EMPTY;
        }
        double stored = 0.0D;
        double max = 0.0D;
        for (EcoEnergyCellBlockEntity cell : mountedEnergyCells()) {
            stored += cell.getAECurrentPower();
            max += cell.getAEMaxPower();
        }
        double drain = computeIdlePowerUsage();
        if (!infiniteModeActive || activeInfiniteData == null) {
            return new HostSnapshot(stored, max, drain, false, ExactAmount.ZERO, List.of());
        }
        List<EcoInfiniteStorageData.ChannelUsage> usages = activeInfiniteData.channelUsages();
        List<InfiniteChannelStats> channels = new ArrayList<>(usages.size());
        for (EcoInfiniteStorageData.ChannelUsage usage : usages) {
            channels.add(new InfiniteChannelStats(
                resolveChannelId(usage.keyType()),
                usage.storedTypes(),
                usage.usedBytes()
            ));
        }
        return new HostSnapshot(
            stored,
            max,
            drain,
            true,
            activeInfiniteData.totalUsedBytes(),
            List.copyOf(channels)
        );
    }

    public double computeIdlePowerUsage() {
        if (!isMultiblockFormed()) {
            return 0.0D;
        }
        double drain = tier().componentIdlePower();
        for (EcoDriveBlockEntity drive : mountedDrives()) {
            EcoStorageCell cell = drive.mountedCell(this);
            if (cell != null) {
                drain += cell.getIdleDrain();
            }
        }
        return drain;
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
        if (infiniteModeActive && activeInfiniteView != null) {
            storageMounts.mount(activeInfiniteView, priority);
        }
        for (EcoDriveBlockEntity drive : mountedDrives()) {
            if (drive.isInfiniteMember()) {
                continue;
            }
            EcoStorageCell cell = drive.mountedCell(this);
            if (cell != null) {
                storageMounts.mount(cell, effectiveMountPriority(priority, cell.priority()));
            }
        }
    }

    public void onDriveInventoryChanged() {
        refreshInfiniteStorageMode();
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
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        if (multiblock.isFormed()) {
            IStorageProvider.requestUpdate(getMainNode());
        }
        refreshDriveLedStates();
        EcoStorageInterfaceBlockEntity iface = findInterface();
        if (iface != null) {
            iface.refreshOnlineState();
            iface.wakeTransferTick();
        }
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
            clearInternalGridLinks();
            return;
        }
        boolean changed = MultiblockGridLinks.syncInternalLinks(
            serverLevel,
            worldPosition,
            getMainNode().getNode(),
            multiblock.members().keySet()
        );
        if (changed) {
            updateIdlePowerUsage();
            IStorageProvider.requestUpdate(getMainNode());
            refreshDriveLedStates();
            EcoStorageInterfaceBlockEntity iface = findInterface();
            if (iface != null) {
                iface.refreshOnlineState();
                iface.wakeTransferTick();
            }
        }
    }

    private void handleTransition(ServerLevel serverLevel, Transition transition) {
        switch (transition.kind()) {
            case FORMED, RESUMED, RECONFIGURED -> {
                syncedRepeats = multiblock.positionsWithRole(SlotRole.DRIVE).size() / 3;
                restoreMembers(serverLevel, transition.removedMembers());
                applyFormedMembers(serverLevel, multiblock.members().keySet());
                syncInternalGridLinks();
                syncControllerBlockState();
                refreshInfiniteStorageMode();
                updateIdlePowerUsage();
                IStorageProvider.requestUpdate(getMainNode());
                refreshDriveLedStates();
                markForUpdate();
                EcoStorageInterfaceBlockEntity iface = findInterface();
                if (iface != null) {
                    iface.refreshOnlineState();
                    iface.wakeTransferTick();
                }
            }
            case HIBERNATED -> {
                clearInternalGridLinks();
                deactivateInfiniteRuntime();
                IStorageProvider.requestUpdate(getMainNode());
                refreshDriveLedStates();
                EcoStorageInterfaceBlockEntity iface = findInterface();
                if (iface != null) {
                    iface.refreshOnlineState();
                }
            }
            case DISBANDED -> {
                syncedRepeats = 0;
                clearInternalGridLinks();
                deactivateInfiniteRuntime();
                restoreMembers(serverLevel, transition.removedMembers());
                syncControllerBlockState();
                updateIdlePowerUsage();
                IStorageProvider.requestUpdate(getMainNode());
                markForUpdate();
            }
            case UNCHANGED -> {
                if (multiblock.isFormed()) {
                    syncInternalGridLinks();
                }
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
        getMainNode().setIdlePowerUsage(computeIdlePowerUsage());
    }

    private void clearInternalGridLinks() {
        MultiblockGridLinks.clearInternalLinks(getMainNode().getNode());
    }

    private void deactivateInfiniteRuntime() {
        infiniteGeneration++;
        infiniteModeActive = false;
        infiniteMissingDisks = 0;
        activeInfiniteView = null;
        activeInfiniteData = null;
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            recheckStructure(serverLevel);
            syncInternalGridLinks();
            refreshInfiniteStorageMode();
            if (multiblock.isFormed()) {
                updateIdlePowerUsage();
                IStorageProvider.requestUpdate(getMainNode());
                refreshDriveLedStates();
                EcoStorageInterfaceBlockEntity iface = findInterface();
                if (iface != null) {
                    iface.refreshOnlineState();
                    iface.wakeTransferTick();
                }
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        clearInternalGridLinks();
        deactivateInfiniteRuntime();
        multiblock.onMemberChunkUnloaded(worldPosition);
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        disbanding = true;
        clearInternalGridLinks();
        deactivateInfiniteRuntime();
        if (level instanceof ServerLevel serverLevel) {
            if (infiniteDomainId != null) {
                EcoInfiniteStorageDomains.releaseClaim(
                    serverLevel.getServer(),
                    infiniteDomainId,
                    GlobalPos.of(serverLevel.dimension(), pos)
                );
            }
            if (!infiniteComponents.isEmpty()) {
                ItemStack drop = infiniteComponents.copy();
                infiniteComponents = ItemStack.EMPTY;
                Containers.dropItemStack(
                    serverLevel,
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5,
                    drop
                );
            }
            Set<BlockPos> members = Set.copyOf(multiblock.members().keySet());
            multiblock.onMemberBroken(worldPosition, LevelMultiblockRegistry.forLevel(serverLevel));
            restoreMembers(serverLevel, members);
        }
        super.preRemoveSideEffects(pos, state);
    }

    private record PrioritizedStorage(MEStorage storage, int effectivePriority) {
    }

    private final class CombinedHostStorage implements MEStorage {
        private List<PrioritizedStorage> snapshotDescending() {
            if (!multiblock.isFormed()) {
                return List.of();
            }
            List<EcoDriveBlockEntity> drives = mountedDrives();
            List<PrioritizedStorage> targets = new ArrayList<>(drives.size() + 1);
            if (infiniteModeActive && activeInfiniteView != null) {
                targets.add(new PrioritizedStorage(activeInfiniteView, priority));
            }
            for (EcoDriveBlockEntity drive : drives) {
                if (drive.isInfiniteMember()) {
                    continue;
                }
                EcoStorageCell cell = drive.mountedCell(EcoStorageSystemBlockEntity.this);
                if (cell != null) {
                    targets.add(new PrioritizedStorage(cell, effectiveMountPriority(priority, cell.priority())));
                }
            }
            targets.sort((a, b) -> Integer.compare(b.effectivePriority(), a.effectivePriority()));
            return targets;
        }

        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (amount <= 0L) {
                return 0L;
            }
            List<PrioritizedStorage> targets = snapshotDescending();
            long remaining = amount;
            List<MEStorage> secondPass = new ArrayList<>(targets.size());
            int index = 0;
            while (index < targets.size() && remaining > 0L) {
                int groupPriority = targets.get(index).effectivePriority();
                secondPass.clear();
                while (index < targets.size() && targets.get(index).effectivePriority() == groupPriority && remaining > 0L) {
                    MEStorage target = targets.get(index++).storage();
                    if (target.isPreferredStorageFor(what, source)) {
                        remaining -= target.insert(what, remaining, mode, source);
                    } else {
                        secondPass.add(target);
                    }
                }
                for (MEStorage target : secondPass) {
                    if (remaining <= 0L) {
                        break;
                    }
                    remaining -= target.insert(what, remaining, mode, source);
                }
            }
            return amount - remaining;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (amount <= 0L) {
                return 0L;
            }
            List<PrioritizedStorage> targets = snapshotDescending();
            long remaining = amount;
            // Extract from lowest priority first, matching AE2's NetworkStorage semantics.
            for (int i = targets.size() - 1; i >= 0 && remaining > 0L; i--) {
                remaining -= targets.get(i).storage().extract(what, remaining, mode, source);
            }
            return amount - remaining;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            for (PrioritizedStorage entry : snapshotDescending()) {
                entry.storage().getAvailableStacks(out);
            }
        }

        @Override
        public Component getDescription() {
            return getBlockState().getBlock().getName();
        }
    }
}
