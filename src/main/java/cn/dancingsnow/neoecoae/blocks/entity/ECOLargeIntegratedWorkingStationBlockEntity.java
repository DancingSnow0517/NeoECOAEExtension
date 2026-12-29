package cn.dancingsnow.neoecoae.blocks.entity;

import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.addCountersExact;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.collectInputTotals;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.collectPatternOutputs;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.counterEntries;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.counterPortion;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.divideCounter;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.isCounterEmpty;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.sameCounter;
import static cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationProcessing.scaleCounter;

import cn.dancingsnow.neoecoae.dev.DevWorkstationProbe;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.api.workstation.ECOWorkstationModules;

import appeng.api.config.Actionable;
import cn.dancingsnow.neoecoae.integration.appflux.WorkstationFluxEnergy;
import cn.dancingsnow.neoecoae.recipe.WorkstationEnergy;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridMultiblock;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.Machine;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.State;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.cluster.IAEMultiBlock;
import appeng.util.inv.AppEngInternalInventory;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.all.NERecipeTypes;
import cn.dancingsnow.neoecoae.all.NETags;
import cn.dancingsnow.neoecoae.achievement.ECOAdvancementService;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;
import cn.dancingsnow.neoecoae.gui.theme.NETextures;
import cn.dancingsnow.neoecoae.gui.workstation.LargeWorkstationUI;
import cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationModule;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEIntegratedWorkingStationControllerCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEIntegratedWorkingStationCluster;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockPlacementService;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipes;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.holder.blockentity.ISyncPersistRPCBlockEntity;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Controller for the fixed 3x2x2 large integrated working station. */
public class ECOLargeIntegratedWorkingStationBlockEntity
    extends ECOIntegratedWorkingStationBlockEntity
    implements ISyncPersistRPCBlockEntity, IGridTickable, IAEMultiBlock<NEIntegratedWorkingStationCluster> {
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOLargeIntegratedWorkingStationBlockEntity.class);
    private static final int MAX_PROCESSING_STEPS = 200;
    /** Maximum simultaneous encoded pattern executions; does not accelerate recipe time. */
    public static final int PARALLELISM = 256;
    private static final int COOLANT_PER_PROCESSING_TICK = LargeWorkstationThermal.COOLANT_PER_TICK;
    public static final int SMART_COOLING_COOLANT_MULTIPLIER = 3;
    public static final int SMART_COOLING_AE_PER_TICK = 100_000;
    private static final int SMART_COOLANT_PER_TICK = COOLANT_PER_PROCESSING_TICK * SMART_COOLING_COOLANT_MULTIPLIER;
    private static final int MAX_PENDING_BATCHES = 512;
    private static final long MAX_PENDING_OUTPUT_STACKS = 100_000L;
    private static final long MAX_SAVE_STACKS = 50_000L;
    private static final int MAX_POWER_STORAGE = 16_000_000;
    private static final int GRID_IDLE_RESERVE_TICKS = 20;

    private final NEIntegratedWorkingStationControllerCalculator calculator;
    private final LargeWorkstationCoolingOutput coolingOutput = new LargeWorkstationCoolingOutput();
    @DescSynced
    @com.lowdragmc.lowdraglib2.syncdata.annotation.RequireRerender
    @lombok.Getter
    private ResourceLocation moduleAppearanceId = ResourceLocation.parse("neoecoae:regular");
    private final LargeWorkstationModuleInventory moduleInventory =
            new LargeWorkstationModuleInventory(this::moduleChanged);
    /** Accepted ordinary-path batches, bounded by MAX_PENDING_BATCHES backpressure. */
    private final Deque<PendingBatch> pendingBatches = new ArrayDeque<>();
    private long taskPageRevision;
    private long pendingOutputStackCount;
    private final LargeWorkstationCoolantLookup coolantRecipes = new LargeWorkstationCoolantLookup();
    private int lastParallelLimit = -1;
    private LargeWorkstationThermalDifficulty lastDifficulty = LargeWorkstationThermal.difficulty();
    private boolean lastIgnoreUpgradeCards = NEConfig.largeWorkstationIgnoreUpgradeCards;
    @Nullable
    private NEIntegratedWorkingStationCluster cluster;
    @DescSynced
    private boolean formed;
    @Persisted
    @DescSynced
    private boolean overclocked;
    @Persisted
    @DescSynced
    private boolean activeCooling;
    @DescSynced
    private boolean fePreferred;
    private int preheatTargetTier = 2;
    /** Crafts worked on paid overclocked ticks awaiting thermal settlement; never persisted or replayed. */
    private long pendingProcessingCrafts;
    /** Transient overheat slowdown accumulator; losing it on reload costs at most one tick. */
    private double speedCredit;
    /** Hysteretic overheat parallel step; rebuilt from the temperature after a reload. */
    private int parallelPenaltyStep;
    @Persisted
    @DescSynced
    private boolean preheating;
    @DescSynced
    private double temperature;
    @DescSynced
    private boolean overheated;
    @DescSynced
    private int recoveryTicks;
    @DescSynced
    private int coolingProblemId;
    @DescSynced
    private int pauseReasonId;
    @DescSynced
    private int outputBlockedReasonId;
    private double pendingPowerRefund;
    private long legacyCoolingPaidTick = Long.MIN_VALUE;
    private int smartCoolingCoolantDemand;
    private LargeWorkstationEnergyUsage uiEnergyUsage = new LargeWorkstationEnergyUsage();
    private final LargeWorkstationEnergyUsage uiFluxUsage = new LargeWorkstationEnergyUsage();
    /** FE already withdrawn from ME but not yet committed; retained if AE/coolant payment fails. */
    private long processingFeBuffer;
    /** Already withdrawn fractional FE; retained so AE-priced ticks never round FE away. */
    private double processingFeCredit;
    private LargeWorkstationThermalUsage uiThermalUsage = new LargeWorkstationThermalUsage();

    public ECOLargeIntegratedWorkingStationBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.calculator = new NEIntegratedWorkingStationControllerCalculator(this);
        getMainNode().setFlags(appeng.api.networking.GridFlags.MULTIBLOCK)
            .setIdlePowerUsage(0)
            .addService(IGridTickable.class, this)
            .addService(IGridMultiblock.class, this::getMultiblockNodes);
        setInternalMaxPower(MAX_POWER_STORAGE);
        setPowerSides(getGridConnectableSides(getOrientation()));
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        if (!formed) {
            return EnumSet.allOf(Direction.class);
        }
        return cluster == null ? EnumSet.noneOf(Direction.class) : cluster.getInternalConnections(this);
    }

    @Override
    public AECableType getCableConnectionType(Direction direction) {
        // Client block state is available before the managed formation field is synchronized.
        boolean formedState = getBlockState().hasProperty(ECOIntegratedWorkingStation.FORMED)
            && getBlockState().getValue(ECOIntegratedWorkingStation.FORMED);
        return formed || formedState ? AECableType.NONE : super.getCableConnectionType(direction);
    }

    @Override
    public @Nullable IEnergyStorage getEnergyStorage(@Nullable Direction side) {
        return formed ? null : super.getEnergyStorage(side);
    }

    @Override
    protected double getFunnelPowerDemand(double maxRequired) {
        return formed ? 0.0D : super.getFunnelPowerDemand(maxRequired);
    }

    @Override
    protected double funnelPowerIntoStorage(double power, Actionable mode) {
        // Also reject adapters cached before formation, while retaining internal batch refunds.
        return formed ? power : super.funnelPowerIntoStorage(power, mode);
    }

    @Override
    public void onReady() {
        super.onReady();
        setPowerSides(getGridConnectableSides(getOrientation()));
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            calculator.calculateMultiblock(serverLevel, worldPosition);
            serverLevel.getServer().executeIfPossible(() -> {
                if (level == serverLevel && canUpdateMultiblock()) {
                    rebuildMultiblock();
                    // A restored batch is loaded before the AE2 grid finishes booting.  Re-forming the
                    // multiblock therefore does not necessarily register a tick immediately; explicitly
                    // wake the node after the deferred rebuild so persisted work can resume on the first
                    // server tick after a reconnect.
                    if (!pendingBatches.isEmpty()) {
                        getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
                    }
                }
            });
        }
    }

    private boolean isServerStopping() {
        return level instanceof ServerLevel serverLevel
            && (serverLevel.getServer().isStopped() || !serverLevel.getServer().isRunning());
    }

    private boolean canUpdateMultiblock() {
        return level instanceof ServerLevel
            && !isRemoved()
            && !isServerStopping()
            && !notLoaded();
    }

    public void updateState(boolean updateExposed) {
        if (!canUpdateMultiblock()) {
            return;
        }
        BlockState state = level.getBlockState(worldPosition);
        if (state.getBlock() instanceof ECOIntegratedWorkingStation) {
            BlockState next = state
                .setValue(ECOIntegratedWorkingStation.WORKING, isWorking())
                .setValue(ECOIntegratedWorkingStation.FORMED, formed)
                .setValue(ECOIntegratedWorkingStation.SMART_COOLING, formed && hasSmartCoolingModule())
                .setValue(cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation.MODULE, getInstalledModule());
            if (next != state) {
                level.setBlock(worldPosition, next, Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public void setWorking(boolean value) {
        super.setWorking(value);
        updateState(false);
    }

    public boolean isFormed() {
        return formed;
    }

    public void setFormed(boolean value) {
        if (formed != value) {
            boolean wasFormed = formed;
            formed = value;
            cachedTask = null;
            setPowerSides(value ? EnumSet.noneOf(Direction.class) : EnumSet.allOf(Direction.class));
            // Unload still detaches the cluster, but must not query chunks or reconnect grid nodes.
            // Accepted batches and their inputs/outputs remain owned by this controller for reload.
            if (!canUpdateMultiblock()) {
                return;
            }
            if (!wasFormed && value && level instanceof ServerLevel serverLevel) {
                ECOAdvancementService.awardNearest(
                    serverLevel,
                    worldPosition,
                    16.0D,
                    "eco/large_integrated_formed",
                    "formed",
                    null
                );
            }
            super.onChangeTank();
            updateState(true);
            if (getMainNode().isReady()) {
                onGridConnectableSidesChanged();
            }
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
            }
            markForUpdate();
        }
    }

    @Override
    @Nullable
    public NEIntegratedWorkingStationCluster getCluster() {
        return cluster;
    }

    public void updateCluster(@Nullable NEIntegratedWorkingStationCluster next) {
        cluster = next;
        setFormed(next != null);
        if (canUpdateMultiblock()) {
            updateParallelLimit();
        }
        // Rebuilding an already formed cluster can replace its cooling component.
        updateState(false);
    }

    private void transferStoredFluid(FluidTank source, FluidTank destination) {
        if (source == destination || source.getFluid().isEmpty()) {
            return;
        }
        int inserted = destination.fill(source.getFluid().copy(), IFluidHandler.FluidAction.EXECUTE);
        if (inserted > 0) {
            source.drain(inserted, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    @Override
    public void disconnect(boolean update) {
        if (cluster != null) {
            cluster.destroy();
            cluster = null;
            setFormed(false);
            if (update) {
                updateState(true);
            }
        }
    }

    @Override
    public boolean isValid() {
        return !isRemoved();
    }

    public void updateMultiBlock(BlockPos changedPos) {
        if (!canUpdateMultiblock()) {
            return;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            calculator.updateMultiblockAfterNeighborUpdate(serverLevel, worldPosition, changedPos);
        }
    }

    public void rebuildMultiblock() {
        if (!canUpdateMultiblock()) {
            return;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            calculator.calculateMultiblock(serverLevel, worldPosition);
        }
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel && !isServerStopping()) {
            disconnect(false);
        }
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        // Mark removal before dismantling the cluster, as its callbacks can reach updateState().
        disconnect(false);
    }

    public void breakCluster() {
        if (cluster != null) {
            cluster.breakCluster();
        }
    }

    private java.util.Iterator<IGridNode> getMultiblockNodes() {
        if (cluster == null) {
            return java.util.Collections.emptyIterator();
        }
        List<IGridNode> nodes = new ArrayList<>();
        var iterator = cluster.getBlockEntities();
        while (iterator.hasNext()) {
            net.minecraft.world.level.block.entity.BlockEntity blockEntity = iterator.next();
            IGridNode node = null;
            if (blockEntity instanceof NEBlockEntity<?, ?> member) {
                node = member.getGridNode();
            } else if (blockEntity instanceof ECOLargeIntegratedWorkingStationBlockEntity member) {
                node = member.getMainNode().getNode();
            }
            if (node != null) {
                nodes.add(node);
            }
        }
        return nodes.iterator();
    }

    @Override
    public int getProcessingTime() {
        if (!formed) {
            return super.getProcessingTime();
        }
        var batch = pendingBatches.peekFirst();
        return batch == null ? 0 : batch.progress;
    }

    @Override
    public void setProcessingTime(int value) {
        if (!formed) {
            super.setProcessingTime(value);
        }
    }

    @Override
    public int getMaxProcessingTime() {
        if (!formed) {
            return super.getMaxProcessingTime();
        }
        var batch = pendingBatches.peekFirst();
        return batch == null ? MAX_PROCESSING_STEPS : batch.processingTicks;
    }

    public int getParallelism() {
        return formed ? PARALLELISM : 1;
    }

    @Override
    protected FluidTank getInputTank() {
        if (hasSmartCoolingModule()) {
            return cluster.getSmartCoolingController().tank;
        }
        return cluster == null || cluster.getInputHatch() == null
                ? super.getInputTank()
                : cluster.getInputHatch().tank;
    }

    @Override
    protected FluidTank getOutputTank() {
        return cluster == null || cluster.getOutputHatch() == null
                ? super.getOutputTank()
                : cluster.getOutputHatch().tank;
    }

    @Nullable
    private LargeWorkstationCoolantLookup.Candidate getCoolingRecipeForInput() {
        return level == null ? null : coolantRecipes.find(level.getRecipeManager(), getInputTank().getFluid());
    }

    private LargeWorkstationOverclock getCurrentBatchProfile() {
        if (!overclocked) {
            return LargeWorkstationOverclock.NORMAL;
        }
        if (!isTemperatureEnabled()) {
            if (!activeCooling) {
                return LargeWorkstationOverclock.NORMAL;
            }
            var coolant = getCoolingRecipeForInput();
            return coolant == null ? LargeWorkstationOverclock.NORMAL : coolant.profile();
        }
        return LargeWorkstationOverclock.forTemperature(overclocked, temperature);
    }

    public boolean isTemperatureEnabled() {
        return LargeWorkstationThermal.temperatureEnabled();
    }

    /** Maximum craft count advertised to AE2 for one newly submitted batch. */
    public int getMaxBatchParallelism() {
        return isOverheated() ? 0 : penalizedParallelism(getCurrentBatchProfile());
    }

    /** MEDIUM overheat penalty on the parallel cap; stepped so AE2 is only woken when a step changes. */
    private int penalizedParallelism(LargeWorkstationOverclock profile) {
        if (!isTemperatureEnabled()) {
            return profile.maxParallelism();
        }
        double multiplier = LargeWorkstationThermal.parallelMultiplier(parallelPenaltyStep);
        return Math.max(1, (int) Math.floor(profile.maxParallelism() * multiplier));
    }

    private double penaltyEnergyMultiplier() {
        return isTemperatureEnabled() ? LargeWorkstationThermal.energyMultiplier(temperature) : 1;
    }

    /** Overheat FE surcharge on top of the exact base ledger, rounded up; the ledger remainder is untouched. */
    private long penalizedFlux(long base) {
        double multiplier = penaltyEnergyMultiplier();
        if (multiplier <= 1 || base == 0) {
            return base;
        }
        double charged = Math.ceil(base * multiplier);
        if (!(charged < Long.MAX_VALUE)) {
            throw new ArithmeticException("FE surcharge overflow");
        }
        return (long) charged;
    }

    private double penaltySpeed() {
        return isTemperatureEnabled() ? LargeWorkstationThermal.speedMultiplier(temperature) : 1;
    }

    /**
     * MEDIUM overheat slowdown: a batch advances only on ticks that complete one unit of speed credit.
     * A skipped tick banks its share; the credit is spent by {@link #spendSpeedCredit()} only once the tick is paid.
     */
    private boolean speedCreditReady() {
        double speed = penaltySpeed();
        if (speed >= 1) {
            speedCredit = 0;
            return true;
        }
        if (speedCredit + speed >= 1) {
            return true;
        }
        speedCredit += speed;
        return false;
    }

    private void spendSpeedCredit() {
        double speed = penaltySpeed();
        speedCredit = speed >= 1 ? 0 : Math.max(0, speedCredit + speed - 1);
    }

    private void updateParallelLimit() {
        int limit = getMaxBatchParallelism();
        if (lastParallelLimit != limit) {
            lastParallelLimit = limit;
            getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
        }
    }

    public boolean isOverclocked() {
        return overclocked;
    }

    public boolean isActiveCooling() {
        return activeCooling;
    }

    public boolean isFePreferred() {
        return fePreferred;
    }

    public void togglePowerPriority() {
        fePreferred = !fePreferred;
        settingsChanged();
    }

    public boolean isOverheated() {
        // A command can lower the shutdown threshold before the next thermal tick latches it.
        return isTemperatureEnabled() && (overheated || temperature >= LargeWorkstationThermal.overheatTemperature());
    }

    private boolean hasSmartCoolingModule() {
        return cluster != null && cluster.getSmartCoolingController() != null;
    }

    public int getCoolantPerTick() {
        if (!hasSmartCoolingModule()) {
            return COOLANT_PER_PROCESSING_TICK;
        }
        int minimum = SMART_COOLANT_PER_TICK;
        if (newtonSmartCooling()) {
            return smartCoolingCoolantDemand;
        }
        return isTemperatureEnabled() ? Math.max(minimum, smartCoolingCoolantDemand) : minimum;
    }

    /** MEDIUM smart cooling bills coolant and power by the heat it removes instead of a flat circulation. */
    private boolean newtonSmartCooling() {
        return LargeWorkstationThermal.mediumRules();
    }

    public Component getSmartCoolingStatusText() {
        if (coolingProblemId > 0) {
            return Component.translatable(PauseReason.values()[coolingProblemId].translationKey);
        }
        if (overheated) {
            return Component.translatable(PauseReason.OVERHEATED.translationKey);
        }
        double target = hasSmartCoolingModule()
                ? cluster.getSmartCoolingController().getTargetTemperature()
                : ECOLargeIntegratedWorkingStationInputHatchBlockEntity.DEFAULT_TARGET_TEMPERATURE;
        if (temperature < target) {
            return Component.translatable("gui.neoecoae.smart_cooling.heating");
        }
        if (temperature > target) {
            return Component.translatable("gui.neoecoae.smart_cooling.cooling");
        }
        return Component.translatable("gui.neoecoae.smart_cooling.holding");
    }

    /** True while smart cooling is blocked by a supply problem or overheating; read-only for UI state. */
    public boolean hasSmartCoolingProblem() {
        return coolingProblemId > 0 || overheated;
    }

    /** In temperature modes the thermostat pays for its own successful circulation. */
    private double legacyCoolingOperatingPower() {
        if (isTemperatureEnabled() || !hasSmartCoolingModule() || legacyCoolingPaidTick == level.getGameTime()) {
            return 0;
        }
        return SMART_COOLING_AE_PER_TICK;
    }

    /** Smart-cooling operating power in AE per tick at the current circulation, excluding module preheating. */
    public double getSmartCoolingPower() {
        if (!newtonSmartCooling()) {
            return SMART_COOLING_AE_PER_TICK;
        }
        // Pump power grows with the square of the circulation relative to the standard smart flow.
        double flow = (double) smartCoolingCoolantDemand / SMART_COOLANT_PER_TICK;
        return SMART_COOLING_AE_PER_TICK * flow * flow;
    }

    private void updateSmartCooling() {
        if (!formed || !hasSmartCoolingModule()) {
            return;
        }
        if (!activeCooling) {
            activeCooling = true;
            settingsChanged();
        }
    }

    public void toggleOverclocked() {
        overclocked = !overclocked;
        if (!overclocked) {
            preheating = false;
        }
        settingsChanged();
    }

    public void toggleActiveCooling() {
        if (hasSmartCoolingModule()) {
            return;
        }
        activeCooling = !activeCooling;
        if (activeCooling) {
            preheating = false;
        }
        settingsChanged();
    }

    public void togglePreheating() {
        if (hasSmartCoolingModule()) {
            return;
        }
        if (!isTemperatureEnabled() || overheated) {
            return;
        }
        preheating = !preheating;
        if (preheating) {
            preheatTargetTier = LargeWorkstationOverclock.nextPreheatTier(temperature);
            overclocked = true;
            activeCooling = false;
        }
        settingsChanged();
    }

    /** Current temperature in kelvin. */
    public double getTemperatureKelvin() { return temperature; }

    /** @deprecated Legacy 0–100 scale retained for addon binaries; read {@link #getTemperatureKelvin()} instead. */
    @Deprecated(since = "21.3.1", forRemoval = false)
    public double getTemperature() { return LargeWorkstationThermal.toPercent(temperature); }

    /** @deprecated Kept for addon binaries. Use {@link #getCoolingTierText()}. */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public Component getSelectedTierText() {
        if (!isTemperatureEnabled()) {
            return coolantModeText();
        }
        int tier = LargeWorkstationOverclock.forTemperature(true, temperature).coolingTier();
        int displayBand = tier == 2 ? 4 : tier;
        return Component.translatable("gui.neoecoae.large_integrated_working_station.selected_tier", displayBand);
    }

    public Component getPreheatText() {
        if (!isTemperatureEnabled()) {
            return coolantModeText();
        }
        return Component.translatable(preheating
            ? "gui.neoecoae.large_integrated_working_station.preheat.on"
            : "gui.neoecoae.large_integrated_working_station.preheat.off");
    }

    /** @deprecated Legacy display formatter; use {@link #getTemperatureKelvin()} and thermal status for new panels. */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public Component getTemperatureText() {
        if (!isTemperatureEnabled()) {
            return coolantModeText();
        }
        String heat = DisplayNumbers.decimal(getTemperature(), 2);
        return overheated ? Component.translatable("gui.neoecoae.large_integrated_working_station.recovery",
            heat, DisplayNumbers.decimal(recoveryTicks / 20.0, 1))
            : Component.translatable("gui.neoecoae.large_integrated_working_station.temperature", heat);
    }

    private void settingsChanged() {
        setChanged();
        updateParallelLimit();
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
    }

    public LargeWorkstationModule getInstalledModule() {
        return LargeWorkstationModule.fromUpgradeCard(moduleInventory.getStackInSlot(0));
    }

    public ECOWorkstationModules.Module getInstalledModuleDescription() {
        var custom = ECOWorkstationModules.customFromCard(moduleInventory.getStackInSlot(0));
        return custom != null ? custom : ECOWorkstationModules.builtin(getInstalledModule());
    }

    public ResourceLocation getInstalledModuleId() { return getInstalledModuleDescription().id(); }

    public IItemHandlerModifiable getModuleInventory() { return moduleInventory; }

    private void moduleChanged() {
        cachedTask = null;
        if (level == null || level.isClientSide) {
            return;
        }
        refreshModuleAppearance();
        settingsChanged();
    }

    public Component getOverclockSettingsText() {
        return Component.translatable(
            "gui.neoecoae.large_integrated_working_station.settings",
            Component.translatable(overclocked
                ? "gui.neoecoae.large_integrated_working_station.enabled"
                : "gui.neoecoae.large_integrated_working_station.disabled"),
            Component.translatable(activeCooling
                ? "gui.neoecoae.large_integrated_working_station.enabled"
                : "gui.neoecoae.large_integrated_working_station.disabled"));
    }

    public Component getCoolingTierText() {
        var name = getCoolingRecipeForInput() == null
                ? Component.translatable("gui.neoecoae.large_integrated_working_station.tier.none")
                : getInputTank().getFluid().getHoverName();
        return Component.translatable("gui.neoecoae.large_integrated_working_station.coolant_tier", name);
    }

    public Component getBatchSettingsText() {
        PendingBatch batch = pendingBatches.peekFirst();
        LargeWorkstationOverclock profile;
        if (batch == null) {
            profile = getCurrentBatchProfile();
        } else if (batch.segmented) {
            profile = LargeWorkstationOverclock.NORMAL;
        } else {
            profile = batch.profile;
        }
        return Component.translatable(
            "gui.neoecoae.large_integrated_working_station.parallel_and_energy",
            profile.maxParallelism(), profile.energyMultiplier());
    }

    public Component getPauseReasonText() {
        PendingBatch batch = pendingBatches.peekFirst();
        if (batch != null && (batch.returningInputs || batch.awaitingRecipeOutputs != null)) {
            return batch.returningInputs
                ? Component.translatable(PauseReason.INPUT_RETURN_BLOCKED.translationKey)
                    .append(Component.translatable(OutputBlockedReason.INPUT_RETURN.translationKey))
                : Component.translatable(PauseReason.MODULE_MISMATCH.translationKey);
        }
        boolean thermal = isTemperatureEnabled();
        if (isOverheated()) {
            return Component.translatable(PauseReason.OVERHEATED.translationKey);
        }
        if (thermal && preheating) {
            return getPreheatText();
        }
        if (batch != null && !batch.segmented && batch.progress < batch.processingTicks
                && batch.profile.isOverclocked()) {
            if (!overclocked) {
                return Component.translatable(PauseReason.OVERCLOCK_DISABLED.translationKey);
            }
            if (thermal && !batch.canRunWith(getCurrentBatchProfile())) {
                return Component.translatable(PauseReason.TEMPERATURE_LOW.translationKey);
            }
        }
        PauseReason[] reasons = PauseReason.values();
        int status = thermal && activeCooling && coolingProblemId > 0 ? coolingProblemId : pauseReasonId;
        if (!thermal && (status == PauseReason.TEMPERATURE_LOW.ordinal()
                || status == PauseReason.OVERHEATED.ordinal())) {
            status = PauseReason.NONE.ordinal();
        }
        int index = Math.max(0, Math.min(status, reasons.length - 1));
        PauseReason reason = reasons[index];
        var result = Component.translatable(reason.translationKey);
        if (reason == PauseReason.OUTPUT_BLOCKED || reason == PauseReason.INPUT_RETURN_BLOCKED) {
            OutputBlockedReason[] details = OutputBlockedReason.values();
            int detailIndex = Math.max(0, Math.min(outputBlockedReasonId, details.length - 1));
            OutputBlockedReason detail = details[detailIndex];
            if (detail != OutputBlockedReason.NONE) {
                result.append(Component.translatable(detail.translationKey));
            }
        }
        return result;
    }

    private Component coolantModeText() {
        return Component.translatable("gui.neoecoae.large_integrated_working_station.temperature_disabled");
    }

    /** Read-only current-cycle observation; queued recipes never inherit the head recipe's progress. */
    public Machine getProcessingStatus(AEKey output) {
        var state = State.QUEUED;
        Component reason = Component.empty();
        PendingBatch batch = pendingBatches.peekFirst();
        boolean matches = formed && batch != null && batch.outputTotal.get(output) > 0;
        if (!formed) {
            state = State.UNAVAILABLE;
            reason = Component.empty();
        } else if (matches && batch.awaitingRecipeOutputs != null) {
            state = State.WAITING;
            reason = getPauseReasonText();
        } else if (isOverheated()) {
            // Admission is blocked even if this output has never entered the queue.
            state = State.WAITING;
            reason = getPauseReasonText();
        } else if (matches) {
            if (!getMainNode().isActive()) {
                state = State.WAITING;
                reason = Component.translatable(OutputBlockedReason.NETWORK_UNAVAILABLE.translationKey);
            } else {
                int pause = pauseReasonId;
                if (!isTemperatureEnabled() && (pause == PauseReason.OVERHEATED.ordinal()
                    || pause == PauseReason.TEMPERATURE_LOW.ordinal())) {
                    pause = PauseReason.NONE.ordinal();
                }
                boolean blocked = pause != PauseReason.NONE.ordinal() || isOverheated();
                state = blocked ? State.WAITING : State.RUNNING;
                if (blocked) {
                    reason = getPauseReasonText();
                }
            }
        }
        long parallel = matches ? activeCrafts(batch) : 0;
        int duration = matches ? batch.processingTicks : 0;
        int progress = matches ? batch.progress : 0;
        if (matches && batch.segmented && duration > 1 && parallel > 0) {
            // Fallback batches retain fractional work across 256-craft portions.
            progress = (int) Math.min(duration, batch.completedWork() / parallel);
        }

        String dimension = level == null ? "unknown" : level.dimension().location().toString();
        String location = dimension + " [" + getBlockPos().toShortString() + "]";
        String recipe = matches && batch.recipeId != null ? batch.recipeId.toString() : "";
        return new Machine(
                getBlockState().getBlock().getName(), location, recipe,
                progress, duration, parallel,
                state, reason
        );
    }

    /** Returns the concrete materials accepted for the batch currently at the head of the work queue. */
    public List<GenericStack> getCurrentBatchInputs() {
        PendingBatch batch = pendingBatches.peekFirst();
        if (batch == null || batch.progress >= batch.processingTicks) {
            return List.of();
        }
        return counterEntries(batch.inputTotal);
    }

    private void setPauseReason(PauseReason reason) {
        setPauseReason(reason, reason == PauseReason.OUTPUT_BLOCKED || reason == PauseReason.INPUT_RETURN_BLOCKED
            ? OutputBlockedReason.UNKNOWN : OutputBlockedReason.NONE);
    }

    private void setPauseReason(PauseReason reason, OutputBlockedReason detail) {
        pauseReasonId = reason.ordinal();
        outputBlockedReasonId = detail.ordinal();
    }

    private void setOutputBlockedReason(OutputBlockedReason detail) {
        setPauseReason(PauseReason.OUTPUT_BLOCKED, detail);
    }

    private void setInputReturnBlockedReason() {
        setPauseReason(PauseReason.INPUT_RETURN_BLOCKED, OutputBlockedReason.INPUT_RETURN);
    }

    public IFluidHandler getFluidCombined() {
        return new IFluidHandler() {
            private FluidTank tank(int slot) {
                return slot == 0 ? getInputTank() : getOutputTank();
            }

            @Override
            public int getTanks() {
                return 2;
            }

            @Override
            public FluidStack getFluidInTank(int slot) {
                return tank(slot).getFluid();
            }

            @Override
            public int getTankCapacity(int slot) {
                return tank(slot).getCapacity();
            }

            @Override
            public boolean isFluidValid(int slot, FluidStack stack) {
                return tank(slot).isFluidValid(stack);
            }

            @Override
            public int fill(FluidStack stack, FluidAction action) {
                return getInputTank().fill(stack, action);
            }

            @Override
            public FluidStack drain(FluidStack stack, FluidAction action) {
                return getOutputTank().drain(stack, action);
            }

            @Override
            public FluidStack drain(int amount, FluidAction action) {
                return getOutputTank().drain(amount, action);
            }
        };
    }

    public void onChangeTankFromHatch() {
        if (!isTemperatureEnabled()) {
            updateParallelLimit();
        }
        onOutputTankChanged();
    }

    void onOutputTankChanged() {
        super.onChangeTank();
        cachedTask = null;
        setChanged();
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inventory, int slot) {
        super.onChangeInventory(inventory, slot);
        cachedTask = null;
        setChanged();
    }

    private void recordUiEnergy(double amount) {
        if (level != null && !level.isClientSide) {
            uiEnergyUsage.record(level.getGameTime(), amount);
        }
    }

    /** The installed card selects the screen and formed-controller theme, including while idle. */
    private void refreshModuleAppearance() {
        if (level != null && !level.isClientSide) {
            moduleAppearanceId = getInstalledModuleId();
        }
        if (level == null || level.isClientSide || !formed
            || !(getBlockState().getBlock() instanceof ECOIntegratedWorkingStation)) {
            return;
        }
        LargeWorkstationModule module = getInstalledModule();
        BlockState current = getBlockState();
        if (current.hasProperty(ECOIntegratedWorkingStation.MODULE)
            && current.getValue(ECOIntegratedWorkingStation.MODULE) != module) {
            var next = current.setValue(ECOIntegratedWorkingStation.MODULE, module);
            level.setBlock(worldPosition, next, Block.UPDATE_CLIENTS);
        }
    }

    /** Returns one queued row's owned inputs after validating the menu's stable row identity. */
    private void returnTaskInputs(UUID interactionId) {
        if (level == null || level.isClientSide || interactionId == null) {
            return;
        }
        PendingBatch selected = null;
        for (PendingBatch batch : pendingBatches) {
            if (batch.interactionId.equals(interactionId)) {
                selected = batch;
                break;
            }
        }
        if (selected == null || selected.progress >= selected.processingTicks) {
            return;
        }
        if (!deliverBatchOutputs(selected)) {
            setChanged();
            return;
        }
        if (!returnBatchInputs(selected)) {
            setInputReturnBlockedReason();
            setChanged();
            return;
        }
        if (selected.craftingJobId != null) {
            ECOCraftingJobLifecycle.finish(level, selected.craftingJobId, false);
        }
        notifyPatternAborted(selected.unlockStack);
        pendingBatches.remove(selected);
        taskPageRevision++;
        refreshAfterBatchReturn();
        setPauseReason(PauseReason.NONE);
        refreshModuleAppearance();
        setChanged();
    }

    /** Read-only status snapshot shared by the panel and the Jade tooltip; excludes the task list. */
    public CompoundTag getUiStatus() {
        CompoundTag snapshot = new CompoundTag();
        snapshot.putInt("totalTasks", pendingBatches.size());
        snapshot.putBoolean("overclocked", overclocked);
        snapshot.putBoolean("activeCooling", activeCooling);
        snapshot.putBoolean("smartCooling", hasSmartCoolingModule());
        snapshot.putBoolean("fePreferred", fePreferred);
        if (hasSmartCoolingModule()) {
            snapshot.putDouble("coolingTarget", cluster.getSmartCoolingController().getTargetTemperature());
        }
        boolean thermal = isTemperatureEnabled();
        var profile = thermal ? LargeWorkstationOverclock.forTemperature(true, temperature) : getCurrentBatchProfile();
        double parallel = thermal ? LargeWorkstationThermal.parallelMultiplier(parallelPenaltyStep) : 1;
        snapshot.putBoolean("temperatureEnabled", thermal);
        snapshot.putBoolean("preheating", thermal && preheating);
        snapshot.putBoolean("overheated", isOverheated());
        snapshot.putInt("recoveryTicks", thermal ? recoveryTicks : 0);
        snapshot.putBoolean("ignoreUpgradeCards", NEConfig.largeWorkstationIgnoreUpgradeCards);
        snapshot.putInt("currentTier", profile.coolingTier());
        var coolant = getCoolingRecipeForInput();
        snapshot.putInt("coolantTier", coolant == null ? 0 : coolant.profile().coolingTier());
        if (level != null && coolant != null) {
            var sample = getInputTank().getFluid().copyWithAmount(1);
            snapshot.put("coolantFluid", sample.saveOptional(level.registryAccess()));
            double rate = LargeWorkstationThermal.scaledCoolingRate(coolant.coolingRate(), temperature);
            snapshot.putDouble("coolantRate", rate);
        }
        snapshot.putInt("coolantPerTick", getCoolantPerTick());
        snapshot.putDouble("temperature", thermal ? temperature : LargeWorkstationThermal.MIN_TEMPERATURE);
        snapshot.putDouble("energyMultiplier", penaltyEnergyMultiplier());
        snapshot.putDouble("speedMultiplier", penaltySpeed());
        snapshot.putDouble("parallelMultiplier", parallel);

        long tick = level == null ? 0 : level.getGameTime();
        var thermalRates = thermal ? uiThermalUsage.rates(tick) : LargeWorkstationThermalUsage.Rates.ZERO;
        snapshot.putDouble("processingHeatPerSecond", thermalRates.processing());
        snapshot.putDouble("preheatPerSecond", thermalRates.preheat());
        snapshot.putDouble("coolingPerSecond", thermalRates.cooling());
        snapshot.putDouble("naturalCoolingPerSecond", thermalRates.naturalCooling());
        snapshot.putDouble("temperatureChangePerSecond", thermalRates.net());
        snapshot.putDouble("energyUsage", uiEnergyUsage.average(tick));
        snapshot.putDouble("energyPeak", uiEnergyUsage.peak(tick));
        snapshot.putDouble("feUsage", uiFluxUsage.average(tick));
        snapshot.putLong("feBuffer", processingFeBuffer);
        snapshot.putBoolean("appliedFlux", WorkstationFluxEnergy.available());
        snapshot.putDouble("energyStored", getAECurrentPower());
        snapshot.putDouble("energyCapacity", getAEMaxPower());
        snapshot.putDouble("energyScale", Math.max(1.0, getAEMaxPower()));
        IGrid grid = getMainNode().getGrid();
        if (grid != null) {
            snapshot.putDouble("networkAE", grid.getEnergyService().getStoredPower());
            if (WorkstationFluxEnergy.available()) {
                snapshot.putLong("networkFE", WorkstationFluxEnergy.stored(grid.getStorageService()));
            }
        }
        PendingBatch head = pendingBatches.peekFirst();
        snapshot.putLong("parallelUsed", head == null ? 0 : activeCrafts(head));
        snapshot.putLong("parallelCapacity", getMaxBatchParallelism());
        writeRecipeModule(snapshot, head, "recipeModule", "recipeModuleId");
        snapshot.putString("module", getInstalledModule().getSerializedName());
        snapshot.putString("moduleId", getInstalledModuleId().toString());
        snapshot.putBoolean("moduleInstalled", !moduleInventory.getStackInSlot(0).isEmpty());
        snapshot.putString("pause", pauseTranslationKey());
        var reasons = PauseReason.values();
        int problem = Math.clamp(coolingProblemId, 0, reasons.length - 1);
        snapshot.putString("coolingProblem", reasons[problem].translationKey);
        return snapshot;
    }

    private final class UiTaskPage {
        private long revision = Long.MIN_VALUE;
        private long recipeGeneration;
        private int first = -1;
        private CompoundTag snapshot;
        private int progress;
        private String status;
        private int detail;

        private CompoundTag get(int requestedOffset) {
            int total = pendingBatches.size();
            int offset = Math.clamp(requestedOffset, 0, Math.max(0, total - LargeWorkstationUI.PAGE_SIZE));
            int taskOffset = Math.max(0, offset - LargeWorkstationUI.SNAPSHOT_PADDING);
            var head = taskOffset == 0 ? pendingBatches.peekFirst() : null;
            int headProgress = head == null ? 0 : head.progress;
            String headStatus = head == null ? "" : pauseTranslationKey();
            int headDetail = head == null ? 0 : outputBlockedReasonId;
            long generation = AE2PatternIntrospection.reloadGeneration();
            boolean rebuild = revision != taskPageRevision || recipeGeneration != generation || first != taskOffset;
            if (!rebuild && progress == headProgress && status.equals(headStatus) && detail == headDetail) {
                return snapshot;
            }

            var entries = new ListTag();
            if (rebuild) {
                int index = 0;
                for (PendingBatch batch : pendingBatches) {
                    if (index++ < taskOffset) {
                        continue;
                    }
                    if (entries.size() >= LargeWorkstationUI.SNAPSHOT_SIZE) {
                        break;
                    }
                    entries.add(encodeUiTask(batch, batch == head));
                }
            } else {
                entries.addAll(snapshot.getList("tasks", Tag.TAG_COMPOUND));
                if (head != null) {
                    entries.set(0, encodeUiTask(head, true));
                }
            }
            revision = taskPageRevision;
            recipeGeneration = generation;
            first = taskOffset;
            progress = headProgress;
            status = headStatus;
            detail = headDetail;
            snapshot = new CompoundTag();
            snapshot.putInt("taskOffset", taskOffset);
            snapshot.putInt("totalTasks", total);
            snapshot.put("tasks", entries);
            return snapshot;
        }
    }

    private CompoundTag encodeUiTask(PendingBatch batch, boolean current) {
        CompoundTag entry = new CompoundTag();
        entry.putUUID("id", batch.interactionId);
        if (batch.recipeId != null) {
            entry.putString("recipeId", batch.recipeId.toString());
        }
        entry.putInt("progress", (int) ((long) batch.progress * 200 / batch.processingTicks));
        entry.putInt("elapsedTicks", batch.progress);
        entry.putInt("processingTicks", batch.processingTicks);
        entry.putBoolean("returnable", batch.progress < batch.processingTicks);
        entry.putBoolean("current", current);
        String status;
        if (current) {
            status = batch.progress >= batch.processingTicks
                    ? "gui.neoecoae.workstation.task_output"
                    : pauseTranslationKey();
        } else if (batch.returningInputs) {
            status = PauseReason.INPUT_RETURN_BLOCKED.translationKey;
        } else if (batch.awaitingRecipeOutputs != null) {
            status = PauseReason.MODULE_MISMATCH.translationKey;
        } else {
            status = "gui.neoecoae.workstation.task_queued";
        }
        entry.putString("status", status);
        if (current && (pauseReasonId == PauseReason.OUTPUT_BLOCKED.ordinal()
                || pauseReasonId == PauseReason.INPUT_RETURN_BLOCKED.ordinal())) {
            var reasons = OutputBlockedReason.values();
            int detail = Math.clamp(outputBlockedReasonId, 0, reasons.length - 1);
            entry.putString("detail", reasons[detail].translationKey);
        }
        writeRecipeModule(entry, batch, "module", "moduleId");

        GenericStack output = firstPositive(batch.outputTotal);
        if (output != null) {
            entry.putLong("amount", output.amount());
            if (output.what() instanceof AEItemKey item && level != null) {
                // The icon is one stack; the batch's exact long count is synchronized separately.
                // ItemStack's codec rejects counts above 99 even when a recipe batch is much larger.
                Tag saved = item.toStack(1).saveOptional(level.registryAccess());
                if (saved instanceof CompoundTag compound) {
                    entry.put("item", compound);
                }
            } else if (output.what() instanceof AEFluidKey fluid && level != null) {
                Tag saved = fluid.toStack(1).saveOptional(level.registryAccess());
                if (saved instanceof CompoundTag compound) {
                    entry.put("fluid", compound);
                }
            }
        }
        return entry;
    }

    private void writeRecipeModule(CompoundTag tag, @Nullable PendingBatch batch, String nameKey, String idKey) {
        var recipe = batch == null || batch.recipeId == null || level == null
                ? null
                : LargeWorkstationRecipes.getById(level, batch.recipeId);
        if (recipe == null) {
            tag.putString(nameKey, LargeWorkstationModule.REGULAR.getSerializedName());
            return;
        }
        var type = recipe.sourceType();
        tag.putString(nameKey, LargeWorkstationModule.fromSourceType(type).getSerializedName());
        tag.putString(idKey, ECOWorkstationModules.fromSourceType(type).id().toString());
    }

    @Nullable
    private static GenericStack firstPositive(KeyCounter counter) {
        for (var entry : counter) {
            if (entry.getLongValue() > 0) {
                return new GenericStack(entry.getKey(), entry.getLongValue());
            }
        }
        return null;
    }

    private String pauseTranslationKey() {
        return getPauseReasonText().getContents() instanceof TranslatableContents text
            ? text.getKey() : PauseReason.NONE.translationKey;
    }

    @Nullable
    public IntegratedWorkingStationRecipe getTask() {
        if (!formed) {
            return super.getTask();
        }
        PendingBatch batch = pendingBatches.peekFirst();
        return batch == null ? null : resolveRecipe(batch);
    }

    @Nullable
    private IntegratedWorkingStationRecipe resolveRecipe(PendingBatch batch) {
        if (batch.recipe != null || level == null) {
            return batch.recipe;
        }

        if (batch.recipeId != null) {
            var adapted = LargeWorkstationRecipes.getById(level, batch.recipeId);
            if (adapted != null) {
                batch.recipe = adapted.display();
                return batch.recipe;
            }
            var holder = level.getRecipeManager().byKey(batch.recipeId).orElse(null);
            if (holder != null && holder.value() instanceof IntegratedWorkingStationRecipe recipe) {
                batch.recipe = recipe;
                return recipe;
            }
        }

        // Saves written before recipeId was persisted still contain the exact owned input ledger.
        // Rebuild one craft's inputs from it so already-running jobs become visible again after updating.
        RecipeHolder<IntegratedWorkingStationRecipe> holder = null;
        KeyCounter perCraftInputs = divideCounter(batch.inputTotal, batch.craftCount);
        if (perCraftInputs != null) {
            IntegratedWorkingStationRecipe.Input input = createRecipeInput(perCraftInputs);
            if (input != null) {
                holder = level.getRecipeManager().getRecipeFor(
                    NERecipeTypes.INTEGRATED_WORKING_STATION.get(), input, level).orElse(null);
            }
        }
        // A completed legacy batch has already exchanged inputTotal for pendingOutput. Its saved primary
        // pattern result plus energy still identifies the recipe well enough to restore the status display.
        if (holder == null && batch.unlockStack != null) {
            for (RecipeHolder<IntegratedWorkingStationRecipe> candidate
                : level.getRecipeManager().getAllRecipesFor(NERecipeTypes.INTEGRATED_WORKING_STATION.get())) {
                if (candidate.value().energy() == batch.energyPerCraft
                    && recipeOutputMatches(candidate.value(), batch.unlockStack)) {
                    holder = candidate;
                    break;
                }
            }
        }
        if (holder == null) {
            return null;
        }
        batch.recipeId = holder.id();
        taskPageRevision++;
        batch.recipe = holder.value();
        if (!level.isClientSide) {
            setChanged();
        }
        return batch.recipe;
    }

    private static boolean recipeOutputMatches(IntegratedWorkingStationRecipe recipe, GenericStack expected) {
        GenericStack output;
        if (recipe.hasItemOutput()) {
            output = ECOKeyFactory.fromItemStack(recipe.itemOutput());
        } else if (recipe.hasFluidOutput()) {
            output = ECOKeyFactory.fromFluidStack(recipe.fluidOutput());
        } else {
            return false;
        }
        return output != null && output.what().equals(expected.what()) && output.amount() == expected.amount();
    }

    @Override
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        data.putLong("processingFeBuffer", processingFeBuffer);
        data.putDouble("processingFeCredit", processingFeCredit);
        data.putBoolean("fePreferred", fePreferred);
        data.put("workstationModule", moduleInventory.serializeNBT(registries));
        CompoundTag thermal = new CompoundTag();
        LargeWorkstationThermal.save(thermalState(), thermal);
        data.put("largeWorkstationThermal", thermal);
        if (pendingPowerRefund > 0.0D) {
            data.putDouble("pendingPowerRefund", pendingPowerRefund);
        }
        coolingOutput.save(data, registries);
        ListTag batches = new ListTag();
        for (PendingBatch batch : pendingBatches) {
            batches.add(batch.save(registries));
        }
        data.put("pendingBatches", batches);
    }

    @Override
    public void loadTag(CompoundTag data, HolderLookup.Provider registries) {
        super.loadTag(data, registries);
        processingFeBuffer = Math.max(0, data.getLong("processingFeBuffer"));
        double restoredCredit = data.getDouble("processingFeCredit");
        processingFeCredit = Double.isFinite(restoredCredit) ? Math.clamp(restoredCredit, 0, Math.nextDown(1.0)) : 0;
        fePreferred = data.getBoolean("fePreferred");
        uiThermalUsage = new LargeWorkstationThermalUsage();
        moduleInventory.deserializeNBT(registries, data.getCompound("workstationModule"));
        var thermal = LargeWorkstationThermal.load(data.getCompound("largeWorkstationThermal"));
        temperature = thermal.temperature();
        overheated = thermal.overheated();
        recoveryTicks = thermal.recoveryTicks();
        pendingProcessingCrafts = 0;
        preheatTargetTier = LargeWorkstationOverclock.nextPreheatTier(temperature);
        if (overheated) {
            preheating = false;
        }
        double restoredRefund = data.getDouble("pendingPowerRefund");
        pendingPowerRefund = Double.isFinite(restoredRefund) && restoredRefund > 0.0D ? restoredRefund : 0.0D;
        coolingOutput.load(data, registries);
        pendingOutputStackCount = 0;
        pendingBatches.clear();
        taskPageRevision++;
        ListTag batches = data.getList("pendingBatches", Tag.TAG_COMPOUND);
        setPauseReason(PauseReason.NONE);
        long currentTick = level == null ? 0L : level.getGameTime();
        for (int index = 0; index < batches.size(); index++) {
            PendingBatch batch = PendingBatch.load(batches.getCompound(index), registries, currentTick);
            if (batch != null) {
                pendingBatches.addLast(batch);
                pendingOutputStackCount += PendingBatch.countStackEntries(batch.pendingOutput);
            }
        }
    }

    /** @deprecated Legacy display formatter; use {@link #getAECurrentPower()} and {@link #getAEMaxPower()}. */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public Component getEnergyText() {
        return Component.translatable("gui.neoecoae.large_integrated_working_station.energy",
            DisplayNumbers.compact(getAECurrentPower()),
            DisplayNumbers.compact(getAEMaxPower()));
    }

    public Component getTaskText() {
        IntegratedWorkingStationRecipe task = getTask();
        return task == null
            ? Component.translatable("gui.neoecoae.large_integrated_working_station.no_task")
            : Component.translatable("gui.neoecoae.large_integrated_working_station.task",
                task.hasItemOutput() ? task.itemOutput().getHoverName() : task.fluidOutput().getHoverName());
    }

    /** @deprecated Legacy single-task formatter; read {@link #getTask()} for the corresponding recipe data. */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public Component getRecipeText() {
        IntegratedWorkingStationRecipe task = getTask();
        if (task == null) {
            return Component.translatable("gui.neoecoae.large_integrated_working_station.recipe_empty");
        }
        long itemCount = task.inputItems().stream().mapToLong(it -> it.count()).sum();
        int fluidAmount = task.inputFluid().ingredient().isEmpty() ? 0 : task.inputFluid().amount();
        return Component.translatable("gui.neoecoae.large_integrated_working_station.recipe",
            itemCount, fluidAmount);
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return formed ? new TickingRequest(1, 20, false) : super.getTickingRequest(node);
    }

    @Override
    protected void writeToStream(RegistryFriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeNbt(serializeInitialData(data.registryAccess()));
    }

    @Override
    protected boolean readFromStream(RegistryFriendlyByteBuf data) {
        boolean changed = super.readFromStream(data);
        var previousAppearance = moduleAppearanceId;
        if (data.isReadable() && data.readNbt() instanceof CompoundTag snapshot) {
            deserializeInitialData(data.registryAccess(), snapshot);
        }
        return changed || !previousAppearance.equals(moduleAppearanceId);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        long probe = DevWorkstationProbe.start(this);
        TickRateModulation rate = tickingRequestBody(node, ticksSinceLastCall);
        DevWorkstationProbe.tickTime(this, false, probe);
        return rate;
    }

    private TickRateModulation tickingRequestBody(IGridNode node, int ticksSinceLastCall) {
        retryPendingPowerRefund();
        if (!formed) {
            return super.tickingRequest(node, ticksSinceLastCall);
        }
        refreshModuleAppearance();
        transferStoredFluid(inputTank, getInputTank());
        transferStoredFluid(outputTank, getOutputTank());
        flushOutputs();
        if (!getMainNode().isActive()) {
            setWorking(false);
            return TickRateModulation.SLOWER;
        }
        TickRateModulation rate = tickPendingBatch();
        chargePowerBuffer(node.getGrid().getEnergyService());
        return rate;
    }

    private void chargePowerBuffer(IEnergyService energy) {
        double requested = getAEMaxPower() - getAECurrentPower();
        if (requested <= 0.0D) {
            return;
        }

        double idlePower = PowerMultiplier.CONFIG.multiply(energy.getIdlePowerUsage());
        double reserve = Math.max(0.1D, idlePower * GRID_IDLE_RESERVE_TICKS);
        double available = energy.extractAEPower(requested + reserve, Actionable.SIMULATE, PowerMultiplier.ONE);
        double charge = Math.min(requested, available - reserve);
        if (charge <= 0.0D) {
            return;
        }

        double extracted = energy.extractAEPower(charge, Actionable.MODULATE, PowerMultiplier.ONE);
        if (extracted <= 0.0D) {
            return;
        }
        double remainder = injectAEPower(extracted, Actionable.MODULATE);
        if (remainder > 0.0D) {
            refundRawPower(energy, remainder);
        }
        if (extracted > remainder) {
            setChanged();
        }
    }

    public boolean canAcceptPattern() {
        return formed
            && !isOverheated()
            && getMainNode().isActive()
            && pendingBatches.size() < MAX_PENDING_BATCHES
            && pendingOutputStackCount < MAX_PENDING_OUTPUT_STACKS;
    }

    private void addBatchOutputs(PendingBatch batch, KeyCounter outputs) {
        for (var entry : outputs) {
            AEKey key = entry.getKey();
            boolean wasPresent = batch.pendingOutput.get(key) > 0;
            batch.pendingOutput.add(key, entry.getLongValue());
            if (wasPresent != (batch.pendingOutput.get(key) > 0)) {
                pendingOutputStackCount += wasPresent ? -1 : 1;
            }
        }
    }

    private void removeBatchOutput(PendingBatch batch, AEKey key, long amount) {
        boolean wasPresent = batch.pendingOutput.get(key) > 0;
        batch.pendingOutput.remove(key, amount);
        if (wasPresent && batch.pendingOutput.get(key) <= 0) {
            pendingOutputStackCount--;
        }
    }

    /** Applies AE2 pattern-provider blocking semantics to the controller's owned, pending input ledger. */
    public boolean containsPendingPatternInput(Set<AEKey> patternInputs) {
        if (patternInputs == null || patternInputs.isEmpty()) {
            return false;
        }
        for (PendingBatch batch : pendingBatches) {
            for (var entry : batch.inputTotal) {
                AEKey key = entry.getKey();
                if (entry.getLongValue() > 0L && patternInputs.contains(key.dropSecondary())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Validate the entire input/output contract before taking ownership of CPU inputs. */
    public boolean acceptPattern(IPatternDetails pattern, KeyCounter[] holders, boolean commit) {
        return acceptPattern(pattern, holders, 1L, null, commit);
    }

    /** One ordinary dispatch transfers the entire scaled input total. */
    public boolean acceptPatternBatch(
            IPatternDetails pattern,
            KeyCounter[] inputTotal,
            long craftCount,
            @Nullable UUID craftingJobId
    ) {
        return acceptPattern(pattern, inputTotal, craftCount, craftingJobId, true);
    }

    private boolean acceptPattern(
            IPatternDetails pattern,
            @Nullable KeyCounter[] holders,
            long craftCount,
            @Nullable UUID craftingJobId,
            boolean commit
    ) {
        if (!formed || level == null || (commit && !canAcceptPattern())) {
            return false;
        }
        var profile = commit ? getCurrentBatchProfile() : LargeWorkstationOverclock.NORMAL;
        if (!profile.acceptsCraftCount(craftCount) || craftCount > penalizedParallelism(profile)) {
            return false;
        }

        // Match one execution of the encoded pattern. Keep all scaled inputs for cancellation.
        KeyCounter totalInputs = collectInputTotals(pattern, holders);
        if (totalInputs == null || isCounterEmpty(totalInputs)) {
            return false;
        }
        KeyCounter perCraftInputs = holders == null && craftCount == 1
                ? totalInputs
                : divideCounter(totalInputs, craftCount);
        if (perCraftInputs == null) {
            return false;
        }
        KeyCounter outputPerCraft = collectPatternOutputs(pattern);
        if (outputPerCraft == null) {
            return false;
        }

        var match = commit
                ? LargeWorkstationRecipes.findScaled(level, perCraftInputs, outputPerCraft, getInstalledModuleId())
                : null;
        boolean awaitingModule = commit && match == null;
        if (match == null) {
            match = LargeWorkstationRecipes.findScaled(level, perCraftInputs, outputPerCraft);
        }
        if (match == null) {
            return false;
        }

        var outputTotal = LargeWorkstationProcessing.batchOutputs(pattern, holders, outputPerCraft, craftCount);
        if (outputTotal == null || isCounterEmpty(outputTotal)) {
            return false;
        }

        // findScaled checks each scaled cost. A preview must also reject overflowing sums of repeated extras.
        if (!commit) {
            return match.recipe().extraInputs().isEmpty()
                    || LargeWorkstationExtraInputs.missing(match, perCraftInputs, craftCount) != null;
        }

        var batch = new PendingBatch(
                craftCount, 0, profile,
                totalInputs, outputTotal,
                craftingJobId, match.recipe().id(), match.recipe().display(),
                pattern.getPrimaryOutput(), level.getGameTime()
        );
        if (awaitingModule) {
            batch.awaitingRecipeOutputs = outputPerCraft;
        } else if (!configureBatchRecipe(batch, perCraftInputs, match)) {
            return false;
        }

        enqueueBatch(batch, holders);
        return true;
    }

    private void enqueueBatch(PendingBatch batch, @Nullable KeyCounter[] consumedInputs) {
        ECOCraftingJobLifecycle.retainForRecovery(level, batch.craftingJobId);
        pendingBatches.addLast(batch);
        taskPageRevision++;
        if (consumedInputs != null) {
            for (KeyCounter counter : consumedInputs) {
                if (counter != null) {
                    counter.clear();
                }
            }
        }
        if (pendingBatches.peekFirst() == batch) {
            setPauseReason(batch.awaitingRecipeOutputs == null ? PauseReason.NONE : PauseReason.MODULE_MISMATCH);
        }
        cachedTask = null;
        setChanged();
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
    }

    private TickRateModulation tickPendingBatch() {
        PendingBatch batch = pendingBatches.peekFirst();
        if (batch == null) {
            setWorking(false);
            setPauseReason(PauseReason.NONE);
            return TickRateModulation.SLOWER;
        }

        // A queued batch represents work even when its progress completed in one tick or its output
        // is temporarily waiting for a destination. Keep the controller screen on until the batch
        // is actually removed from the queue.
        setWorking(batch.awaitingRecipeOutputs == null);

        boolean terminal = batch.craftingJobId != null
                && ECOCraftingJobLifecycle.isTerminated(level, batch.craftingJobId);
        if (terminal) {
            boolean incomplete = batch.progress < batch.processingTicks;
            boolean cleared = deliverBatchOutputs(batch);
            if (cleared && incomplete && !returnBatchInputs(batch)) {
                setInputReturnBlockedReason();
                cleared = false;
            }
            if (cleared) {
                if (incomplete) {
                    notifyPatternAborted(batch.unlockStack);
                }
                removeFirstBatch(batch);
                setPauseReason(PauseReason.NONE);
            }

            setChanged();
            return cleared ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
        }

        if (!isCounterEmpty(batch.pendingOutput)) {
            boolean delivered = deliverBatchOutputs(batch);
            if (delivered && batch.progress >= batch.processingTicks) {
                removeFirstBatch(batch);
                setPauseReason(PauseReason.NONE);
            }

            setChanged();
            return delivered ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
        }

        if (batch.returningInputs) {
            // A partially refunded batch no longer owns its full input contract; it may only finish refunding.
            if (!returnBatchInputs(batch)) {
                setInputReturnBlockedReason();
                return TickRateModulation.SLOWER;
            }

            if (batch.craftingJobId != null) {
                ECOCraftingJobLifecycle.finish(level, batch.craftingJobId, false);
            }
            notifyPatternAborted(batch.unlockStack);
            removeFirstBatch(batch);
            setPauseReason(PauseReason.NONE);
            setChanged();
            return TickRateModulation.URGENT;
        }

        if (batch.awaitingRecipeOutputs != null) {
            if (!activateWaitingBatch(batch)) {
                if (batch.returningInputs) {
                    setInputReturnBlockedReason();
                } else {
                    setPauseReason(PauseReason.MODULE_MISMATCH);
                }
                return TickRateModulation.SLOWER;
            }
            setWorking(true);
        }

        boolean thermal = isTemperatureEnabled();
        if (!prepareBatchInputs(batch, thermal)) {
            return TickRateModulation.SLOWER;
        }
        refillPendingBatch(batch);
        return processBatchStep(batch, thermal);
    }

    private boolean prepareBatchInputs(PendingBatch batch, boolean thermal) {
        if (isOverheated()) {
            setPauseReason(PauseReason.OVERHEATED);
            return false;
        }

        if (batch.profile.isOverclocked() && !batch.segmented) {
            if (!overclocked) {
                setPauseReason(PauseReason.OVERCLOCK_DISABLED);
                return false;
            }
            if (thermal && !batch.canRunWith(getCurrentBatchProfile())) {
                // Keep one ownership ledger and spend its already-paid work on 256-craft portions.
                batch.segmented = true;
                setChanged();
            }
        }

        boolean restoreBatch = batch.segmented && batch.profile.isOverclocked()
                && batch.canRunWith(getCurrentBatchProfile());
        long work = activeCrafts(batch, batch.segmented && !restoreBatch);
        if (!acquireExtraInputs(batch, batch.inputsForStep(work))) {
            setPauseReason(PauseReason.LIGHTNING_MISSING);
            return false;
        }

        if (restoreBatch) {
            // The restored portion must own its extras before it can run.
            batch.segmented = false;
            setChanged();
        }
        return true;
    }

    private long activeCrafts(PendingBatch batch) {
        return activeCrafts(batch, batch.segmented);
    }

    private long activeCrafts(PendingBatch batch, boolean segmented) {
        if (batch.awaitingRecipeOutputs != null) {
            return 0;
        }
        if (batch.processingTicks != 1) {
            return segmented
                    ? Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, batch.craftCount)
                    : batch.craftCount;
        }
        var profile = segmented ? LargeWorkstationOverclock.NORMAL : batch.profile;
        return Math.min(penalizedParallelism(profile), batch.craftCount - batch.progressRemainder);
    }

    private TickRateModulation processBatchStep(PendingBatch batch, boolean thermal) {
        int remainingProgress = batch.processingTicks - batch.progress;
        int advance = Math.min(batch.legacyTiming ? getParallelism() : 1, Math.max(0, remainingProgress));
        if (advance <= 0) {
            completeBatch(batch);
            boolean delivered = deliverBatchOutputs(batch);
            if (delivered) {
                removeFirstBatch(batch);
                setPauseReason(PauseReason.NONE);
            }
            setChanged();
            return TickRateModulation.URGENT;
        }

        if (thermal && !speedCreditReady()) {
            // Overheat slowdown: skipped ticks advance nothing, so they generate no processing heat either.
            DevWorkstationProbe.speedSkip(this, temperature);
            setPauseReason(PauseReason.NONE);
            return TickRateModulation.URGENT;
        }

        CoolingTickPlan legacyCooling = null;
        if (!thermal && batch.profile.isOverclocked() && !batch.segmented) {
            legacyCooling = prepareLegacyCoolingTick(batch);
            if (legacyCooling == null) {
                return TickRateModulation.SLOWER;
            }
        }

        long completedWork = batch.completedWork();
        long portionCount = activeCrafts(batch);
        long work;
        if (batch.processingTicks == 1) {
            work = portionCount;
        } else if (batch.segmented) {
            long remaining = Math.max(0L, portionCount * batch.processingTicks - completedWork);
            work = Math.min(remaining, (batch.legacyTiming ? (long) getParallelism() : 1L) * portionCount);
        } else {
            work = (long) advance * batch.craftCount - batch.progressRemainder;
        }

        double energyPerCraft = batch.energyPerCraft * penaltyEnergyMultiplier();
        double operatingPower = legacyCoolingOperatingPower();
        double recipePower = energyPerCraft * work / batch.processingTicks;
        double required = recipePower + operatingPower;

        // A scaled pattern may be much larger than the machine's energy buffer.
        boolean partial = batch.segmented || batch.patternMultiplier > 1;
        ProcessingEnergySource estimate = null;
        if (energyPerCraft > 0 && required > 0 && (partial || advance > 1)) {
            estimate = processingEnergySource(required);
            double available = estimate.simulate();
            if (!LargeWorkstationTickPayment.covers(available, required)) {
                estimate = null;
                double availableWork = Math.max(0, available - operatingPower)
                        * batch.processingTicks / energyPerCraft;
                if (partial) {
                    work = Math.min(work, Math.max(0L, (long) Math.floor(availableWork)));
                } else {
                    double affordableSteps = (availableWork + batch.progressRemainder) / batch.craftCount;
                    advance = (int) Math.min(advance, Math.max(0L, (long) Math.floor(affordableSteps)));
                    work = (long) advance * batch.craftCount - batch.progressRemainder;
                }
                if (work <= 0) {
                    setPauseReason(PauseReason.POWER_MISSING);
                    return TickRateModulation.SLOWER;
                }
                recipePower = energyPerCraft * work / batch.processingTicks;
            }
        }

        if (!payForStep(batch, work, recipePower, operatingPower, estimate, legacyCooling)) {
            return TickRateModulation.SLOWER;
        }

        if (thermal) {
            spendSpeedCredit();
        }
        if (operatingPower > 0) {
            legacyCoolingPaidTick = level.getGameTime();
        }
        preheating = false;

        if (thermal && overclocked && work > 0) {
            // Every batch worked this tick adds its crafts; the thermal tick turns the sum into a heat load.
            pendingProcessingCrafts = pendingProcessingCrafts > Long.MAX_VALUE - work
                    ? Long.MAX_VALUE
                    : pendingProcessingCrafts + work;
        }

        if (batch.processingTicks == 1) {
            long paid = completedWork + work;
            long finished = paid - paid % batch.settlementSize;
            advanceBatchPortion(batch, finished, paid);
        } else if (batch.segmented) {
            advanceBatchPortion(batch, portionCount, completedWork + work);
        } else {
            batch.progress += advance;
            batch.progressRemainder = 0;
            if (batch.progress >= batch.processingTicks) {
                completeBatch(batch);
            } else {
                setWorking(true);
            }
        }

        setPauseReason(PauseReason.NONE);
        if (!isCounterEmpty(batch.pendingOutput)
                && deliverBatchOutputs(batch)
                && batch.progress >= batch.processingTicks) {
            removeFirstBatch(batch);
        }
        setChanged();
        return TickRateModulation.URGENT;
    }

    private boolean payForStep(
            PendingBatch batch,
            long work,
            double recipePower,
            double operatingPower,
            @Nullable ProcessingEnergySource estimate,
            @Nullable CoolingTickPlan legacyCooling
    ) {
        LargeWorkstationProcessing.FluxPayment flux;
        try {
            flux = LargeWorkstationProcessing.fluxPayment(
                    batch.fePerCraft, work,
                    batch.processingTicks, batch.feRemainder
            );
        } catch (ArithmeticException overflow) {
            setPauseReason(PauseReason.FE_MISSING);
            return false;
        }

        ProcessingEnergySource paymentSource = estimate;
        long billedFlux;
        try {
            billedFlux = penalizedFlux(flux.amount());
            if (paymentSource == null || billedFlux != 0) {
                paymentSource = processingEnergySource(recipePower + operatingPower, billedFlux);
            }
        } catch (IllegalArgumentException | ArithmeticException invalidConversion) {
            setPauseReason(PauseReason.POWER_MISSING);
            return false;
        }

        if (paymentSource != estimate && !paymentSource.canPay()) {
            setPauseReason(PauseReason.POWER_MISSING);
            return false;
        }

        var payment = paymentSource.pay(legacyCooling);
        if (payment != LargeWorkstationTickPayment.Result.PAID) {
            setPauseReason(paymentFailure(payment));
            return false;
        }

        var profile = getCurrentBatchProfile();
        DevWorkstationProbe.processing(
                this, temperature,
                batch.energyPerCraft * work / batch.processingTicks,
                recipePower,
                operatingPower, smartCoolingCoolantDemand,
                flux.amount(), billedFlux,
                paymentSource.requiredAE,
                paymentSource.networkPaid + paymentSource.localPaid, paymentSource.fluxPaid,
                batch.processingTicks == 1 ? work : activeCrafts(batch),
                penalizedParallelism(profile), profile.maxParallelism(), parallelPenaltyStep,
                isTemperatureEnabled() && overclocked ? work : 0
        );

        batch.feRemainder = flux.remainder();
        return true;
    }

    private void completeBatch(PendingBatch batch) {
        // Only the output ledger remains recoverable after exchanging all owned inputs.
        batch.progress = batch.processingTicks;
        batch.progressRemainder = 0;
        batch.inputTotal.clear();
        addBatchOutputs(batch, batch.outputTotal);
    }

    private static PauseReason paymentFailure(LargeWorkstationTickPayment.Result payment) {
        return payment == LargeWorkstationTickPayment.Result.POWER_MISSING
                ? PauseReason.POWER_MISSING
                : PauseReason.COOLANT_OUTPUT_BLOCKED;
    }

    private ProcessingEnergySource processingEnergySource(double ae) {
        return processingEnergySource(ae, 0);
    }

    private ProcessingEnergySource processingEnergySource(double ae, long fe) {
        return new ProcessingEnergySource(ae, fe);
    }

    /** One payment combines the selected source with its fallback and remembers each debit for rollback. */
    private final class ProcessingEnergySource implements IEnergySource {
        private final IEnergyService network;
        private final MEStorage storage;
        private final boolean preferFe = fePreferred;
        private final BigDecimal requiredFe;
        private final double requiredAE;
        private double networkPaid;
        private double localPaid;
        private long fluxDebited;
        private final double previousCredit = processingFeCredit;
        private double fluxPaid;

        private ProcessingEnergySource(double ae, long fe) {
            if (!Double.isFinite(ae) || ae < 0 || fe < 0) {
                throw new IllegalArgumentException("Invalid energy budget");
            }
            double ratio = PowerUnit.AE.convertTo(PowerUnit.FE, PowerMultiplier.CONFIG.multiply(1));
            if (!Double.isFinite(ratio) || ratio <= 0) {
                throw new IllegalArgumentException("Invalid FE conversion");
            }
            requiredFe = BigDecimal.valueOf(ae).multiply(BigDecimal.valueOf(ratio)).add(BigDecimal.valueOf(fe));
            requiredAE = fe == 0 ? ae : ae + WorkstationEnergy.aeEquivalent(fe).doubleValue();
            IGrid grid = getMainNode().getGrid();
            network = grid == null ? null : grid.getEnergyService();
            storage = grid == null || !WorkstationFluxEnergy.available()
                    ? null
                    : grid.getStorageService().getInventory();
        }

        private double simulate() {
            return extractAEPower(requiredAE, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        }

        private boolean canPay() {
            return LargeWorkstationTickPayment.covers(simulate(), requiredAE);
        }

        private LargeWorkstationTickPayment.Result pay(@Nullable CoolingTickPlan coolant) {
            var result = LargeWorkstationTickPayment.commit(
                    this, requiredAE,
                    () -> coolant == null || consumeCoolingTick(coolant),
                    amount -> refund()
            );
            if (result == LargeWorkstationTickPayment.Result.PAID) {
                recordUsage();
                recordUiEnergy(requiredAE);
            }
            return result;
        }

        @Override
        public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
            if (!Double.isFinite(amount) || amount <= 0) {
                return 0;
            }
            // All workstation callers use CONFIG. Keep the source contract valid for other multipliers as well.
            BigDecimal ratio = BigDecimal.valueOf(PowerUnit.AE.convertTo(PowerUnit.FE, multiplier.multiply(1)));
            BigDecimal requested = multiplier == PowerMultiplier.CONFIG && amount == requiredAE
                    ? requiredFe
                    : BigDecimal.valueOf(amount).multiply(ratio);
            BigDecimal remaining = requested;
            if (!preferFe) {
                remaining = drawAe(network, remaining, ratio, mode, multiplier);
            }
            remaining = drawFlux(remaining, mode);
            remaining = drawAe(ECOLargeIntegratedWorkingStationBlockEntity.this, remaining, ratio, mode, multiplier);
            if (preferFe) {
                remaining = drawAe(network, remaining, ratio, mode, multiplier);
            }
            if (remaining.signum() == 0) {
                return amount;
            }
            return Math.min(amount, requested.subtract(remaining).divide(ratio, MathContext.DECIMAL128).doubleValue());
        }

        private BigDecimal drawAe(
                @Nullable IEnergySource source,
                BigDecimal remaining,
                BigDecimal ratio,
                Actionable mode,
                PowerMultiplier multiplier
        ) {
            if (source == null || remaining.signum() <= 0) {
                return remaining;
            }
            double wanted = remaining.divide(ratio, MathContext.DECIMAL128).doubleValue();
            double paid = source.extractAEPower(wanted, mode, multiplier);
            if (!Double.isFinite(paid) || paid <= 0) {
                return remaining;
            }
            paid = Math.min(wanted, paid);
            if (mode == Actionable.MODULATE) {
                // Keep raw AE here; the configured multiplier is applied exactly once by the source.
                if (source == network) {
                    networkPaid += multiplier.multiply(paid);
                } else {
                    localPaid += multiplier.multiply(paid);
                }
                setChanged();
            }
            return paid >= wanted
                    ? BigDecimal.ZERO
                    : remaining.subtract(BigDecimal.valueOf(paid).multiply(ratio)).max(BigDecimal.ZERO);
        }

        private BigDecimal drawFlux(BigDecimal remaining, Actionable mode) {
            if (remaining.signum() <= 0) {
                return remaining;
            }
            BigDecimal credit = BigDecimal.valueOf(processingFeCredit);
            long whole = remaining.subtract(credit).max(BigDecimal.ZERO).setScale(0, RoundingMode.CEILING)
                    .min(BigDecimal.valueOf(Long.MAX_VALUE)).longValueExact();
            long buffered = Math.min(whole, processingFeBuffer);
            long missing = whole - buffered;
            long offered = 0;
            if (missing > 0 && storage != null) {
                var actionSource = IActionSource.ofMachine(ECOLargeIntegratedWorkingStationBlockEntity.this);
                offered = Math.clamp(WorkstationFluxEnergy.extract(storage, missing, mode, actionSource), 0, missing);
            }
            long debit = buffered + offered;
            BigDecimal paid = remaining.min(credit.add(BigDecimal.valueOf(debit)));
            if (mode == Actionable.MODULATE && paid.signum() > 0) {
                // Unused withdrawals remain owned here after a failed coolant/energy transaction.
                processingFeBuffer += offered;
                processingFeBuffer -= debit;
                fluxDebited += debit;
                processingFeCredit = credit.add(BigDecimal.valueOf(debit)).subtract(paid).doubleValue();
                fluxPaid += paid.doubleValue();
                setChanged();
            }
            return remaining.subtract(paid);
        }

        private void refund() {
            processingFeBuffer += fluxDebited;
            processingFeCredit = previousCredit;
            if (networkPaid > 0) {
                refundRawPower(network, networkPaid);
            }
            if (localPaid > 0) {
                refundRawPower(ECOLargeIntegratedWorkingStationBlockEntity.this, localPaid);
            }
            networkPaid = localPaid = fluxPaid = 0;
            fluxDebited = 0;
            setChanged();
        }

        private void recordUsage() {
            if (level != null) {
                double localFlux = PowerUnit.AE.convertTo(PowerUnit.FE, localPaid);
                uiFluxUsage.record(level.getGameTime(), fluxPaid + localFlux);
            }
        }
    }

    /** Fill from ready, equivalent owned work within the same job without replaying paid progress. */
    private void refillPendingBatch(PendingBatch batch) {
        if (batch.segmented || batch.settlementSize > 1 || pendingBatches.size() < 2) {
            return;
        }

        LargeWorkstationOverclock profile = getCurrentBatchProfile();
        int limit = penalizedParallelism(profile);
        if (batch.recipeId == null
                || profile.coolingTier() < batch.profile.coolingTier()
                || batch.craftCount >= limit
                || batch.progress >= batch.processingTicks) {
            return;
        }

        KeyCounter inputsPerCraft = divideCounter(batch.inputTotal, batch.craftCount);
        KeyCounter outputsPerCraft = divideCounter(batch.outputTotal, batch.craftCount);
        if (inputsPerCraft == null || outputsPerCraft == null) {
            return;
        }

        var iterator = pendingBatches.iterator();
        if (!iterator.hasNext() || iterator.next() != batch) {
            return;
        }

        boolean changed = false;
        boolean consecutive = true;
        while (iterator.hasNext() && batch.craftCount < limit) {
            PendingBatch next = iterator.next();
            if (next.awaitingRecipeOutputs != null || next.returningInputs || next.segmented
                    || next.progress != 0 || next.progressRemainder != 0 || next.feRemainder != 0
                    || !isCounterEmpty(next.pendingOutput)
                    || !Objects.equals(next.craftingJobId, batch.craftingJobId)) {
                break;
            }

            // Only pass fully owned, unstarted tasks. Never borrow a later task's missing inputs
            // ahead of another recipe, or cross a task that may still depend on earlier output.
            if (!consecutive && !isCounterEmpty(next.missingExtras)) {
                break;
            }
            if (!batch.canMerge(next, profile)) {
                if (!isCounterEmpty(next.missingExtras)) {
                    break;
                }
                consecutive = false;
                continue;
            }

            long taken = Math.min(limit - batch.craftCount, next.craftCount);
            KeyCounter ownedInputs;
            KeyCounter ownedOutputs;
            KeyCounter inputPortion;
            KeyCounter outputPortion;
            try {
                KeyCounter expectedInputs = addCountersExact(next.inputTotal, next.missingExtras);
                if (!sameCounter(inputsPerCraft, divideCounter(expectedInputs, next.craftCount))
                        || !sameCounter(outputsPerCraft, divideCounter(next.outputTotal, next.craftCount))) {
                    if (!isCounterEmpty(next.missingExtras)) {
                        break;
                    }
                    consecutive = false;
                    continue;
                }
                // Check before extracting extras or taking ownership of any part of the next batch.
                if (!canPowerRefilledStep(batch, batch.craftCount + taken)) {
                    if (consecutive) {
                        break;
                    }
                    continue;
                }

                inputPortion = scaleCounter(inputsPerCraft, taken);
                outputPortion = scaleCounter(outputsPerCraft, taken);
                ownedInputs = addCountersExact(batch.inputTotal, inputPortion);
                ownedOutputs = addCountersExact(batch.outputTotal, outputPortion);
            } catch (ArithmeticException overflow) {
                break;
            }

            // Only withdraw the extras needed by the portion joining the head.
            // A partial withdrawal stays on its original queued task and is saved/refunded there.
            if (!acquireExtraInputs(next, taken)) {
                break;
            }

            // Matrix substitution can change the physical input contract while acquiring extras.
            // Keep that task separate instead of merging the previously calculated EHV portion.
            var afterAcquisition = isCounterEmpty(next.missingExtras)
                    ? next.inputTotal
                    : addCountersExact(next.inputTotal, next.missingExtras);
            if (!sameCounter(inputsPerCraft, divideCounter(afterAcquisition, next.craftCount))) {
                break;
            }

            long completedWork = batch.completedWork();
            batch.craftCount += taken;
            batch.profile = profile;
            batch.progress = (int) (completedWork / batch.craftCount);
            batch.progressRemainder = completedWork % batch.craftCount;
            batch.inputTotal.clear();
            batch.inputTotal.addAll(ownedInputs);
            batch.outputTotal.clear();
            batch.outputTotal.addAll(ownedOutputs);

            if (taken == next.craftCount) {
                iterator.remove();
            } else {
                next.craftCount -= taken;
                for (var entry : inputPortion) {
                    next.inputTotal.remove(entry.getKey(), entry.getLongValue());
                }
                for (var entry : outputPortion) {
                    next.outputTotal.remove(entry.getKey(), entry.getLongValue());
                }
            }
            changed = true;
        }

        if (changed) {
            cachedTask = null;
            taskPageRevision++;
            setChanged();
        }
    }

    /** Preserve a runnable head when the larger step cannot be paid, including adjacent batches. */
    private boolean canPowerRefilledStep(PendingBatch batch, long count) {
        long paidWork = batch.completedWork();
        int progress = (int) (paidWork / count);
        int advance = Math.min(batch.legacyTiming ? getParallelism() : 1, batch.processingTicks - progress);
        long work = (long) advance * count - paidWork % count;
        double required = batch.energyPerCraft * penaltyEnergyMultiplier() * work / batch.processingTicks
                + legacyCoolingOperatingPower();

        try {
            var flux = LargeWorkstationProcessing.fluxPayment(
                    batch.fePerCraft, work,
                    batch.processingTicks, batch.feRemainder
            );
            return processingEnergySource(required, penalizedFlux(flux.amount())).canPay();
        } catch (ArithmeticException | IllegalArgumentException invalid) {
            return false;
        }
    }

    /** Finish just one portion; remaining inputs, outputs and paid craft steps stay on the same task. */
    private void advanceBatchPortion(PendingBatch batch, long count, long completedWork) {
        long portionWork = count * batch.processingTicks;
        if (count == 0 || completedWork < portionWork) {
            batch.progress = (int) (completedWork / batch.craftCount);
            batch.progressRemainder = completedWork % batch.craftCount;
            return;
        }
        if (count == batch.craftCount) {
            completeBatch(batch);
            return;
        }

        long remainingPaidWork = completedWork - portionWork;
        var allInputs = addCountersExact(batch.inputTotal, batch.missingExtras);
        var inputs = counterPortion(allInputs, count, batch.craftCount);
        KeyCounter outputs = counterPortion(batch.outputTotal, count, batch.craftCount);
        for (var entry : inputs) {
            batch.inputTotal.remove(entry.getKey(), entry.getLongValue());
        }
        for (var entry : outputs) {
            batch.outputTotal.remove(entry.getKey(), entry.getLongValue());
        }
        taskPageRevision++;
        addBatchOutputs(batch, outputs);
        batch.craftCount -= count;
        batch.progress = (int) (remainingPaidWork / batch.craftCount);
        batch.progressRemainder = remainingPaidWork % batch.craftCount;
        cachedTask = null;
    }

    private void refundRawPower(IEnergySource source, double amount) {
        double remaining = source instanceof IEnergyService network
            ? network.injectPower(amount, Actionable.MODULATE)
            : injectAEPower(amount, Actionable.MODULATE);
        if (remaining > 0.0D && source != this) {
            remaining = injectAEPower(remaining, Actionable.MODULATE);
        } else if (remaining > 0.0D) {
            IGrid grid = getMainNode().getGrid();
            if (grid != null) {
                remaining = grid.getEnergyService().injectPower(remaining, Actionable.MODULATE);
            }
        }
        if (remaining > 0.0D) {
            pendingPowerRefund += remaining;
            setChanged();
        }
    }

    private void retryPendingPowerRefund() {
        if (pendingPowerRefund <= 0.0D) {
            return;
        }
        double remaining = injectAEPower(pendingPowerRefund, Actionable.MODULATE);
        if (remaining > 0.0D) {
            IGrid grid = getMainNode().getGrid();
            if (grid != null) {
                remaining = grid.getEnergyService().injectPower(remaining, Actionable.MODULATE);
            }
        }
        if (remaining != pendingPowerRefund) {
            pendingPowerRefund = remaining;
            setChanged();
        }
    }

    private LargeWorkstationThermal.State thermalState() {
        return new LargeWorkstationThermal.State(temperature, overheated, recoveryTicks);
    }

    private void applyThermalState(LargeWorkstationThermal.State next) {
        boolean changed = temperature != next.temperature() || overheated != next.overheated()
            || recoveryTicks != next.recoveryTicks();
        temperature = next.temperature();
        overheated = next.overheated();
        recoveryTicks = next.recoveryTicks();
        parallelPenaltyStep = LargeWorkstationThermal.parallelStep(parallelPenaltyStep, temperature);
        if (overheated) {
            preheating = false;
        }
        if (changed) {
            setChanged();
        }
        if (formed) {
            updateParallelLimit();
        }
    }

    /** Runs independently of AE2's adaptive processing scheduler, including paused and idle machines. */
    public void tickThermal(Level tickLevel, BlockPos pos, BlockState state) {
        if (tickLevel.isClientSide) {
            return;
        }
        long probe = DevWorkstationProbe.start(this);
        tickThermalBody(tickLevel);
        DevWorkstationProbe.tickTime(this, true, probe);
    }

    private void tickThermalBody(Level tickLevel) {
        var difficulty = LargeWorkstationThermal.difficulty();
        boolean ignoreCards = NEConfig.largeWorkstationIgnoreUpgradeCards;
        if (lastDifficulty != difficulty || lastIgnoreUpgradeCards != ignoreCards) {
            lastDifficulty = difficulty;
            lastIgnoreUpgradeCards = ignoreCards;
            if (formed && !pendingBatches.isEmpty()) {
                // A paused batch can be awake but polling slowly. Retry on the next grid tick.
                getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
            }
        }

        double processingLoad = LargeWorkstationThermal.processingLoad(pendingProcessingCrafts);
        pendingProcessingCrafts = 0;
        if (formed && hasSmartCoolingModule() && cluster.getInputHatch() != null) {
            var manual = cluster.getInputHatch().tank;
            if (cluster.getSmartCoolingController().acceptsManualCoolant(manual.getFluid())) {
                transferStoredFluid(manual, getInputTank());
            }
        }
        updateSmartCooling();
        if (!isTemperatureEnabled()) {
            uiThermalUsage.clear();
            // Freeze saved thermal state while disabled; it applies again when temperature mode is enabled.
            if (preheating || recoveryTicks > 0) {
                preheating = false;
                recoveryTicks = 0;
                if (overheated) {
                    temperature = LargeWorkstationThermal.overheatTemperature();
                }
                setChanged();
            }
            coolingProblemId = 0;
            if (formed) {
                updateParallelLimit();
            }
            return;
        }
        if (!formed) {
            settleThermalTick(tickLevel.getGameTime(), 0, 0, 0);
            return;
        }
        if (hasSmartCoolingModule()) {
            tickSmartTemperature(processingLoad);
            return;
        }
        double preheatFraction = 0;
        if (preheating && !overheated && getMainNode().isActive()) {
            LargeWorkstationOverclock selected = LargeWorkstationOverclock.forCoolingTier(preheatTargetTier);
            double target = selected.minimumTemperature();
            if (temperature >= target) {
                preheating = false;
                setChanged();
            } else {
                double heatRate = LargeWorkstationThermal.preheatPerSecond(temperature);
                double deficit = target - temperature;
                double fraction = Math.min(1, deficit * LargeWorkstationThermal.TICKS_PER_SECOND / heatRate);
                double required = LargeWorkstationThermal.PREHEAT_AE_PER_TICK * fraction;
                ProcessingEnergySource source = processingEnergySource(required);
                double paid = source.extractAEPower(required, Actionable.MODULATE, PowerMultiplier.CONFIG);
                source.recordUsage();
                recordUiEnergy(paid);
                preheatFraction = Math.clamp(paid / LargeWorkstationThermal.PREHEAT_AE_PER_TICK, 0, fraction);
            }
        }
        double coolingRate = 0;
        coolingProblemId = 0;
        if (activeCooling && !preheating && temperature > LargeWorkstationThermal.MIN_TEMPERATURE) {
            var coolant = getThermalCoolant();
            if (coolant != null) {
                var plan = prepareCoolingTick(coolant, getCoolantPerTick());
                if (plan != null && consumeCoolingTick(plan)) {
                    coolingRate = coolant.coolingRate();
                }
            }
        }
        settleThermalTick(tickLevel.getGameTime(), processingLoad, preheatFraction, coolingRate);
        if (preheating) {
            LargeWorkstationOverclock selected = LargeWorkstationOverclock.forCoolingTier(preheatTargetTier);
            if (selected != null && temperature >= selected.minimumTemperature()) {
                preheating = false;
                setChanged();
            }
        }
    }

    private void tickSmartTemperature(double processingLoad) {
        var before = thermalState();
        double target = cluster.getSmartCoolingController().getTargetTemperature();
        smartCoolingCoolantDemand = 0;
        coolingProblemId = PauseReason.NONE.ordinal();

        var coolant = getThermalCoolant();
        var plan = coolant == null ? null : tryRegulateTemperature(before, processingLoad, target, coolant);
        boolean regulated = plan != null;
        var result = regulated
                ? plan.result()
                : LargeWorkstationThermal.stepWithCooling(before, processingLoad, 0, 0);
        preheating = result.preheatHeat() > 0;

        DevWorkstationProbe.smartThermal(
                this, before, processingLoad,
                regulated, regulated ? target : Double.NaN,
                regulated ? coolant.coolingRate() : 0,
                regulated ? plan.coolantAmount() : -1,
                result.state()
        );
        uiThermalUsage.record(level.getGameTime(), before, result);
        applyThermalState(result.state());
    }

    @Nullable
    private LargeWorkstationCoolantLookup.Candidate getThermalCoolant() {
        var coolant = getCoolingRecipeForInput();
        if (coolant == null) {
            coolingProblemId = PauseReason.COOLANT_MISSING.ordinal();
            return null;
        }
        if (isOverheated() && !getInputTank().getFluid().is(NETags.Fluids.WORKSTATION_RECOVERY_COOLANTS)) {
            coolingProblemId = PauseReason.OVERHEATED.ordinal();
            return null;
        }
        return coolant;
    }

    @Nullable
    private LargeWorkstationThermal.RegulationPlan tryRegulateTemperature(
            LargeWorkstationThermal.State before,
            double processingLoad,
            double target,
            LargeWorkstationCoolantLookup.Candidate coolant
    ) {
        if (!getMainNode().isActive()) {
            coolingProblemId = PauseReason.POWER_MISSING.ordinal();
            return null;
        }
        var plan = LargeWorkstationThermal.regulate(
                before, processingLoad, target,
                coolant.coolingRate(), SMART_COOLANT_PER_TICK
        );
        smartCoolingCoolantDemand = plan.coolantAmount();
        var paymentPlan = smartCoolingCoolantDemand > 0 ? prepareCoolingTick(coolant, smartCoolingCoolantDemand) : null;
        if (smartCoolingCoolantDemand > 0 && paymentPlan == null) {
            return null;
        }

        double required = getSmartCoolingPower() + smartPreheatPower(before, plan.result());
        var source = processingEnergySource(required);
        if (!source.canPay()) {
            coolingProblemId = PauseReason.POWER_MISSING.ordinal();
            return null;
        }
        var payment = source.pay(paymentPlan);
        if (payment != LargeWorkstationTickPayment.Result.PAID) {
            coolingProblemId = paymentFailure(payment).ordinal();
            return null;
        }
        return plan;
    }

    /** MEDIUM smart preheating pays the manual preheat price. EASY's flat operating power already covers it. */
    private double smartPreheatPower(LargeWorkstationThermal.State before, LargeWorkstationThermal.TickResult result) {
        if (!newtonSmartCooling() || result.preheatHeat() <= 0) {
            return 0;
        }
        double fullTick = LargeWorkstationThermal.preheatPerSecond(before.temperature())
                / LargeWorkstationThermal.TICKS_PER_SECOND;
        return LargeWorkstationThermal.PREHEAT_AE_PER_TICK * Math.min(1, result.preheatHeat() / fullTick);
    }

    private void settleThermalTick(
            long tick,
            double processingLoad,
            double preheatFraction,
            double coolingRate
    ) {
        var before = thermalState();
        var result = LargeWorkstationThermal.stepWithCooling(before, processingLoad, preheatFraction, coolingRate);
        DevWorkstationProbe.manualThermal(
                this, before,
                processingLoad, preheatFraction,
                coolingRate,
                result.state()
        );
        uiThermalUsage.record(tick, before, result);
        applyThermalState(result.state());
    }

    @Nullable
    private CoolingTickPlan prepareLegacyCoolingTick(PendingBatch batch) {
        if (!activeCooling) {
            setPauseReason(PauseReason.COOLING_DISABLED);
            return null;
        }
        var coolant = getCoolingRecipeForInput();
        if (coolant == null) {
            setPauseReason(PauseReason.COOLANT_MISSING);
            return null;
        }
        if (!batch.canRunWith(coolant.profile())) {
            setPauseReason(PauseReason.COOLANT_TIER_LOW);
            return null;
        }
        var plan = prepareCoolingTick(coolant, getCoolantPerTick());
        if (plan == null) {
            setPauseReason(PauseReason.values()[coolingProblemId]);
        }
        return plan;
    }

    @Nullable
    private CoolingTickPlan prepareCoolingTick(LargeWorkstationCoolantLookup.Candidate coolant, int coolantPerTick) {
        if (getInputTank().getFluidAmount() < coolantPerTick) {
            coolingProblemId = PauseReason.COOLANT_INSUFFICIENT.ordinal();
            return null;
        }

        var recipe = coolant.holder().value();
        var output = coolingOutput.plan(
                coolant.holder().id(), recipe.output(),
                recipe.inputAmount(), recipe.outputAmount(), coolantPerTick
        );
        if (output == null) {
            coolingProblemId = PauseReason.COOLANT_OUTPUT_BLOCKED.ordinal();
            return null;
        }
        FluidStack byproduct = output.output();
        if (!byproduct.isEmpty()
            && getOutputTank().fill(byproduct, IFluidHandler.FluidAction.SIMULATE) != byproduct.getAmount()) {
            coolingProblemId = PauseReason.COOLANT_OUTPUT_BLOCKED.ordinal();
            return null;
        }
        coolingProblemId = PauseReason.NONE.ordinal();
        return new CoolingTickPlan(getInputTank().getFluid().copyWithAmount(coolantPerTick), output);
    }

    private boolean consumeCoolingTick(CoolingTickPlan plan) {
        int coolantPerTick = plan.input.getAmount();
        FluidStack drained = getInputTank().drain(coolantPerTick, IFluidHandler.FluidAction.EXECUTE);
        if (drained.getAmount() != coolantPerTick
            || !FluidStack.isSameFluidSameComponents(drained, plan.input)) {
            if (!drained.isEmpty()) {
                getInputTank().fill(drained, IFluidHandler.FluidAction.EXECUTE);
            }
            return false;
        }

        FluidStack byproduct = plan.output.output();
        if (!byproduct.isEmpty()) {
            int filled = getOutputTank().fill(byproduct, IFluidHandler.FluidAction.EXECUTE);
            if (filled != byproduct.getAmount()) {
                if (filled > 0) {
                    getOutputTank().drain(filled, IFluidHandler.FluidAction.EXECUTE);
                }
                getInputTank().fill(drained, IFluidHandler.FluidAction.EXECUTE);
                return false;
            }
        }
        coolingOutput.commit(plan.output);
        DevWorkstationProbe.coolant(this, drained.getFluid(), coolantPerTick);
        return true;
    }

    private void removeFirstBatch(PendingBatch batch) {
        if (pendingBatches.peekFirst() != batch) {
            return;
        }
        pendingBatches.removeFirst();
        taskPageRevision++;
        if (!pendingBatches.isEmpty()) {
            setWorking(true);
        }
        cachedTask = null;
    }

    private boolean deliverBatchOutputs(PendingBatch batch) {
        if (isCounterEmpty(batch.pendingOutput)) {
            return true;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            setOutputBlockedReason(OutputBlockedReason.NETWORK_UNAVAILABLE);
            return false;
        }

        // Like any AE2 machine, return outputs through network storage; AE2's crafting interceptor
        // hands waiting CPUs what they still need.
        MEStorage storage = grid.getStorageService().getInventory();
        for (GenericStack stack : counterEntries(batch.pendingOutput)) {
            long requested = stack.amount();
            long inserted = storage.insert(
                    stack.what(), requested,
                    Actionable.MODULATE, IActionSource.ofMachine(this)
            );
            if (inserted < 0L || inserted > requested) {
                throw new IllegalStateException(
                    "Invalid large workstation output insertion amount: " + inserted + " for " + requested);
            }
            if (inserted > 0L) {
                removeBatchOutput(batch, stack.what(), inserted);
            }
            if (inserted < requested) {
                setOutputBlockedReason(OutputBlockedReason.NETWORK_INSERT);
                return false;
            }
        }
        boolean complete = isCounterEmpty(batch.pendingOutput);
        if (complete && batch.progress >= batch.processingTicks) {
            notifyPatternResult(batch.unlockStack);
        }
        return complete;
    }

    private void notifyPatternResult(@Nullable GenericStack result) {
        if (result == null || cluster == null) {
            return;
        }
        if (cluster.getCommunication() instanceof ECOLargeIntegratedWorkingStationInterfaceBlockEntity communication) {
            communication.getWorkstationProvider().onPatternResult(result);
        }
    }

    private void notifyPatternAborted(@Nullable GenericStack expectedResult) {
        if (expectedResult == null || cluster == null) {
            return;
        }
        if (cluster.getCommunication() instanceof ECOLargeIntegratedWorkingStationInterfaceBlockEntity communication) {
            communication.getWorkstationProvider().onPatternAborted(expectedResult);
        }
    }

    /** Partial extractions remain owned and persisted, so retries and cancellation cannot double-charge. */
    private boolean acquireExtraInputs(PendingBatch batch, long portionCount) {
        if (isCounterEmpty(batch.missingExtras)) {
            return true;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return false;
        }
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource source = IActionSource.ofMachine(this);
        // A partially withdrawn voltage cost must stay divisible when the next portion is exchanged.
        // Finish that withdrawal in its original key before considering a new substitution.
        if (getInstalledModule() == LargeWorkstationModule.LIGHTNING_TECH
                && (batch.patternMultiplier == 1 || divideCounter(batch.missingExtras, batch.craftCount) != null)) {
            LargeWorkstationExtraInputs.prepareLightningSubstitution(
                    batch.missingExtras, batch.inputTotal,
                    storage, source,
                    portionCount, batch.craftCount,
                    this::setChanged
            );
        }
        return LargeWorkstationExtraInputs.acquire(
                batch.missingExtras, batch.inputTotal,
                storage, source,
                portionCount, batch.craftCount,
                this::setChanged
        );
    }

    private boolean recoverCounterToNetwork(KeyCounter counter) {
        if (isCounterEmpty(counter)) {
            return true;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return false;
        }
        return LargeWorkstationExtraInputs.returnOwned(
            counter, grid.getStorageService().getInventory(), IActionSource.ofMachine(this), this::setChanged);
    }

    private boolean returnBatchInputs(PendingBatch batch) {
        if (recoverCounterToNetwork(batch.inputTotal)) {
            return true;
        }
        if (!batch.returningInputs) {
            batch.returningInputs = true;
            taskPageRevision++;
        }
        return false;
    }

    private boolean activateWaitingBatch(PendingBatch batch) {
        if (batch.returningInputs || level == null) {
            return false;
        }
        KeyCounter perCraftInputs = divideCounter(batch.inputTotal, batch.craftCount);
        if (perCraftInputs == null) {
            return false;
        }
        var match = LargeWorkstationRecipes.findScaled(
                level, perCraftInputs, batch.awaitingRecipeOutputs, getInstalledModuleId()
        );
        if (match == null || !configureBatchRecipe(batch, perCraftInputs, match)) {
            return false;
        }

        batch.awaitingRecipeOutputs = null;
        taskPageRevision++;
        setPauseReason(PauseReason.NONE);
        setChanged();
        return true;
    }

    private boolean configureBatchRecipe(
            PendingBatch batch,
            KeyCounter perCraftInputs,
            LargeWorkstationRecipes.PatternMatch match
    ) {
        var adapted = match.recipe();
        if (!adapted.extraInputs().isEmpty()) {
            var missing = LargeWorkstationExtraInputs.missing(match, perCraftInputs, batch.craftCount);
            if (missing == null) {
                return false;
            }
            batch.missingExtras.addAll(missing);
        }

        // The provider transfers whole encoded patterns. From here on the queue counts base recipes,
        // so a scaled order uses the same parallel slots, energy and heat as separate executions.
        int multiplier = Math.toIntExact(match.multiplier());
        if (multiplier > 1) {
            long recipes = Math.multiplyExact(batch.craftCount, multiplier);
            // Mixed tag alternatives and container returns may only be divisible per pattern.
            // Bank paid work until a complete material exchange is possible in that case.
            if (divideCounter(perCraftInputs, multiplier) == null
                    || divideCounter(batch.outputTotal, recipes) == null) {
                batch.settlementSize = divideCounter(batch.outputTotal, batch.craftCount) == null
                        ? recipes
                        : multiplier;
            }
            batch.patternMultiplier = multiplier;
            batch.craftCount = recipes;
        }

        // Lock the chosen price across priority changes.
        batch.recipeId = adapted.id();
        batch.recipe = adapted.display();
        batch.energyPerCraft = adapted.feAlternative() && fePreferred ? 0 : adapted.energy();
        batch.fePerCraft = adapted.feAlternative() && !fePreferred ? 0 : adapted.feEnergy();
        return true;
    }

    @Nullable
    private static IntegratedWorkingStationRecipe.Input createRecipeInput(KeyCounter perCraftInputs) {
        List<ItemStack> items = new ArrayList<>();
        FluidStack fluid = FluidStack.EMPTY;
        for (var entry : perCraftInputs) {
            AEKey key = entry.getKey();
            long amount = entry.getLongValue();
            if (amount <= 0L) {
                return null;
            }
            if (key instanceof AEItemKey itemKey) {
                ItemStack one = itemKey.toStack();
                if (one.isEmpty()) {
                    return null;
                }
                int maxStackSize = Math.max(1, Math.min(64, one.getMaxStackSize()));
                while (amount > 0L) {
                    int count = (int) Math.min(amount, maxStackSize);
                    items.add(itemKey.toStack(count));
                    amount -= count;
                }
            } else if (key instanceof AEFluidKey fluidKey) {
                if (!fluid.isEmpty() || amount > Integer.MAX_VALUE) {
                    return null;
                }
                fluid = fluidKey.toStack((int) amount);
            } else {
                return null;
            }
        }
        return new IntegratedWorkingStationRecipe.Input(items, fluid);
    }

    private void flushOutputs() {
        if (!getMainNode().isActive()) {
            return;
        }
        getMainNode().ifPresent((grid, node) -> {
            MEStorage storage = grid.getStorageService().getInventory();
            GenericStack item = ECOKeyFactory.fromItemStack(outputInv.getStackInSlot(0));
            if (item != null) {
                long inserted = storage.insert(
                        item.what(), item.amount(),
                        Actionable.MODULATE, IActionSource.ofMachine(this)
                );
                if (inserted > 0) {
                    outputInv.extractItem(0, (int) inserted, false);
                }
            }
        });
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        // The open-menu state can arrive before the client world's block update.
        BlockState state = holder != null && holder.blockState != null ? holder.blockState : getBlockState();
        if (!state.getValue(ECOIntegratedWorkingStation.FORMED)) {
            return super.createUI(holder);
        }
        return LargeWorkstationUI.create(new LargeWorkstationUI.Config(
            getFluidCombined(), offset -> getUiStatus(), () -> level.registryAccess(), this::returnTaskInputs,
            this::toggleOverclocked, this::toggleActiveCooling,
            this::togglePreheating, moduleInventory), holder.player, this::isFePreferred, this::togglePowerPriority,
            new UiTaskPage()::get);
    }

    public Button createAutoBuildButton(Player player) {
        return LargeWorkstationUI.settingButton(NETextures.MULTIBLOCK, () -> autoBuild(player),
            () -> Component.translatable("gui.neoecoae.large_integrated_working_station.auto_build"));
    }

    /**
     * Returns inputs still owned by incomplete batches to the ME network.
     * @deprecated Legacy bulk recovery entry retained for addon binaries. It has no general replacement;
     * invoke only on the owning server thread, and preserve partially returned batches for retry.
     */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public void returnStoredInputs() {
        if (level == null || level.isClientSide) {
            return;
        }
        var batches = new ArrayList<>(pendingBatches);
        for (PendingBatch batch : batches) {
            if (batch.progress >= batch.processingTicks) {
                continue;
            }
            if (!deliverBatchOutputs(batch)) {
                setChanged();
                return;
            }
            if (!returnBatchInputs(batch)) {
                setInputReturnBlockedReason();
                setChanged();
                return;
            }
            if (batch.craftingJobId != null) {
                ECOCraftingJobLifecycle.finish(level, batch.craftingJobId, false);
            }
            notifyPatternAborted(batch.unlockStack);
            pendingBatches.remove(batch);
            taskPageRevision++;
        }
        refreshAfterBatchReturn();
        setPauseReason(PauseReason.NONE);
        setChanged();
    }

    private void refreshAfterBatchReturn() {
        if (!formed) {
            return;
        }
        setWorking(!pendingBatches.isEmpty());
        cachedTask = null;
    }

    private void autoBuild(Player player) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
            || player.level() != level || player.distanceToSqr(worldPosition.getCenter()) > 64
            || isRemoved() || formed || !player.mayBuild() || !level.mayInteract(player, worldPosition)) {
            return;
        }
        var plan = MultiBlockPlacementService.preview(level, worldPosition, getBlockState(),
            NEMultiBlocks.LARGE_INTEGRATED_WORKING_STATION, 1, false);
        if (!plan.getConflictPositions().isEmpty()) {
            var message = Component.translatable("gui.neoecoae.multiblock.status.conflicts_detected");
            player.displayClientMessage(message, true);
            return;
        }
        if (!player.isCreative() && !MultiBlockPlacementService.hasRequiredItems(player, plan.getRequiredItems())) {
            var message = Component.translatable("gui.neoecoae.multiblock.status.not_enough_items");
            player.displayClientMessage(message, true);
            return;
        }
        if (!MultiBlockPlacementService.buildInstant(serverLevel, plan, serverPlayer)) {
            return;
        }
        rebuildMultiblock();
        if (formed) {
            BlockUIMenuType.openUI(serverPlayer, worldPosition);
        }
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        ItemStack card = moduleInventory.getStackInSlot(0);
        if (!card.isEmpty()) {
            drops.add(card.copy());
        }
        for (PendingBatch batch : pendingBatches) {
            if (batch.craftingJobId != null) {
                ECOCraftingJobLifecycle.finish(level, batch.craftingJobId, false);
            }
            // A segmented task can own finished products and unprocessed inputs at the same time.
            for (KeyCounter owned : List.of(batch.inputTotal, batch.pendingOutput)) {
                for (GenericStack stack : counterEntries(owned)) {
                    stack.what().addDrops(stack.amount(), drops, level, pos);
                }
            }
        }
        pendingOutputStackCount = 0;
        pendingBatches.clear();
        taskPageRevision++;
    }

    @Override
    public void clearContent() {
        for (PendingBatch batch : pendingBatches) {
            if (batch.craftingJobId != null) {
                ECOCraftingJobLifecycle.finish(level, batch.craftingJobId, false);
            }
        }
        pendingOutputStackCount = 0;
        pendingBatches.clear();
        taskPageRevision++;
        super.clearContent();
        moduleInventory.setStackInSlot(0, ItemStack.EMPTY);
    }

    private enum PauseReason {
        NONE("gui.neoecoae.large_integrated_working_station.pause.none"),
        OVERCLOCK_DISABLED("gui.neoecoae.large_integrated_working_station.pause.overclock_disabled"),
        COOLING_DISABLED("gui.neoecoae.large_integrated_working_station.pause.cooling_disabled"),
        COOLANT_MISSING("gui.neoecoae.large_integrated_working_station.pause.coolant_missing"),
        COOLANT_TIER_LOW("gui.neoecoae.large_integrated_working_station.pause.coolant_tier_low"),
        COOLANT_INSUFFICIENT("gui.neoecoae.large_integrated_working_station.pause.coolant_insufficient"),
        COOLANT_OUTPUT_BLOCKED("gui.neoecoae.large_integrated_working_station.pause.coolant_output_blocked"),
        POWER_MISSING("gui.neoecoae.large_integrated_working_station.pause.power_missing"),
        OUTPUT_BLOCKED("gui.neoecoae.large_integrated_working_station.pause.output_blocked"),
        INPUT_RETURN_BLOCKED("gui.neoecoae.large_integrated_working_station.pause.input_return_blocked"),
        LIGHTNING_MISSING("gui.neoecoae.large_integrated_working_station.pause.lightning_missing"),
        TEMPERATURE_LOW("gui.neoecoae.large_integrated_working_station.pause.temperature_low"),
        OVERHEATED("gui.neoecoae.large_integrated_working_station.pause.overheated"),
        APPLIED_FLUX_MISSING("gui.neoecoae.large_integrated_working_station.pause.applied_flux_missing"),
        FE_MISSING("gui.neoecoae.large_integrated_working_station.pause.fe_missing"),
        MODULE_MISMATCH("gui.neoecoae.large_integrated_working_station.pause.module_mismatch");

        private final String translationKey;

        PauseReason(String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private enum OutputBlockedReason {
        NONE(null),
        UNKNOWN("gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.unknown"),
        NETWORK_UNAVAILABLE(
                "gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.network_unavailable"
        ),
        NETWORK_INSERT("gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.network_insert"),
        INPUT_RETURN("gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.input_return");

        private final String translationKey;

        OutputBlockedReason(String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private record CoolingTickPlan(FluidStack input, LargeWorkstationCoolingOutput.Plan output) {
    }

    private static final class PendingBatch {
        /** Menu actions identify an owned batch, never its changing viewport index. */
        private final UUID interactionId = UUID.randomUUID();
        /** Encoded executions while waiting for a module, remaining base recipes once configured. */
        private long craftCount;
        private int patternMultiplier = 1;
        /** Number of base recipes exchanged together to keep every resource amount integral. */
        private long settlementSize = 1;
        private long energyPerCraft;
        private LargeWorkstationOverclock profile;
        private final KeyCounter inputTotal = new KeyCounter();
        private final KeyCounter outputTotal = new KeyCounter();
        private final KeyCounter pendingOutput = new KeyCounter();
        private final KeyCounter missingExtras = new KeyCounter();
        @Nullable
        private KeyCounter awaitingRecipeOutputs;
        private boolean returningInputs;
        private final long createdTick;
        @Nullable
        private final UUID craftingJobId;
        @Nullable
        private ResourceLocation recipeId;
        @Nullable
        private IntegratedWorkingStationRecipe recipe;
        @Nullable
        private final GenericStack unlockStack;
        // New orders take one tick. Loading restores the original timing of existing orders.
        private int processingTicks = 1;
        private long fePerCraft;
        private long feRemainder;
        private boolean legacyTiming;
        private int progress;
        /** Already-paid craft steps left over when a larger batch cannot express them as whole progress steps. */
        private long progressRemainder;
        private long thermalWorkMultiplier = 1;
        /** Temperature fallback uses 256-craft portions until this batch's overclock conditions recover. */
        private boolean segmented;

        private PendingBatch(
                long craftCount,
                long energyPerCraft,
                LargeWorkstationOverclock profile,
                KeyCounter inputTotal,
                KeyCounter outputTotal,
                @Nullable UUID craftingJobId,
                @Nullable ResourceLocation recipeId,
                @Nullable IntegratedWorkingStationRecipe recipe,
                @Nullable GenericStack unlockStack,
                long createdTick
        ) {
            this.craftCount = craftCount;
            this.energyPerCraft = energyPerCraft;
            this.profile = profile;
            this.inputTotal.addAll(inputTotal);
            this.outputTotal.addAll(outputTotal);
            this.craftingJobId = craftingJobId;
            this.recipeId = recipeId;
            this.recipe = recipe;
            this.unlockStack = unlockStack == null ? null : new GenericStack(unlockStack.what(), unlockStack.amount());
            this.createdTick = createdTick;
        }

        private long completedWork() {
            return progress * craftCount + progressRemainder;
        }

        private long inputsForStep(long work) {
            if (settlementSize == 1) {
                return work;
            }
            return Math.ceilDiv(progressRemainder + work, settlementSize) * settlementSize;
        }

        private boolean canRunWith(LargeWorkstationOverclock available) {
            long needed = Math.min(craftCount, profile.maxParallelism());
            return available.coolingTier() >= profile.coolingTier() && available.acceptsCraftCount(needed);
        }

        private boolean canMerge(PendingBatch next, LargeWorkstationOverclock available) {
            return next.profile.coolingTier() <= available.coolingTier()
                    && next.settlementSize == 1
                    && next.energyPerCraft == energyPerCraft
                    && next.profile.energyMultiplier() == profile.energyMultiplier()
                    && next.thermalWorkMultiplier == thermalWorkMultiplier
                    && next.processingTicks == processingTicks
                    && next.fePerCraft == fePerCraft
                    && next.legacyTiming == legacyTiming
                    && Objects.equals(next.recipeId, recipeId)
                    && Objects.equals(next.unlockStack, unlockStack);
        }

        private CompoundTag save(HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            tag.putLong("craftCount", craftCount);
            if (patternMultiplier > 1) {
                tag.putInt("patternMultiplier", patternMultiplier);
                tag.putLong("settlementSize", settlementSize);
            }
            tag.putLong("energyPerCraft", energyPerCraft);
            tag.putInt("processingTicks", processingTicks);
            tag.putLong("fePerCraft", fePerCraft);
            tag.putLong("feRemainder", feRemainder);
            tag.putBoolean("legacyTiming", legacyTiming);
            tag.putInt("coolingTier", profile.coolingTier());
            tag.putInt("energyMultiplier", profile.energyMultiplier());
            if (profile.isOverclocked()) {
                tag.putInt("maxParallelism", profile.maxParallelism());
            }
            tag.putInt("progress", progress);
            if (progressRemainder > 0) {
                tag.putLong("progressRemainder", progressRemainder);
            }
            if (segmented) {
                tag.putBoolean("segmented", true);
            }
            tag.putLong("thermalWorkMultiplier", thermalWorkMultiplier);
            tag.putLong("createdTick", createdTick);
            if (craftingJobId != null) {
                tag.putUUID("craftingJobId", craftingJobId);
            }
            if (recipeId != null) {
                tag.putString("recipeId", recipeId.toString());
            }
            long saveStackCount = countStackEntries(inputTotal)
                + countStackEntries(outputTotal)
                + countStackEntries(pendingOutput)
                + countStackEntries(missingExtras)
                + (awaitingRecipeOutputs == null ? 0L : countStackEntries(awaitingRecipeOutputs))
                + (unlockStack == null ? 0L : 1L);
            if (saveStackCount > MAX_SAVE_STACKS) {
                if (NEConfig.ecoDispatchWatchdogDebug) {
                    LOGGER.error(
                            "Skipping oversized large workstation batch save at {}: {} stack entries",
                            createdTick, saveStackCount
                    );
                }
                tag.putBoolean("pendingStateTooLarge", true);
                return tag;
            }
            tag.put("inputTotal", writeCounter(registries, inputTotal));
            tag.put("missingExtras", writeCounter(registries, missingExtras));
            tag.put("outputTotal", writeCounter(registries, outputTotal));
            tag.put("pendingOutput", writeCounter(registries, pendingOutput));
            if (awaitingRecipeOutputs != null) {
                tag.put("awaitingRecipeOutputs", writeCounter(registries, awaitingRecipeOutputs));
            }
            if (returningInputs) {
                tag.putBoolean("returningInputs", true);
            }
            if (unlockStack != null) {
                tag.put("unlockStack", GenericStack.writeTag(registries, unlockStack));
            }
            return tag;
        }

        @Nullable
        private static PendingBatch load(CompoundTag tag, HolderLookup.Provider registries, long currentTick) {
            if (tag.getBoolean("pendingStateTooLarge")) {
                if (NEConfig.ecoDispatchWatchdogDebug) {
                    LOGGER.error("Discarding a large workstation batch whose persisted state exceeded the save limit");
                }
                return null;
            }
            long craftCount = tag.getLong("craftCount");
            int patternMultiplier = tag.contains("patternMultiplier") ? tag.getInt("patternMultiplier") : 1;
            long settlementSize = tag.contains("settlementSize") ? tag.getLong("settlementSize") : 1;
            long energyPerCraft = tag.getLong("energyPerCraft");
            int processingTicks = tag.contains("processingTicks")
                    ? tag.getInt("processingTicks")
                    : MAX_PROCESSING_STEPS;
            long fePerCraft = tag.getLong("fePerCraft");
            long feRemainder = tag.getLong("feRemainder");
            boolean legacyTiming = !tag.contains("processingTicks") || tag.getBoolean("legacyTiming");
            int coolingTier = tag.contains("coolingTier", Tag.TAG_INT) ? tag.getInt("coolingTier") : 0;
            int energyMultiplier = tag.contains("energyMultiplier", Tag.TAG_INT) ? tag.getInt("energyMultiplier") : 1;
            int progress = tag.getInt("progress");
            long progressRemainder = tag.getLong("progressRemainder");
            boolean segmented = tag.getBoolean("segmented");
            var profile = LargeWorkstationOverclock.fromPersisted(coolingTier, energyMultiplier);
            int parallelism = tag.getInt("maxParallelism");
            if (profile == null || parallelism < 0) {
                return null;
            }
            // Validate owned work against the original recipe even if the datapack has since changed.
            if (profile.isOverclocked()) {
                profile = profile.withParallelism(parallelism);
            }
            // Grandfather already-owned normal batches accepted under the old 1,024 limit.
            long savedLimit = coolingTier == 0 && patternMultiplier == 1 ? 1_024 : profile.maxParallelism();
            if (processingTicks <= 0 || fePerCraft < 0 || feRemainder < 0 || feRemainder >= processingTicks
                || fePerCraft == 0 && feRemainder != 0 || progress == processingTicks && feRemainder != 0
                || patternMultiplier <= 0 || patternMultiplier > 1 && (processingTicks != 1 || legacyTiming)
                || craftCount <= 0 || craftCount > savedLimit * patternMultiplier || energyPerCraft < 0
                || settlementSize <= 0 || craftCount % settlementSize != 0
                || patternMultiplier > 1 && progressRemainder >= settlementSize
                || progress < 0 || progress > processingTicks
                || progressRemainder < 0 || progressRemainder >= craftCount
                || progress == processingTicks && progressRemainder != 0) {
                return null;
            }
            KeyCounter inputTotal = readCounter(registries, tag, "inputTotal", false);
            KeyCounter outputTotal = readCounter(registries, tag, "outputTotal", true);
            KeyCounter pendingOutput = readCounter(registries, tag, "pendingOutput", false);
            KeyCounter missingExtras = readCounter(registries, tag, "missingExtras", false);
            boolean awaitingModule = tag.contains("awaitingRecipeOutputs");
            KeyCounter awaitingRecipeOutputs = awaitingModule
                ? readCounter(registries, tag, "awaitingRecipeOutputs", true) : null;
            if (inputTotal == null || outputTotal == null || pendingOutput == null || missingExtras == null
                || awaitingModule && (awaitingRecipeOutputs == null || patternMultiplier != 1
                    || progress != 0 || progressRemainder != 0
                    || energyPerCraft != 0 || fePerCraft != 0 || segmented
                    || !pendingOutput.isEmpty() || !missingExtras.isEmpty())
                || !segmented && patternMultiplier == 1 && (progress > 0 || progressRemainder > 0)
                    && !missingExtras.isEmpty()
                || progress < processingTicks && inputTotal.isEmpty()
                || progress >= processingTicks && pendingOutput.isEmpty()) {
                return null;
            }
            UUID craftingJobId = tag.hasUUID("craftingJobId") ? tag.getUUID("craftingJobId") : null;
            ResourceLocation recipeId = tag.contains("recipeId", Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString("recipeId")) : null;
            GenericStack unlockStack = tag.contains("unlockStack", Tag.TAG_COMPOUND)
                ? ECOKeyFactory.readTag(registries, tag.getCompound("unlockStack")) : null;
            long createdTick = tag.contains("createdTick", Tag.TAG_LONG)
                ? tag.getLong("createdTick") : currentTick;
            PendingBatch batch = new PendingBatch(
                    craftCount, energyPerCraft, profile,
                    inputTotal, outputTotal,
                    craftingJobId, recipeId, null, unlockStack, createdTick
            );
            batch.pendingOutput.addAll(pendingOutput);
            batch.patternMultiplier = patternMultiplier;
            batch.settlementSize = settlementSize;
            batch.missingExtras.addAll(missingExtras);
            batch.awaitingRecipeOutputs = awaitingRecipeOutputs;
            batch.returningInputs = tag.getBoolean("returningInputs");
            batch.processingTicks = processingTicks;
            batch.fePerCraft = fePerCraft;
            batch.feRemainder = feRemainder;
            batch.legacyTiming = legacyTiming;
            batch.progress = progress;
            batch.progressRemainder = progressRemainder;
            batch.segmented = segmented;
            batch.thermalWorkMultiplier = tag.contains("thermalWorkMultiplier", Tag.TAG_LONG)
                ? Math.max(1, tag.getLong("thermalWorkMultiplier")) : 1;
            return batch;
        }

        private static long countStackEntries(KeyCounter counter) {
            long count = 0L;
            for (var entry : counter) {
                if (entry.getLongValue() > 0L) {
                    count++;
                }
            }
            return count;
        }

        private static ListTag writeCounter(HolderLookup.Provider registries, KeyCounter counter) {
            return ECOFastPathStacks.writeGenericStacks(registries, ECOFastPathStacks.copyCounter(counter));
        }

        @Nullable
        private static KeyCounter readCounter(
                HolderLookup.Provider registries,
                CompoundTag tag,
                String name,
                boolean requireNonEmpty
        ) {
            ListTag entries = tag.getList(name, Tag.TAG_COMPOUND);
            if (entries.size() > ECOBatchCraftingHelper.MAX_BATCH_STACK_ENTRIES
                || requireNonEmpty && entries.isEmpty()) {
                return null;
            }
            try {
                KeyCounter result = new KeyCounter();
                for (int i = 0; i < entries.size(); i++) {
                    GenericStack stack = ECOKeyFactory.readTag(registries, entries.getCompound(i));
                    if (stack == null || stack.amount() <= 0
                        || stack.amount() > ECOBatchCraftingHelper.MAX_BATCH_STACK_AMOUNT) {
                        return null;
                    }
                    long total = result.get(stack.what());
                    if (total > ECOBatchCraftingHelper.MAX_BATCH_STACK_AMOUNT - stack.amount()) {
                        return null;
                    }
                    result.add(stack.what(), stack.amount());
                }
                return result;
            } catch (RuntimeException failure) {
                return null;
            }
        }
    }
}
