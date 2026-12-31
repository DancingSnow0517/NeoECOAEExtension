package cn.dancingsnow.neoecoae.block.entity.computation;

import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.events.GridCraftingCpuChange;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AECableType;
import appeng.crafting.CraftingLink;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationCasingBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationCoolingControllerBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationDriveBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationInterfaceBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationNetworkSwitchBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationSystemBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationThreadingCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationTransmitterBlock;
import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import cn.dancingsnow.neoecoae.computation.ComputationCapabilitySnapshot;
import cn.dancingsnow.neoecoae.computation.EcoComputationLogicalNetwork;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpuHost;
import cn.dancingsnow.neoecoae.content.computation.ComputationStructures;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingFrequency;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.Transition;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.world.LevelMultiblockRegistry;
import cn.dancingsnow.neoecoae.multiblock.world.LevelWorldView;
import cn.dancingsnow.neoecoae.multiblock.world.MultiblockGridLinks;
import cn.dancingsnow.neoecoae.ui.computation.ComputationHostPanel;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Controller block entity for the ECO Computation Subsystem (L4 / L6 / L9).
 *
 * <p>Manages variable-length mirrorable multiblock formation, internal AE2 grid links, Flash
 * Crystal Matrix drive bays, Threading Core CPU slots, optional L9 network switch pooling, and
 * open-UI telemetry snapshots.</p>
 */
public final class EcoComputationSystemBlockEntity extends EcoNetworkedBlockEntity implements EcoCraftingCpuHost {
    private static final int MAX_BUILD_LENGTH = ComputationStructures.MAX_REPEATS;

    public record ActiveJobInfo(
        int index,
        ItemStack outputItem,
        long outputAmount,
        long startItems,
        long remainingItems,
        long reservedBytes,
        boolean suspended,
        boolean cantStoreItems
    ) {
        public static final Codec<ActiveJobInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("idx").forGetter(ActiveJobInfo::index),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("item", ItemStack.EMPTY).forGetter(ActiveJobInfo::outputItem),
            Codec.LONG.fieldOf("amt").forGetter(ActiveJobInfo::outputAmount),
            Codec.LONG.fieldOf("st").forGetter(ActiveJobInfo::startItems),
            Codec.LONG.fieldOf("rm").forGetter(ActiveJobInfo::remainingItems),
            Codec.LONG.fieldOf("rb").forGetter(ActiveJobInfo::reservedBytes),
            Codec.BOOL.fieldOf("sp").forGetter(ActiveJobInfo::suspended),
            Codec.BOOL.fieldOf("cs").forGetter(ActiveJobInfo::cantStoreItems)
        ).apply(i, ActiveJobInfo::new));
    }

    public record ColumnInfo(
        int upperParallelTier,
        int threadingTier,
        int lowerParallelTier
    ) {
        public static final Codec<ColumnInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("u").forGetter(ColumnInfo::upperParallelTier),
            Codec.INT.fieldOf("t").forGetter(ColumnInfo::threadingTier),
            Codec.INT.fieldOf("l").forGetter(ColumnInfo::lowerParallelTier)
        ).apply(i, ColumnInfo::new));
    }

    public record CoreMetrics(
        boolean formed,
        boolean mirrored,
        boolean online,
        boolean endgameActive,
        boolean allowSubstitutions,
        boolean cyclePlanning,
        boolean fastPlanner,
        int networkFrequency,
        int networkMultiplier,
        int normalSwitches,
        int highEnergySwitches,
        int selectionModeOrdinal,
        int columnCount
    ) {
        public static final CoreMetrics EMPTY =
            new CoreMetrics(false, false, false, false, false, true, true, 1, 1, 0, 0, 0, 0);

        public static final Codec<CoreMetrics> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("f").forGetter(CoreMetrics::formed),
            Codec.BOOL.fieldOf("m").forGetter(CoreMetrics::mirrored),
            Codec.BOOL.fieldOf("on").forGetter(CoreMetrics::online),
            Codec.BOOL.fieldOf("eg").forGetter(CoreMetrics::endgameActive),
            Codec.BOOL.optionalFieldOf("sub", false).forGetter(CoreMetrics::allowSubstitutions),
            Codec.BOOL.optionalFieldOf("cyc", true).forGetter(CoreMetrics::cyclePlanning),
            Codec.BOOL.optionalFieldOf("fst", true).forGetter(CoreMetrics::fastPlanner),
            Codec.INT.fieldOf("nf").forGetter(CoreMetrics::networkFrequency),
            Codec.INT.fieldOf("nm").forGetter(CoreMetrics::networkMultiplier),
            Codec.INT.fieldOf("ns").forGetter(CoreMetrics::normalSwitches),
            Codec.INT.fieldOf("hs").forGetter(CoreMetrics::highEnergySwitches),
            Codec.INT.fieldOf("sm").forGetter(CoreMetrics::selectionModeOrdinal),
            Codec.INT.fieldOf("cc").forGetter(CoreMetrics::columnCount)
        ).apply(i, CoreMetrics::new));
    }

    public record CapacityMetrics(
        long totalBytes,
        long usedBytes,
        long availableBytes,
        int activeThreads,
        int maxThreads,
        int coProcessors,
        int fullCoProcessors
    ) {
        public static final CapacityMetrics EMPTY = new CapacityMetrics(0L, 0L, 0L, 0, 0, 0, 0);

        public static final Codec<CapacityMetrics> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("tb").forGetter(CapacityMetrics::totalBytes),
            Codec.LONG.fieldOf("ub").forGetter(CapacityMetrics::usedBytes),
            Codec.LONG.fieldOf("ab").forGetter(CapacityMetrics::availableBytes),
            Codec.INT.fieldOf("at").forGetter(CapacityMetrics::activeThreads),
            Codec.INT.fieldOf("mt").forGetter(CapacityMetrics::maxThreads),
            Codec.INT.fieldOf("cp").forGetter(CapacityMetrics::coProcessors),
            Codec.INT.fieldOf("fc").forGetter(CapacityMetrics::fullCoProcessors)
        ).apply(i, CapacityMetrics::new));
    }

    public record HostSnapshot(
        CoreMetrics core,
        CapacityMetrics capacity,
        List<String> endgameBlockers,
        List<ActiveJobInfo> jobs,
        List<ColumnInfo> columns
    ) {
        public static final HostSnapshot EMPTY = new HostSnapshot(
            CoreMetrics.EMPTY, CapacityMetrics.EMPTY, List.of("host_count"), List.of(), List.of()
        );

        public static final Codec<HostSnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
            CoreMetrics.CODEC.fieldOf("core").forGetter(HostSnapshot::core),
            CapacityMetrics.CODEC.fieldOf("cap").forGetter(HostSnapshot::capacity),
            Codec.STRING.listOf().fieldOf("blk").forGetter(HostSnapshot::endgameBlockers),
            ActiveJobInfo.CODEC.listOf().fieldOf("jobs").forGetter(HostSnapshot::jobs),
            ColumnInfo.CODEC.listOf().optionalFieldOf("cols", List.of()).forGetter(HostSnapshot::columns)
        ).apply(i, HostSnapshot::new));
    }

    private final Supplier<EcoTierSpec> tierSupplier;
    private final MultiblockInstance<BlockState> multiblock;
    private final IActionSource actionSource = IActionSource.ofMachine(this);
    private final Map<ICraftingPlan, EcoCraftingCpu> activeCpusByPlan = new IdentityHashMap<>();
    private final EcoCraftingCpu placeholderCpu;

    private @Nullable EcoComputationLogicalNetwork logicalNetwork;

    @Persisted(key = "network_frequency")
    @DescSynced
    private int networkFrequency = 1;

    @Persisted(key = "cpu_selection_mode")
    @DescSynced
    private CpuSelectionMode cpuSelectionMode = CpuSelectionMode.ANY;

    @Persisted(key = "allow_substitutions")
    @DescSynced
    private boolean allowSubstitutions = false;

    @Persisted(key = "cycle_planning")
    @DescSynced
    private boolean cyclePlanning = true;

    @Persisted(key = "fast_planner")
    @DescSynced
    private boolean fastPlanner = true;

    @DescSynced
    private boolean syncedFormed = false;

    @DescSynced
    private boolean syncedMirrored = false;

    @DescSynced
    private int syncedRepeats = 0;

    @DescSynced
    private long[] syncedUpperDrives = new long[0];

    @DescSynced
    private long[] syncedLowerDrives = new long[0];

    public EcoComputationSystemBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState state,
        Supplier<EcoTierSpec> tierSupplier
    ) {
        super(type, pos, state);
        this.tierSupplier = tierSupplier;
        this.multiblock = new MultiblockInstance<>(ComputationStructures.computationSystem(tierSupplier.get()), pos);
        this.placeholderCpu = EcoCraftingCpu.placeholder(this);
        this.getMainNode()
            .setIdlePowerUsage(tierSupplier.get().componentIdlePower())
            .setExposedOnSides(Set.of())
            .setVisualRepresentation(state.getBlock());
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    public Direction frontFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(EcoComputationSystemBlock.FACING)
            ? state.getValue(EcoComputationSystemBlock.FACING)
            : Direction.NORTH;
    }

    public boolean isMultiblockFormed() {
        if (level != null && level.isClientSide()) {
            return syncedFormed;
        }
        return multiblock.isFormed();
    }

    public boolean isMirrored() {
        if (level != null && level.isClientSide()) {
            return syncedMirrored;
        }
        return multiblock.isFormed()
            && multiblock.orientation() != null
            && multiblock.orientation().mirrored();
    }

    public int columnCount() {
        if (level != null && level.isClientSide()) {
            return syncedRepeats;
        }
        return multiblock.isFormed() ? multiblock.repeats() : 0;
    }

    public int networkFrequency() {
        return EcoCraftingFrequency.normalize(networkFrequency);
    }

    public void setNetworkFrequency(int freq) {
        int normalized = EcoCraftingFrequency.normalize(freq);
        if (this.networkFrequency == normalized) {
            return;
        }
        this.networkFrequency = normalized;
        saveChanges();
        markForUpdate();
        if (level instanceof ServerLevel) {
            EcoComputationLogicalNetwork.refresh(this);
            notifyGridCpuChange();
        }
    }

    @Override
    public CpuSelectionMode cpuSelectionMode() {
        return cpuSelectionMode;
    }

    public void setCpuSelectionMode(CpuSelectionMode mode) {
        if (logicalNetwork != null) {
            logicalNetwork.broadcastSelectionMode(mode);
            return;
        }
        applyNetworkCpuSelectionMode(mode);
    }

    public void cycleCpuSelectionMode() {
        setCpuSelectionMode(switch (cpuSelectionMode) {
            case ANY -> CpuSelectionMode.PLAYER_ONLY;
            case PLAYER_ONLY -> CpuSelectionMode.MACHINE_ONLY;
            case MACHINE_ONLY -> CpuSelectionMode.ANY;
        });
    }

    public void applyNetworkCpuSelectionMode(CpuSelectionMode mode) {
        if (this.cpuSelectionMode == mode) {
            return;
        }
        this.cpuSelectionMode = mode;
        saveChanges();
        markForUpdate();
        notifyGridCpuChange();
    }

    public boolean canBeAutoSelectedFor(IActionSource src) {
        return switch (cpuSelectionMode) {
            case ANY -> true;
            case PLAYER_ONLY -> src.player().isPresent();
            case MACHINE_ONLY -> src.player().isEmpty();
        };
    }

    public boolean isPreferredFor(IActionSource src) {
        return switch (cpuSelectionMode) {
            case ANY -> false;
            case PLAYER_ONLY -> src.player().isPresent();
            case MACHINE_ONLY -> src.player().isEmpty();
        };
    }

    public boolean hasNormalNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(EcoComputationSystemBlock.NETWORK_SWITCH)
            && state.getValue(EcoComputationSystemBlock.NETWORK_SWITCH);
    }

    public boolean hasHighEnergyNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(EcoComputationSystemBlock.HIGH_ENERGY_NETWORK_SWITCH)
            && state.getValue(EcoComputationSystemBlock.HIGH_ENERGY_NETWORK_SWITCH);
    }

    public boolean hasNetworkSwitch() {
        return hasNormalNetworkSwitch() || hasHighEnergyNetworkSwitch();
    }

    public void setLogicalNetwork(@Nullable EcoComputationLogicalNetwork net) {
        this.logicalNetwork = net;
    }

    public @Nullable EcoComputationLogicalNetwork logicalNetwork() {
        return logicalNetwork;
    }

    public boolean isNetworkRepresentative() {
        return logicalNetwork == null || logicalNetwork.isLeader(this);
    }

    public EcoCraftingCpu placeholderCpu() {
        return placeholderCpu;
    }

    // =========================================================================
    // Mounted Member Accessors
    // =========================================================================

    public List<EcoComputationDriveBlockEntity> upperDrives() {
        return resolveDrives(syncedUpperDrives, false);
    }

    public List<EcoComputationDriveBlockEntity> lowerDrives() {
        return resolveDrives(syncedLowerDrives, true);
    }

    private List<EcoComputationDriveBlockEntity> resolveDrives(long[] synced, boolean lower) {
        if (level == null) {
            return List.of();
        }
        if (level.isClientSide()) {
            List<EcoComputationDriveBlockEntity> result = new ArrayList<>(synced.length);
            for (long packed : synced) {
                BlockPos pos = BlockPos.of(packed);
                if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoComputationDriveBlockEntity drive) {
                    result.add(drive);
                }
            }
            return result;
        }
        if (!multiblock.isFormed()) {
            return List.of();
        }
        List<BlockPos> positions = new ArrayList<>();
        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.DRIVE)) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoComputationDriveBlockEntity drive) {
                if (drive.resolveIsLowerDrive() == lower) {
                    positions.add(pos);
                }
            }
        }
        positions.sort(Comparator.comparingDouble(p -> p.distSqr(worldPosition)));
        List<EcoComputationDriveBlockEntity> result = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (level.getBlockEntity(pos) instanceof EcoComputationDriveBlockEntity drive) {
                result.add(drive);
            }
        }
        return result;
    }

    public List<EcoComputationThreadingCoreBlockEntity> threadingCores() {
        if (level == null || !multiblock.isFormed()) {
            return List.of();
        }
        List<BlockPos> positions = new ArrayList<>(multiblock.positionsWithRole(SlotRole.THREADING_CORE));
        positions.sort(Comparator.comparingDouble(p -> p.distSqr(worldPosition)));
        List<EcoComputationThreadingCoreBlockEntity> result = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoComputationThreadingCoreBlockEntity core) {
                result.add(core);
            }
        }
        return result;
    }

    public List<EcoComputationParallelCoreBlockEntity> parallelCores() {
        if (level == null || !multiblock.isFormed()) {
            return List.of();
        }
        List<EcoComputationParallelCoreBlockEntity> result = new ArrayList<>();
        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.PARALLEL_CORE)) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoComputationParallelCoreBlockEntity core) {
                result.add(core);
            }
        }
        return result;
    }

    // =========================================================================
    // Capability Calculation & Active CPU Management
    // =========================================================================

    public List<EcoCraftingCpu> localActiveCpus() {
        List<EcoCraftingCpu> list = new ArrayList<>();
        for (EcoComputationThreadingCoreBlockEntity core : threadingCores()) {
            list.addAll(core.activeCpus());
        }
        return list;
    }

    public List<EcoCraftingCpu> pooledActiveCpus() {
        return logicalNetwork != null ? logicalNetwork.allActiveCpus() : localActiveCpus();
    }

    public long ownTotalBytes() {
        EcoTierSpec hostTier = tier();
        long sum = 0L;
        for (EcoComputationDriveBlockEntity drive : upperDrives()) {
            sum = ComputationCapabilitySnapshot.saturatingAdd(sum, drive.computationBytes(hostTier));
        }
        for (EcoComputationDriveBlockEntity drive : lowerDrives()) {
            sum = ComputationCapabilitySnapshot.saturatingAdd(sum, drive.computationBytes(hostTier));
        }
        return sum;
    }

    public long ownUsedBytes() {
        long used = 0L;
        for (EcoCraftingCpu cpu : localActiveCpus()) {
            used = ComputationCapabilitySnapshot.saturatingAdd(used, cpu.reservedBytes());
        }
        return used;
    }

    public int ownMaxThreads() {
        int total = 0;
        for (EcoComputationThreadingCoreBlockEntity core : threadingCores()) {
            total += core.threadSlotCount();
        }
        return total;
    }

    public int ownCoProcessors() {
        long sum = 0L;
        for (EcoComputationParallelCoreBlockEntity core : parallelCores()) {
            sum += core.coProcessors();
        }
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    public int ownFullCoProcessors() {
        long sum = (long) parallelCores().size() * 64L;
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    public boolean allDrivesMaxTier() {
        List<EcoComputationDriveBlockEntity> upper = upperDrives();
        List<EcoComputationDriveBlockEntity> lower = lowerDrives();
        if (upper.isEmpty() || lower.isEmpty()) {
            return false;
        }
        for (EcoComputationDriveBlockEntity drive : upper) {
            if (!drive.hasMaxTierCell()) {
                return false;
            }
        }
        for (EcoComputationDriveBlockEntity drive : lower) {
            if (!drive.hasMaxTierCell()) {
                return false;
            }
        }
        return true;
    }

    public ComputationCapabilitySnapshot.MemberInput toMemberInput() {
        List<EcoComputationThreadingCoreBlockEntity> cores = threadingCores();
        return new ComputationCapabilitySnapshot.MemberInput(
            tier(),
            cores.size(),
            MAX_BUILD_LENGTH,
            hasNormalNetworkSwitch(),
            hasHighEnergyNetworkSwitch(),
            allDrivesMaxTier(),
            ownTotalBytes(),
            ownUsedBytes(),
            ownMaxThreads(),
            localActiveCpus().size(),
            ownCoProcessors(),
            ownFullCoProcessors()
        );
    }

    public ComputationCapabilitySnapshot capabilitySnapshot() {
        if (!isMultiblockFormed()) {
            return ComputationCapabilitySnapshot.EMPTY;
        }
        if (logicalNetwork != null) {
            return logicalNetwork.capabilitySnapshot();
        }
        return ComputationCapabilitySnapshot.compute(List.of(toMemberInput()));
    }

    public void onDriveContentsChanged() {
        if (level instanceof ServerLevel) {
            EcoComputationLogicalNetwork.refresh(this);
            notifyGridCpuChange();
        }
    }

    public void registerRestoredCpu(EcoCraftingCpu cpu) {
        if (cpu.plan() != null) {
            activeCpusByPlan.put(cpu.plan(), cpu);
        }
        IGrid grid = getMainNode().getGrid();
        if (grid != null && grid.getCraftingService() instanceof CraftingService craftingService) {
            ICraftingLink link = cpu.logic().lastLink();
            if (link instanceof CraftingLink craftingLink) {
                craftingService.addLink(craftingLink);
            }
        }
        notifyGridCpuChange();
    }

    public void pruneInactiveCpus() {
        boolean changed = false;
        for (EcoComputationThreadingCoreBlockEntity core : threadingCores()) {
            for (EcoCraftingCpu cpu : List.copyOf(core.activeCpus())) {
                if (!cpu.isBusy()) {
                    if (cpu.plan() != null) {
                        activeCpusByPlan.remove(cpu.plan());
                    }
                    core.releaseCpu(cpu);
                    changed = true;
                }
            }
        }
        if (changed) {
            notifyGridCpuChange();
        }
    }

    public @Nullable ICraftingSubmitResult trySpawnLocalJob(
        IGrid grid,
        ICraftingPlan job,
        IActionSource src,
        @Nullable ICraftingRequester requester
    ) {
        if (!isCpuHostActive()) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
        for (EcoComputationThreadingCoreBlockEntity core : threadingCores()) {
            EcoCraftingCpu cpu = core.spawnCpu(this, job);
            if (cpu == null) {
                continue;
            }
            activeCpusByPlan.put(job, cpu);
            ICraftingSubmitResult result = cpu.logic().trySubmitJob(grid, job, src, requester);
            if (result.successful()) {
                core.syncWorkingBlockState();
                notifyGridCpuChange();
                return result;
            }
            activeCpusByPlan.remove(job);
            core.releaseCpu(cpu);
            return result;
        }
        return null;
    }

    public void toggleJobSuspendedByIndex(int jobIndex) {
        List<EcoCraftingCpu> cpus = pooledActiveCpus();
        if (jobIndex >= 0 && jobIndex < cpus.size()) {
            EcoCraftingCpu cpu = cpus.get(jobIndex);
            cpu.logic().setSuspended(!cpu.logic().isSuspended());
        }
    }

    public void cancelJobByIndex(int jobIndex) {
        List<EcoCraftingCpu> cpus = pooledActiveCpus();
        if (jobIndex >= 0 && jobIndex < cpus.size()) {
            cpus.get(jobIndex).cancelJob();
        }
    }

    // =========================================================================
    // EcoCraftingCpuHost
    // =========================================================================

    @Override
    public int hostTierLevel() {
        return tier().level();
    }

    @Override
    public boolean isCpuHostActive() {
        if (isRemoved() || !isMultiblockFormed()) {
            return false;
        }
        IGridNode node = getMainNode().getNode();
        return node != null && node.isActive();
    }

    @Override
    public long pooledAvailableStorage() {
        return capabilitySnapshot().availableBytes();
    }

    @Override
    public int pooledCoProcessors() {
        return capabilitySnapshot().coProcessors();
    }

    @Override
    public @Nullable Level hostLevel() {
        return level;
    }

    @Override
    public @Nullable IGrid hostGrid() {
        return getMainNode().getGrid();
    }

    @Override
    public IActionSource hostActionSource() {
        return actionSource;
    }

    @Override
    public boolean isPlanRegistered(ICraftingPlan plan) {
        return activeCpusByPlan.containsKey(plan);
    }

    @Override
    public void onCpuDeactivated(EcoCraftingCpu cpu) {
        if (cpu.plan() != null) {
            activeCpusByPlan.remove(cpu.plan());
        }
        for (EcoComputationThreadingCoreBlockEntity core : threadingCores()) {
            if (core.releaseCpu(cpu)) {
                break;
            }
        }
        notifyGridCpuChange();
    }

    @Override
    public void markCpuDirty(EcoCraftingCpu cpu) {
        for (EcoComputationThreadingCoreBlockEntity core : threadingCores()) {
            if (core.activeCpus().contains(cpu)) {
                core.saveChanges();
                core.syncWorkingBlockState();
                return;
            }
        }
    }

    @Override
    public ICraftingSubmitResult submitJobToHost(
        IGrid grid,
        ICraftingPlan job,
        IActionSource src,
        @Nullable ICraftingRequester requester
    ) {
        if (logicalNetwork != null) {
            return logicalNetwork.submitJob(grid, job, src, requester);
        }
        if (!isCpuHostActive()) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
        if (job.bytes() > pooledAvailableStorage()) {
            return CraftingSubmitResult.CPU_TOO_SMALL;
        }
        ICraftingSubmitResult res = trySpawnLocalJob(grid, job, src, requester);
        return res == null ? CraftingSubmitResult.CPU_BUSY : res;
    }

    public void notifyGridCpuChange() {
        IGrid grid = hostGrid();
        IGridNode node = getMainNode().getNode();
        if (grid != null && node != null) {
            grid.postEvent(new GridCraftingCpuChange(node));
        }
    }

    // =========================================================================
    // Open-UI Snapshot
    // =========================================================================

    public HostSnapshot snapshotHost() {
        if (!isMultiblockFormed()) {
            return new HostSnapshot(
                new CoreMetrics(
                    false,
                    isMirrored(),
                    false,
                    false,
                    allowSubstitutions,
                    cyclePlanning,
                    fastPlanner,
                    networkFrequency(),
                    1,
                    0,
                    0,
                    cpuSelectionMode.ordinal(),
                    0
                ),
                CapacityMetrics.EMPTY,
                List.of("host_count"),
                List.of(),
                List.of()
            );
        }
        ComputationCapabilitySnapshot cap = capabilitySnapshot();
        List<EcoCraftingCpu> cpus = pooledActiveCpus();
        List<ActiveJobInfo> jobInfos = new ArrayList<>(cpus.size());
        for (int i = 0; i < cpus.size(); i++) {
            EcoCraftingCpu cpu = cpus.get(i);
            GenericStack out = cpu.logic().finalJobOutput();
            ItemStack item = out != null && out.what() instanceof AEItemKey itemKey
                ? itemKey.toStack(1)
                : ItemStack.EMPTY;
            long amt = out != null ? out.amount() : 0L;
            jobInfos.add(new ActiveJobInfo(
                i,
                item,
                amt,
                cpu.logic().startItemCount(),
                cpu.logic().remainingItemCount(),
                cpu.reservedBytes(),
                cpu.logic().isSuspended(),
                cpu.logic().isCantStoreItems()
            ));
        }
        List<ColumnInfo> columns = new ArrayList<>();
        StructureOrientation orientation = multiblock.orientation();
        int cols = columnCount();
        if (orientation != null && level != null) {
            for (int c = 0; c < cols; c++) {
                int localX = -2 - c;
                int upperTier = parallelCoreTierAt(orientation.localToWorld(worldPosition, new BlockPos(localX, 1, 1)));
                int threadTier = threadingCoreTierAt(orientation.localToWorld(worldPosition, new BlockPos(localX, 0, 1)));
                int lowerTier = parallelCoreTierAt(orientation.localToWorld(worldPosition, new BlockPos(localX, -1, 1)));
                columns.add(new ColumnInfo(upperTier, threadTier, lowerTier));
            }
        }
        return new HostSnapshot(
            new CoreMetrics(
                true,
                isMirrored(),
                isCpuHostActive(),
                cap.endgameActive(),
                allowSubstitutions,
                cyclePlanning,
                fastPlanner,
                networkFrequency(),
                cap.networkMultiplier(),
                cap.normalSwitchHosts(),
                cap.highEnergySwitchHosts(),
                cpuSelectionMode.ordinal(),
                cols
            ),
            new CapacityMetrics(
                cap.totalBytes(),
                cap.usedBytes(),
                cap.availableBytes(),
                cap.activeThreads(),
                cap.maxThreads(),
                cap.coProcessors(),
                cap.fullCoProcessors()
            ),
            cap.endgameBlockers(),
            jobInfos,
            columns
        );
    }

    public boolean allowSubstitutions() {
        return allowSubstitutions;
    }

    public void toggleSubstitutions() {
        this.allowSubstitutions = !this.allowSubstitutions;
        saveChanges();
        markForUpdate();
    }

    public boolean cyclePlanningEnabled() {
        return cyclePlanning;
    }

    public void toggleCyclePlanning() {
        this.cyclePlanning = !this.cyclePlanning;
        saveChanges();
        markForUpdate();
    }

    public boolean fastPlannerEnabled() {
        return fastPlanner;
    }

    public void toggleFastPlanner() {
        this.fastPlanner = !this.fastPlanner;
        saveChanges();
        markForUpdate();
    }

    private int parallelCoreTierAt(BlockPos pos) {
        if (level != null && level.isLoaded(pos)
            && level.getBlockEntity(pos) instanceof EcoComputationParallelCoreBlockEntity core) {
            return core.tier().level();
        }
        return 0;
    }

    private int threadingCoreTierAt(BlockPos pos) {
        if (level != null && level.isLoaded(pos)
            && level.getBlockEntity(pos) instanceof EcoComputationThreadingCoreBlockEntity core) {
            return core.tier().level();
        }
        return 0;
    }

    public ModularUI createUI(Player player) {
        return ComputationHostPanel.create(this, player);
    }

    // =========================================================================
    // Multiblock Lifecycle & Internal Grid Links
    // =========================================================================

    public void recheckStructure(ServerLevel serverLevel) {
        if (isRemoved()) {
            return;
        }
        var registry = LevelMultiblockRegistry.forLevel(serverLevel);
        var view = new LevelWorldView(serverLevel);
        Set<BlockPos> previousMembers = Set.copyOf(multiblock.members().keySet());
        Transition transition = multiblock.recheck(view, registry, frontFacing());
        handleTransition(serverLevel, transition, previousMembers);
    }

    public void onMemberChunkLoaded(BlockPos memberPos) {
        if (!(level instanceof ServerLevel serverLevel) || isRemoved()) {
            return;
        }
        var registry = LevelMultiblockRegistry.forLevel(serverLevel);
        var view = new LevelWorldView(serverLevel);
        Set<BlockPos> previousMembers = Set.copyOf(multiblock.members().keySet());
        Transition transition = multiblock.onMemberChunkLoaded(memberPos, view, registry, frontFacing());
        handleTransition(serverLevel, transition, previousMembers);
    }

    public void onMemberChunkUnloaded(BlockPos memberPos) {
        if (level instanceof ServerLevel) {
            multiblock.onMemberChunkUnloaded(memberPos);
        }
    }

    public void onMemberBroken(BlockPos brokenPos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        var registry = LevelMultiblockRegistry.forLevel(serverLevel);
        Set<BlockPos> previousMembers = Set.copyOf(multiblock.members().keySet());
        Transition transition = multiblock.onMemberBroken(brokenPos, registry);
        handleTransition(serverLevel, transition, previousMembers);
    }

    private void handleTransition(ServerLevel serverLevel, Transition transition, Set<BlockPos> previousMembers) {
        switch (transition.kind()) {
            case FORMED, RESUMED, RECONFIGURED -> applyFormedStates(serverLevel, previousMembers);
            case DISBANDED -> clearFormedStates(serverLevel, previousMembers);
            case HIBERNATED -> {
                this.logicalNetwork = null;
                EcoComputationLogicalNetwork.refresh(this);
                destroyInternalGridLinks();
            }
            case UNCHANGED -> {
                if (multiblock.isFormed()) {
                    syncInternalGridLinks();
                }
            }
        }
    }

    private void applyFormedStates(ServerLevel serverLevel, Set<BlockPos> previousMembers) {
        StructureOrientation orientation = multiblock.orientation();
        boolean mirrored = orientation != null && orientation.mirrored();
        boolean normalSw = false;
        boolean heSw = false;
        for (BlockPos swPos : multiblock.positionsWithRole(SlotRole.NETWORK_SWITCH)) {
            if (serverLevel.getBlockState(swPos).getBlock() instanceof EcoComputationNetworkSwitchBlock sw) {
                if (sw.isHighEnergy()) {
                    heSw = true;
                } else {
                    normalSw = true;
                }
            }
        }

        // Release stale members if length changed
        for (BlockPos oldPos : previousMembers) {
            if (!multiblock.members().containsKey(oldPos) && serverLevel.isLoaded(oldPos)) {
                resetMemberState(serverLevel, oldPos);
            }
        }

        BlockState hostState = getBlockState();
        if (hostState.getBlock() instanceof EcoComputationSystemBlock) {
            BlockState updated = hostState
                .setValue(EcoComputationSystemBlock.FORMED, true)
                .setValue(EcoComputationSystemBlock.MIRRORED, mirrored)
                .setValue(EcoComputationSystemBlock.NETWORK_SWITCH, normalSw)
                .setValue(EcoComputationSystemBlock.HIGH_ENERGY_NETWORK_SWITCH, heSw);
            if (!updated.equals(hostState)) {
                serverLevel.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
            }
        }

        List<BlockPos> upperPositions = new ArrayList<>();
        List<BlockPos> lowerPositions = new ArrayList<>();
        for (BlockPos pos : multiblock.members().keySet()) {
            if (pos.equals(worldPosition) || !serverLevel.isLoaded(pos)) {
                continue;
            }
            BlockState s = serverLevel.getBlockState(pos);
            BlockState next = s;
            if (s.hasProperty(EcoComputationCasingBlock.FORMED)) {
                next = next.setValue(EcoComputationCasingBlock.FORMED, true);
            }
            if (s.getBlock() instanceof EcoComputationCoolingControllerBlock) {
                next = next.setValue(EcoComputationCoolingControllerBlock.MIRRORED, mirrored);
            }
            if (!next.equals(s)) {
                serverLevel.setBlock(pos, next, Block.UPDATE_CLIENTS);
            }
            if (serverLevel.getBlockEntity(pos) instanceof ComputationMember member) {
                member.bindController(worldPosition);
            }
            if (serverLevel.getBlockEntity(pos) instanceof EcoComputationDriveBlockEntity drive) {
                boolean isLower = drive.resolveIsLowerDrive();
                drive.updateRenderMetadata(isLower, tier().level());
                if (isLower) {
                    lowerPositions.add(pos);
                } else {
                    upperPositions.add(pos);
                }
            }
            if (serverLevel.getBlockEntity(pos) instanceof EcoComputationThreadingCoreBlockEntity core) {
                core.attachToHost(this);
            }
        }

        upperPositions.sort(Comparator.comparingDouble(p -> p.distSqr(worldPosition)));
        lowerPositions.sort(Comparator.comparingDouble(p -> p.distSqr(worldPosition)));
        this.syncedUpperDrives = upperPositions.stream().mapToLong(BlockPos::asLong).toArray();
        this.syncedLowerDrives = lowerPositions.stream().mapToLong(BlockPos::asLong).toArray();
        this.syncedFormed = true;
        this.syncedMirrored = mirrored;
        this.syncedRepeats = multiblock.repeats();
        markForUpdate();

        syncInternalGridLinks();
        EcoComputationLogicalNetwork.refresh(this);
        notifyGridCpuChange();
    }

    private void clearFormedStates(ServerLevel serverLevel, Set<BlockPos> previousMembers) {
        destroyInternalGridLinks();
        for (BlockPos pos : previousMembers) {
            if (!pos.equals(worldPosition) && serverLevel.isLoaded(pos)) {
                resetMemberState(serverLevel, pos);
            }
        }
        activeCpusByPlan.clear();
        BlockState hostState = getBlockState();
        if (hostState.getBlock() instanceof EcoComputationSystemBlock) {
            BlockState reset = hostState
                .setValue(EcoComputationSystemBlock.FORMED, false)
                .setValue(EcoComputationSystemBlock.MIRRORED, false)
                .setValue(EcoComputationSystemBlock.NETWORK_SWITCH, false)
                .setValue(EcoComputationSystemBlock.HIGH_ENERGY_NETWORK_SWITCH, false);
            if (!reset.equals(hostState)) {
                serverLevel.setBlock(worldPosition, reset, Block.UPDATE_CLIENTS);
            }
        }
        this.syncedFormed = false;
        this.syncedMirrored = false;
        this.syncedRepeats = 0;
        this.syncedUpperDrives = new long[0];
        this.syncedLowerDrives = new long[0];
        this.logicalNetwork = null;
        markForUpdate();
        EcoComputationLogicalNetwork.refresh(this);
        notifyGridCpuChange();
    }

    private void resetMemberState(ServerLevel serverLevel, BlockPos pos) {
        if (serverLevel.getBlockEntity(pos) instanceof EcoComputationThreadingCoreBlockEntity core) {
            core.detachFromHost();
        }
        BlockState s = serverLevel.getBlockState(pos);
        BlockState next = s;
        if (s.hasProperty(EcoComputationCasingBlock.FORMED)) {
            next = next.setValue(EcoComputationCasingBlock.FORMED, false);
        }
        if (s.hasProperty(EcoComputationThreadingCoreBlock.WORKING)) {
            next = next.setValue(EcoComputationThreadingCoreBlock.WORKING, false);
        }
        if (s.hasProperty(EcoComputationCoolingControllerBlock.MIRRORED)) {
            next = next.setValue(EcoComputationCoolingControllerBlock.MIRRORED, false);
        }
        if (!next.equals(s)) {
            serverLevel.setBlock(pos, next, Block.UPDATE_CLIENTS);
        }
        if (serverLevel.getBlockEntity(pos) instanceof ComputationMember member
            && worldPosition.equals(member.controllerPos())) {
            member.bindController(null);
        }
    }

    public void syncInternalGridLinks() {
        if (!(level instanceof ServerLevel serverLevel) || !multiblock.isFormed()) {
            destroyInternalGridLinks();
            return;
        }
        boolean changed = MultiblockGridLinks.syncInternalLinks(
            serverLevel,
            worldPosition,
            getMainNode().getNode(),
            multiblock.members().keySet()
        );
        if (changed) {
            registerActiveCpuLinksOnGrid();
            EcoComputationLogicalNetwork.refresh(this);
            notifyGridCpuChange();
        }
    }

    private void registerActiveCpuLinksOnGrid() {
        IGrid grid = getMainNode().getGrid();
        if (grid == null || !(grid.getCraftingService() instanceof CraftingService craftingService)) {
            return;
        }
        for (EcoCraftingCpu cpu : localActiveCpus()) {
            ICraftingLink link = cpu.logic().lastLink();
            if (link instanceof CraftingLink craftingLink) {
                craftingService.addLink(craftingLink);
            }
        }
    }

    private void destroyInternalGridLinks() {
        MultiblockGridLinks.clearInternalLinks(getMainNode().getNode());
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return Set.of();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.NONE;
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        if (level instanceof ServerLevel) {
            registerActiveCpuLinksOnGrid();
            EcoComputationLogicalNetwork.refresh(this);
            notifyGridCpuChange();
        }
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            recheckStructure(serverLevel);
            syncInternalGridLinks();
            if (multiblock.isFormed()) {
                registerActiveCpuLinksOnGrid();
                EcoComputationLogicalNetwork.refresh(this);
                notifyGridCpuChange();
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        destroyInternalGridLinks();
        if (level instanceof ServerLevel serverLevel) {
            multiblock.releaseOnControllerUnload(LevelMultiblockRegistry.forLevel(serverLevel));
        }
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel) {
            Set<BlockPos> members = Set.copyOf(multiblock.members().keySet());
            multiblock.onMemberBroken(pos, LevelMultiblockRegistry.forLevel(serverLevel));
            clearFormedStates(serverLevel, members);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
