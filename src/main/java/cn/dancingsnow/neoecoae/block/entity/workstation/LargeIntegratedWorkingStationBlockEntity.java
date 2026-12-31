package cn.dancingsnow.neoecoae.block.entity.workstation;

import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.EcoProgressLane;
import cn.dancingsnow.neoecoae.api.crafting.IEcoCraftingProgressProvider;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import cn.dancingsnow.neoecoae.content.NERecipes;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationStructures;
import cn.dancingsnow.neoecoae.multiblock.MultiblockInstance;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.world.LevelMultiblockRegistry;
import cn.dancingsnow.neoecoae.multiblock.world.LevelWorldView;
import cn.dancingsnow.neoecoae.multiblock.world.MultiblockGridLinks;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeIntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.util.WorkstationOverclock;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import cn.dancingsnow.neoecoae.util.WorkstationThermal.ThermalState;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.RequireRerender;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Independent controller BlockEntity for the formed 3x2x2 Large Integrated Working Station.
 * Strictly isolated from {@link IntegratedWorkingStationBlockEntity} (zero inheritance).
 *
 * <p>Delegates multiblock formation and chunk-unload hibernation to {@link MultiblockInstance}, thermal math to
 * {@link WorkstationThermal}, parallel limits to {@link WorkstationOverclock}, and AE/FE routing to
 * {@link WorkstationPowerPriority}.
 */
public final class LargeIntegratedWorkingStationBlockEntity extends EcoNetworkedBlockEntity
    implements IGridTickable, InternalInventoryHost, IEcoCraftingProgressProvider {

    public static final double MAX_AE_STORAGE = 64_000_000.0;
    public static final int MAX_QUEUED_JOBS = 16;

    public record ActiveJob(
        List<GenericStack> outputs,
        long craftCount,
        double lockedAeCost,
        double progress,
        double speedMultiplier
    ) {
        public static final Codec<ActiveJob> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            GenericStack.CODEC.listOf().fieldOf("outputs").forGetter(ActiveJob::outputs),
            Codec.LONG.fieldOf("crafts").forGetter(ActiveJob::craftCount),
            Codec.DOUBLE.fieldOf("ae_cost").forGetter(ActiveJob::lockedAeCost),
            Codec.DOUBLE.fieldOf("progress").forGetter(ActiveJob::progress),
            Codec.DOUBLE.fieldOf("speed").forGetter(ActiveJob::speedMultiplier)
        ).apply(instance, ActiveJob::new));
    }

    /**
     * Compact UI-only high-frequency telemetry snapshot synced exclusively while a player has the screen open.
     */
    public record Telemetry(
        double temperature,
        boolean overheated,
        double internalAePower,
        int parallelMax,
        long parallelUsed,
        double coolingPerSecond,
        double naturalCoolingPerSecond,
        List<ActiveJob> activeJobs
    ) {
        public static final Codec<Telemetry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("temp").forGetter(Telemetry::temperature),
            Codec.BOOL.fieldOf("overheated").forGetter(Telemetry::overheated),
            Codec.DOUBLE.fieldOf("ae").forGetter(Telemetry::internalAePower),
            Codec.INT.fieldOf("p_max").forGetter(Telemetry::parallelMax),
            Codec.LONG.fieldOf("p_used").forGetter(Telemetry::parallelUsed),
            Codec.DOUBLE.fieldOf("cool").forGetter(Telemetry::coolingPerSecond),
            Codec.DOUBLE.fieldOf("nat_cool").forGetter(Telemetry::naturalCoolingPerSecond),
            ActiveJob.CODEC.listOf().fieldOf("jobs").forGetter(Telemetry::activeJobs)
        ).apply(instance, Telemetry::new));
    }

    private final IActionSource actionSource;
    private final MultiblockInstance<BlockState> multiblock;
    private final UnifiedFeEnergyHandler feCharger = new UnifiedFeEnergyHandler();
    private final AppEngInternalInventory moduleInv = new AppEngInternalInventory(this, 1, 1);

    @Persisted(key = "ae_power")
    private double internalAePower = 0.0;

    @Persisted(key = "thermal")
    private ThermalState thermalState = ThermalState.IDLE;

    @Persisted(key = "parallel_step")
    private int parallelPenaltyStep = 0;

    private double lastCoolingPerSecond = 0.0;
    private double lastNaturalCoolingPerSecond = 0.0;

    @Persisted(key = "overclock")
    @DescSynced
    private boolean overclockEnabled = false;

    @Persisted(key = "active_cooling")
    @DescSynced
    private boolean activeCoolingEnabled = false;

    @Persisted(key = "preheat_tier")
    @DescSynced
    private int preheatTargetTier = 0;

    @Persisted(key = "active_jobs")
    private final List<ActiveJob> activeJobs = new ArrayList<>();

    @DescSynced
    @RequireRerender
    private @Nullable Identifier syncedModuleId;

    @DescSynced
    private boolean syncedModuleInstalled = false;

    @DescSynced
    private int syncedCoolantTier = 0;

    private boolean disbanding = false;

    public LargeIntegratedWorkingStationBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.multiblock = new MultiblockInstance<>(WorkstationStructures.largeWorkstation(), pos);
        this.getMainNode()
            .setIdlePowerUsage(0.0)
            .setVisualRepresentation(WorkstationContent.INTEGRATED_WORKING_STATION.get())
            .setExposedOnSides(Set.of())
            .addService(IGridTickable.class, this);
        this.actionSource = IActionSource.ofMachine(this);
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return Set.of();
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        wakeGrid();
    }

    @Override
    public boolean isValidBlockState(BlockState state) {
        return super.isValidBlockState(state)
            && state.hasProperty(IntegratedWorkingStationBlock.FORMED)
            && state.getValue(IntegratedWorkingStationBlock.FORMED);
    }

    public void wakeGrid() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 20, !needsTicking());
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return TickRateModulation.SLEEP;
        }
        return tickServer(serverLevel);
    }

    public void initializeFromMorph(double carriedAePower) {
        this.internalAePower = Math.clamp(carriedAePower, 0.0, MAX_AE_STORAGE);
        if (level instanceof ServerLevel serverLevel) {
            recheckStructure(serverLevel);
        }
        setChanged();
        wakeGrid();
    }

    public boolean isMultiblockFormed() {
        return multiblock.isFormed();
    }

    public int internalFaceMask(BlockPos memberPos) {
        if (!multiblock.isFormed()) {
            return 0;
        }
        int mask = 0;
        for (Direction face : Direction.values()) {
            if (multiblock.members().containsKey(memberPos.relative(face))) {
                mask |= 1 << face.ordinal();
            }
        }
        return mask;
    }

    public boolean isPowerCorner(BlockPos memberPos) {
        StructureOrientation orientation = multiblock.orientation();
        if (!multiblock.isFormed() || orientation == null) {
            return false;
        }
        BlockPos local = orientation.worldToLocal(worldPosition, memberPos);
        return local.getY() == 0 && Math.abs(local.getX()) == 1 && (local.getZ() == 0 || local.getZ() == 1);
    }

    public @Nullable EnergyHandler getFeEnergyHandler(@Nullable Direction side) {
        return multiblock.isFormed() ? feCharger : null;
    }

    public double internalAePower() {
        return internalAePower;
    }

    public ThermalState thermalState() {
        return thermalState;
    }

    public int parallelPenaltyStep() {
        return parallelPenaltyStep;
    }

    public boolean isOverclockEnabled() {
        return overclockEnabled;
    }

    public void setOverclockEnabled(boolean enabled) {
        if (this.overclockEnabled != enabled) {
            this.overclockEnabled = enabled;
            setChanged();
            wakeGrid();
        }
    }

    public boolean isActiveCoolingEnabled() {
        return activeCoolingEnabled;
    }

    public void setActiveCoolingEnabled(boolean enabled) {
        if (this.activeCoolingEnabled != enabled) {
            this.activeCoolingEnabled = enabled;
            setChanged();
            wakeGrid();
        }
    }

    public int preheatTargetTier() {
        return preheatTargetTier;
    }

    public void togglePreheat() {
        if (preheatTargetTier > 0) {
            preheatTargetTier = 0;
        } else {
            preheatTargetTier = WorkstationOverclock.nextPreheatTier(thermalState.temperature());
        }
        setChanged();
        wakeGrid();
    }

    public AppEngInternalInventory moduleInventory() {
        return moduleInv;
    }

    public boolean hasInstalledModule() {
        if (level != null && level.isClientSide()) {
            return syncedModuleInstalled;
        }
        return !moduleInv.getStackInSlot(0).isEmpty();
    }

    public @Nullable WorkstationModule installedModule() {
        if (level != null && level.isClientSide()) {
            return syncedModuleId == null ? null : NERegistries.WORKSTATION_MODULE.getValue(syncedModuleId);
        }
        ItemStack stack = moduleInv.getStackInSlot(0);
        if (stack.isEmpty()) {
            return null;
        }
        for (WorkstationModule module : NERegistries.WORKSTATION_MODULE) {
            if (module.matches(stack)) {
                return module;
            }
        }
        return null;
    }

    public WorkstationModule.ModulePalette activePalette() {
        if (syncedModuleId != null) {
            WorkstationModule byId = NERegistries.WORKSTATION_MODULE.getValue(syncedModuleId);
            if (byId != null) {
                return byId.palette();
            }
        }
        WorkstationModule installed = installedModule();
        return installed != null ? installed.palette() : WorkstationModule.ModulePalette.DEFAULT;
    }

    public List<ActiveJob> activeJobs() {
        return List.copyOf(activeJobs);
    }

    /**
     * Returns the parallelism of the currently executing head batch ({@code 0} when idle), since
     * {@link #activeJobs} is a FIFO queue processed one batch at a time.
     */
    public long currentParallelUsed() {
        return activeJobs.isEmpty() ? 0L : activeJobs.getFirst().craftCount();
    }

    public int currentCoolantTier() {
        if (level != null && level.isClientSide()) {
            return syncedCoolantTier;
        }
        return peekCoolantTier();
    }

    public double lastCoolingPerSecond() {
        return lastCoolingPerSecond;
    }

    public double lastNaturalCoolingPerSecond() {
        return lastNaturalCoolingPerSecond;
    }

    public Telemetry snapshotTelemetry() {
        return new Telemetry(
            thermalState.temperature(),
            thermalState.overheated(),
            internalAePower,
            currentMaxParallelism(),
            currentParallelUsed(),
            lastCoolingPerSecond,
            lastNaturalCoolingPerSecond,
            List.copyOf(activeJobs)
        );
    }

    public boolean cancelJob(int index) {
        if (index < 0 || index >= activeJobs.size()) {
            return false;
        }
        activeJobs.remove(index);
        setChanged();
        wakeGrid();
        return true;
    }

    public int currentMaxParallelism() {
        ThermalDifficulty difficulty = WorkstationThermal.activeDifficulty();
        if (thermalState.overheated()) {
            return 0;
        }
        WorkstationOverclock profile;
        if (WorkstationThermal.temperatureEnabled(difficulty)) {
            profile = WorkstationOverclock.forTemperature(overclockEnabled, thermalState.temperature(), difficulty);
            return profile.effectiveParallelism(parallelPenaltyStep);
        }
        int coolantTier = peekCoolantTier();
        profile = WorkstationOverclock.forCoolant(overclockEnabled, activeCoolingEnabled, coolantTier);
        return profile.maxParallelism();
    }

    public boolean canAcceptJobs() {
        return multiblock.isFormed()
            && !thermalState.overheated()
            && activeJobs.size() < MAX_QUEUED_JOBS
            && currentMaxParallelism() > 0;
    }

    public boolean acceptPushedPattern(
        IPatternDetails patternDetails,
        KeyCounter[] inputHolder,
        LargeWorkstationInterfaceBlockEntity sourceInterface
    ) {
        return acceptPushedPatternBatch(patternDetails, inputHolder, 1L, sourceInterface) > 0L;
    }

    public long acceptPushedPatternBatch(
        IPatternDetails patternDetails,
        KeyCounter[] unitInputs,
        long maxBatchCount,
        LargeWorkstationInterfaceBlockEntity sourceInterface
    ) {
        if (!(level instanceof ServerLevel serverLevel) || !canAcceptJobs() || maxBatchCount <= 0L) {
            return 0L;
        }
        if (patternDetails.getOutputs().isEmpty()) {
            return 0L;
        }

        long maxParallel = currentMaxParallelism();
        long crafts = Math.min(maxParallel, maxBatchCount);
        for (GenericStack out : patternDetails.getOutputs()) {
            if (out != null && out.amount() > 0L) {
                crafts = Math.min(crafts, Long.MAX_VALUE / out.amount());
            }
        }
        if (crafts <= 0L) {
            return 0L;
        }

        double baseEnergyPerCraft = resolvePatternEnergyCost(serverLevel, patternDetails);
        ThermalDifficulty difficulty = WorkstationThermal.activeDifficulty();
        double energyMult = WorkstationThermal.energyMultiplier(thermalState.temperature(), difficulty);
        double speedMult = WorkstationThermal.speedMultiplier(thermalState.temperature(), difficulty);

        List<GenericStack> outputs = new ArrayList<>(patternDetails.getOutputs().size());
        for (GenericStack out : patternDetails.getOutputs()) {
            if (out != null && out.amount() > 0L) {
                outputs.add(new GenericStack(out.what(), out.amount() * crafts));
            }
        }
        if (outputs.isEmpty()) {
            return 0L;
        }

        double lockedAe = baseEnergyPerCraft * crafts * energyMult;
        activeJobs.add(new ActiveJob(List.copyOf(outputs), crafts, lockedAe, 0.0, speedMult));
        setChanged();
        wakeGrid();
        return crafts;
    }

    public void recheckStructure(ServerLevel serverLevel) {
        if (disbanding) {
            return;
        }
        Direction front = getBlockState().getValue(IntegratedWorkingStationBlock.FACING);
        var registry = LevelMultiblockRegistry.forLevel(serverLevel);
        var transition = multiblock.recheck(new LevelWorldView(serverLevel), registry, front);
        handleTransition(serverLevel, transition);
    }

    public void onMemberChunkUnloaded(BlockPos memberPos) {
        multiblock.onMemberChunkUnloaded(memberPos);
    }

    public void onMemberChunkLoaded(BlockPos memberPos) {
        if (level instanceof ServerLevel serverLevel) {
            Direction front = getBlockState().getValue(IntegratedWorkingStationBlock.FACING);
            var transition = multiblock.onMemberChunkLoaded(
                memberPos,
                new LevelWorldView(serverLevel),
                LevelMultiblockRegistry.forLevel(serverLevel),
                front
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

    public @Nullable LargeWorkstationInputHatchBlockEntity findInputHatch() {
        return findSingleMember(SlotRole.INPUT_HATCH, LargeWorkstationInputHatchBlockEntity.class);
    }

    public @Nullable LargeWorkstationOutputHatchBlockEntity findOutputHatch() {
        return findSingleMember(SlotRole.OUTPUT_HATCH, LargeWorkstationOutputHatchBlockEntity.class);
    }

    public @Nullable LargeWorkstationInterfaceBlockEntity findInterface() {
        return findSingleMember(SlotRole.INTERFACE, LargeWorkstationInterfaceBlockEntity.class);
    }

    public @Nullable LargeWorkstationSmartCoolingBlockEntity findSmartCooling() {
        return findSingleMember(SlotRole.COOLING_MODULE, LargeWorkstationSmartCoolingBlockEntity.class);
    }

    private <T extends BlockEntity> @Nullable T findSingleMember(SlotRole role, Class<T> type) {
        if (level == null || !multiblock.isFormed()) {
            return null;
        }
        for (BlockPos pos : multiblock.positionsWithRole(role)) {
            if (level.isLoaded(pos) && type.isInstance(level.getBlockEntity(pos))) {
                return type.cast(level.getBlockEntity(pos));
            }
        }
        return null;
    }

    @Override
    public int laneCapacity() {
        return 1;
    }

    @Override
    public @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern) {
        if (!multiblock.isFormed()) {
            return null;
        }
        GenericStack primary = pattern.getPrimaryOutput();
        if (primary == null) {
            return null;
        }
        LargeWorkstationInterfaceBlockEntity iface = findInterface();
        boolean waitingOut = iface != null && iface.hasPendingOutputs();
        boolean overheated = thermalState.overheated();
        long maxParallel = Math.max(1L, currentMaxParallelism());

        ActiveJob runningHead = null;
        long queuedCrafts = 0L;
        for (int i = 0; i < activeJobs.size(); i++) {
            ActiveJob job = activeJobs.get(i);
            boolean hit = false;
            for (GenericStack out : job.outputs()) {
                if (out != null && out.what().equals(primary.what())) {
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                continue;
            }
            long crafts = Math.max(1L, job.craftCount());
            if (i == 0) {
                runningHead = job;
            } else {
                queuedCrafts += crafts;
            }
        }

        if (runningHead == null && queuedCrafts == 0L) {
            if (waitingOut) {
                return EcoMachineProgress.single(EcoProgressLane.waitingOutput(
                    null,
                    1L,
                    0L,
                    Component.translatable("gui.neoecoae.craft_status.dispatch.waiting_output")
                ));
            }
            return null;
        }

        if (runningHead == null) {
            EcoProgressLane lane = overheated
                ? EcoProgressLane.stalled(
                    null,
                    0.0F,
                    1L,
                    Math.max(0L, queuedCrafts - 1L),
                    Component.translatable("gui.neoecoae.large_workstation.status_overheated")
                )
                : EcoProgressLane.queued(null, 1L, Math.max(0L, queuedCrafts - 1L), null);
            return EcoMachineProgress.single(lane);
        }

        long headBatch = Math.max(1L, runningHead.craftCount());
        long parallelCap = Math.max(headBatch, maxParallel);
        float prog = (float) Math.clamp(runningHead.progress(), 0.0D, 1.0D);
        if (overheated) {
            return EcoMachineProgress.single(EcoProgressLane.stalled(
                null,
                prog,
                headBatch,
                queuedCrafts,
                Component.translatable("gui.neoecoae.large_workstation.status_overheated")
            ));
        }
        if (waitingOut) {
            return EcoMachineProgress.single(EcoProgressLane.waitingOutput(
                null,
                headBatch,
                queuedCrafts,
                Component.translatable("gui.neoecoae.craft_status.dispatch.waiting_output")
            ));
        }
        int remTicks = runningHead.speedMultiplier() > 1e-6D
            ? Math.max(0, (int) Math.ceil((1.0D - prog) / runningHead.speedMultiplier()))
            : -1;
        float cycleTicks = runningHead.speedMultiplier() > 1e-6D
            ? (float) (1.0D / runningHead.speedMultiplier())
            : -1.0F;
        return EcoMachineProgress.single(EcoProgressLane.running(
            null,
            prog,
            headBatch,
            parallelCap,
            queuedCrafts,
            remTicks,
            cycleTicks,
            null
        ));
    }

    @Override
    public @Nullable Component craftingMachineName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public @Nullable Object craftingMachineKey() {
        return level != null ? GlobalPos.of(level.dimension(), worldPosition) : null;
    }

    private boolean needsTicking() {
        if (!multiblock.isFormed()) {
            return false;
        }
        if (!activeJobs.isEmpty() || preheatTargetTier > 0 || thermalState.overheated()) {
            return true;
        }
        ThermalDifficulty difficulty = WorkstationThermal.activeDifficulty();
        if (WorkstationThermal.temperatureEnabled(difficulty)
            && thermalState.temperature() > WorkstationThermal.MIN_TEMPERATURE + 1e-4) {
            return true;
        }
        LargeWorkstationInterfaceBlockEntity iface = findInterface();
        if (iface != null && iface.hasPendingOutputs()) {
            return true;
        }
        LargeWorkstationSmartCoolingBlockEntity smartCooling = findSmartCooling();
        if (smartCooling != null && smartCooling.isEnabled()) {
            if (WorkstationThermal.temperatureEnabled(difficulty)
                && smartCooling.targetKelvin() > WorkstationThermal.MIN_TEMPERATURE + 1e-4) {
                return true;
            }
            if (smartCooling.needsRefill(findInputHatch())) {
                return true;
            }
        }
        return false;
    }

    private TickRateModulation tickServer(ServerLevel serverLevel) {
        if (!multiblock.isFormed()) {
            if (!multiblock.isHibernated()) {
                recheckStructure(serverLevel);
            }
            return TickRateModulation.SLEEP;
        }

        // Top off internal AE buffer from connected ME grid when available.
        boolean chargedAe = refillInternalAeFromGrid();

        LargeWorkstationInterfaceBlockEntity iface = findInterface();
        if (iface != null) {
            iface.flushPendingOutputs();
        }

        LargeWorkstationInputHatchBlockEntity inputHatch = findInputHatch();
        LargeWorkstationOutputHatchBlockEntity outputHatch = findOutputHatch();
        LargeWorkstationSmartCoolingBlockEntity smartCooling = findSmartCooling();

        if (smartCooling != null && inputHatch != null) {
            IGrid grid = getMainNode().getGrid();
            if (grid != null) {
                smartCooling.tryRefillFromNetwork(grid, actionSource, inputHatch);
            }
        }

        // Process at most one active job step per tick. Energy is deducted incrementally from the
        // internal buffer plus the connected ME grid so high-parallel batches never deadlock when
        // lockedAeCost exceeds MAX_AE_STORAGE.
        long workedCrafts = 0L;
        if (!thermalState.overheated() && !activeJobs.isEmpty() && iface != null && !iface.hasPendingOutputs()) {
            ActiveJob head = activeJobs.getFirst();
            double remainingFraction = Math.max(0.0, 1.0 - head.progress());
            double targetFraction = Math.min(remainingFraction, Math.clamp(head.speedMultiplier(), 0.0, 1.0));
            double totalCost = Math.max(0.0, head.lockedAeCost());

            double actualFraction;
            if (totalCost <= 1e-6) {
                actualFraction = targetFraction;
            } else {
                double wantAe = totalCost * targetFraction;
                double paidAe = consumeJobEnergy(wantAe);
                actualFraction = paidAe > 0.0 ? Math.min(remainingFraction, paidAe / totalCost) : 0.0;
            }

            if (actualFraction > 0.0) {
                double nextProgress = Math.min(1.0, head.progress() + actualFraction);
                workedCrafts = Math.max(1L, Math.round(head.craftCount() * actualFraction));
                if (nextProgress >= 1.0 - 1e-6) {
                    activeJobs.removeFirst();
                    for (GenericStack out : head.outputs()) {
                        iface.enqueueOutput(out.what(), out.amount());
                    }
                } else {
                    activeJobs.set(0, new ActiveJob(
                        head.outputs(),
                        head.craftCount(),
                        head.lockedAeCost(),
                        nextProgress,
                        head.speedMultiplier()
                    ));
                }
                setChanged();
            }
        }

        // Settle thermal physics for this tick.
        tickThermal(serverLevel, workedCrafts, inputHatch, outputHatch, smartCooling);
        syncedCoolantTier = peekCoolantTier();

        boolean workingNow = workedCrafts > 0L || preheatTargetTier > 0;
        boolean hasSmartCooling = smartCooling != null;
        BlockState current = getBlockState();
        if (current.getValue(IntegratedWorkingStationBlock.WORKING) != workingNow
            || current.getValue(IntegratedWorkingStationBlock.SMART_COOLING) != hasSmartCooling) {
            serverLevel.setBlock(
                worldPosition,
                current
                    .setValue(IntegratedWorkingStationBlock.WORKING, workingNow)
                    .setValue(IntegratedWorkingStationBlock.SMART_COOLING, hasSmartCooling),
                Block.UPDATE_ALL
            );
        }

        if (needsTicking()) {
            return TickRateModulation.URGENT;
        }
        return chargedAe ? TickRateModulation.SAME : TickRateModulation.SLEEP;
    }

    private void tickThermal(
        ServerLevel serverLevel,
        long workedCrafts,
        @Nullable LargeWorkstationInputHatchBlockEntity inputHatch,
        @Nullable LargeWorkstationOutputHatchBlockEntity outputHatch,
        @Nullable LargeWorkstationSmartCoolingBlockEntity smartCooling
    ) {
        ThermalDifficulty difficulty = WorkstationThermal.activeDifficulty();
        if (!WorkstationThermal.temperatureEnabled(difficulty)) {
            lastCoolingPerSecond = 0.0;
            lastNaturalCoolingPerSecond = 0.0;
            return;
        }

        double load = WorkstationThermal.processingLoad(workedCrafts, difficulty);
        CoolingLookup coolant = lookupCoolant(serverLevel, inputHatch);

        if (smartCooling != null && smartCooling.isEnabled() && coolant != null) {
            preheatTargetTier = 0;
            var plan = WorkstationThermal.regulate(
                thermalState,
                load,
                smartCooling.targetKelvin(),
                coolant.tier,
                smartCooling.circulation(),
                difficulty
            );
            boolean canCool = plan.coolantAmount() <= 0
                || consumeCoolant(inputHatch, outputHatch, coolant.recipe, plan.coolantAmount());
            boolean canHeat = plan.result().preheatHeat() <= 0.0
                || payAeEnergy(WorkstationThermal.PREHEAT_AE_PER_TICK);
            if (canCool && canHeat) {
                thermalState = plan.result().state();
                lastCoolingPerSecond = plan.result().cooling() * WorkstationThermal.TICKS_PER_SECOND;
                lastNaturalCoolingPerSecond = plan.result().naturalCooling() * WorkstationThermal.TICKS_PER_SECOND;
            } else {
                var fallback = WorkstationThermal.step(thermalState, load, 0.0, 0, false, difficulty);
                thermalState = fallback.state();
                lastCoolingPerSecond = fallback.cooling() * WorkstationThermal.TICKS_PER_SECOND;
                lastNaturalCoolingPerSecond = fallback.naturalCooling() * WorkstationThermal.TICKS_PER_SECOND;
            }
        } else {
            double preheatFraction = 0.0;
            if (preheatTargetTier > 0 && !thermalState.overheated()) {
                WorkstationOverclock target = WorkstationOverclock.forCoolingTier(preheatTargetTier);
                if (target == null || thermalState.temperature() >= target.minimumTemperature()) {
                    preheatTargetTier = 0;
                } else if (payAeEnergy(WorkstationThermal.PREHEAT_AE_PER_TICK)) {
                    preheatFraction = 1.0;
                }
            }

            boolean wantCool = (activeCoolingEnabled || thermalState.overheated()) && coolant != null;
            boolean consumed = wantCool
                && consumeCoolant(inputHatch, outputHatch, coolant.recipe, WorkstationThermal.COOLANT_PER_TICK);
            var step = WorkstationThermal.step(
                thermalState,
                load,
                preheatFraction,
                consumed ? coolant.tier : 0,
                consumed,
                difficulty
            );
            thermalState = step.state();
            lastCoolingPerSecond = step.cooling() * WorkstationThermal.TICKS_PER_SECOND;
            lastNaturalCoolingPerSecond = step.naturalCooling() * WorkstationThermal.TICKS_PER_SECOND;
        }

        parallelPenaltyStep = WorkstationThermal.parallelStep(parallelPenaltyStep, thermalState.temperature(), difficulty);
    }

    private double consumeJobEnergy(double wantAe) {
        if (wantAe <= 0.0) {
            return 0.0;
        }
        double paid = 0.0;
        IGrid grid = getMainNode().getGrid();
        if (grid != null) {
            paid += grid.getEnergyService()
                .extractAEPower(wantAe, Actionable.MODULATE, PowerMultiplier.CONFIG);
        }
        double shortfall = wantAe - paid;
        if (shortfall > 1e-6 && internalAePower > 0.0) {
            double fromBuffer = Math.min(internalAePower, shortfall);
            internalAePower = Math.max(0.0, internalAePower - fromBuffer);
            paid += fromBuffer;
        }
        if (paid > 0.0) {
            setChanged();
        }
        return paid;
    }

    private boolean payAeEnergy(double requiredAe) {
        if (requiredAe <= 0.0) {
            return true;
        }
        IGrid grid = getMainNode().getGrid();
        double gridAvail = grid != null
            ? grid.getEnergyService().extractAEPower(requiredAe, Actionable.SIMULATE, PowerMultiplier.CONFIG)
            : 0.0;
        if (gridAvail + internalAePower + 1e-6 < requiredAe) {
            return false;
        }
        double paidFromGrid = grid != null
            ? grid.getEnergyService().extractAEPower(requiredAe, Actionable.MODULATE, PowerMultiplier.CONFIG)
            : 0.0;
        double shortfall = Math.max(0.0, requiredAe - paidFromGrid);
        if (shortfall > 0.0) {
            internalAePower = Math.max(0.0, internalAePower - shortfall);
            setChanged();
        }
        return true;
    }

    /**
     * Transaction-safe external FE charger feeding the single unified {@link #internalAePower} buffer
     * using AE2's exact {@link PowerUnit#FE} conversion ratio.
     */
    private final class UnifiedFeEnergyHandler extends SnapshotJournal<Double> implements EnergyHandler {
        @Override
        protected Double createSnapshot() {
            return internalAePower;
        }

        @Override
        protected void revertToSnapshot(Double snapshot) {
            internalAePower = snapshot;
        }

        @Override
        protected void onRootCommit(Double originalState) {
            if (Double.compare(originalState, internalAePower) != 0) {
                saveChanges();
                wakeGrid();
            }
        }

        @Override
        public long getAmountAsLong() {
            return multiblock.isFormed()
                ? Math.round(PowerUnit.AE.convertTo(PowerUnit.FE, internalAePower))
                : 0L;
        }

        @Override
        public long getCapacityAsLong() {
            return multiblock.isFormed()
                ? Math.round(PowerUnit.AE.convertTo(PowerUnit.FE, MAX_AE_STORAGE))
                : 0L;
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            if (!multiblock.isFormed() || amount <= 0) {
                return 0;
            }
            double spaceAe = Math.max(0.0, MAX_AE_STORAGE - internalAePower);
            if (spaceAe <= 1e-6) {
                return 0;
            }
            long maxFeRoom = (long) Math.floor(PowerUnit.AE.convertTo(PowerUnit.FE, spaceAe));
            int acceptedFe = (int) Math.min(amount, maxFeRoom);
            if (acceptedFe <= 0) {
                return 0;
            }
            double addedAe = PowerUnit.FE.convertTo(PowerUnit.AE, acceptedFe);
            updateSnapshots(transaction);
            internalAePower = Math.min(MAX_AE_STORAGE, internalAePower + addedAe);
            return acceptedFe;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            return 0;
        }
    }

    private boolean refillInternalAeFromGrid() {
        double space = MAX_AE_STORAGE - internalAePower;
        if (space < 1.0) {
            return false;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return false;
        }
        IEnergyService energy = grid.getEnergyService();
        double pulled = energy.extractAEPower(Math.min(space, 1_000_000.0), Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (pulled > 0.0) {
            internalAePower = Math.min(MAX_AE_STORAGE, internalAePower + pulled);
            setChanged();
            return true;
        }
        return false;
    }

    private double resolvePatternEnergyCost(ServerLevel serverLevel, IPatternDetails pattern) {
        GenericStack primary = pattern.getPrimaryOutput();
        if (primary.what() instanceof AEItemKey itemKey) {
            for (RecipeHolder<LargeIntegratedWorkingStationRecipe> holder :
                serverLevel.recipeAccess().recipeMap().byType(NERecipes.LARGE_INTEGRATED_WORKING_STATION.type().get())) {
                IntegratedWorkingStationRecipe spec = holder.value().spec();
                if (spec.itemOutput().map(t -> t.item().value() == itemKey.getItem()).orElse(false)) {
                    return spec.energy();
                }
            }
            for (RecipeHolder<IntegratedWorkingStationRecipe> holder :
                serverLevel.recipeAccess().recipeMap().byType(NERecipes.INTEGRATED_WORKING_STATION.type().get())) {
                if (holder.value().itemOutput().map(t -> t.item().value() == itemKey.getItem()).orElse(false)) {
                    return holder.value().energy();
                }
            }
        } else if (primary.what() instanceof AEFluidKey fluidKey) {
            for (RecipeHolder<LargeIntegratedWorkingStationRecipe> holder :
                serverLevel.recipeAccess().recipeMap().byType(NERecipes.LARGE_INTEGRATED_WORKING_STATION.type().get())) {
                IntegratedWorkingStationRecipe spec = holder.value().spec();
                if (spec.fluidOutput().map(t -> t.fluid().value() == fluidKey.getFluid()).orElse(false)) {
                    return spec.energy();
                }
            }
        }
        return 1_000.0;
    }

    private int peekCoolantTier() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        CoolingLookup lookup = lookupCoolant(serverLevel, findInputHatch());
        return lookup == null ? 0 : lookup.tier;
    }

    private record CoolingLookup(CoolingRecipe recipe, int tier) {
    }

    private @Nullable CoolingLookup lookupCoolant(
        ServerLevel serverLevel,
        @Nullable LargeWorkstationInputHatchBlockEntity inputHatch
    ) {
        if (inputHatch == null) {
            return null;
        }
        FluidResource fluid = inputHatch.internalTank().getResource(0);
        CoolingRecipe recipe = CoolingRecipe.findForInput(serverLevel, fluid);
        return recipe == null ? null : new CoolingLookup(recipe, recipe.maxOverclock());
    }

    private boolean consumeCoolant(
        @Nullable LargeWorkstationInputHatchBlockEntity inputHatch,
        @Nullable LargeWorkstationOutputHatchBlockEntity outputHatch,
        CoolingRecipe recipe,
        int amount
    ) {
        if (inputHatch == null || amount <= 0) {
            return false;
        }
        var inTank = inputHatch.internalTank();
        FluidResource inFluid = inTank.getResource(0);
        if (inFluid.isEmpty() || inTank.getAmountAsLong(0) < amount) {
            return false;
        }

        try (Transaction tx = Transaction.openRoot()) {
            if (inTank.extract(0, inFluid, amount, tx) != amount) {
                return false;
            }
            Optional<FluidResource> outOpt = recipe.output().map(t -> FluidResource.of(t.create()));
            if (outOpt.isPresent()) {
                if (outputHatch == null) {
                    return false;
                }
                if (outputHatch.internalTank().insert(0, outOpt.get(), amount, tx) != amount) {
                    return false;
                }
            }
            tx.commit();
            return true;
        }
    }

    private void handleTransition(ServerLevel serverLevel, MultiblockInstance.Transition transition) {
        switch (transition.kind()) {
            case FORMED, RECONFIGURED -> {
                for (BlockPos added : transition.addedMembers()) {
                    bindMember(serverLevel, added, worldPosition, true);
                }
                for (BlockPos removed : transition.removedMembers()) {
                    bindMember(serverLevel, removed, null, false);
                }
                syncSmartCoolingProperty(serverLevel);
                syncInternalGridLinks();
                setChanged();
                wakeGrid();
            }
            case RESUMED -> {
                for (BlockPos pos : multiblock.members().keySet()) {
                    bindMember(serverLevel, pos, worldPosition, true);
                }
                syncSmartCoolingProperty(serverLevel);
                syncInternalGridLinks();
                wakeGrid();
            }
            case DISBANDED -> disbandAndMorphToStandalone(serverLevel, transition.removedMembers());
            case HIBERNATED -> clearInternalGridLinks();
            case UNCHANGED -> {
                if (multiblock.isFormed()) {
                    syncInternalGridLinks();
                }
            }
        }
    }

    private void bindMember(ServerLevel level, BlockPos pos, @Nullable BlockPos controller, boolean formed) {
        if (pos.equals(worldPosition) || !level.isLoaded(pos)) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof LargeWorkstationMember member) {
            member.bindController(controller);
        }
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(IntegratedWorkingStationBlock.FORMED)
            && state.getValue(IntegratedWorkingStationBlock.FORMED) != formed) {
            level.setBlock(pos, state.setValue(IntegratedWorkingStationBlock.FORMED, formed), Block.UPDATE_ALL);
        }
    }

    private void syncSmartCoolingProperty(ServerLevel serverLevel) {
        boolean hasSmart = findSmartCooling() != null;
        BlockState current = getBlockState();
        if (current.hasProperty(IntegratedWorkingStationBlock.SMART_COOLING)
            && current.getValue(IntegratedWorkingStationBlock.SMART_COOLING) != hasSmart) {
            serverLevel.setBlock(
                worldPosition,
                current.setValue(IntegratedWorkingStationBlock.SMART_COOLING, hasSmart),
                Block.UPDATE_ALL
            );
        }
    }

    /**
     * Links all formed multiblock member grid nodes (Interface, Smart Cooling, Hatches, Casings) internally
     * to the controller node via non-in-world {@link IGridConnection}s so the entire 3x2x2 enters the ME
     * network exclusively through the Pattern Bus Interface.
     */
    public void syncInternalGridLinks() {
        if (!multiblock.isFormed() || !(level instanceof ServerLevel serverLevel)) {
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
            LargeWorkstationInterfaceBlockEntity iface = findInterface();
            if (iface != null) {
                ICraftingProvider.requestUpdate(iface.getMainNode());
            }
            wakeGrid();
        }
    }

    private void clearInternalGridLinks() {
        MultiblockGridLinks.clearInternalLinks(getMainNode().getNode());
    }

    private void disbandAndMorphToStandalone(ServerLevel serverLevel, java.util.Set<BlockPos> releasedMembers) {
        if (disbanding) {
            return;
        }
        disbanding = true;
        try {
            clearInternalGridLinks();
            for (BlockPos pos : releasedMembers) {
                bindMember(serverLevel, pos, null, false);
            }
            ejectModuleItem(serverLevel);
            IntegratedWorkingStationBlock.morphToStandalone(serverLevel, worldPosition, internalAePower);
        } finally {
            disbanding = false;
        }
    }

    private void ejectModuleItem(ServerLevel serverLevel) {
        ItemStack stack = moduleInv.getStackInSlot(0);
        if (!stack.isEmpty()) {
            moduleInv.setItemDirect(0, ItemStack.EMPTY);
            Containers.dropItemStack(
                serverLevel,
                worldPosition.getX() + 0.5,
                worldPosition.getY() + 0.5,
                worldPosition.getZ() + 0.5,
                stack
            );
        }
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        WorkstationModule installed = installedModule();
        syncedModuleId = installed == null ? null : NERegistries.WORKSTATION_MODULE.getKey(installed);
        syncedModuleInstalled = !moduleInv.getStackInSlot(0).isEmpty();
        saveChanges();
        markForUpdate();
    }

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
        saveChanges();
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            recheckStructure(serverLevel);
            syncInternalGridLinks();
        }
    }

    @Override
    public void onChunkUnloaded() {
        clearInternalGridLinks();
        super.onChunkUnloaded();
        if (level instanceof ServerLevel serverLevel) {
            multiblock.releaseOnControllerUnload(LevelMultiblockRegistry.forLevel(serverLevel));
        }
    }

    @Override
    public void setRemoved() {
        clearInternalGridLinks();
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            multiblock.releaseOnControllerUnload(LevelMultiblockRegistry.forLevel(serverLevel));
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        clearInternalGridLinks();
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel && !disbanding) {
            var released = multiblock.releaseOnControllerUnload(LevelMultiblockRegistry.forLevel(serverLevel));
            for (BlockPos memberPos : released) {
                bindMember(serverLevel, memberPos, null, false);
            }
            ejectModuleItem(serverLevel);
        }
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.NONE;
    }

    @Override
    public void saveCustomPersistedData(ValueOutput output, boolean forDrop) {
        moduleInv.writeToNBT(output, "module");
    }

    @Override
    public void loadCustomPersistedData(ValueInput input) {
        moduleInv.readFromNBT(input, "module");
        internalAePower = Double.isFinite(internalAePower) ? Math.clamp(internalAePower, 0.0, MAX_AE_STORAGE) : 0.0;
        thermalState = thermalState == null
            ? ThermalState.IDLE
            : thermalState.afterReload(WorkstationThermal.activeDifficulty());
        WorkstationModule installed = installedModule();
        syncedModuleId = installed == null ? null : NERegistries.WORKSTATION_MODULE.getKey(installed);
        syncedModuleInstalled = !moduleInv.getStackInSlot(0).isEmpty();
    }
}
