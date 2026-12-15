package cn.dancingsnow.neoecoae.blocks.entity.crafting;

import cn.dancingsnow.neoecoae.api.capability.ECOFeature;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMachineKind;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockDefinitions;
import cn.dancingsnow.neoecoae.api.power.ECOPowerRole;

import com.y271727uy.computatio.api.amount.PlannerAmount;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.OrientationStrategies;
import appeng.api.orientation.RelativeSide;
import appeng.hooks.ticking.TickHandler;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.api.me.cooling.ECOVirtualCraftingCoolantRegistry;
import cn.dancingsnow.neoecoae.api.me.network.CraftingCapabilitySnapshot;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingSystem;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.config.NEConfig;
import com.y271727uy.computatio.api.math.SafeMath;
import cn.dancingsnow.neoecoae.grid.crafting.display.CraftingOutputDisplay;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.summary.ECOCraftingTaskSummary;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.ECOCraftingThread;
import cn.dancingsnow.neoecoae.gui.common.ECOModularUI;
import cn.dancingsnow.neoecoae.gui.common.GuideButton;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingControllerPanelState;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingHostPanelUI;
import cn.dancingsnow.neoecoae.gui.multiblock.MultiblockBuilderUI;
import cn.dancingsnow.neoecoae.gui.task.ComputationTaskEntry;
import cn.dancingsnow.neoecoae.multiblock.calculator.NECraftingClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingNetworkCluster;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.network.NEFrequencyAllocator;
import cn.dancingsnow.neoecoae.multiblock.network.NELogicalNetworkManager;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockBuildController;
import cn.dancingsnow.neoecoae.util.ServerTaskUtil;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.holder.blockentity.ISyncPersistRPCBlockEntity;
import com.lowdragmc.lowdraglib2.syncdata.storage.FieldManagedStorage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import org.apache.commons.lang3.mutable.MutableLong;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ECOCraftingSystemBlockEntity extends NEBlockEntity<NECraftingCluster, ECOCraftingSystemBlockEntity>
    implements ISyncPersistRPCBlockEntity, IGridTickable, MultiBlockBuildController.Host {
    private static final Logger LOGGER = LoggerFactory.getLogger(NeoECOAE.MOD_ID);

    public static final int MAX_COOLANT = 1_000_000;
    public static final int VIRTUAL_COOLANT_PER_LANE_TICK = 10_000;
    private static final long MODE_SWITCH_NOTICE_DURATION_MS = 3_000L;
    /** Highest overclock level the progress model can represent: 10 + 9 * 10 == MAX_PROGRESS. */
    public static final int MAX_OVERCLOCK_TIMES = 9;

    public enum VirtualLaneStartResult {
        STARTED,
        COOLANT_UNAVAILABLE,
        ENERGY_UNAVAILABLE
    }

    @Getter
    private final FieldManagedStorage syncStorage = new FieldManagedStorage(this);

    @Getter
    private final IECOTier tier;

    @Persisted
    private boolean overclocked = false;

    @Persisted
    private boolean activeCooling = false;

    @Persisted
    private boolean liteCraftingMode = true;

    @Getter
    @Persisted
    @DescSynced
    private int coolant = 0;
    @Getter
    @Persisted
    @DescSynced
    private int coolantMaxOverclock = -1;
    @Getter
    @Persisted
    @DescSynced
    private FluidStack currentCoolantFluid = FluidStack.EMPTY;

    private int workerCount = 0;

    @Getter(AccessLevel.NONE)
    private int runningThreadCount = 0;

    @Getter(AccessLevel.NONE)
    private int threadCount = 0;
    private long exactThreadCount = 0L;

    /**
     * Runtime capability values are read from the server thread only. Keep one immutable result until a runtime
     * mutation invalidates it; the hot dispatch path uses the separate capacity-only cache for worker slot checks.
     */
    @Nullable
    private CraftingCapabilitySnapshot capabilitySnapshotCache;

    /** Capacity-only view retained while runtime counters and coolant change. */
    @Nullable
    private CraftingCapabilitySnapshot capabilityCapacityCache;

    /** Detects a network regroup without retaining a stale standalone capacity view. */
    @Nullable
    private NECraftingNetworkCluster capabilityNetworkAssociation;
    private @Nullable IGrid dispatchGrid;
    private boolean dispatchOnline;

    @Getter
    private long performanceAverageNanos = 0L;
    private final ECOCraftingPerformanceMeter performanceMeter =
        new ECOCraftingPerformanceMeter(this::updatePerformanceAverage);
    @Persisted
    @DescSynced
    private int selectedBuildLength = NEConfig.craftingSystemMaxLength - 4;
    @Persisted
    @DescSynced
    private boolean mirrorBuild;
    @Persisted
    @DescSynced
    private int networkFrequency = NEFrequencyAllocator.DEFAULT_FREQUENCY;
    @DescSynced
    private boolean buildInProgress;
    private final MultiBlockBuildController buildController = new MultiBlockBuildController(this);
    private final ECOCraftingCoolingController coolingController = new ECOCraftingCoolingController(this);
    // Transient derived state rebuilt by the calculator; the BlockState property is render-only persistence.
    @Setter
    @Getter
    private boolean mirrored;

    public ECOCraftingSystemBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState blockState,
        IECOTier tier
    ) {
        super(type, pos, blockState, NECraftingClusterCalculator::new);
        this.tier = tier;
        getMainNode().addService(IGridTickable.class, this);
    }

    @Override
    public void onReady() {
        super.onReady();
        applyIdlePower(ECOPowerRole.CRAFTING_CONTROLLER, 64, 0);
        updateInfo();
    }

    @Override
    public void notifyPersistence() {
        if (level instanceof ServerLevel serverLevel) {
            ServerTaskUtil.executeIfServerRunning(serverLevel, () -> {
                setChanged();
                markForUpdate();
                updateInfo();
            });
        }
    }

    @Override
    public void updateState(boolean updateExposed) {
        if (isServerStopping() || isMultiblockReplacementInProgress()) {
            return;
        }
        super.updateState(updateExposed);
        if (this.level == null || this.notLoaded() || this.isRemoved()) {
            return;
        }
        BlockState state = level.getBlockState(worldPosition);
        if (state.hasProperty(ECOCraftingSystem.MIRRORED)) {
            BlockState newState = state.setValue(ECOCraftingSystem.MIRRORED, formed && mirrored);
            if (newState != state) {
                level.setBlock(
                    worldPosition,
                    newState,
                    Block.UPDATE_CLIENTS
                );
            }
        }
        if (updateExposed) {
            updateInfo();
        }
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 10, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        long startNanos = System.nanoTime();
        try {
            return doTickingRequest(node, ticksSinceLastCall);
        } finally {
            recordPerformanceSample(System.nanoTime() - startNanos);
        }
    }

    private TickRateModulation doTickingRequest(IGridNode node, int ticksSinceLastCall) {
        return coolingController.tick();
    }

    void recordPerformanceSample(long elapsedNanos) {
        performanceMeter.record(elapsedNanos);
    }

    private void updatePerformanceAverage(long nextAverageNanos) {
        if (performanceAverageNanos == nextAverageNanos) {
            return;
        }
        performanceAverageNanos = nextAverageNanos;
        setChanged();
    }

    private void updateInfo() {
        invalidateCapabilityCapacity();
        updateCount();
        updateThreadCount();
    }

    private void updateThreadCount() {
        if (cluster != null && !cluster.getParallelCores().isEmpty()) {
            exactThreadCount = cluster.getParallelCores()
                .stream()
                .mapToLong(core -> SafeMath.saturatingMultiply(
                    getCoreThreadCountLong(core.getTier(), overclocked),
                    1
                ))
                .reduce(0L, SafeMath::saturatingAdd);
            threadCount = (int) Math.min(Integer.MAX_VALUE, exactThreadCount);
        } else {
            threadCount = 0;
            exactThreadCount = 0L;
        }
        runningThreadCount = cluster == null ? 0 : cluster.getRunningBatchCount();
    }

    private void updateCount() {
        if (cluster != null) {
            workerCount = cluster.getWorkers().size();
        } else {
            workerCount = 0;
        }
    }

    public int getWorkerCount() {
        if (cluster != null) {
            return cluster.getWorkers().size();
        }
        return workerCount;
    }

    public void recalculateRunningThreadCountFromWorkers() {
        if (cluster == null) {
            runningThreadCount = 0;
            return;
        }
        cluster.recountWorkerBatches();
        cluster.invalidateDispatchAvailability();
    }

    public void onWorkerBatchCountsChanged(NECraftingCluster owner) {
        if (cluster != owner) return;
        runningThreadCount = owner.getRunningBatchCount();
        invalidateCapabilitySnapshot();
        setChanged();
    }

    /**
     * Craft slots this worker may hold in flight. A fully virtualized endgame network reports the accounting
     * headroom instead of a hardware-derived number, so one batch can absorb an entire remaining task - that
     * is what "unlimited processing capacity" means, and it is the same number the UI and Jade display.
     *
     * <p>The override is still gated on real hardware: a host without parallel cores has a per-worker craft
     * count of zero and must keep rejecting every dispatch.
     */
    public int getThreadCountForWorker(ECOCraftingWorkerBlockEntity worker) {
        NECraftingNetworkCluster network = refreshCapabilityNetworkAssociation();
        CraftingCapabilitySnapshot.Capacity capacity = network != null
            ? network.getBatchPerFxCapacity()
            : getStandaloneCapabilityCapacitySnapshot().batchPerFx();
        if (capacity.unlimited()) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.min(Integer.MAX_VALUE, capacity.finiteValue());
    }

    /**
     * How many {@link ECOCraftingThread} objects a worker may keep alive. Craft slots are virtual, but every
     * thread object is real memory that is ticked and persisted, so this ceiling is never lifted - not even in
     * the endgame network.
     */
    public int getThreadObjectCapacityForWorker(ECOCraftingWorkerBlockEntity worker) {
        return 1;
    }

    /**
     * Parallel-core thread ceiling a dispatch through this host may fill. It mirrors
     * {@link #getThreadCountForWorker}: both halves of the pattern bus limit have to lift together, otherwise
     * the FT parallel-core total silently caps a network that advertises unlimited capacity.
     */
    public int getDispatchThreadCapacity() {
        NECraftingNetworkCluster network = refreshCapabilityNetworkAssociation();
        CraftingCapabilitySnapshot.Capacity capacity = network != null
            ? network.getTotalBatchCapacity()
            : getStandaloneCapabilityCapacitySnapshot().totalBatchCapacity();
        return capacity.unlimited() ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, capacity.finiteValue());
    }

    public int getLocalThreadCountForWorker(ECOCraftingWorkerBlockEntity worker) {
        long capacity = isLocallyOverclocked()
            ? SafeMath.saturatingMultiply(NEConfig.CRAFTING_WORKER_BASE_CRAFTS,
                getTier().getOverclockedCrafterQueueMultiply())
            : NEConfig.CRAFTING_WORKER_BASE_CRAFTS;
        return (int) Math.min(Integer.MAX_VALUE, capacity);
    }

    private static long getCoreThreadCountLong(IECOTier coreTier, boolean overclocked) {
        long threads = Math.max(0L, coreTier.getCrafterParallel());
        if (overclocked) {
            threads = SafeMath.saturatingAdd(threads, Math.max(0L, coreTier.getOverclockedCrafterParallel()));
        }
        return threads;
    }

    static int getParallelCoreMultiplier(BlockPos corePos, Map<BlockPos, Integer> workerCapacityMultipliers) {
        return 1;
    }

    /**
     * Overclock level implied by how far the FT parallel cores overshoot the FX worker queue capacity.
     *
     * <p>{@code availableThreads} is the current FX batch limit (see {@link CraftingCapabilitySnapshot#parallelLimit()});
     * an exchange multiplier must be applied to both arguments.
     */
    static int calculateOverclockTimes(long threadCount, long availableThreads) {
        long overflow = threadCount - availableThreads;
        if (threadCount <= 0 || overflow <= 0) {
            return 0;
        }
        double overflowRatio = (double) overflow / (double) threadCount;
        return (int) Math.clamp(Math.round(overflowRatio / 0.05D), 0L, MAX_OVERCLOCK_TIMES);
    }

    public boolean tryConsumeCoolant(int amount, int requiredOverclock) {
        if (cluster != null && cluster.getNetworkCluster() != null) {
            return cluster.getNetworkCluster().tryConsumeCoolant(amount, requiredOverclock);
        }
        return tryConsumeLocalCoolant(amount, requiredOverclock);
    }

    public boolean tryConsumeLocalCoolant(int amount, int requiredOverclock) {
        return coolingController.tryConsumeLocalCoolant(amount, requiredOverclock);
    }

    public boolean usesTickBasedCoolant() {
        return isFullVirtualCraftingMode();
    }

    public boolean tryConsumeTickBasedCoolant(
        int occupiedThreadSlots,
        int attemptedProgress,
        int effectiveOverclock
    ) {
        return !usesTickBasedCoolant() || tryConsumeVirtualLaneCoolant();
    }

    public int getLocalAvailableCoolant(int requested, int requiredOverclock) {
        return coolingController.getLocalAvailableCoolant(requested, requiredOverclock);
    }

    /** Flat virtual coolant cost per active physical lane; craft count never participates. */
    public boolean tryConsumeVirtualLaneCoolant() {
        return coolingController.tryConsumeVirtualLaneCoolant();
    }

    /** Checks the flat lane coolant before paying the once-per-network-tick virtual power charge. */
    public boolean tryStartVirtualLaneTick() {
        return tryStartVirtualLaneTickWithResult() == VirtualLaneStartResult.STARTED;
    }

    public VirtualLaneStartResult tryStartVirtualLaneTickWithResult() {
        boolean hasCoolant = true;
        if (isActiveCooling()) {
            hasCoolant = cluster != null && cluster.getNetworkCluster() != null
                ? cluster.getNetworkCluster().hasCoolant(VIRTUAL_COOLANT_PER_LANE_TICK, MAX_OVERCLOCK_TIMES)
                : getLocalAvailableCoolant(VIRTUAL_COOLANT_PER_LANE_TICK, MAX_OVERCLOCK_TIMES)
                    >= VIRTUAL_COOLANT_PER_LANE_TICK;
        }
        if (!hasCoolant) {
            return VirtualLaneStartResult.COOLANT_UNAVAILABLE;
        }
        if (!tryConsumeVirtualCraftingPower()) {
            return VirtualLaneStartResult.ENERGY_UNAVAILABLE;
        }
        return tryConsumeVirtualLaneCoolant()
            ? VirtualLaneStartResult.STARTED : VirtualLaneStartResult.COOLANT_UNAVAILABLE;
    }

    public int getCraftingCoolantCraftLimit(int coolantPerCraft, int requiredOverclock, int requestedCrafts) {
        if (cluster != null && cluster.getNetworkCluster() != null) {
            return cluster.getNetworkCluster().getCraftingCoolantCraftLimit(coolantPerCraft, requiredOverclock, requestedCrafts);
        }
        return getLocalCraftingCoolantCraftLimit(coolantPerCraft, requiredOverclock, requestedCrafts);
    }

    public int getLocalCraftingCoolantCraftLimit(int coolantPerCraft, int requiredOverclock, int requestedCrafts) {
        return coolingController.getLocalCraftingCoolantCraftLimit(
            coolantPerCraft, requiredOverclock, requestedCrafts);
    }

    public int getEffectiveOverclockTimes() {
        return getCapabilitySnapshot().effectiveOverclock();
    }

    /** Progress-speed overclock: exchange networks always run one-tick batches. */
    public int getExecutionOverclockTimes() {
        return getCapabilitySnapshot().executionOverclock();
    }

    public int getDisplayedCoolingMaxOverclock() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().getCoolantMaxOverclock() : coolingController.getCurrentCoolingMaxOverclock();
    }

    public int getLocalCoolingMaxOverclock() {
        return coolingController.getCurrentCoolingMaxOverclock();
    }

    public boolean hasLocalVirtualCraftingCoolant() {
        return coolingController.hasVirtualCraftingCoolant();
    }

    boolean hasVirtualCraftingCoolant() {
        NECraftingNetworkCluster network = cluster == null ? null : cluster.getNetworkCluster();
        if (network == null) return hasLocalVirtualCraftingCoolant();
        for (NECraftingCluster member : network.getMembers()) {
            ECOCraftingSystemBlockEntity controller = member.getController();
            if (controller != null && controller.hasLocalVirtualCraftingCoolant()) return true;
        }
        return false;
    }

    private static Component getVirtualCraftingCoolantNames() {
        MutableComponent names = Component.empty();
        for (var id : ECOVirtualCraftingCoolantRegistry.registeredFluidIds()) {
            if (!names.getSiblings().isEmpty()) names.append(", ");
            names.append(BuiltInRegistries.FLUID.getOptional(id)
                .map(fluid -> new FluidStack(fluid, 1).getHoverName())
                .orElseGet(() -> Component.literal(id.toString())));
        }
        return names;
    }

    /**
     * Returns the combined queue capacity of all workers reachable by this host, <em>before</em> subtracting
     * the threads that are currently running. Callers that need the remaining room subtract
     * {@link #getRunningThreadCount()} themselves, so this must never do it for them.
     */
    public int getTotalWorkerThreadCapacity() {
        CraftingCapabilitySnapshot.Capacity capacity = getCapabilitySnapshot().totalBatchCapacity();
        return capacity.unlimited() ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, capacity.finiteValue());
    }

    /**
     * Identity of the set of workers a dispatch through this host can reach: the Network Switch group when one
     * is formed, otherwise this host alone. Used to search each reachable worker set exactly once per dispatch,
     * since any bus of a group now offers every worker of that group.
     */
    public Object getDispatchScope() {
        if (cluster != null && cluster.getNetworkCluster() != null) {
            return cluster.getNetworkCluster();
        }
        return this;
    }

    private long getMaxEnergyUsage() {
        return getCapabilitySnapshot().energyUsage();
    }

    /**
     * Pays this tick's flat virtual-crafting draw and reports whether crafting may progress.
     *
     * <p>Charged once per game tick for the whole exchange group, so it replaces - never adds to - the per
     * craft, per batch and per occupied-slot charges. A host outside the fully virtualized mode always answers
     * {@code true}: its threads pay their own scaling cost as before.
     */
    public boolean tryConsumeVirtualCraftingPower() {
        if (!isFullVirtualCraftingMode()) {
            return true;
        }
        NECraftingNetworkCluster network = cluster.getNetworkCluster();
        return network != null
            && network.tryConsumeVirtualCraftingPower(
                TickHandler.instance().getCurrentTick(), this::extractGridPower);
    }

    private boolean extractGridPower(double amount) {
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return false;
        }
        IEnergyService energyService = grid.getEnergyService();
        // Simulate first: a partial extraction would burn power without buying a single tick of progress.
        if (energyService.extractAEPower(amount, Actionable.SIMULATE, PowerMultiplier.CONFIG) < amount - 0.01D) {
            return false;
        }
        double charged = energyService.extractAEPower(amount, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (Double.isFinite(charged) && charged >= amount - 0.01D && charged <= amount + 0.01D) {
            return true;
        }
        if (Double.isFinite(charged) && charged > 0.0D) {
            try {
                double overflow = energyService.injectPower(charged, Actionable.MODULATE);
                if (!Double.isFinite(overflow) || overflow > 0.01D) {
                    if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error(
                        "ECO virtual crafting energy refund was incomplete: overflow {} of {}", overflow, charged);
                }
            } catch (RuntimeException failure) {
                if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error("ECO virtual crafting energy refund failed for {} energy", charged, failure);
            }
        }
        return false;
    }

    public boolean hasNormalNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(ECOCraftingSystem.NETWORK_SWITCH) && state.getValue(ECOCraftingSystem.NETWORK_SWITCH);
    }

    public boolean hasHighEnergyNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(ECOCraftingSystem.HIGH_ENERGY_NETWORK_SWITCH) && state.getValue(ECOCraftingSystem.HIGH_ENERGY_NETWORK_SWITCH);
    }

    public boolean hasNetworkSwitch() {
        return hasNormalNetworkSwitch() || hasHighEnergyNetworkSwitch();
    }

    public boolean hasNetworkFrequency() {
        return networkFrequency >= 1 && networkFrequency <= NEFrequencyAllocator.FREQUENCY_COUNT;
    }

    public int getLocalThreadCount() { return threadCount; }
    public int getLocalRunningThreadCount() { return runningThreadCount; }
    public int getThreadCount() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().getThreadCount() : threadCount;
    }
    public int getRunningThreadCount() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().getRunningThreadCount() : runningThreadCount;
    }

    public int getNetworkFrequency() {
        return hasNetworkFrequency() ? networkFrequency : NEFrequencyAllocator.DEFAULT_FREQUENCY;
    }

    /** Manager-only: assigns a frequency to a newly-eligible host that has none yet. */
    public void assignNetworkFrequency(int frequency) {
        if (hasNetworkFrequency()) {
            return;
        }
        this.networkFrequency = NEFrequencyAllocator.normalize(frequency);
        setChanged();
        markForUpdate();
    }

    public void cycleNetworkFrequency(Player player) {
        if (!canPlayerInteract(player)) return;
        adjustNetworkFrequency(1);
    }

    public void adjustNetworkFrequency(int delta) {
        int current = hasNetworkFrequency() ? networkFrequency : NEFrequencyAllocator.DEFAULT_FREQUENCY;
        setNetworkFrequency(NEFrequencyAllocator.normalize(current + delta));
    }

    /** Player-facing: manually reassigns this host's frequency, splitting/rejoining groups. */
    public void setNetworkFrequency(int frequency) {
        this.networkFrequency = NEFrequencyAllocator.normalize(frequency);
        setChanged();
        markForUpdate();
        if (cluster != null) {
            NELogicalNetworkManager.refresh(cluster);
        }
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        if (!isServerStopping()) {
            // Becoming online does not necessarily change the grid identity.
            onMainNodeGridChanged();
        }
    }

    @Override
    protected void onMainNodeGridChanged() {
        IGrid grid = getMainNode().getGrid();
        boolean online = getMainNode().isOnline();
        if (cluster != null) {
            if (dispatchGrid != grid || dispatchOnline != online) cluster.invalidateDispatchTopology();
            NELogicalNetworkManager.refreshAfterGridChange(cluster);
        }
        dispatchGrid = grid;
        dispatchOnline = online;
    }

    public int getPooledParallelism() {
        return (int) Math.min(Integer.MAX_VALUE, getCapabilitySnapshot().ftParallelCapacity());
    }

    public int getPooledCraftingCapability() {
        return getTotalWorkerThreadCapacity();
    }

    private int getPooledWorkerCount() {
        return getCapabilitySnapshot().physicalFxCount();
    }

    private int getPooledActiveWorkerCount() {
        return getCapabilitySnapshot().activeFxCount();
    }

    private int getSingleCoreProcessingCapacity() {
        CraftingCapabilitySnapshot snapshot = getCapabilitySnapshot();
        var perCore = snapshot.batchPerFx();
        long capacity = snapshot.virtualMode() && !isCraftingPanelVirtualMode(snapshot)
            ? snapshot.parallelLimit() / Math.max(1, snapshot.physicalFxCount())
            : perCore.unlimited() ? Long.MAX_VALUE : perCore.finiteValue();
        return (int) Math.min(Integer.MAX_VALUE, capacity);
    }

    protected boolean isCraftingPanelVirtualMode(CraftingCapabilitySnapshot snapshot) {
        return snapshot.virtualMode();
    }

    private CraftingCapabilitySnapshot.Capacity getCraftingPanelBatchCapacity(CraftingCapabilitySnapshot snapshot) {
        return snapshot.virtualMode() && !isCraftingPanelVirtualMode(snapshot)
            ? CraftingCapabilitySnapshot.Capacity.finite(snapshot.parallelLimit()) : snapshot.totalBatchCapacity();
    }

    /**
     * The single predicate every "unlimited" claim goes through - dispatch limits, the panel readout, the
     * statistics tooltip and the Jade overlay all read it, so the display can never promise a capacity the
     * dispatch path does not actually grant.
     *
     * <p>FT parallel capacity is deliberately absent from this predicate: virtual eligibility is physical FX
     * topology, while FT remains an ordinary-mode timing input.
     */
    public boolean isFullVirtualCraftingMode() {
        NECraftingNetworkCluster network = refreshCapabilityNetworkAssociation();
        if (network != null) {
            return network.isVirtualMode();
        }
        return getStandaloneCapabilityCapacitySnapshot().virtualMode();
    }

    /** Authoritative server-side capability state consumed by dispatch, GUI, tooltips and Jade. */
    public CraftingCapabilitySnapshot getCapabilitySnapshot() {
        NECraftingNetworkCluster network = refreshCapabilityNetworkAssociation();
        if (network != null) {
            return network.getCapabilitySnapshot();
        }
        if (capabilitySnapshotCache != null) {
            return capabilitySnapshotCache;
        }
        int physicalFx = cluster == null ? 0 : cluster.getWorkers().size();
        int activeFx = cluster == null ? 0 : cluster.getActiveWorkerCount();
        int runningBatches = cluster == null ? 0 : cluster.getRunningBatchCount();
        long standaloneOverclockedBatch = SafeMath.saturatingMultiply(
            NEConfig.CRAFTING_WORKER_BASE_CRAFTS,
            getTier().getOverclockedCrafterQueueMultiply()
        );
        CraftingCapabilitySnapshot snapshot = CraftingCapabilitySnapshot.calculate(new CraftingCapabilitySnapshot.Input(
            physicalFx,
            activeFx,
            0,
            0,
            standaloneOverclockedBatch,
            exactThreadCount,
            runningBatches,
            overclocked,
            activeCooling,
            getTier().getOverclockedCrafterPowerMultiply(),
            false,
            new CraftingCapabilitySnapshot.CoolantState(
                activeCooling, coolant, MAX_COOLANT, coolingController.getCurrentCoolingMaxOverclock())
        ));
        capabilitySnapshotCache = snapshot;
        return snapshot;
    }

    /** Invalidates the standalone cache and the shared network cache, if this host belongs to one. */
    void invalidateCapabilitySnapshot() {
        capabilitySnapshotCache = null;
        if (cluster != null && cluster.getNetworkCluster() != null) {
            cluster.getNetworkCluster().invalidateCapabilitySnapshot();
        }
    }

    /** Invalidates both runtime and capacity views after topology or overclock changes. */
    private void invalidateCapabilityCapacity() {
        capabilitySnapshotCache = null;
        capabilityCapacityCache = null;
        if (cluster != null) {
            cluster.invalidateDispatchAvailability();
            if (cluster.getNetworkCluster() != null) cluster.getNetworkCluster().invalidateCapabilityCapacity();
        }
    }

    private CraftingCapabilitySnapshot getStandaloneCapabilityCapacitySnapshot() {
        if (capabilityCapacityCache == null) {
            capabilityCapacityCache = getCapabilitySnapshot();
        }
        return capabilityCapacityCache;
    }

    @Nullable
    private NECraftingNetworkCluster refreshCapabilityNetworkAssociation() {
        NECraftingNetworkCluster network = cluster == null ? null : cluster.getNetworkCluster();
        if (network != capabilityNetworkAssociation) {
            capabilityNetworkAssociation = network;
            capabilitySnapshotCache = null;
            capabilityCapacityCache = null;
        }
        return network;
    }

    public long getLocalFtParallelCapacity() {
        return Math.max(0L, exactThreadCount);
    }

    /** Compatibility name for UI integrations; the authoritative value lives in the snapshot. */
    public int getOverlockTimes() {
        return getCapabilitySnapshot().theoreticalOverclock();
    }

    private int getCraftingNetworkMemberCount() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? Math.max(1, cluster.getNetworkCluster().getMembers().size())
            : 1;
    }

    private Component getCraftingDisplayTitle() {
        return Component.translatable("gui.neoecoae.crafting.ui.title");
    }

    public int getDisplayedCoolantAmount() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().getCoolantAmount() : coolant;
    }

    public int getDisplayedCoolantCapacity() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().getCoolantCapacity() : MAX_COOLANT;
    }

    public FluidStack getDisplayedCoolantFluid() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().getCoolantFluid() : currentCoolantFluid;
    }

    public FluidStack getDisplayedOutputFluid() {
        return cluster != null && cluster.getOutputHatch() != null
            ? cluster.getOutputHatch().tank.getFluid() : FluidStack.EMPTY;
    }

    public int getDisplayedOutputCapacity() {
        return cluster != null && cluster.getOutputHatch() != null
            ? cluster.getOutputHatch().tank.getCapacity() : 0;
    }

    public boolean isOverclocked() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().isOverclocked() : overclocked;
    }

    public boolean isActiveCooling() {
        return cluster != null && cluster.getNetworkCluster() != null
            ? cluster.getNetworkCluster().isActiveCooling() : activeCooling;
    }

    public boolean isLocallyOverclocked() {
        return overclocked;
    }

    public boolean isLocallyActiveCooling() {
        return activeCooling;
    }

    public boolean isLocallyIgnoringPatternSubstitutions() {
        return liteCraftingMode;
    }

    public void applyNetworkIgnoringPatternSubstitutions(boolean value) {
        if (liteCraftingMode == value) return;
        liteCraftingMode = value;
        setChanged();
        markForUpdate();
    }

    public void applyNetworkOverclocked(boolean value) {
        if (overclocked == value) return;
        overclocked = value;
        updateInfo();
        setChanged();
        markForUpdate();
    }

    public void applyNetworkActiveCooling(boolean value) {
        if (activeCooling == value) return;
        activeCooling = value;
        // Cooling also gates unlimited virtual admission, so dispatch capacity must change with the mode.
        invalidateCapabilityCapacity();
        setChanged();
        markForUpdate();
    }

    void updateLocalCoolantState(int amount, int maxOverclock, FluidStack fluid) {
        coolant = amount;
        coolantMaxOverclock = maxOverclock;
        currentCoolantFluid = fluid;
        invalidateCapabilitySnapshot();
        setChanged();
        markForUpdate();
    }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (isMultiblockReplacementInProgress()) return;
        long startNanos = System.nanoTime();
        try {
            buildController.tick(level);
        } finally {
            recordPerformanceSample(System.nanoTime() - startNanos);
        }
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        UIElement buildWindow = buildPanel(holder);

        CraftingHostPanelUI.Config panelConfig = createCraftingPanelConfig(holder.player);
        UIElement root = CraftingHostPanelUI.create(panelConfig,
            GuideButton.create(holder.player, "neoecoae:neoecoae_intro/crafting_system.md"),
            MultiblockBuilderUI.createInlineOpenButton(buildWindow), buildWindow, this::getMaintenanceStatusTooltip,
            this::getTier, this::getBlockState);
        return ECOModularUI.create(root, holder.player);
    }

    private CraftingHostPanelUI.Config createCraftingPanelConfig(Player player) {
        MutableLong modeSwitchNoticeUntil = new MutableLong();
        Runnable showModeSwitchNotice = () -> modeSwitchNoticeUntil.setValue(Util.getMillis() + MODE_SWITCH_NOTICE_DURATION_MS);
        return new CraftingHostPanelUI.Config(
            this::getCraftingDisplayTitle,
            () -> Util.getMillis() < modeSwitchNoticeUntil.longValue()
                ? Component.translatable("gui.neoecoae.crafting.mode_switch_blocked") : Component.empty(),
            () -> Math.max(1, getCapabilitySnapshot().networkMultiplier()),
            () -> getMainNode().isOnline() && getMainNode().getGrid() != null,
            this::isOverclocked,
            () -> isCraftingPanelVirtualMode(getCapabilitySnapshot()),
            () -> setOverclocked(player, !isOverclocked(), showModeSwitchNotice),
            this::isActiveCooling,
            () -> setActiveCooling(player, !isActiveCooling(), showModeSwitchNotice),
            this::getPooledActiveWorkerCount,
            this::getPooledWorkerCount,
            this::getSingleCoreProcessingCapacity,
            () -> getCapabilitySnapshot().ftParallelCapacity(),
            () -> getCapabilitySnapshot().overflowCapacity(),
            () -> getCapabilitySnapshot().parallelLimit(),
            this::getOverlockTimes,
            this::getEffectiveOverclockTimes,
            () -> getCapabilitySnapshot().virtualMode()
                ? 1 : CraftingHostPanelUI.formatRecipeTimeTicks(getExecutionOverclockTimes()),
            this::getPerformanceAverageNanos,
            this::getMaxEnergyUsage,
            this::hasCreativeEnergy,
            this::getDisplayedCoolantAmount,
            this::getDisplayedCoolantCapacity,
            this::getDisplayedCoolingMaxOverclock,
            this::getDisplayedCoolantFluid,
            this::getDisplayedOutputFluid,
            this::getDisplayedOutputCapacity,
            this::getRegistryAccessForUi,
            this::getActiveTaskEntries,
            this::isIgnoringPatternSubstitutions,
            this::getSubstitutionPatternCount,
            () -> toggleIgnoringPatternSubstitutions(player),
            this::getNetworkFrequency,
            delta -> {
                if (canPlayerInteract(player)) adjustNetworkFrequency(delta);
            },
            this::getCraftingControllerPanelState,
            () -> getDisplayedQueuedCraftQuantity().toBigInteger(),
            () -> {
                CraftingCapabilitySnapshot.Capacity capacity = getCraftingPanelBatchCapacity(getCapabilitySnapshot());
                return capacity.unlimited() ? Long.MAX_VALUE : capacity.finiteValue();
            },
            () -> {
                NECraftingNetworkCluster network = cluster == null ? null : cluster.getNetworkCluster();
                return network == null ? (hasNormalNetworkSwitch() ? 1 : 0) : network.getNormalSwitchHostCount();
            },
            () -> {
                NECraftingNetworkCluster network = cluster == null ? null : cluster.getNetworkCluster();
                return network == null ? (hasHighEnergyNetworkSwitch() ? 1 : 0) : network.getHighEnergySwitchHostCount();
            },
            () -> new ItemStack(getBlockState().getBlock()),
            this::getCraftingControllerWorkerOutputs
        );
    }

    /** Uses local physical FT positions and the exchange domain's shared runtime counters. */
    public CraftingControllerPanelState getCraftingControllerPanelState() {
        if (!formed || cluster == null) {
            return CraftingControllerPanelState.UNFORMED;
        }
        Direction top = OrientationStrategies.horizontalFacing().getSide(getBlockState(), RelativeSide.TOP);
        Map<BlockPos, Integer> cores = new LinkedHashMap<>();
        for (ECOCraftingParallelCoreBlockEntity core : cluster.getParallelCores()) {
            cores.put(core.getBlockPos(), core.getTier().getTier());
        }
        List<ECOCraftingWorkerBlockEntity> workers = getCraftingControllerWorkers();
        List<Integer> upper = new ArrayList<>(workers.size());
        List<Integer> lower = new ArrayList<>(workers.size());
        for (ECOCraftingWorkerBlockEntity worker : workers) {
            upper.add(cores.getOrDefault(worker.getBlockPos().relative(top), 0));
            lower.add(cores.getOrDefault(worker.getBlockPos().relative(top.getOpposite()), 0));
        }
        CraftingCapabilitySnapshot snapshot = getCapabilitySnapshot();
        var batchCapacity = getCraftingPanelBatchCapacity(snapshot);
        return CraftingControllerPanelState.of(
            getTier().getTier(), upper, lower, workers.size(), mirrored,
            CraftingControllerPanelState.coolantVisible(
                isActiveCooling(), getDisplayedCoolantFluid(), getDisplayedCoolantAmount()),
            hasNetworkSwitch(),
            batchCapacity.unlimited() ? CraftingControllerPanelState.FULL
                : CraftingControllerPanelState.permille(
                    getDisplayedQueuedCraftCount(), batchCapacity.finiteValue()),
            CraftingControllerPanelState.permille(snapshot.activeFxCount(), snapshot.physicalFxCount())
        );
    }

    private List<ECOCraftingWorkerBlockEntity> getCraftingControllerWorkers() {
        if (!formed || cluster == null) return List.of();
        return cluster.getWorkers().stream()
            .sorted(Comparator.comparingDouble(worker -> worker.getBlockPos().distSqr(getBlockPos())))
            .limit(CraftingControllerPanelState.SLOT_COUNT)
            .toList();
    }

    /** Item icons in the same screen cells as the local FX/FT layout, including empty and mirrored cells. */
    public List<ItemStack> getCraftingControllerWorkerItems() {
        return getCraftingControllerWorkerOutputs().stream()
            .map(CraftingOutputDisplay::item).toList();
    }

    public List<CraftingOutputDisplay> getCraftingControllerWorkerOutputs() {
        var outputs = new ArrayList<>(java.util.Collections.nCopies(
            CraftingControllerPanelState.SLOT_COUNT, CraftingOutputDisplay.EMPTY));
        NECraftingNetworkCluster network = formed && cluster != null ? cluster.getNetworkCluster() : null;
        if (network != null) {
            // Jobs run on any member, so the cells list the group's busy workers, not just this host's.
            List<CraftingOutputDisplay> pooled = packOutputs(network.collectCandidateWorkers().stream()
                .map(ECOCraftingWorkerBlockEntity::getCraftingDisplayOutput).toList(), outputs.size());
            for (int slot = 0; slot < Math.min(pooled.size(), outputs.size()); slot++) {
                outputs.set(CraftingControllerPanelState.cellOf(slot, mirrored), pooled.get(slot));
            }
            return outputs;
        }
        List<ECOCraftingWorkerBlockEntity> workers = getCraftingControllerWorkers();
        for (int slot = 0; slot < workers.size(); slot++) {
            outputs.set(CraftingControllerPanelState.cellOf(slot, mirrored), workers.get(slot).getCraftingDisplayOutput());
        }
        return outputs;
    }

    /**
     * Idle workers drop out and each busy worker keeps its own cell, so the panel shows per-worker batch amounts.
     * Only workers beyond the available cells fold into the least-loaded cell already showing the same item.
     */
    static List<CraftingOutputDisplay> packOutputs(List<CraftingOutputDisplay> perWorker, int cells) {
        List<CraftingOutputDisplay> packed = new ArrayList<>();
        for (CraftingOutputDisplay output : perWorker) {
            if (output.item().isEmpty()) continue;
            if (packed.size() < cells) {
                packed.add(output);
                continue;
            }
            int targetIndex = -1;
            for (int index = 0; index < packed.size(); index++) {
                CraftingOutputDisplay shown = packed.get(index);
                if (!ItemStack.isSameItemSameComponents(shown.item(), output.item())) continue;
                if (targetIndex < 0 || shown.amount().compareTo(packed.get(targetIndex).amount()) < 0) {
                    targetIndex = index;
                }
            }
            if (targetIndex >= 0) {
                CraftingOutputDisplay shown = packed.get(targetIndex);
                packed.set(targetIndex, new CraftingOutputDisplay(shown.item(), PlannerAmount.of(shown.amount())
                    .add(PlannerAmount.of(output.amount())).toBigInteger()));
            }
        }
        return packed;
    }

    public long getDisplayedQueuedCraftCount() {
        return getDisplayedQueuedCraftQuantity().longValueSaturated();
    }

    private PlannerAmount getDisplayedQueuedCraftQuantity() {
        PlannerAmount total = PlannerAmount.ZERO;
        for (ECOCraftingWorkerBlockEntity worker : collectDisplayedWorkers()) {
            total = total.add(worker.getQueuedCraftQuantity());
        }
        return total;
    }

    private boolean isIgnoringPatternSubstitutions() {
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        return settings != null
            ? settings.neoecoae$isIgnoringPatternSubstitutions()
            : liteCraftingMode;
    }

    private int getSubstitutionPatternCount() {
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        return settings == null ? 0 : settings.neoecoae$getSubstitutionPatternCount();
    }

    private void toggleIgnoringPatternSubstitutions(Player player) {
        if (!canPlayerInteract(player)) return;
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        if (settings != null) {
            settings.neoecoae$setIgnoringPatternSubstitutions(
                !settings.neoecoae$isIgnoringPatternSubstitutions());
        } else {
            applyNetworkIgnoringPatternSubstitutions(!liteCraftingMode);
        }
    }

    private boolean hasRunningCrafting() {
        // Include every host in the network: mode changes affect all running batches.
        return getRunningThreadCount() > 0;
    }

    protected Component getVirtualCraftingBlockedNotice() {
        if (!isFullVirtualCraftingMode()) return Component.empty();
        int coolantTier = getDisplayedCoolingMaxOverclock();
        if (isActiveCooling() && coolantTier >= 0 && coolantTier < MAX_OVERCLOCK_TIMES) {
            return Component.translatable("gui.neoecoae.crafting.virtual_blocked.coolant_tier",
                coolantTier, MAX_OVERCLOCK_TIMES);
        }
        if (!hasVirtualCraftingCoolant()) {
            return Component.translatable("gui.neoecoae.crafting.virtual_blocked.coolant_type",
                getVirtualCraftingCoolantNames());
        }
        return switch (getVirtualCraftingBlockedResult()) {
            case COOLANT_UNAVAILABLE -> Component.translatable("gui.neoecoae.crafting.virtual_blocked.coolant");
            case ENERGY_UNAVAILABLE -> Component.translatable("gui.neoecoae.crafting.virtual_blocked.energy");
            case STARTED -> Component.empty();
        };
    }

    private VirtualLaneStartResult getVirtualCraftingBlockedResult() {
        if (!isFullVirtualCraftingMode() || getRunningThreadCount() <= 0) return VirtualLaneStartResult.STARTED;
        // Use the same network-wide worker population as the task list. Successful lanes cannot hide a
        // different lane's failure, and querying diagnostics never probes or charges resources again.
        long tick = TickHandler.instance().getCurrentTick();
        VirtualLaneStartResult result = VirtualLaneStartResult.STARTED;
        for (ECOCraftingWorkerBlockEntity worker : collectDisplayedWorkers()) {
            if (worker.isRemoved()) continue;
            VirtualLaneStartResult blocked = worker.getVirtualCraftingBlockedResult(tick);
            if (blocked == VirtualLaneStartResult.COOLANT_UNAVAILABLE) return blocked;
            if (blocked == VirtualLaneStartResult.ENERGY_UNAVAILABLE) result = blocked;
        }
        return result;
    }

    Component getMaintenanceStatusTooltip() {
        List<Component> lines = new ArrayList<>();
        CraftingCapabilitySnapshot snapshot = getCapabilitySnapshot();
        if (formed && snapshot.virtualMode()) {
            Component blocked = getVirtualCraftingBlockedNotice();
            if (!blocked.getString().isEmpty()) {
                MutableComponent result = Component.translatable("gui.neoecoae.crafting.virtual_blocked.title")
                    .withColor(0xFFFF5555)
                    .append("\n").append(blocked)
                    .append("\n").append(Component.translatable("gui.neoecoae.crafting.virtual_blocked.coolant_required",
                        getVirtualCraftingCoolantNames(), MAX_OVERCLOCK_TIMES, VIRTUAL_COOLANT_PER_LANE_TICK))
                    .append("\n").append(Component.translatable("gui.neoecoae.crafting.virtual_blocked.energy_required",
                        NECraftingNetworkCluster.VIRTUAL_CRAFTING_POWER_PER_TICK));
                int coolantTier = getDisplayedCoolingMaxOverclock();
                // Lower-tier or unsupported buffers must be emptied outside virtual execution.
                if ((coolantTier >= 0 && coolantTier < MAX_OVERCLOCK_TIMES) || !hasVirtualCraftingCoolant()) {
                    result.append("\n").append(Component.translatable("gui.neoecoae.crafting.virtual_blocked.coolant_hint"));
                    result.append("\n").append(Component.translatable("gui.neoecoae.crafting.virtual_blocked.coolant_recovery"));
                }
                return result;
            }
            return Component.translatable("gui.neoecoae.crafting.virtual_status.infinite")
                .withColor(0xFF55FF8A);
        }
        MutableComponent title = Component.translatable("gui.neoecoae.crafting.virtual_status.title")
            .withColor(0xFFD8B4FE);
        if (!isOverclocked()) lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.overclock"));
        if (!isActiveCooling()) lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.cooling"));
        if (!hasVirtualCraftingCoolant()) lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.coolant_type",
            getVirtualCraftingCoolantNames()));
        NECraftingNetworkCluster network = cluster == null ? null : cluster.getNetworkCluster();
        List<NECraftingCluster> members = network == null ? List.of() : network.getMembers();
        int hostCount = getCraftingNetworkMemberCount();
        if (hostCount != NEFrequencyAllocator.HOST_LIMIT) {
            lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.host_count", hostCount, NEFrequencyAllocator.HOST_LIMIT));
        }
        boolean highEnergy = false, wrongTier = false, shortHost = false;
        if (network != null) for (NECraftingCluster member : members) {
            ECOCraftingSystemBlockEntity controller = member.getController();
            if (controller != null) {
                highEnergy |= !controller.hasHighEnergyNetworkSwitch();
                wrongTier |= !controller.getTier().supportsFeature(ECOFeature.VIRTUAL_CRAFTING);
                shortHost |= member.getWorkers().size() != controller.getMaxBuildLength();
            }
        }
        if (network == null) {
            highEnergy = !hasHighEnergyNetworkSwitch();
            wrongTier = !getTier().supportsFeature(ECOFeature.VIRTUAL_CRAFTING);
            shortHost = cluster == null || cluster.getWorkers().size() != getMaxBuildLength();
        }
        if (wrongTier) lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.f9"));
        if (highEnergy) lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.high_energy_switch"));
        if (shortHost) lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.max_length"));
        if (lines.isEmpty()) lines.add(Component.translatable("gui.neoecoae.crafting.virtual_reason.topology"));
        MutableComponent result = title;
        for (Component line : lines) {
            result.append("\n").append(line.copy().withColor(0xFFFF5555));
        }
        return result;
    }

    private void setOverclocked(Player player, boolean overclocked, Runnable onBlocked) {
        if (!canPlayerInteract(player)) return;
        if (hasRunningCrafting()) {
            onBlocked.run();
            return;
        }
        if (cluster != null && cluster.getNetworkCluster() != null) {
            cluster.getNetworkCluster().setOverclocked(overclocked);
        } else {
            applyNetworkOverclocked(overclocked);
        }
    }

    private void setActiveCooling(Player player, boolean activeCooling, Runnable onBlocked) {
        if (!canPlayerInteract(player)) return;
        if (hasRunningCrafting()) {
            onBlocked.run();
            return;
        }
        if (cluster != null && cluster.getNetworkCluster() != null) {
            cluster.getNetworkCluster().setActiveCooling(activeCooling);
        } else {
            applyNetworkActiveCooling(activeCooling);
        }
    }

    private HolderLookup.Provider getRegistryAccessForUi() {
        if (level != null) {
            return level.registryAccess();
        }
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer()
            .getServerResources()
            .managers()
            .fullRegistries()
            .get();
    }

    private List<ComputationTaskEntry> getActiveTaskEntries() {
        if (cluster == null) {
            return List.of();
        }
        return ECOCraftingTaskSummary.collect(collectDisplayedWorkers(), worldPosition);
    }

    /**
     * The task list has to describe the same worker population the FX-core readout counts. Both are pooled
     * across the Network Switch group, so a host whose own workers happen to be idle no longer reports "no
     * active tasks" while the group-wide core counter is moving.
     */
    private List<ECOCraftingWorkerBlockEntity> collectDisplayedWorkers() {
        if (cluster == null) {
            return List.of();
        }
        var network = cluster.getNetworkCluster();
        return network != null ? network.collectCandidateWorkers() : cluster.getWorkers();
    }

    private UIElement buildPanel(BlockUIMenuType.BlockUIHolder holder) {
        return MultiblockBuilderUI.createFloatingPanel(new MultiblockBuilderUI.Config(
            holder.player,
            () -> selectedBuildLength,
            () -> formed ? getBlockState().getOptionalValue(ECOCraftingSystem.MIRRORED).orElse(false) : mirrorBuild,
            mirror -> buildController.setMirrorBuild(holder.player, mirror),
            () -> buildController.decreaseBuildLength(holder.player),
            () -> buildController.increaseBuildLength(holder.player),
            () -> buildController.autoBuild(holder.player),
            () -> formed,
            () -> buildInProgress,
            buildController::createLocalPreviewPlan,
            this::getBuildDefinition
        ), buildController);
    }

    @Override
    public @Nullable MultiBlockDefinition getBuildDefinition() {
        return ECOMultiblockDefinitions.resolve(this,
            ECOMachineKind.CRAFTING, tier,
            () -> NEMultiBlocks.getCraftingSystemDefinition(tier));
    }

    @Override
    public int getMinBuildLength() {
        MultiBlockDefinition definition = getBuildDefinition();
        return definition == null ? 1 : definition.getExpandMin();
    }

    @Override
    public int getMaxBuildLength() {
        MultiBlockDefinition definition = getBuildDefinition();
        return definition == null ? 1 : definition.getExpandMax();
    }

    @Override
    public boolean canPlayerInteract(Player player) {
        return level != null && ECOCraftingSystem.isPlayerCloseEnough(level, worldPosition, player);
    }

    @Override
    public Level getBuildLevel() { return level; }

    @Override
    public BlockPos getBuildPosition() { return worldPosition; }

    @Override
    public BlockState getBuildState() { return getBlockState(); }

    @Override
    public int getSelectedBuildLength() { return selectedBuildLength; }

    @Override
    public void setSelectedBuildLength(int length) {
        if (selectedBuildLength == length) return;
        selectedBuildLength = length;
        invalidateCapabilityCapacity();
    }

    @Override
    public boolean isMirrorBuild() { return mirrorBuild; }

    @Override
    public void setMirrorBuild(boolean mirrorBuild) { this.mirrorBuild = mirrorBuild; }

    @Override
    public boolean isBuildInProgress() { return buildInProgress; }

    @Override
    public void setBuildInProgress(boolean buildInProgress) { this.buildInProgress = buildInProgress; }

    @Override
    public boolean isFormed() { return formed; }

    @Override
    public void rebuildAfterBuild() { rebuildMultiblock(); }

    @Override
    public void buildStateChanged() {
        setChanged();
        markForUpdate();
    }

}
