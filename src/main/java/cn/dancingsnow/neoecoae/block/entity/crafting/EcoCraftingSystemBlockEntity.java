package cn.dancingsnow.neoecoae.block.entity.crafting;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.EcoProgressLane;
import cn.dancingsnow.neoecoae.api.crafting.IEcoCraftingProgressProvider;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingCasingBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingInterfaceBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingNetworkSwitchBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingPatternBusBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingSystemBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingVentBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoFluidHatchBlock;
import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import cn.dancingsnow.neoecoae.config.NEServerConfig;
import cn.dancingsnow.neoecoae.content.crafting.CraftingStructures;
import cn.dancingsnow.neoecoae.crafting.CraftingCapabilitySnapshot;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingCoolingController;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingFrequency;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingLogicalNetwork;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.Transition;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance.TransitionKind;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.world.LevelMultiblockRegistry;
import cn.dancingsnow.neoecoae.multiblock.world.LevelWorldView;
import cn.dancingsnow.neoecoae.multiblock.world.MultiblockGridLinks;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingHostPanel;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import org.jspecify.annotations.Nullable;

/**
 * Controller block entity for the variable-length, mirrorable ECO Crafting Subsystem (L4 / L6 / L9).
 *
 * <p>Manages deterministic multiblock formation/hibernation, internal AE2 grid linking, coolant
 * buffering, capability/overclock calculation, worker dispatch, and optional logical pooling via
 * {@link EcoCraftingLogicalNetwork}.</p>
 */
public final class EcoCraftingSystemBlockEntity extends EcoNetworkedBlockEntity
    implements IGridTickable, IEcoCraftingProgressProvider {
    private record LogicalNetworkMachineKey(ResourceKey<Level> dimension, int frequency) {
    }
    private final Supplier<EcoTierSpec> tierSupplier;
    private final MultiblockInstance<BlockState> multiblock;
    private final EcoCraftingCoolingController coolingController;

    @DescSynced
    private int syncedRepeats = 0;

    @Persisted(key = "overclocked")
    @DescSynced
    private boolean overclocked = false;

    @Persisted(key = "active_cooling")
    @DescSynced
    private boolean activeCooling = false;

    @Persisted(key = "network_frequency")
    @DescSynced
    private int networkFrequency = EcoCraftingFrequency.DEFAULT_FREQUENCY;

    @Persisted(key = "selected_build_length")
    @DescSynced
    private int selectedBuildLength = CraftingStructures.maxRepeats();

    @Persisted(key = "mirror_build")
    @DescSynced
    private boolean mirrorBuild = false;

    // High-frequency runtime coolant state: persisted only (NOT @DescSynced), synced via open-UI bindings.
    @Persisted(key = "coolant")
    private int coolant = 0;

    @Persisted(key = "coolant_max_overclock")
    private int coolantMaxOverclock = -1;

    @Persisted(key = "coolant_fluid")
    private FluidStack currentCoolantFluid = FluidStack.EMPTY;

    private @Nullable EcoCraftingLogicalNetwork logicalNetwork;
    private @Nullable CraftingCapabilitySnapshot cachedStandaloneSnapshot;
    private int roundRobinWorkerIndex = 0;

    public record CoreMetrics(
        boolean formed,
        boolean mirrored,
        boolean overclocked,
        boolean activeCooling,
        boolean virtualMode,
        boolean online,
        int networkFrequency,
        int networkMultiplier,
        int normalSwitches,
        int highEnergySwitches,
        int activeFx,
        int physicalFx
    ) {
        public static final CoreMetrics EMPTY = new CoreMetrics(
            false, false, false, false, false, false, EcoCraftingFrequency.DEFAULT_FREQUENCY, 0, 0, 0, 0, 0
        );

        public static final Codec<CoreMetrics> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("f").forGetter(CoreMetrics::formed),
            Codec.BOOL.fieldOf("m").forGetter(CoreMetrics::mirrored),
            Codec.BOOL.fieldOf("o").forGetter(CoreMetrics::overclocked),
            Codec.BOOL.fieldOf("c").forGetter(CoreMetrics::activeCooling),
            Codec.BOOL.fieldOf("v").forGetter(CoreMetrics::virtualMode),
            Codec.BOOL.fieldOf("on").forGetter(CoreMetrics::online),
            Codec.INT.fieldOf("fr").forGetter(CoreMetrics::networkFrequency),
            Codec.INT.fieldOf("mu").forGetter(CoreMetrics::networkMultiplier),
            Codec.INT.fieldOf("ns").forGetter(CoreMetrics::normalSwitches),
            Codec.INT.fieldOf("hs").forGetter(CoreMetrics::highEnergySwitches),
            Codec.INT.fieldOf("af").forGetter(CoreMetrics::activeFx),
            Codec.INT.fieldOf("pf").forGetter(CoreMetrics::physicalFx)
        ).apply(i, CoreMetrics::new));
    }

    public record ThroughputMetrics(
        long queuedCrafts,
        long batchCapacity,
        long ftParallel,
        long overflow,
        long parallelLimit,
        int theoreticalOc,
        int effectiveOc,
        int executionTicks,
        long energyUsage,
        double storedEnergy,
        double maxEnergy
    ) {
        public static final ThroughputMetrics EMPTY =
            new ThroughputMetrics(0L, 0L, 0L, 0L, 0L, 0, 0, 10, 0L, 0.0D, 0.0D);

        public static final Codec<ThroughputMetrics> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("q").forGetter(ThroughputMetrics::queuedCrafts),
            Codec.LONG.fieldOf("bc").forGetter(ThroughputMetrics::batchCapacity),
            Codec.LONG.fieldOf("ft").forGetter(ThroughputMetrics::ftParallel),
            Codec.LONG.fieldOf("ov").forGetter(ThroughputMetrics::overflow),
            Codec.LONG.fieldOf("pl").forGetter(ThroughputMetrics::parallelLimit),
            Codec.INT.fieldOf("to").forGetter(ThroughputMetrics::theoreticalOc),
            Codec.INT.fieldOf("eo").forGetter(ThroughputMetrics::effectiveOc),
            Codec.INT.fieldOf("et").forGetter(ThroughputMetrics::executionTicks),
            Codec.LONG.fieldOf("eu").forGetter(ThroughputMetrics::energyUsage),
            Codec.DOUBLE.fieldOf("se").forGetter(ThroughputMetrics::storedEnergy),
            Codec.DOUBLE.fieldOf("me").forGetter(ThroughputMetrics::maxEnergy)
        ).apply(i, ThroughputMetrics::new));
    }

    public record CoolantMetrics(
        int amount,
        int capacity,
        int maxOverclock,
        FluidStack coolantFluid,
        FluidStack outputFluid,
        int outputCapacity
    ) {
        public static final CoolantMetrics EMPTY = new CoolantMetrics(
            0, EcoCraftingCoolingController.MAX_COOLANT, -1, FluidStack.EMPTY, FluidStack.EMPTY, 0
        );

        public static final Codec<CoolantMetrics> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("a").forGetter(CoolantMetrics::amount),
            Codec.INT.fieldOf("ca").forGetter(CoolantMetrics::capacity),
            Codec.INT.fieldOf("mo").forGetter(CoolantMetrics::maxOverclock),
            FluidStack.OPTIONAL_CODEC.optionalFieldOf("cf", FluidStack.EMPTY).forGetter(CoolantMetrics::coolantFluid),
            FluidStack.OPTIONAL_CODEC.optionalFieldOf("of", FluidStack.EMPTY).forGetter(CoolantMetrics::outputFluid),
            Codec.INT.fieldOf("oc").forGetter(CoolantMetrics::outputCapacity)
        ).apply(i, CoolantMetrics::new));
    }

    public record WorkerCellInfo(
        int upperTier,
        int lowerTier,
        ItemStack outputItem,
        long outputAmount
    ) {
        public static final Codec<WorkerCellInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("u").forGetter(WorkerCellInfo::upperTier),
            Codec.INT.fieldOf("l").forGetter(WorkerCellInfo::lowerTier),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("i", ItemStack.EMPTY).forGetter(WorkerCellInfo::outputItem),
            Codec.LONG.fieldOf("a").forGetter(WorkerCellInfo::outputAmount)
        ).apply(i, WorkerCellInfo::new));
    }

    /**
     * Open-UI-only telemetry snapshot bound while a player has {@link CraftingHostPanel} open.
     */
    public record HostSnapshot(
        CoreMetrics core,
        ThroughputMetrics throughput,
        CoolantMetrics coolant,
        List<WorkerCellInfo> cells
    ) {
        public static final HostSnapshot EMPTY =
            new HostSnapshot(CoreMetrics.EMPTY, ThroughputMetrics.EMPTY, CoolantMetrics.EMPTY, List.of());

        public static final Codec<HostSnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
            CoreMetrics.CODEC.fieldOf("c").forGetter(HostSnapshot::core),
            ThroughputMetrics.CODEC.fieldOf("t").forGetter(HostSnapshot::throughput),
            CoolantMetrics.CODEC.fieldOf("l").forGetter(HostSnapshot::coolant),
            WorkerCellInfo.CODEC.listOf().optionalFieldOf("w", List.of()).forGetter(HostSnapshot::cells)
        ).apply(i, HostSnapshot::new));
    }

    public EcoCraftingSystemBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState state,
        Supplier<EcoTierSpec> tierSupplier
    ) {
        super(type, pos, state);
        this.tierSupplier = tierSupplier;
        this.multiblock = new MultiblockInstance<>(CraftingStructures.craftingSystem(tierSupplier.get()), pos);
        this.coolingController = new EcoCraftingCoolingController(new CoolantHostAdapter());
        this.getMainNode()
            .setIdlePowerUsage(64.0D)
            .setExposedOnSides(Set.of())
            .setVisualRepresentation(state.getBlock())
            .addService(IGridTickable.class, this);
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    public Direction frontFacing() {
        return getBlockState().getValue(EcoCraftingSystemBlock.FACING);
    }

    public int maxRepeats() {
        return CraftingStructures.maxRepeats();
    }

    public boolean isMultiblockFormed() {
        if (level != null && level.isClientSide()) {
            BlockState state = getBlockState();
            return state.hasProperty(EcoCraftingSystemBlock.FORMED)
                && state.getValue(EcoCraftingSystemBlock.FORMED);
        }
        return multiblock.isFormed();
    }

    public boolean isMirrored() {
        if (level != null && level.isClientSide()) {
            BlockState state = getBlockState();
            return state.hasProperty(EcoCraftingSystemBlock.MIRRORED)
                && state.getValue(EcoCraftingSystemBlock.MIRRORED);
        }
        StructureOrientation orientation = multiblock.orientation();
        return orientation != null && orientation.mirrored();
    }

    public boolean hasNormalNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(EcoCraftingSystemBlock.NETWORK_SWITCH)
            && state.getValue(EcoCraftingSystemBlock.NETWORK_SWITCH);
    }

    public boolean hasHighEnergyNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(EcoCraftingSystemBlock.HIGH_ENERGY_NETWORK_SWITCH)
            && state.getValue(EcoCraftingSystemBlock.HIGH_ENERGY_NETWORK_SWITCH);
    }

    public boolean hasNetworkSwitch() {
        return hasNormalNetworkSwitch() || hasHighEnergyNetworkSwitch();
    }

    public int syncedRepeats() {
        return syncedRepeats;
    }

    public int selectedBuildLength() {
        return Math.clamp(selectedBuildLength, CraftingStructures.MIN_REPEATS, maxRepeats());
    }

    public void setSelectedBuildLength(int length) {
        this.selectedBuildLength = Math.clamp(length, CraftingStructures.MIN_REPEATS, maxRepeats());
        saveChanges();
    }

    public boolean mirrorBuild() {
        return mirrorBuild;
    }

    public void setMirrorBuild(boolean mirror) {
        this.mirrorBuild = mirror;
        saveChanges();
    }

    public int networkFrequency() {
        return EcoCraftingFrequency.normalize(networkFrequency);
    }

    public void setNetworkFrequency(int frequency) {
        int normalized = EcoCraftingFrequency.normalize(frequency);
        if (this.networkFrequency == normalized) {
            return;
        }
        this.networkFrequency = normalized;
        saveChanges();
        if (level instanceof ServerLevel) {
            EcoCraftingLogicalNetwork.refresh(this);
            invalidateCapability();
        }
    }

    public @Nullable EcoCraftingLogicalNetwork logicalNetwork() {
        return logicalNetwork;
    }

    public void setLogicalNetwork(@Nullable EcoCraftingLogicalNetwork network) {
        this.logicalNetwork = network;
        invalidateCapability();
    }

    public boolean isLocallyOverclocked() {
        return overclocked;
    }

    public boolean isLocallyActiveCooling() {
        return activeCooling;
    }

    public boolean isOverclocked() {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        return net != null ? net.isOverclocked() : overclocked;
    }

    public boolean isActiveCooling() {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        return net != null ? net.isActiveCooling() : activeCooling;
    }

    public boolean setOverclocked(boolean value) {
        if (hasRunningCrafts()) {
            return false;
        }
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        if (net != null) {
            net.broadcastModes(value, net.isActiveCooling());
        } else {
            applyNetworkModes(value, activeCooling);
        }
        return true;
    }

    public boolean setActiveCooling(boolean value) {
        if (hasRunningCrafts()) {
            return false;
        }
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        if (net != null) {
            net.broadcastModes(net.isOverclocked(), value);
        } else {
            applyNetworkModes(overclocked, value);
        }
        return true;
    }

    public void applyNetworkModes(boolean newOverclocked, boolean newActiveCooling) {
        if (this.overclocked == newOverclocked && this.activeCooling == newActiveCooling) {
            return;
        }
        this.overclocked = newOverclocked;
        this.activeCooling = newActiveCooling;
        invalidateCapability();
        saveChanges();
        wakeGrid();
    }

    public boolean isFullVirtualCraftingMode() {
        return capabilitySnapshot().virtualMode();
    }

    public boolean hasRunningCrafts() {
        return capabilitySnapshot().runningBatchCount() > 0;
    }

    public int batchPerWorkerCapacity() {
        CraftingCapabilitySnapshot.Capacity cap = capabilitySnapshot().batchPerFx();
        if (cap.unlimited()) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.min(Integer.MAX_VALUE, cap.finiteValue());
    }

    public CraftingCapabilitySnapshot capabilitySnapshot() {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        if (net != null) {
            return net.capabilitySnapshot();
        }
        if (cachedStandaloneSnapshot != null) {
            return cachedStandaloneSnapshot;
        }
        List<EcoCraftingWorkerBlockEntity> workers = localWorkers();
        int activeFx = 0;
        for (EcoCraftingWorkerBlockEntity worker : workers) {
            if (worker.isWorking()) {
                activeFx++;
            }
        }
        long standaloneOverclockedBatch = CraftingCapabilitySnapshot.saturatingMultiply(
            NEServerConfig.CRAFTING_WORKER_BASE_CRAFTS,
            tier().overclockedQueueMultiplier()
        );
        CraftingCapabilitySnapshot snapshot = CraftingCapabilitySnapshot.calculate(new CraftingCapabilitySnapshot.Input(
            workers.size(),
            activeFx,
            hasNormalNetworkSwitch() ? 1 : 0,
            hasHighEnergyNetworkSwitch() ? 1 : 0,
            standaloneOverclockedBatch,
            localFtParallelCapacity(),
            activeFx,
            overclocked,
            activeCooling,
            tier().overclockedPowerMultiplier(),
            false,
            new CraftingCapabilitySnapshot.CoolantState(
                activeCooling,
                coolant,
                EcoCraftingCoolingController.MAX_COOLANT,
                coolingController.getCurrentCoolingMaxOverclock()
            )
        ));
        cachedStandaloneSnapshot = snapshot;
        return snapshot;
    }

    public void invalidateCapability() {
        cachedStandaloneSnapshot = null;
        if (logicalNetwork != null) {
            logicalNetwork.invalidateSnapshot();
        }
    }

    public void onWorkerStateChanged() {
        invalidateCapability();
    }

    public long localFtParallelCapacity() {
        if (!multiblock.isFormed() || level == null) {
            return 0L;
        }
        long total = 0L;
        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.PARALLEL_CORE)) {
            if (level.isLoaded(pos)
                && level.getBlockEntity(pos) instanceof EcoCraftingParallelCoreBlockEntity core) {
                long contrib = Math.max(0L, core.tier().crafterParallel());
                if (overclocked) {
                    contrib = CraftingCapabilitySnapshot.saturatingAdd(
                        contrib,
                        Math.max(0L, core.tier().overclockedCrafterParallel())
                    );
                }
                total = CraftingCapabilitySnapshot.saturatingAdd(total, contrib);
            }
        }
        return total;
    }

    public List<EcoCraftingWorkerBlockEntity> localWorkers() {
        if (!multiblock.isFormed() || level == null) {
            return List.of();
        }
        List<BlockPos> positions = new ArrayList<>(multiblock.positionsWithRole(SlotRole.WORKER));
        positions.sort(Comparator.comparingDouble(p -> p.distSqr(worldPosition)));
        List<EcoCraftingWorkerBlockEntity> result = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoCraftingWorkerBlockEntity worker) {
                result.add(worker);
            }
        }
        return result;
    }

    public List<EcoCraftingPatternBusBlockEntity> localPatternBuses() {
        if (!multiblock.isFormed() || level == null) {
            return List.of();
        }
        List<BlockPos> positions = new ArrayList<>(multiblock.positionsWithRole(SlotRole.PATTERN_BUS));
        positions.sort(Comparator.comparingDouble(p -> p.distSqr(worldPosition)));
        List<EcoCraftingPatternBusBlockEntity> result = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoCraftingPatternBusBlockEntity bus) {
                result.add(bus);
            }
        }
        return result;
    }

    public List<EcoCraftingPatternBusBlockEntity> patternDomainBuses() {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        return net != null ? net.patternBuses() : localPatternBuses();
    }

    public List<EcoCraftingWorkerBlockEntity> dispatchCandidateWorkers() {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        return net != null ? net.candidateWorkers() : localWorkers();
    }

    public boolean hasAvailableDispatchWorker() {
        return findAvailableDispatchWorker() != null;
    }

    public @Nullable EcoCraftingWorkerBlockEntity findAvailableDispatchWorker() {
        List<EcoCraftingWorkerBlockEntity> candidates = dispatchCandidateWorkers();
        int size = candidates.size();
        if (size == 0) {
            return null;
        }
        int start = Math.floorMod(roundRobinWorkerIndex, size);
        for (int offset = 0; offset < size; offset++) {
            int idx = (start + offset) % size;
            EcoCraftingWorkerBlockEntity candidate = candidates.get(idx);
            if (candidate.isAvailableForDispatch()) {
                roundRobinWorkerIndex = (idx + 1) % size;
                return candidate;
            }
        }
        return null;
    }

    public @Nullable EcoFluidInputHatchBlockEntity inputHatch() {
        if (!multiblock.isFormed() || level == null) {
            return null;
        }
        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.INPUT_HATCH)) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoFluidInputHatchBlockEntity hatch) {
                return hatch;
            }
        }
        return null;
    }

    public @Nullable EcoFluidOutputHatchBlockEntity outputHatch() {
        if (!multiblock.isFormed() || level == null) {
            return null;
        }
        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.OUTPUT_HATCH)) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EcoFluidOutputHatchBlockEntity hatch) {
                return hatch;
            }
        }
        return null;
    }

    public int localCoolantAmount() {
        return coolant;
    }

    public FluidStack localCoolantFluid() {
        return currentCoolantFluid;
    }

    public int localCoolingMaxOverclock() {
        return coolingController.getCurrentCoolingMaxOverclock();
    }

    public int localAvailableCoolant(int requested, int requiredOverclock) {
        return coolingController.getLocalAvailableCoolant(requested, requiredOverclock);
    }

    public boolean tryConsumeLocalCoolant(int amount, int requiredOverclock) {
        return coolingController.tryConsumeLocalCoolant(amount, requiredOverclock);
    }

    public boolean tryConsumeCoolant(int amount, int requiredOverclock) {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        if (net != null) {
            return net.tryConsumeCoolant(amount, requiredOverclock);
        }
        return tryConsumeLocalCoolant(amount, requiredOverclock);
    }

    public boolean tryStartVirtualLaneTick() {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        if (net == null || !isFullVirtualCraftingMode()) {
            return false;
        }
        if (isActiveCooling()
            && !net.hasCoolant(
                EcoCraftingCoolingController.VIRTUAL_COOLANT_PER_LANE_TICK,
                CraftingCapabilitySnapshot.MAX_OVERCLOCK
            )) {
            return false;
        }
        long gameTick = level == null ? 0L : level.getGameTime();
        if (!net.tryConsumeVirtualCraftingPower(gameTick, this::extractGridPower)) {
            return false;
        }
        return !isActiveCooling()
            || net.tryConsumeCoolant(
                EcoCraftingCoolingController.VIRTUAL_COOLANT_PER_LANE_TICK,
                CraftingCapabilitySnapshot.MAX_OVERCLOCK
            );
    }

    private boolean extractGridPower(double amount) {
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return false;
        }
        IEnergyService energy = grid.getEnergyService();
        if (energy.extractAEPower(amount, Actionable.SIMULATE, PowerMultiplier.CONFIG) < amount - 0.01D) {
            return false;
        }
        double extracted = energy.extractAEPower(amount, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (Double.isFinite(extracted) && extracted >= amount - 0.01D) {
            return true;
        }
        if (Double.isFinite(extracted) && extracted > 0.0D) {
            energy.injectPower(extracted, Actionable.MODULATE);
        }
        return false;
    }

    public int internalFaceMask(BlockPos memberPos) {
        if (!multiblock.isFormed()) {
            return 0;
        }
        int mask = 0;
        for (Direction dir : Direction.values()) {
            if (multiblock.members().containsKey(memberPos.relative(dir))) {
                mask |= (1 << dir.ordinal());
            }
        }
        return mask;
    }

    public void wakeGrid() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    @Override
    public int laneCapacity() {
        if (!isMultiblockFormed()) {
            return 1;
        }
        return Math.max(1, dispatchCandidateWorkers().size());
    }

    @Override
    public @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern) {
        if (!isMultiblockFormed()) {
            return null;
        }
        CraftingCapabilitySnapshot cap = capabilitySnapshot();
        int progressPerTick = Math.max(1, CraftingCapabilitySnapshot.progressPerTick(cap.effectiveOverclock()));
        long parallelCap = Math.max(1L, batchPerWorkerCapacity());
        List<EcoCraftingWorkerBlockEntity> candidates = dispatchCandidateWorkers();
        List<EcoProgressLane> lanes = new ArrayList<>();
        int virtualLanes = 0;
        int laneOrdinal = 0;

        for (EcoCraftingWorkerBlockEntity worker : candidates) {
            if (!worker.matchesPattern(pattern)) {
                continue;
            }
            var snap = worker.threadSnapshot();
            if (!snap.busy()) {
                continue;
            }
            laneOrdinal++;
            long batch = Math.max(1L, snap.craftCount());
            long laneCap = Math.max(batch, parallelCap);
            Component laneLabel = Component.literal("#" + laneOrdinal);
            if (snap.virtualBatch()) {
                virtualLanes++;
            }
            if (snap.outputsReady()) {
                lanes.add(EcoProgressLane.waitingOutput(
                    laneLabel,
                    batch,
                    0L,
                    Component.translatable("gui.neoecoae.craft_status.dispatch.waiting_output")
                ));
            } else {
                float laneProg = snap.maxProgress() > 0
                    ? (float) Math.clamp((double) snap.progress() / (double) snap.maxProgress(), 0.0D, 1.0D)
                    : 0.0F;
                int remProg = Math.max(0, snap.maxProgress() - snap.progress());
                int laneTicks = snap.virtualBatch() ? 1 : Math.ceilDiv(remProg, progressPerTick);
                float cycleTicks = snap.virtualBatch()
                    ? 1.0F
                    : (float) Math.max(1, Math.ceilDiv(Math.max(1, snap.maxProgress()), progressPerTick));
                lanes.add(EcoProgressLane.running(
                    laneLabel,
                    laneProg,
                    batch,
                    laneCap,
                    0L,
                    laneTicks,
                    cycleTicks,
                    null
                ));
            }
        }
        if (lanes.isEmpty()) {
            return null;
        }
        Component detail = virtualLanes > 0
            ? Component.translatable("gui.neoecoae.craft_status.dispatch.virtual_mode")
            : (cap.effectiveOverclock() > 0
                ? Component.translatable("gui.neoecoae.craft_status.dispatch.overclock", cap.effectiveOverclock())
                : null);
        return EcoMachineProgress.multi(Math.max(lanes.size(), candidates.size()), 0L, lanes, detail);
    }

    @Override
    public @Nullable Component craftingMachineName() {
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        Component base = getBlockState().getBlock().getName();
        if (net != null) {
            return Component.translatable("gui.neoecoae.craft_status.dispatch.crafting_network", base, networkFrequency());
        }
        return base;
    }

    @Override
    public @Nullable Object craftingMachineKey() {
        if (level == null) {
            return null;
        }
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        if (net != null) {
            return new LogicalNetworkMachineKey(level.dimension(), networkFrequency());
        }
        return GlobalPos.of(level.dimension(), worldPosition);
    }

    public HostSnapshot snapshotHost() {
        boolean formed = isMultiblockFormed();
        if (!formed || level == null || level.isClientSide()) {
            return new HostSnapshot(
                new CoreMetrics(
                    formed,
                    isMirrored(),
                    isOverclocked(),
                    isActiveCooling(),
                    false,
                    false,
                    networkFrequency(),
                    0,
                    hasNormalNetworkSwitch() ? 1 : 0,
                    hasHighEnergyNetworkSwitch() ? 1 : 0,
                    0,
                    0
                ),
                ThroughputMetrics.EMPTY,
                CoolantMetrics.EMPTY,
                List.of()
            );
        }

        CraftingCapabilitySnapshot cap = capabilitySnapshot();
        EcoCraftingLogicalNetwork net = activePooledNetwork();
        IGrid grid = getMainNode().getGrid();
        boolean online = grid != null && getMainNode().isOnline();
        double storedAe = grid == null ? 0.0D : grid.getEnergyService().getStoredPower();
        double maxAe = grid == null ? 0.0D : grid.getEnergyService().getMaxStoredPower();

        long queued = 0L;
        for (EcoCraftingWorkerBlockEntity worker : dispatchCandidateWorkers()) {
            queued = CraftingCapabilitySnapshot.saturatingAdd(queued, worker.queuedCraftCount());
        }

        long batchCap = cap.totalBatchCapacity().unlimited() ? -1L : cap.totalBatchCapacity().finiteValue();
        int execTicks = cap.virtualMode() ? 1 : CraftingCapabilitySnapshot.recipeTimeTicks(cap.executionOverclock());

        FluidStack coolantFluid = net != null ? net.displayedCoolantFluid() : currentCoolantFluid;
        EcoFluidOutputHatchBlockEntity outHatch = outputHatch();
        FluidStack outFluid = FluidStack.EMPTY;
        int outCap = 0;
        if (outHatch != null) {
            FluidResource outRes = outHatch.internalTank().getResource(0);
            int outAmt = outHatch.internalTank().getAmountAsInt(0);
            outCap = EcoFluidOutputHatchBlockEntity.CAPACITY;
            if (!outRes.isEmpty() && outAmt > 0) {
                outFluid = outRes.toStack(outAmt);
            }
        }

        List<EcoCraftingWorkerBlockEntity> localWorkers = localWorkers();
        List<WorkerCellInfo> cells = new ArrayList<>(Math.min(11, localWorkers.size()));
        int cellLimit = Math.min(11, localWorkers.size());
        for (int i = 0; i < cellLimit; i++) {
            EcoCraftingWorkerBlockEntity worker = localWorkers.get(i);
            BlockPos wp = worker.getBlockPos();
            int upperTier = parallelCoreTierAt(wp.above());
            int lowerTier = parallelCoreTierAt(wp.below());
            GenericStack disp = worker.displayedOutput();
            ItemStack item = disp != null && disp.what() instanceof AEItemKey itemKey
                ? itemKey.toStack(1)
                : ItemStack.EMPTY;
            long amt = disp != null ? disp.amount() : 0L;
            cells.add(new WorkerCellInfo(upperTier, lowerTier, item, amt));
        }

        return new HostSnapshot(
            new CoreMetrics(
                true,
                isMirrored(),
                isOverclocked(),
                isActiveCooling(),
                cap.virtualMode(),
                online,
                networkFrequency(),
                cap.networkMultiplier(),
                cap.normalSwitchHosts(),
                cap.highEnergySwitchHosts(),
                cap.activeFxCount(),
                cap.physicalFxCount()
            ),
            new ThroughputMetrics(
                queued,
                batchCap,
                cap.ftParallelCapacity(),
                cap.overflowCapacity(),
                cap.parallelLimit(),
                cap.theoreticalOverclock(),
                cap.effectiveOverclock(),
                execTicks,
                cap.energyUsage(),
                storedAe,
                maxAe
            ),
            new CoolantMetrics(
                (int) Math.min(Integer.MAX_VALUE, cap.coolantState().amount()),
                (int) Math.min(Integer.MAX_VALUE, cap.coolantState().capacity()),
                cap.coolantState().maxSupportedOverclock(),
                coolantFluid.isEmpty() ? FluidStack.EMPTY : coolantFluid.copyWithAmount(1),
                outFluid,
                outCap
            ),
            cells
        );
    }

    private int parallelCoreTierAt(BlockPos pos) {
        if (level != null && level.isLoaded(pos)
            && level.getBlockEntity(pos) instanceof EcoCraftingParallelCoreBlockEntity core) {
            return core.tier().level();
        }
        return 0;
    }

    public ModularUI createUI(Player player) {
        return CraftingHostPanel.create(this, player);
    }

    // -------------------------------------------------------------------------
    // Multiblock formation, hibernation & internal AE2 grid links
    // -------------------------------------------------------------------------

    public void recheckStructure(ServerLevel serverLevel) {
        if (isRemoved()) {
            return;
        }
        var registry = LevelMultiblockRegistry.forLevel(serverLevel);
        var view = new LevelWorldView(serverLevel);
        Set<BlockPos> previousClaimed = Set.copyOf(multiblock.members().keySet());
        Transition transition = multiblock.recheck(view, registry, frontFacing());
        handleTransition(serverLevel, transition, previousClaimed);
    }

    public void onMemberChunkLoaded(BlockPos memberPos) {
        if (!(level instanceof ServerLevel serverLevel) || isRemoved()) {
            return;
        }
        var registry = LevelMultiblockRegistry.forLevel(serverLevel);
        var view = new LevelWorldView(serverLevel);
        Set<BlockPos> previousClaimed = Set.copyOf(multiblock.members().keySet());
        Transition transition = multiblock.onMemberChunkLoaded(memberPos, view, registry, frontFacing());
        handleTransition(serverLevel, transition, previousClaimed);
    }

    public void onMemberChunkUnloaded(BlockPos memberPos) {
        if (level instanceof ServerLevel) {
            multiblock.onMemberChunkUnloaded(memberPos);
        }
    }

    public void onMemberBroken(BlockPos memberPos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        var registry = LevelMultiblockRegistry.forLevel(serverLevel);
        Set<BlockPos> previousClaimed = Set.copyOf(multiblock.members().keySet());
        Transition transition = multiblock.onMemberBroken(memberPos, registry);
        handleTransition(serverLevel, transition, previousClaimed);
    }

    private void handleTransition(ServerLevel serverLevel, Transition transition, Set<BlockPos> previousClaimed) {
        switch (transition.kind()) {
            case FORMED, RESUMED, RECONFIGURED -> {
                if (!transition.removedMembers().isEmpty()) {
                    releaseMemberStates(serverLevel, transition.removedMembers());
                }
                onFormed(serverLevel);
            }
            case DISBANDED -> onDisbanded(serverLevel, previousClaimed);
            case HIBERNATED -> {
                EcoCraftingLogicalNetwork.detach(this);
                destroyInternalGridLinks();
            }
            case UNCHANGED -> {
                if (multiblock.isFormed()) {
                    syncInternalGridLinks();
                }
            }
        }
    }

    private void onFormed(ServerLevel serverLevel) {
        StructureOrientation orientation = multiblock.orientation();
        boolean mirrored = orientation != null && orientation.mirrored();
        boolean hasNormalSwitch = false;
        boolean hasHighEnergySwitch = false;

        for (BlockPos pos : multiblock.positionsWithRole(SlotRole.NETWORK_SWITCH)) {
            BlockState swState = serverLevel.getBlockState(pos);
            if (swState.getBlock() instanceof EcoCraftingNetworkSwitchBlock sw) {
                if (sw.isHighEnergy()) {
                    hasHighEnergySwitch = true;
                } else {
                    hasNormalSwitch = true;
                }
            }
        }

        BlockState hostState = serverLevel.getBlockState(worldPosition);
        if (hostState.getBlock() instanceof EcoCraftingSystemBlock) {
            BlockState updated = hostState
                .setValue(EcoCraftingSystemBlock.FORMED, true)
                .setValue(EcoCraftingSystemBlock.MIRRORED, mirrored)
                .setValue(EcoCraftingSystemBlock.NETWORK_SWITCH, hasNormalSwitch)
                .setValue(EcoCraftingSystemBlock.HIGH_ENERGY_NETWORK_SWITCH, hasHighEnergySwitch);
            if (updated != hostState) {
                serverLevel.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
            }
        }

        for (BlockPos pos : multiblock.members().keySet()) {
            if (pos.equals(worldPosition) || !serverLevel.isLoaded(pos)) {
                continue;
            }
            BlockState st = serverLevel.getBlockState(pos);
            BlockState next = st;
            if (st.hasProperty(EcoCraftingCasingBlock.FORMED)) {
                next = next.setValue(EcoCraftingCasingBlock.FORMED, true);
            }
            if (st.hasProperty(EcoCraftingCasingBlock.INVISIBLE)) {
                boolean hidden = pos.distSqr(worldPosition) <= 3.0D;
                next = next.setValue(EcoCraftingCasingBlock.INVISIBLE, hidden);
            }
            if (next != st) {
                serverLevel.setBlock(pos, next, Block.UPDATE_CLIENTS);
            }
            if (serverLevel.getBlockEntity(pos) instanceof CraftingMember member) {
                member.bindController(worldPosition);
            }
        }

        this.syncedRepeats = multiblock.repeats();
        syncInternalGridLinks();
        EcoCraftingLogicalNetwork.refresh(this);
        invalidateCapability();
        saveChanges();
        markForUpdate();
        wakeGrid();
    }

    private void onDisbanded(ServerLevel serverLevel, Set<BlockPos> previousClaimed) {
        EcoCraftingLogicalNetwork.detach(this);
        destroyInternalGridLinks();

        if (!isRemoved() && serverLevel.isLoaded(worldPosition)) {
            BlockState hostState = serverLevel.getBlockState(worldPosition);
            if (hostState.getBlock() instanceof EcoCraftingSystemBlock) {
                BlockState updated = hostState
                    .setValue(EcoCraftingSystemBlock.FORMED, false)
                    .setValue(EcoCraftingSystemBlock.MIRRORED, false)
                    .setValue(EcoCraftingSystemBlock.NETWORK_SWITCH, false)
                    .setValue(EcoCraftingSystemBlock.HIGH_ENERGY_NETWORK_SWITCH, false);
                if (updated != hostState) {
                    serverLevel.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
                }
            }
        }

        releaseMemberStates(serverLevel, previousClaimed);

        this.syncedRepeats = 0;
        invalidateCapability();
        if (!isRemoved()) {
            saveChanges();
            markForUpdate();
        }
    }

    private void releaseMemberStates(ServerLevel serverLevel, Set<BlockPos> positions) {
        for (BlockPos pos : positions) {
            if (pos.equals(worldPosition) || !serverLevel.isLoaded(pos)) {
                continue;
            }
            BlockState st = serverLevel.getBlockState(pos);
            BlockState next = st;
            if (st.hasProperty(EcoCraftingCasingBlock.FORMED)) {
                next = next.setValue(EcoCraftingCasingBlock.FORMED, false);
            }
            if (st.hasProperty(EcoCraftingCasingBlock.INVISIBLE)) {
                next = next.setValue(EcoCraftingCasingBlock.INVISIBLE, false);
            }
            if (next != st) {
                serverLevel.setBlock(pos, next, Block.UPDATE_CLIENTS);
            }
            if (serverLevel.getBlockEntity(pos) instanceof CraftingMember member) {
                if (worldPosition.equals(member.controllerPos())) {
                    member.bindController(null);
                }
            }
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
            EcoCraftingLogicalNetwork.refresh(this);
            invalidateCapability();
            for (EcoCraftingPatternBusBlockEntity bus : localPatternBuses()) {
                ICraftingProvider.requestUpdate(bus.getMainNode());
            }
            for (EcoCraftingWorkerBlockEntity worker : localWorkers()) {
                if (worker.isWorking()) {
                    worker.wakeGrid();
                }
            }
            wakeGrid();
        }
    }

    private void destroyInternalGridLinks() {
        MultiblockGridLinks.clearInternalLinks(getMainNode().getNode());
    }

    private @Nullable EcoCraftingLogicalNetwork activePooledNetwork() {
        return logicalNetwork != null && logicalNetwork.isPooled() ? logicalNetwork : null;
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
            EcoCraftingLogicalNetwork.refresh(this);
            invalidateCapability();
        }
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 10, !multiblock.isFormed());
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!multiblock.isFormed()) {
            return TickRateModulation.SLEEP;
        }
        return coolingController.tickRefill() ? TickRateModulation.URGENT : TickRateModulation.IDLE;
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            recheckStructure(serverLevel);
            syncInternalGridLinks();
            if (multiblock.isFormed()) {
                EcoCraftingLogicalNetwork.refresh(this);
                invalidateCapability();
                wakeGrid();
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        EcoCraftingLogicalNetwork.detach(this);
        destroyInternalGridLinks();
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel) {
            var registry = LevelMultiblockRegistry.forLevel(serverLevel);
            Set<BlockPos> previousClaimed = multiblock.releaseOnControllerUnload(registry);
            onDisbanded(serverLevel, previousClaimed);
        }
        super.preRemoveSideEffects(pos, state);
    }

    private final class CoolantHostAdapter implements EcoCraftingCoolingController.Host {
        @Override
        public int coolantAmount() {
            return coolant;
        }

        @Override
        public int coolantMaxOverclock() {
            return coolantMaxOverclock;
        }

        @Override
        public FluidStack currentCoolantFluid() {
            return currentCoolantFluid;
        }

        @Override
        public boolean isLocallyActiveCooling() {
            return activeCooling;
        }

        @Override
        public boolean usesTickBasedCoolant() {
            return isFullVirtualCraftingMode();
        }

        @Override
        public void updateLocalCoolantState(int amount, int maxOverclock, FluidStack fluid) {
            coolant = amount;
            coolantMaxOverclock = maxOverclock;
            currentCoolantFluid = fluid;
            invalidateCapability();
            setChanged();
        }

        @Override
        public @Nullable FluidStacksResourceHandler inputTank() {
            EcoFluidInputHatchBlockEntity hatch = inputHatch();
            return hatch == null ? null : hatch.internalTank();
        }

        @Override
        public @Nullable FluidStacksResourceHandler outputTank() {
            EcoFluidOutputHatchBlockEntity hatch = outputHatch();
            return hatch == null ? null : hatch.internalTank();
        }

        @Override
        public @Nullable CoolingRecipe findCoolingRecipe(FluidStack input, FluidStack output) {
            if (!(level instanceof ServerLevel serverLevel) || input.isEmpty()) {
                return null;
            }
            CoolingRecipe recipe = CoolingRecipe.findForInput(serverLevel, FluidResource.of(input));
            if (recipe == null || !recipe.isOutputCompatible(output)) {
                return null;
            }
            return recipe;
        }
    }
}
