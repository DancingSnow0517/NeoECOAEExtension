package cn.dancingsnow.neoecoae.blocks.entity;

import com.lowdragmc.lowdraglib.syncdata.annotation.RequireRerender;
import cn.dancingsnow.neoecoae.api.workstation.ECOWorkstationModules;
import cn.dancingsnow.neoecoae.all.NETags;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import cn.dancingsnow.neoecoae.platform.JdkCompat;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.Machine;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.State;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;

import appeng.api.config.Actionable;
import cn.dancingsnow.neoecoae.integration.ae2lt.WorkstationLightningInputs;
import cn.dancingsnow.neoecoae.integration.appflux.WorkstationFluxEnergy;
import cn.dancingsnow.neoecoae.recipe.WorkstationEnergy;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnits;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridMultiblock;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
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
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.me.cluster.IAEMultiBlock;
import appeng.util.inv.AppEngInternalInventory;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.all.NERecipeTypes;
import cn.dancingsnow.neoecoae.achievement.ECOAdvancementService;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputRouter;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize.ECOBatchMaterializer;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.gui.theme.NETextures;
import cn.dancingsnow.neoecoae.gui.workstation.LargeWorkstationUI;
import cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationModule;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEIntegratedWorkingStationControllerCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEIntegratedWorkingStationCluster;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockPlacementService;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipes;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.ModularUI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import cn.dancingsnow.neoecoae.platform.sync.NEManagedBlockEntity;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Controller for the fixed 3x2x2 large integrated working station. */
public class ECOLargeIntegratedWorkingStationBlockEntity
    extends ECOIntegratedWorkingStationBlockEntity
    implements NEManagedBlockEntity, IGridTickable, IAEMultiBlock<NEIntegratedWorkingStationCluster> {
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOLargeIntegratedWorkingStationBlockEntity.class);
    private static final int MAX_PROCESSING_STEPS = 200;
    /** Maximum simultaneous encoded pattern executions; does not accelerate recipe time. */
    public static final int PARALLELISM = 256;
    private static final int COOLANT_PER_PROCESSING_TICK = LargeWorkstationThermal.COOLANT_PER_TICK;
    public static final int SMART_COOLING_COOLANT_MULTIPLIER = 3;
    public static final int SMART_COOLING_AE_PER_TICK = 100_000;
    private static final int MAX_PENDING_BATCHES = 512;
    private static final long MAX_PENDING_OUTPUT_STACKS = 100_000L;
    private static final long MAX_SAVE_STACKS = 50_000L;
    private static final int MAX_POWER_STORAGE = 16_000_000;
    private static final int GRID_IDLE_RESERVE_TICKS = 20;

    private final NEIntegratedWorkingStationControllerCalculator calculator;
    private final LargeWorkstationCoolingOutput coolingOutput = new LargeWorkstationCoolingOutput();
    @DescSynced
    @RequireRerender
    private String customModuleId = "";
    private final LargeWorkstationModuleInventory moduleInventory = new LargeWorkstationModuleInventory(this::moduleChanged);
    /** Accepted ordinary-path batches, bounded by MAX_PENDING_BATCHES backpressure. */
    private final Deque<PendingBatch> pendingBatches = new ArrayDeque<>();
    private long pendingOutputStackCount;
    private int communicationUpdateDepth;
    private boolean communicationUpdatePending;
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
    private LargeWorkstationThermalDifficulty lastDifficulty = LargeWorkstationThermal.difficulty();
    private boolean lastIgnoreCards = NEConfig.largeWorkstationIgnoreUpgradeCards;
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
        if (!formed) return EnumSet.allOf(Direction.class);
        return cluster == null ? EnumSet.noneOf(Direction.class) : cluster.getInternalConnections(this);
    }

    @Override
    public AECableType getCableConnectionType(Direction direction) {
        // Client block state is available before the managed formation field is synchronized.
        boolean formedState = getBlockState().hasProperty(cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation.FORMED)
            && getBlockState().getValue(cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation.FORMED);
        return formed || formedState ? AECableType.NONE : super.getCableConnectionType(direction);
    }

    @Override
    public @Nullable IEnergyStorage getEnergyStorage(@Nullable Direction side) {
        return formed ? null : super.getEnergyStorage(side);
    }

    @Override
    public <T>net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,Direction side){
        if(formed&&capability==net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY)return net.minecraftforge.common.util.LazyOptional.empty();
        return super.getCapability(capability,side);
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
                        requestCommunicationProviderUpdate();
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
        if (!canUpdateMultiblock()) return;
        BlockState state = level.getBlockState(worldPosition);
        if (state.getBlock() instanceof ECOIntegratedWorkingStation) {
            BlockState next = state
                .setValue(cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation.WORKING, isWorking())
                .setValue(cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation.FORMED, formed)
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
            PendingBatch batch = pendingBatches.peekFirst();
            setProcessingTime(value && batch != null ? batch.progress : 0);
            cachedTask = null;
            setPowerSides(value ? EnumSet.noneOf(Direction.class) : EnumSet.allOf(Direction.class));
            // Unload still detaches the cluster, but must not query chunks or reconnect grid nodes.
            // Accepted batches and their inputs/outputs remain owned by this controller for reload.
            if (!canUpdateMultiblock()) return;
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
            cn.dancingsnow.neoecoae.platform.ForgeBlockCapabilities.refresh(this);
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
        // Rebuilding an already formed cluster can replace its cooling component.
        updateState(false);
    }

    private void transferStoredFluid(FluidTank source, FluidTank destination) {
        if (source == destination || source.getFluid().isEmpty()) return;
        int inserted = destination.fill(source.getFluid().copy(), IFluidHandler.FluidAction.EXECUTE);
        if (inserted > 0) source.drain(inserted, IFluidHandler.FluidAction.EXECUTE);
    }

    @Override
    public void disconnect(boolean update) {
        if (cluster != null) {
            cluster.destroy();
            cluster = null;
            setFormed(false);
            if (update) updateState(true);
        }
    }

    @Override
    public boolean isValid() {
        return !isRemoved();
    }

    public void updateMultiBlock(BlockPos changedPos) {
        if (!canUpdateMultiblock()) return;
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            calculator.updateMultiblockAfterNeighborUpdate(serverLevel, worldPosition, changedPos);
        }
    }

    public void rebuildMultiblock() {
        if (!canUpdateMultiblock()) return;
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
        if (cluster != null) cluster.breakCluster();
    }

    private java.util.Iterator<IGridNode> getMultiblockNodes() {
        if (cluster == null) return java.util.Collections.emptyIterator();
        List<IGridNode> nodes = new ArrayList<>();
        java.util.Iterator<? extends net.minecraft.world.level.block.entity.BlockEntity> iterator = cluster.getBlockEntities();
        while (iterator.hasNext()) {
            net.minecraft.world.level.block.entity.BlockEntity blockEntity = iterator.next();
            IGridNode node = null;
            if (blockEntity instanceof NEBlockEntity<?, ?> member) node = member.getGridNode();
            else if (blockEntity instanceof ECOLargeIntegratedWorkingStationBlockEntity member) node = member.getMainNode().getNode();
            if (node != null) nodes.add(node);
        }
        return nodes.iterator();
    }

    @Override
    public int getMaxProcessingTime() {
        if (!formed) return super.getMaxProcessingTime();
        var batch = pendingBatches.peekFirst();
        return batch == null ? MAX_PROCESSING_STEPS : batch.processingTicks;
    }

    public int getParallelism() {
        return formed ? PARALLELISM : 1;
    }

    @Override
    protected FluidTank getInputTank() {
        if (hasSmartCoolingModule()) return cluster.getSmartCoolingController().tank;
        return cluster == null || cluster.getInputHatch() == null ? super.getInputTank() : cluster.getInputHatch().tank;
    }

    @Override
    protected FluidTank getOutputTank() {
        return cluster == null || cluster.getOutputHatch() == null ? super.getOutputTank() : cluster.getOutputHatch().tank;
    }

    @Nullable
    private final LargeWorkstationCoolantLookup coolantRecipes = new LargeWorkstationCoolantLookup();

    private CoolingRecipe getCoolingRecipeForInput() {
        return coolantRecipes.find(level, getInputTank().getFluid());
    }

    private LargeWorkstationOverclock getCurrentBatchProfile() {
        if (!overclocked) return LargeWorkstationOverclock.NORMAL;
        return isTemperatureEnabled() ? LargeWorkstationOverclock.forTemperature(overclocked, temperature)
            : getCoolantBatchProfile(getCoolingRecipeForInput());
    }

    private LargeWorkstationOverclock getCoolantBatchProfile(@Nullable CoolingRecipe recipe) {
        if (!overclocked || !activeCooling || recipe == null || recipe.maxOverclock() <= 0) {
            return LargeWorkstationOverclock.NORMAL;
        }
        return LargeWorkstationOverclock.forCoolingTier(recipe.maxOverclock())
                .withParallelism(recipe.workstationParallelism());
    }

    private static double coolingRate(@Nullable CoolingRecipe recipe) {
        if (recipe == null || recipe.maxOverclock() <= 0) {
            return 0;
        }
        return recipe.workstationCoolingRate() > 0
                ? recipe.workstationCoolingRate()
                : LargeWorkstationThermal.coolingPerSecond(recipe.maxOverclock());
    }

    private boolean hasRecoveryFluid() {
        return getInputTank().getFluid().getFluid().is(NETags.Fluids.WORKSTATION_RECOVERY_COOLANTS);
    }

    public boolean isTemperatureEnabled() {
        return LargeWorkstationThermal.temperatureEnabled();
    }

    /** Maximum craft count advertised to AE2 for one newly submitted batch. */
    public int getMaxBatchParallelism() {
        return isTemperatureEnabled() && overheated ? 0 : penalizedParallelism(getCurrentBatchProfile());
    }

    /** MEDIUM overheat penalty on the parallel cap; stepped so AE2 is only woken when a step changes. */
    private int penalizedParallelism(LargeWorkstationOverclock profile) {
        if (!isTemperatureEnabled()) return profile.maxParallelism();
        return Math.max(1, (int) Math.floor(profile.maxParallelism() * LargeWorkstationThermal.parallelMultiplier(parallelPenaltyStep)));
    }

    private double penaltyEnergyMultiplier() {
        return isTemperatureEnabled() ? LargeWorkstationThermal.energyMultiplier(temperature) : 1;
    }

    /** Overheat FE surcharge on top of the exact base ledger, rounded up; the ledger remainder is untouched. */
    private long penalizedFlux(long base) {
        double multiplier = penaltyEnergyMultiplier();
        if (multiplier <= 1 || base == 0) return base;
        double charged = Math.ceil(base * multiplier);
        if (!(charged < Long.MAX_VALUE)) throw new ArithmeticException("FE surcharge overflow");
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
        if (speedCredit + speed >= 1) return true;
        speedCredit += speed;
        return false;
    }

    private void spendSpeedCredit() {
        double speed = penaltySpeed();
        speedCredit = speed >= 1 ? 0 : Math.max(0, speedCredit + speed - 1);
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

    public boolean isOverheated() { return isTemperatureEnabled() && overheated; }

    private boolean hasSmartCoolingModule() {
        return cluster != null && cluster.getSmartCoolingController() != null;
    }

    public int getCoolantPerTick() {
        if (!hasSmartCoolingModule()) return COOLANT_PER_PROCESSING_TICK;
        int minimum = COOLANT_PER_PROCESSING_TICK * SMART_COOLING_COOLANT_MULTIPLIER;
        if (newtonSmartCooling()) return smartCoolingCoolantDemand;
        return isTemperatureEnabled() ? Math.max(minimum, smartCoolingCoolantDemand) : minimum;
    }

    /** MEDIUM smart cooling bills coolant and power by the heat it removes instead of a flat circulation. */
    private boolean newtonSmartCooling() {
        return LargeWorkstationThermal.mediumRules();
    }

    public Component getSmartCoolingStatusText() {
        if (coolingProblemId > 0) return Component.translatable(PauseReason.values()[coolingProblemId].translationKey);
        if (overheated) return Component.translatable(PauseReason.OVERHEATED.translationKey);
        double target = hasSmartCoolingModule() ? cluster.getSmartCoolingController().getTargetTemperatureKelvin()
            : ECOLargeIntegratedWorkingStationInputHatchBlockEntity.DEFAULT_TARGET_TEMPERATURE;
        return Component.translatable(temperature < target ? "gui.neoecoae.smart_cooling.heating"
            : temperature > target ? "gui.neoecoae.smart_cooling.cooling" : "gui.neoecoae.smart_cooling.holding");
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
        if (!newtonSmartCooling()) return SMART_COOLING_AE_PER_TICK;
        // Pump power grows with the square of the circulation relative to the standard smart flow.
        double flow = (double) smartCoolingCoolantDemand / (COOLANT_PER_PROCESSING_TICK * SMART_COOLING_COOLANT_MULTIPLIER);
        return SMART_COOLING_AE_PER_TICK * flow * flow;
    }

    private void updateSmartCooling() {
        if (!formed || !hasSmartCoolingModule()) return;
        if (!activeCooling) {
            activeCooling = true;
            settingsChanged();
        }
    }

    public void toggleOverclocked() {
        overclocked = !overclocked;
        if (!overclocked) preheating = false;
        settingsChanged();
    }

    public void toggleActiveCooling() {
        if (hasSmartCoolingModule()) return;
        activeCooling = !activeCooling;
        if (activeCooling) preheating = false;
        settingsChanged();
    }

    public void togglePreheating() {
        if (hasSmartCoolingModule()) return;
        if (!isTemperatureEnabled() || overheated) return;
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
    @Deprecated
    public double getTemperature() { return LargeWorkstationThermal.toPercent(temperature); }

    /** @deprecated Legacy display formatter retained for addon binaries; read {@link #getCoolingTierText()} instead. */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public Component getSelectedTierText() {
        if (!isTemperatureEnabled()) return coolantModeText();
        int tier = LargeWorkstationOverclock.forTemperature(true, temperature).coolingTier();
        int displayBand = tier == 2 ? 4 : tier;
        return Component.translatable("gui.neoecoae.large_integrated_working_station.selected_tier", displayBand);
    }

    public Component getPreheatText() {
        if (!isTemperatureEnabled()) return coolantModeText();
        return Component.translatable(preheating
            ? "gui.neoecoae.large_integrated_working_station.preheat.on"
            : "gui.neoecoae.large_integrated_working_station.preheat.off");
    }

    /** @deprecated Legacy display formatter; use {@link #getTemperatureKelvin()} and thermal status for new panels. */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public Component getTemperatureText() {
        if (!isTemperatureEnabled()) return coolantModeText();
        String heat = DisplayNumbers.decimal(getTemperature(), 2);
        return overheated ? Component.translatable("gui.neoecoae.large_integrated_working_station.recovery",
            heat, DisplayNumbers.decimal(recoveryTicks / 20.0, 1))
            : Component.translatable("gui.neoecoae.large_integrated_working_station.temperature", heat);
    }

    private void settingsChanged() {
        setChanged();
        markForUpdate();
        requestCommunicationProviderUpdate();
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
    }

    public LargeWorkstationModule getInstalledModule() {
        return moduleInventory == null ? LargeWorkstationModule.REGULAR
            : LargeWorkstationModule.fromUpgradeCard(moduleInventory.getStackInSlot(0));
    }

    @org.jetbrains.annotations.Nullable
    public ECOWorkstationModules.Module getInstalledModuleDescription() {
        if (level != null && level.isClientSide && !customModuleId.isEmpty()) {
            return ECOWorkstationModules.find(ResourceLocation.tryParse(customModuleId));
        }
        return moduleInventory == null ? null
            : ECOWorkstationModules.customFromCard(moduleInventory.getStackInSlot(0));
    }

    public net.minecraft.resources.ResourceLocation getModuleAppearanceId() {
        var custom = getInstalledModuleDescription();
        return custom != null ? custom.id()
            : cn.dancingsnow.neoecoae.NeoECOAE.id(getInstalledModule().getSerializedName());
    }

    public IItemHandlerModifiable getModuleInventory() { return moduleInventory; }

    private void moduleChanged() {
        if (level == null || level.isClientSide) {
            return;
        }
        syncModuleId();
        refreshModuleAppearance();
        settingsChanged();
    }

    private void syncModuleId() {
        var custom = ECOWorkstationModules.customFromCard(moduleInventory.getStackInSlot(0));
        customModuleId = custom == null ? "" : custom.id().toString();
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
        Component fluid = coolingTierForRecipe(getCoolingRecipeForInput()) == 0
                ? Component.translatable("gui.neoecoae.large_integrated_working_station.tier.none")
                : getInputTank().getFluid().getDisplayName();
        return Component.translatable("gui.neoecoae.large_integrated_working_station.coolant_tier", fluid);
    }

    public Component getBatchSettingsText() {
        PendingBatch batch = pendingBatches.peekFirst();
        LargeWorkstationOverclock profile = batch != null && batch.segmented
            ? LargeWorkstationOverclock.NORMAL : batch != null
            ? LargeWorkstationOverclock.fromPersisted(batch.coolingTier, batch.energyMultiplier).withParallelism(batch.maxParallelism)
            : getCurrentBatchProfile();
        if (profile == null) profile = LargeWorkstationOverclock.NORMAL;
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
        if (thermal && overheated) return Component.translatable(PauseReason.OVERHEATED.translationKey);
        if (thermal && preheating) return getPreheatText();
        if (batch != null && !batch.segmented && batch.progress < batch.processingTicks && batch.coolingTier > 0) {
            if (!overclocked) return Component.translatable(PauseReason.OVERCLOCK_DISABLED.translationKey);
            LargeWorkstationOverclock locked = LargeWorkstationOverclock.forCoolingTier(batch.coolingTier);
            if (thermal && locked != null && !locked.isTemperatureReady(temperature)) {
                return Component.translatable(PauseReason.TEMPERATURE_LOW.translationKey);
            }
        }
        PauseReason[] reasons = PauseReason.values();
        int status = thermal && activeCooling && coolingProblemId > 0 ? coolingProblemId : pauseReasonId;
        if (!thermal && (status == PauseReason.TEMPERATURE_LOW.ordinal() || status == PauseReason.OVERHEATED.ordinal())) {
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
            reason = Component.translatable("gui.neoecoae.processing.unformed");
        } else if (matches && (batch.returningInputs || batch.awaitingRecipeOutputs != null)) {
            state = State.WAITING;
            reason = getPauseReasonText();
        } else if (isTemperatureEnabled() && overheated) {
            // Admission is blocked even if this output has never entered the queue.
            state = State.WAITING;
            reason = getPauseReasonText();
        } else if (matches) {
            if (!getMainNode().isActive()) {
                state = State.WAITING;
                reason = Component.translatable("gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.network_unavailable");
            } else {
                int pause = pauseReasonId;
                if (!isTemperatureEnabled() && (pause == PauseReason.OVERHEATED.ordinal()
                    || pause == PauseReason.TEMPERATURE_LOW.ordinal())) pause = PauseReason.NONE.ordinal();
                boolean blocked = pause != PauseReason.NONE.ordinal() || isTemperatureEnabled() && overheated;
                state = blocked ? State.WAITING : State.RUNNING;
                if (blocked) reason = getPauseReasonText();
            }
        }
        long parallel = matches && batch.awaitingRecipeOutputs == null ? batch.segmented
            ? Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, batch.craftCount) : batch.craftCount : 0;
        int duration = matches ? batch.processingTicks : 0;
        // Fallback batches pay work for one 256-craft portion at a time, retaining fractional work.
        int progress = matches ? batch.segmented
            ? (int) Math.min(duration, ((long) batch.progress * batch.craftCount + batch.progressRemainder) / parallel)
            : batch.progress : 0;
        return new Machine(
            getBlockState().getBlock().getName(),
            (level == null ? "unknown" : level.dimension().location().toString()) + " [" + getBlockPos().toShortString() + "]",
            matches && batch.recipeId != null ? batch.recipeId.toString() : "", progress, duration, parallel, state, reason);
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
        boolean changed = false;
        if (pauseReasonId != reason.ordinal()) {
            pauseReasonId = reason.ordinal();
            changed = true;
        }
        if (outputBlockedReasonId != detail.ordinal()) {
            outputBlockedReasonId = detail.ordinal();
            changed = true;
        }
        if (changed) {
            markForUpdate();
        }
    }

    private void setOutputBlockedReason(OutputBlockedReason detail) {
        setPauseReason(PauseReason.OUTPUT_BLOCKED, detail);
    }

    private void setInputReturnBlockedReason() {
        setPauseReason(PauseReason.INPUT_RETURN_BLOCKED, OutputBlockedReason.INPUT_RETURN);
    }

    public IFluidHandler getFluidCombined() {
        return new IFluidHandler() {
            public int getTanks() { return 2; }
            public FluidStack getFluidInTank(int tank) { return tank == 0 ? getInputTank().getFluid() : getOutputTank().getFluid(); }
            public int getTankCapacity(int tank) { return tank == 0 ? getInputTank().getCapacity() : getOutputTank().getCapacity(); }
            public boolean isFluidValid(int tank, FluidStack stack) { return tank == 0 ? getInputTank().isFluidValid(stack) : getOutputTank().isFluidValid(stack); }
            public int fill(FluidStack stack, FluidAction action) { return getInputTank().fill(stack, action); }
            public FluidStack drain(FluidStack stack, FluidAction action) { return getOutputTank().drain(stack, action); }
            public FluidStack drain(int amount, FluidAction action) { return getOutputTank().drain(amount, action); }
        };
    }

    public void onChangeTankFromHatch() {
        super.onChangeTank();
        cachedTask = null;
        setChanged();
        markForUpdate();
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
        requestCommunicationProviderUpdate();
    }

    @Override
    public void onChangeInventory(appeng.api.inventories.InternalInventory inventory, int slot) {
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
        if (level == null || level.isClientSide || !formed
            || !(getBlockState().getBlock() instanceof ECOIntegratedWorkingStation)) return;
        LargeWorkstationModule module = getInstalledModule();
        BlockState current = getBlockState();
        if (current.hasProperty(ECOIntegratedWorkingStation.MODULE)
            && current.getValue(ECOIntegratedWorkingStation.MODULE) != module) {
            level.setBlock(worldPosition, current.setValue(ECOIntegratedWorkingStation.MODULE, module), Block.UPDATE_CLIENTS);
        }
    }

    /** Returns one queued row's owned inputs after validating the menu's stable row identity. */
    private void returnTaskInputs(UUID interactionId) {
        if (level == null || level.isClientSide || interactionId == null) return;
        PendingBatch selected = null;
        for (PendingBatch batch : pendingBatches) {
            if (batch.interactionId.equals(interactionId)) {
                selected = batch;
                break;
            }
        }
        if (selected == null || selected.progress >= selected.processingTicks) return;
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
        pendingOutputStackCount -= PendingBatch.countStackEntries(selected.pendingOutput);
        pendingBatches.remove(selected);
        PendingBatch first = pendingBatches.peekFirst();
        setProcessingTime(first == null ? 0 : first.progress);
        setWorking(first != null);
        cachedTask = null;
        setPauseReason(PauseReason.NONE);
        refreshModuleAppearance();
        setChanged();
        requestCommunicationProviderUpdate();
    }

    /** Read-only status snapshot shared by the panel and Jade; excludes the task list. */
    public CompoundTag getUiStatus() {
        CompoundTag snapshot = new CompoundTag();
        snapshot.putBoolean("overclocked", overclocked);
        snapshot.putBoolean("activeCooling", activeCooling);
        snapshot.putBoolean("smartCooling", hasSmartCoolingModule());
        snapshot.putBoolean("fePreferred", fePreferred);
        if (hasSmartCoolingModule()) snapshot.putDouble("coolingTarget", cluster.getSmartCoolingController().getTargetTemperatureKelvin());
        boolean thermal = isTemperatureEnabled();
        snapshot.putBoolean("temperatureEnabled", thermal);
        snapshot.putBoolean("preheating", thermal && preheating);
        snapshot.putBoolean("overheated", thermal && overheated);
        snapshot.putInt("recoveryTicks", thermal ? recoveryTicks : 0);
        snapshot.putBoolean("ignoreUpgradeCards", NEConfig.largeWorkstationIgnoreUpgradeCards);
        CoolingRecipe coolantRecipe = getCoolingRecipeForInput();
        LargeWorkstationOverclock tierProfile = thermal ? LargeWorkstationOverclock.forTemperature(true, temperature)
            : getCoolantBatchProfile(coolantRecipe);
        snapshot.putInt("currentTier", tierProfile.coolingTier());
        snapshot.putInt("coolantTier", coolingTierForRecipe(coolantRecipe));
        snapshot.putInt("coolantPerTick", getCoolantPerTick());
        snapshot.putDouble("coolantRate", LargeWorkstationThermal.scaledCoolingRate(coolingRate(coolantRecipe), temperature));
        snapshot.putDouble("pumpPower", getSmartCoolingPower());
        if (coolingTierForRecipe(coolantRecipe) > 0) {
            var fluid = getInputTank().getFluid().copy();
            fluid.setAmount(1);
            snapshot.put("coolantFluid", fluid.writeToNBT(new CompoundTag()));
        }
        snapshot.putInt("coolantMaxOverclock", coolantRecipe == null ? 0 : coolantRecipe.maxOverclock());
        snapshot.putDouble("temperature", thermal ? temperature : LargeWorkstationThermal.MIN_TEMPERATURE);
        snapshot.putDouble("energyMultiplier", penaltyEnergyMultiplier());
        snapshot.putDouble("speedMultiplier", penaltySpeed());
        snapshot.putDouble("parallelMultiplier", thermal ? LargeWorkstationThermal.parallelMultiplier(parallelPenaltyStep) : 1);
        var thermalRates = thermal
            ? uiThermalUsage.rates(level == null ? 0 : level.getGameTime()) : LargeWorkstationThermalUsage.Rates.ZERO;
        snapshot.putDouble("processingHeatPerSecond", thermalRates.processing());
        snapshot.putDouble("preheatPerSecond", thermalRates.preheat());
        snapshot.putDouble("coolingPerSecond", thermalRates.cooling());
        snapshot.putDouble("naturalCoolingPerSecond", thermalRates.naturalCooling());
        snapshot.putDouble("temperatureChangePerSecond", thermalRates.net());
        snapshot.putDouble("energyUsage", uiEnergyUsage.average(level == null ? 0 : level.getGameTime()));
        snapshot.putDouble("energyPeak", uiEnergyUsage.peak(level == null ? 0 : level.getGameTime()));
        snapshot.putDouble("feUsage", uiFluxUsage.average(level == null ? 0 : level.getGameTime()));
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
        snapshot.putLong("parallelUsed", head == null || head.returningInputs || head.awaitingRecipeOutputs != null ? 0 : head.segmented
            ? Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, head.craftCount) : head.craftCount);
        snapshot.putLong("parallelCapacity", thermal ? getMaxBatchParallelism() : tierProfile.maxParallelism());
        LargeWorkstationModule module = LargeWorkstationModule.REGULAR;
        if (head != null && head.recipeId != null && level != null) {
            var adapted = LargeWorkstationRecipes.getById(level, head.recipeId);
            if (adapted != null) {
                module = LargeWorkstationModule.fromSourceType(adapted.sourceType());
                var recipeModule = ECOWorkstationModules.customForSource(adapted.sourceType());
                if (recipeModule != null) {
                    snapshot.putString("customRecipeModule", recipeModule.id().toString());
                }
            }
        }
        snapshot.putString("recipeModule", module.getSerializedName());
        snapshot.putString("module", getInstalledModule().getSerializedName());
        var custom = getInstalledModuleDescription();
        if (custom != null) {
            snapshot.putString("customModule", custom.id().toString());
        }
        snapshot.putBoolean("moduleInstalled", !moduleInventory.getStackInSlot(0).isEmpty());
        snapshot.putString("pause", pauseTranslationKey());
        snapshot.putString("coolingProblem", PauseReason.values()[JdkCompat.clamp(coolingProblemId, 0, PauseReason.values().length - 1)].translationKey);
        return snapshot;
    }

    private CompoundTag getUiSnapshot(int requestedOffset) {
        CompoundTag snapshot = getUiStatus();
        int total = pendingBatches.size();
        int offset = JdkCompat.clamp(requestedOffset, 0, Math.max(0, total - LargeWorkstationUI.PAGE_SIZE));
        snapshot.putInt("offset", offset);
        snapshot.putInt("totalTasks", total);
        int taskOffset = Math.max(0, offset - LargeWorkstationUI.SNAPSHOT_PADDING);
        snapshot.putInt("taskOffset", taskOffset);
        PendingBatch head = pendingBatches.peekFirst();
        ListTag entries = new ListTag();
        int index = 0;
        for (PendingBatch batch : pendingBatches) {
            if (index++ < taskOffset) continue;
            if (entries.size() >= LargeWorkstationUI.SNAPSHOT_SIZE) break;
            CompoundTag entry = new CompoundTag();
            entry.putUUID("id", batch.interactionId);
            if (batch.recipeId != null) entry.putString("recipeId", batch.recipeId.toString());
            entry.putInt("progress", (int) ((long) batch.progress * 200 / batch.processingTicks));
            entry.putInt("elapsedTicks", batch.progress);
            entry.putInt("processingTicks", batch.processingTicks);
            entry.putBoolean("returnable", batch.progress < batch.processingTicks);
            entry.putBoolean("current", batch == head);
            String status = batch != head ? "gui.neoecoae.workstation.task_queued"
                : batch.progress >= batch.processingTicks ? "gui.neoecoae.workstation.task_output"
                : pauseTranslationKey();
            if (batch != head && (batch.returningInputs || batch.awaitingRecipeOutputs != null)) {
                status = (batch.returningInputs ? PauseReason.INPUT_RETURN_BLOCKED : PauseReason.MODULE_MISMATCH).translationKey;
            }
            entry.putString("status", status);
            if (batch == head && (pauseReasonId == PauseReason.OUTPUT_BLOCKED.ordinal()
                || pauseReasonId == PauseReason.INPUT_RETURN_BLOCKED.ordinal())) {
                entry.putString("detail", OutputBlockedReason.values()[JdkCompat.clamp(outputBlockedReasonId,
                    0, OutputBlockedReason.values().length - 1)].translationKey);
            }
            var source = batch.recipeId == null || level == null ? null : LargeWorkstationRecipes.getById(level, batch.recipeId);
            entry.putString("module", (source == null ? LargeWorkstationModule.REGULAR
                : LargeWorkstationModule.fromSourceType(source.sourceType())).getSerializedName());
            var custom = source == null ? null : ECOWorkstationModules.customForSource(source.sourceType());
            if (custom != null) {
                entry.putString("customModule", custom.id().toString());
            }
            GenericStack output = firstPositive(batch.outputTotal);
            if (output != null) {
                entry.putLong("amount", output.amount());
                if (output.what() instanceof AEItemKey item && level != null) {
                    // The icon is one stack; the batch's exact long count is synchronized separately.
                    entry.put("item", item.toStack(1).save(new CompoundTag()));
                } else if (output.what() instanceof AEFluidKey fluid && level != null) {
                    entry.put("fluid", fluid.toStack(1).writeToNBT(new CompoundTag()));
                }
            }
            entries.add(entry);
        }
        snapshot.put("tasks", entries);
        return snapshot;
    }

    @Nullable
    private static GenericStack firstPositive(KeyCounter counter) {
        for (var entry : counter) if (entry.getLongValue() > 0) {
            return new GenericStack(entry.getKey(), entry.getLongValue());
        }
        return null;
    }

    private String pauseTranslationKey() {
        return getPauseReasonText().getContents() instanceof TranslatableContents text
            ? text.getKey() : PauseReason.NONE.translationKey;
    }

    private static int coolingTierForRecipe(@Nullable CoolingRecipe recipe) {
        var profile = recipe == null ? null : LargeWorkstationOverclock.forCoolantCapability(recipe.maxOverclock());
        return profile == null ? 0 : profile.coolingTier();
    }

    @Nullable
    public IntegratedWorkingStationRecipe getTask() {
        if (!formed) return super.getTask();
        PendingBatch batch = pendingBatches.peekFirst();
        return batch == null ? null : resolveRecipe(batch);
    }

    @Nullable
    private IntegratedWorkingStationRecipe resolveRecipe(PendingBatch batch) {
        if (batch.recipe != null || level == null) return batch.recipe;

        if (batch.recipeId != null) {
            var adapted = LargeWorkstationRecipes.getById(level, batch.recipeId);
            if (adapted != null) {
                batch.recipe = adapted.display();
                return batch.recipe;
            }
            var holder = level.getRecipeManager().byKey(batch.recipeId).orElse(null);
            if (holder != null && holder instanceof IntegratedWorkingStationRecipe recipe) {
                batch.recipe = recipe;
                return recipe;
            }
        }

        // Saves written before recipeId was persisted still contain the exact owned input ledger.
        // Rebuild one craft's inputs from it so already-running jobs become visible again after updating.
        IntegratedWorkingStationRecipe holder = null;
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
            for (IntegratedWorkingStationRecipe candidate
                : level.getRecipeManager().getAllRecipesFor(NERecipeTypes.INTEGRATED_WORKING_STATION.get())) {
                if (candidate.energy() == batch.energyPerCraft
                    && recipeOutputMatches(candidate, batch.unlockStack)) {
                    holder = candidate;
                    break;
                }
            }
        }
        if (holder == null) return null;
        batch.recipeId = holder.getId();
        batch.recipe = holder;
        if (!level.isClientSide) setChanged();
        return batch.recipe;
    }

    private static boolean recipeOutputMatches(IntegratedWorkingStationRecipe recipe, GenericStack expected) {
        GenericStack output = recipe.hasItemOutput()
            ? ECOKeyFactory.fromItemStack(recipe.itemOutput())
            : recipe.hasFluidOutput() ? ECOKeyFactory.fromFluidStack(recipe.fluidOutput()) : null;
        return output != null && output.what().equals(expected.what()) && output.amount() == expected.amount();
    }

    @Override
    public void saveAdditional(CompoundTag data) {
        super.saveAdditional(data);
        data.putLong("processingFeBuffer", processingFeBuffer);
        data.putDouble("processingFeCredit", processingFeCredit);
        data.putBoolean("fePreferred", fePreferred);
        data.put("workstationModule", moduleInventory.serializeNBT());
        CompoundTag thermal = new CompoundTag();
        LargeWorkstationThermal.save(thermalState(), thermal);
        data.put("largeWorkstationThermal", thermal);
        if (pendingPowerRefund > 0.0D) data.putDouble("pendingPowerRefund", pendingPowerRefund);
        coolingOutput.save(data);
        ListTag batches = new ListTag();
        for (PendingBatch batch : pendingBatches) {
            batches.add(batch.save());
        }
        data.put("pendingBatches", batches);
    }

    @Override
    public void loadTag(CompoundTag data) {
        super.loadTag(data);
        processingFeBuffer = Math.max(0, data.getLong("processingFeBuffer"));
        double restoredCredit = data.getDouble("processingFeCredit");
        processingFeCredit = Double.isFinite(restoredCredit) ? cn.dancingsnow.neoecoae.platform.JdkCompat.clamp(restoredCredit, 0, Math.nextDown(1.0)) : 0;
        fePreferred = data.getBoolean("fePreferred");
        uiThermalUsage = new LargeWorkstationThermalUsage();
        moduleInventory.deserializeNBT(data.getCompound("workstationModule"));
        syncModuleId();
        var thermal = LargeWorkstationThermal.load(data.getCompound("largeWorkstationThermal"));
        temperature = thermal.temperature();
        overheated = thermal.overheated();
        recoveryTicks = thermal.recoveryTicks();
        pendingProcessingCrafts = 0;
        preheatTargetTier = LargeWorkstationOverclock.nextPreheatTier(temperature);
        if (overheated) preheating = false;
        double restoredRefund = data.getDouble("pendingPowerRefund");
        pendingPowerRefund = Double.isFinite(restoredRefund) && restoredRefund > 0.0D ? restoredRefund : 0.0D;
        coolingOutput.load(data);
        pendingOutputStackCount = 0;
        pendingBatches.clear();
        ListTag batches = data.getList("pendingBatches", Tag.TAG_COMPOUND);
        setPauseReason(PauseReason.NONE);
        long currentTick = level == null ? 0L : level.getGameTime();
        for (int index = 0; index < batches.size(); index++) {
            PendingBatch batch = PendingBatch.load(batches.getCompound(index), currentTick);
            if (batch != null) {
                pendingBatches.addLast(batch);
                pendingOutputStackCount += PendingBatch.countStackEntries(batch.pendingOutput);
            }
        }
        PendingBatch first = pendingBatches.peekFirst();
        setProcessingTime(first == null ? 0 : first.progress);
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
                task.hasItemOutput() ? task.itemOutput().getHoverName() : task.fluidOutput().getDisplayName());
    }

    /** @deprecated Legacy single-task formatter; read {@link #getTask()} for the corresponding recipe data. */
    @Deprecated(since = "21.2.15", forRemoval = false)
    public Component getRecipeText() {
        IntegratedWorkingStationRecipe task = getTask();
        if (task == null) return Component.translatable("gui.neoecoae.large_integrated_working_station.recipe_empty");
        long itemCount = task.inputItems().stream().mapToLong(it -> it.count()).sum();
        int fluidAmount = task.inputFluid().ingredient().isEmpty() ? 0 : task.inputFluid().amount();
        return Component.translatable("gui.neoecoae.large_integrated_working_station.recipe",
            itemCount, fluidAmount);
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return formed ? new TickingRequest(1, 20, false, true) : super.getTickingRequest(node);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        retryPendingPowerRefund();
        if (!formed) return super.tickingRequest(node, ticksSinceLastCall);
        communicationUpdateDepth++;
        try {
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
        } finally {
            // A tick can move coolant, finish portions and dequeue batches. Publish one final
            // provider update even when one of those operations exits exceptionally.
            finishCommunicationUpdates();
        }
    }

    private void chargePowerBuffer(IEnergyService energy) {
        double requested = getAEMaxPower() - getAECurrentPower();
        if (requested <= 0.0D) return;

        double idlePower = PowerMultiplier.CONFIG.multiply(energy.getIdlePowerUsage());
        double reserve = Math.max(0.1D, idlePower * GRID_IDLE_RESERVE_TICKS);
        double available = energy.extractAEPower(requested + reserve, Actionable.SIMULATE, PowerMultiplier.ONE);
        double charge = Math.min(requested, available - reserve);
        if (charge <= 0.0D) return;

        double extracted = energy.extractAEPower(charge, Actionable.MODULATE, PowerMultiplier.ONE);
        if (extracted <= 0.0D) return;
        double remainder = injectAEPower(extracted, Actionable.MODULATE);
        if (remainder > 0.0D) refundRawPower(energy, remainder);
        if (extracted > remainder) setChanged();
    }

    public boolean canAcceptPattern() {
        return formed
            && (!isTemperatureEnabled() || !overheated)
            && getMainNode().isActive()
            && pendingBatches.size() < MAX_PENDING_BATCHES
            && pendingOutputStackCount < MAX_PENDING_OUTPUT_STACKS;
    }

    private void addBatchOutputs(PendingBatch batch, KeyCounter outputs) {
        for (var entry : outputs) {
            AEKey key = entry.getKey();
            boolean wasPresent = batch.pendingOutput.get(key) > 0;
            batch.pendingOutput.add(key, entry.getLongValue());
            if (wasPresent != (batch.pendingOutput.get(key) > 0)) pendingOutputStackCount += wasPresent ? -1 : 1;
        }
    }

    private void removeBatchOutput(PendingBatch batch, AEKey key, long amount) {
        boolean wasPresent = batch.pendingOutput.get(key) > 0;
        batch.pendingOutput.remove(key, amount);
        if (wasPresent && batch.pendingOutput.get(key) <= 0) pendingOutputStackCount--;
    }

    /** Applies AE2 pattern-provider blocking semantics to the controller's owned, pending input ledger. */
    public boolean containsPendingPatternInput(Set<AEKey> patternInputs) {
        if (patternInputs == null || patternInputs.isEmpty()) {
            return false;
        }
        for (PendingBatch batch : pendingBatches) {
            for (var entry : batch.inputTotal) {
                AEKey key = entry.getKey();
                if (entry.getLongValue() > 0L && key != null && patternInputs.contains(key.dropSecondary())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Validate the entire input/output contract before taking ownership of CPU inputs. */
    public boolean acceptPattern(IPatternDetails pattern, KeyCounter[] holders, boolean commit) {
        if (commit && !canAcceptPattern()) return false;
        PendingBatch batch = createPendingBatch(pattern, holders, 1L, null, pattern == null ? null : pattern.getPrimaryOutput(), commit);
        if (batch == null) return false;
        if (commit) {
            enqueueBatch(batch, holders);
        }
        return true;
    }

    /** Ordinary-path batch entry used by the communication interface; one call owns the whole scaled input total. */
    public boolean acceptPatternBatch(
        IPatternDetails pattern,
        KeyCounter[] inputTotal,
        long craftCount,
        @Nullable UUID craftingJobId
    ) {
        if (!canAcceptPattern()) return false;
        PendingBatch batch = createPendingBatch(
            pattern,
            inputTotal,
            craftCount,
            craftingJobId,
            pattern == null ? null : pattern.getPrimaryOutput(), true);
        if (batch == null) return false;
        enqueueBatch(batch, inputTotal);
        return true;
    }

    private void enqueueBatch(PendingBatch batch, @Nullable KeyCounter[] consumedInputs) {
        boolean wasEmpty = pendingBatches.isEmpty();
        pendingOutputStackCount += PendingBatch.countStackEntries(batch.pendingOutput);
        pendingBatches.addLast(batch);
        if (consumedInputs != null) {
            for (KeyCounter counter : consumedInputs) {
                if (counter != null) counter.clear();
            }
        }
        if (wasEmpty) setProcessingTime(batch.progress);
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
            setProcessingTime(0);
            setPauseReason(PauseReason.NONE);
            return TickRateModulation.SLOWER;
        }

        // A queued batch represents work even when its progress completed in one tick or its output
        // is temporarily waiting for a destination. Keep the controller screen on until the batch
        // is actually removed from the queue.
        setWorking(batch.awaitingRecipeOutputs == null);
        setProcessingTime(batch.progress);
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
                if (incomplete) notifyPatternAborted(batch.unlockStack);
                removeFirstBatch(batch);
            }
            if (cleared) setPauseReason(PauseReason.NONE);
            setChanged();
            return cleared ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
        }

        if (!isCounterEmpty(batch.pendingOutput)) {
            boolean delivered = deliverBatchOutputs(batch);
            if (delivered && batch.progress >= batch.processingTicks) removeFirstBatch(batch);
            if (delivered) setPauseReason(PauseReason.NONE);
            setChanged();
            return delivered ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
        }

        if (batch.returningInputs) {
            if (!returnBatchInputs(batch)) {
                setInputReturnBlockedReason();
                return TickRateModulation.SLOWER;
            }
            if (batch.craftingJobId != null) ECOCraftingJobLifecycle.finish(level, batch.craftingJobId, false);
            notifyPatternAborted(batch.unlockStack);
            removeFirstBatch(batch);
            setPauseReason(PauseReason.NONE);
            setChanged();
            return TickRateModulation.URGENT;
        }

        if (batch.awaitingRecipeOutputs != null) {
            if (!activateWaitingBatch(batch)) {
                if (batch.returningInputs) setInputReturnBlockedReason();
                else setPauseReason(PauseReason.MODULE_MISMATCH);
                return TickRateModulation.SLOWER;
            }
            setWorking(true);
        }

        boolean thermal = isTemperatureEnabled();
        if (thermal && overheated) {
            setPauseReason(PauseReason.OVERHEATED);
            return TickRateModulation.SLOWER;
        }
        if (batch.coolingTier > 0 && !batch.segmented) {
            if (!overclocked) {
                setPauseReason(PauseReason.OVERCLOCK_DISABLED);
                return TickRateModulation.SLOWER;
            }
            LargeWorkstationOverclock locked = LargeWorkstationOverclock.forCoolingTier(batch.coolingTier);
            if (thermal && (locked == null || !locked.isTemperatureReady(temperature)
                    || !getCurrentBatchProfile().acceptsCraftCount(batch.craftCount))) {
                // Keep one ownership ledger and spend its already-paid work on 256-craft portions.
                batch.segmented = true;
                setChanged();
            }
        }

        boolean restoreBatch = batch.segmented && batch.coolingTier > 0
            && getCurrentBatchProfile().coolingTier() >= batch.coolingTier
            && getCurrentBatchProfile().acceptsCraftCount(batch.craftCount);
        if (!acquireExtraInputs(batch, batch.segmented && !restoreBatch)) {
            setPauseReason(PauseReason.LIGHTNING_MISSING);
            return TickRateModulation.SLOWER;
        }
        if (restoreBatch) {
            // Restore only after owning the full batch's extras, keeping interrupted saves valid.
            batch.segmented = false;
            setChanged();
        }
        refillPendingBatch(batch);

        int remainingProgress = batch.processingTicks - batch.progress;
        int advance = Math.min(batch.legacyTiming ? getParallelism() : 1, Math.max(0, remainingProgress));
        if (advance <= 0) {
            batch.progress = batch.processingTicks;
            batch.inputTotal.clear();
            addBatchOutputs(batch, batch.outputTotal);
            boolean delivered = deliverBatchOutputs(batch);
            if (delivered) removeFirstBatch(batch);
            if (delivered) setPauseReason(PauseReason.NONE);
            setChanged();
            return TickRateModulation.URGENT;
        }

        if (thermal && !speedCreditReady()) {
            // Overheat slowdown: skipped ticks advance nothing, so they generate no processing heat either.
            setPauseReason(PauseReason.NONE);
            return TickRateModulation.URGENT;
        }

        CoolingTickPlan legacyCooling = null;
        if (!thermal && batch.coolingTier > 0 && !batch.segmented) {
            legacyCooling = prepareLegacyCoolingTick(batch);
            if (legacyCooling == null) return TickRateModulation.SLOWER;
        }

        long completedWork = batch.progress * batch.craftCount + batch.progressRemainder;
        long portionCount = Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, batch.craftCount);
        long portionWork = portionCount * batch.processingTicks;
        long work = batch.segmented
            ? Math.min(Math.max(0L, portionWork - completedWork), (batch.legacyTiming ? (long) getParallelism() : 1L) * portionCount)
            : (long) advance * batch.craftCount - batch.progressRemainder;
        double energyPerCraft = batch.energyPerCraft * penaltyEnergyMultiplier();
        double operatingPower = legacyCoolingOperatingPower();
        double required = energyPerCraft * work / batch.processingTicks + operatingPower;
        var estimate = processingEnergySource(required);
        double available = estimate.simulate();
        if (required > 0.0D && available + 0.001D < required) {
            available = Math.max(0, available - operatingPower);
            if (batch.segmented) {
                work = Math.min(work, Math.max(0L, (long) Math.floor(available * batch.processingTicks / energyPerCraft)));
            } else {
                advance = (int) Math.min(
                    (long) advance,
                    Math.max(0L, (long) Math.floor((available * batch.processingTicks / energyPerCraft
                        + batch.progressRemainder) / batch.craftCount))
                );
                work = (long) advance * batch.craftCount - batch.progressRemainder;
            }
            if (work <= 0 || !batch.segmented && advance <= 0) {
                setPauseReason(PauseReason.POWER_MISSING);
                return TickRateModulation.SLOWER;
            }
            required = energyPerCraft * work / batch.processingTicks + operatingPower;
        }

        LargeWorkstationProcessing.FluxPayment flux;
        try {
            flux = LargeWorkstationProcessing.fluxPayment(batch.fePerCraft, work, batch.processingTicks, batch.feRemainder);
        } catch (ArithmeticException overflow) {
            setPauseReason(PauseReason.FE_MISSING);
            return TickRateModulation.SLOWER;
        }
        ProcessingEnergySource paymentSource;
        long billedFlux;
        try {
            billedFlux = penalizedFlux(flux.amount());
            paymentSource = billedFlux == 0 && estimate.requiredAE == required
                    ? estimate : processingEnergySource(required, billedFlux);
        } catch (IllegalArgumentException | ArithmeticException invalidConversion) {
            setPauseReason(PauseReason.POWER_MISSING);
            return TickRateModulation.SLOWER;
        }
        boolean powered = paymentSource == estimate
                ? LargeWorkstationTickPayment.covers(available, required)
                : paymentSource.canPay();
        if (!powered) {
            setPauseReason(PauseReason.POWER_MISSING);
            return TickRateModulation.SLOWER;
        }
        var payment = paymentSource.pay(legacyCooling);
        if (payment != LargeWorkstationTickPayment.Result.PAID) {
            setPauseReason(payment == LargeWorkstationTickPayment.Result.POWER_MISSING
                ? PauseReason.POWER_MISSING : PauseReason.COOLANT_OUTPUT_BLOCKED);
            return TickRateModulation.SLOWER;
        }

        batch.feRemainder = flux.remainder();
        if (thermal) spendSpeedCredit();
        if (operatingPower > 0) {
            legacyCoolingPaidTick = level.getGameTime();
        }
        preheating = false;

        if (thermal && overclocked && work > 0) {
            // Every batch worked this tick adds its crafts; the thermal tick turns the sum into a heat load.
            pendingProcessingCrafts = pendingProcessingCrafts > Long.MAX_VALUE - work ? Long.MAX_VALUE : pendingProcessingCrafts + work;
        }
        if (batch.segmented) {
            completedWork += work;
            if (completedWork >= portionWork) {
                finishBatchPortion(batch, portionCount, completedWork - portionWork);
            } else {
                batch.progress = (int) (completedWork / batch.craftCount);
                batch.progressRemainder = completedWork % batch.craftCount;
            }
            setProcessingTime(batch.progress);
            setPauseReason(PauseReason.NONE);
            if (!isCounterEmpty(batch.pendingOutput) && deliverBatchOutputs(batch)
                && batch.progress >= batch.processingTicks) removeFirstBatch(batch);
            setChanged();
            return TickRateModulation.URGENT;
        }
        batch.progress += advance;
        batch.progressRemainder = 0;
        setProcessingTime(batch.progress);
        setPauseReason(PauseReason.NONE);
        if (batch.progress >= batch.processingTicks) {
            batch.progress = batch.processingTicks;
            // Inputs are already owned by this controller. Once the batch reaches completion, only the output
            // ledger remains recoverable and the original input total must never be replayed.
            batch.inputTotal.clear();
            addBatchOutputs(batch, batch.outputTotal);
            if (deliverBatchOutputs(batch)) removeFirstBatch(batch);
        } else {
            setWorking(true);
        }
        setChanged();
        return TickRateModulation.URGENT;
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
            if (!Double.isFinite(ae) || ae < 0 || fe < 0) throw new IllegalArgumentException("Invalid energy budget");
            double ratio = PowerUnits.AE.convertTo(PowerUnits.FE, PowerMultiplier.CONFIG.multiply(1));
            if (!Double.isFinite(ratio) || ratio <= 0) throw new IllegalArgumentException("Invalid FE conversion");
            requiredFe = BigDecimal.valueOf(ae).multiply(BigDecimal.valueOf(ratio)).add(BigDecimal.valueOf(fe));
            requiredAE = ae + WorkstationEnergy.aeEquivalent(fe).doubleValue();
            IGrid grid = getMainNode().getGrid();
            network = grid == null ? null : grid.getEnergyService();
            storage = grid == null || !WorkstationFluxEnergy.available() ? null : grid.getStorageService().getInventory();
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
            if (!Double.isFinite(amount) || amount <= 0) return 0;
            // All workstation callers use CONFIG. Keep the source contract valid for other multipliers as well.
            BigDecimal ratio = BigDecimal.valueOf(PowerUnits.AE.convertTo(PowerUnits.FE, multiplier.multiply(1)));
            BigDecimal requested = multiplier == PowerMultiplier.CONFIG && amount == requiredAE
                ? requiredFe : BigDecimal.valueOf(amount).multiply(ratio);
            BigDecimal remaining = requested;
            if (!preferFe) remaining = drawAe(network, remaining, ratio, mode, multiplier);
            remaining = drawFlux(remaining, mode);
            remaining = drawAe(ECOLargeIntegratedWorkingStationBlockEntity.this, remaining, ratio, mode, multiplier);
            if (preferFe) remaining = drawAe(network, remaining, ratio, mode, multiplier);
            if (remaining.signum() == 0) return amount;
            return Math.min(amount, requested.subtract(remaining).divide(ratio, MathContext.DECIMAL128).doubleValue());
        }

        private BigDecimal drawAe(@Nullable IEnergySource source, BigDecimal remaining, BigDecimal ratio,
            Actionable mode, PowerMultiplier multiplier) {
            if (source == null || remaining.signum() <= 0) return remaining;
            double wanted = remaining.divide(ratio, MathContext.DECIMAL128).doubleValue();
            double paid = source.extractAEPower(wanted, mode, multiplier);
            if (!Double.isFinite(paid) || paid <= 0) return remaining;
            paid = Math.min(wanted, paid);
            if (mode == Actionable.MODULATE) {
                // Keep raw AE here; the configured multiplier is applied exactly once by the source.
                if (source == network) networkPaid += multiplier.multiply(paid);
                else localPaid += multiplier.multiply(paid);
                setChanged();
            }
            return paid >= wanted ? BigDecimal.ZERO
                : remaining.subtract(BigDecimal.valueOf(paid).multiply(ratio)).max(BigDecimal.ZERO);
        }

        private BigDecimal drawFlux(BigDecimal remaining, Actionable mode) {
            if (remaining.signum() <= 0) return remaining;
            BigDecimal credit = BigDecimal.valueOf(processingFeCredit);
            long whole = remaining.subtract(credit).max(BigDecimal.ZERO).setScale(0, RoundingMode.CEILING)
                .min(BigDecimal.valueOf(Long.MAX_VALUE)).longValueExact();
            long buffered = Math.min(whole, processingFeBuffer);
            long missing = whole - buffered;
            long offered = missing == 0 || storage == null ? 0
                : cn.dancingsnow.neoecoae.platform.JdkCompat.clamp(WorkstationFluxEnergy.extract(storage, missing, mode, IActionSource.ofMachine(ECOLargeIntegratedWorkingStationBlockEntity.this)), 0, missing);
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
            if (networkPaid > 0) refundRawPower(network, networkPaid);
            if (localPaid > 0) refundRawPower(ECOLargeIntegratedWorkingStationBlockEntity.this, localPaid);
            networkPaid = localPaid = fluxPaid = 0;
            fluxDebited = 0;
            setChanged();
        }

        private void recordUsage() {
            if (level != null) uiFluxUsage.record(level.getGameTime(), fluxPaid + PowerUnits.AE.convertTo(PowerUnits.FE, localPaid));
        }
    }

    /** Fill from ready, equivalent owned work within the same job without replaying paid progress. */
    private void refillPendingBatch(PendingBatch batch) {
        if (batch.segmented || pendingBatches.size() < 2) {
            return;
        }
        LargeWorkstationOverclock profile = getCurrentBatchProfile();
        int limit = penalizedParallelism(profile);
        if (batch.recipeId == null || profile.coolingTier() < batch.coolingTier
            || batch.craftCount >= limit || batch.progress >= batch.processingTicks) return;
        KeyCounter inputsPerCraft = divideCounter(batch.inputTotal, batch.craftCount);
        KeyCounter outputsPerCraft = divideCounter(batch.outputTotal, batch.craftCount);
        if (inputsPerCraft == null || outputsPerCraft == null) return;

        var iterator = pendingBatches.iterator();
        if (!iterator.hasNext() || iterator.next() != batch) return;
        boolean changed = false;
        boolean consecutive = true;
        while (iterator.hasNext() && batch.craftCount < limit) {
            PendingBatch next = iterator.next();
            if (next.awaitingRecipeOutputs != null || next.returningInputs || next.segmented || next.progress != 0
                || next.progressRemainder != 0 || next.feRemainder != 0
                || !isCounterEmpty(next.pendingOutput)
                || !Objects.equals(next.craftingJobId, batch.craftingJobId)) break;
            // Only pass fully owned, unstarted tasks. Never borrow a later task's missing inputs
            // ahead of another recipe, or cross a task that may still depend on earlier output.
            if (!consecutive && !isCounterEmpty(next.missingExtras)) break;
            if (next.coolingTier > profile.coolingTier() || next.energyPerCraft != batch.energyPerCraft
                || next.energyMultiplier != batch.energyMultiplier || next.thermalWorkMultiplier != batch.thermalWorkMultiplier
                || next.processingTicks != batch.processingTicks || next.fePerCraft != batch.fePerCraft
                || next.legacyTiming != batch.legacyTiming
                || !Objects.equals(next.recipeId, batch.recipeId)
                || !Objects.equals(next.unlockStack, batch.unlockStack)) {
                if (!isCounterEmpty(next.missingExtras)) break;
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
                    if (!isCounterEmpty(next.missingExtras)) break;
                    consecutive = false;
                    continue;
                }
                // Do not merge an adjacent batch if it would stall the runnable head.
                if (!canPowerRefilledStep(batch, batch.craftCount + taken)) {
                    if (consecutive) {
                        break;
                    }
                    continue;
                }
                inputPortion = ECOBatchMaterializer.scaleCounter(inputsPerCraft, taken);
                outputPortion = ECOBatchMaterializer.scaleCounter(outputsPerCraft, taken);
                ownedInputs = addCountersExact(batch.inputTotal, inputPortion);
                ownedOutputs = addCountersExact(batch.outputTotal, outputPortion);
            } catch (ArithmeticException overflow) {
                break;
            }
            // Compatibility inputs must be fully owned before any of this task joins progressed work.
            // A partial withdrawal stays on its original queued task and is saved/refunded there.
            if (!acquireExtraInputs(next)) break;
            // Do not merge an HV payment using the EHV input portion computed before extraction.
            if (!sameCounter(inputsPerCraft, divideCounter(next.inputTotal, next.craftCount))) break;

            long completedWork = batch.progress * batch.craftCount + batch.progressRemainder;
            batch.craftCount += taken;
            batch.lightningSubstituted |= next.lightningSubstituted;
            batch.coolingTier = profile.coolingTier();
            batch.maxParallelism = profile.maxParallelism();
            batch.progress = (int) (completedWork / batch.craftCount);
            batch.progressRemainder = completedWork % batch.craftCount;
            batch.inputTotal.clear();
            batch.inputTotal.addAll(ownedInputs);
            batch.outputTotal.clear();
            batch.outputTotal.addAll(ownedOutputs);
            if (taken == next.craftCount) {
                pendingOutputStackCount -= PendingBatch.countStackEntries(next.pendingOutput);
                iterator.remove();
            } else {
                next.craftCount -= taken;
                for (var entry : inputPortion) next.inputTotal.remove(entry.getKey(), entry.getLongValue());
                for (var entry : outputPortion) next.outputTotal.remove(entry.getKey(), entry.getLongValue());
            }
            changed = true;
        }
        if (changed) {
            setProcessingTime(batch.progress);
            cachedTask = null;
            setChanged();
            requestCommunicationProviderUpdate();
        }
    }

    /** Read-only admission for out-of-order refills: preserve a runnable head when its larger step cannot be paid. */
    private boolean canPowerRefilledStep(PendingBatch batch, long count) {
        long paidWork = batch.progress * batch.craftCount + batch.progressRemainder;
        int progress = (int) (paidWork / count);
        int advance = Math.min(batch.legacyTiming ? getParallelism() : 1, batch.processingTicks - progress);
        long work = (long) advance * count - paidWork % count;
        double required = batch.energyPerCraft * penaltyEnergyMultiplier() * work / batch.processingTicks
            + legacyCoolingOperatingPower();
        try {
            long flux = penalizedFlux(LargeWorkstationProcessing.fluxPayment(batch.fePerCraft, work,
                batch.processingTicks, batch.feRemainder).amount());
            var source = processingEnergySource(required, flux);
            return source.canPay();
        } catch (ArithmeticException | IllegalArgumentException invalid) {
            return false;
        }
    }

    /** Finish just one portion; remaining inputs, outputs and paid craft steps stay on the same task. */
    private void finishBatchPortion(PendingBatch batch, long count, long remainingPaidWork) {
        if (count == batch.craftCount) {
            batch.progress = batch.processingTicks;
            batch.progressRemainder = 0;
            batch.inputTotal.clear();
            addBatchOutputs(batch, batch.outputTotal);
            return;
        }
        KeyCounter inputs = inputPortion(batch, count);
        KeyCounter outputs = counterPortion(batch.outputTotal, count, batch.craftCount);
        for (var entry : inputs) batch.inputTotal.remove(entry.getKey(), entry.getLongValue());
        for (var entry : outputs) batch.outputTotal.remove(entry.getKey(), entry.getLongValue());
        addBatchOutputs(batch, outputs);
        batch.craftCount -= count;
        batch.progress = (int) (remainingPaidWork / batch.craftCount);
        batch.progressRemainder = remainingPaidWork % batch.craftCount;
        cachedTask = null;
    }

    private static KeyCounter inputPortion(PendingBatch batch, long count) {
        KeyCounter total = addCountersExact(batch.inputTotal, batch.missingExtras);
        KeyCounter portion = counterPortion(total, count, batch.craftCount);
        if (batch.lightningSubstituted) LargeWorkstationExtraInputs.priceLightningPortion(total, portion, count, batch.craftCount);
        return portion;
    }

    private static KeyCounter counterPortion(KeyCounter total, long count, long totalCount) {
        KeyCounter result = new KeyCounter();
        for (var entry : total) {
            long amount = LargeWorkstationExtraInputs.portionAmount(entry.getLongValue(), count, totalCount);
            if (amount > 0) result.add(entry.getKey(), amount);
        }
        return result;
    }

    private static KeyCounter addCountersExact(KeyCounter first, KeyCounter second) {
        KeyCounter result = new KeyCounter();
        result.addAll(first);
        for (var entry : second) {
            Math.addExact(result.get(entry.getKey()), entry.getLongValue());
            result.add(entry.getKey(), entry.getLongValue());
        }
        return result;
    }

    private static boolean sameCounter(KeyCounter expected, @Nullable KeyCounter actual) {
        if (actual == null) return false;
        for (var entry : expected) if (actual.get(entry.getKey()) != entry.getLongValue()) return false;
        for (var entry : actual) if (expected.get(entry.getKey()) != entry.getLongValue()) return false;
        return true;
    }

    private void refundRawPower(IEnergySource source, double amount) {
        double remaining = source instanceof IEnergyService network
            ? network.injectPower(amount, Actionable.MODULATE)
            : injectAEPower(amount, Actionable.MODULATE);
        if (remaining > 0.0D && source != this) {
            remaining = injectAEPower(remaining, Actionable.MODULATE);
        } else if (remaining > 0.0D) {
            IGrid grid = getMainNode().getGrid();
            if (grid != null) remaining = grid.getEnergyService().injectPower(remaining, Actionable.MODULATE);
        }
        if (remaining > 0.0D) {
            pendingPowerRefund += remaining;
            setChanged();
        }
    }

    private void retryPendingPowerRefund() {
        if (pendingPowerRefund <= 0.0D) return;
        double remaining = injectAEPower(pendingPowerRefund, Actionable.MODULATE);
        if (remaining > 0.0D) {
            IGrid grid = getMainNode().getGrid();
            if (grid != null) remaining = grid.getEnergyService().injectPower(remaining, Actionable.MODULATE);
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
        int previousLimit = getMaxBatchParallelism();
        boolean changed = temperature != next.temperature() || overheated != next.overheated()
            || recoveryTicks != next.recoveryTicks();
        temperature = next.temperature();
        overheated = next.overheated();
        recoveryTicks = next.recoveryTicks();
        parallelPenaltyStep = LargeWorkstationThermal.parallelStep(parallelPenaltyStep, temperature);
        if (overheated) preheating = false;
        if (changed) setChanged();
        if (previousLimit != getMaxBatchParallelism()) {
            requestCommunicationProviderUpdate();
            getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
        }
    }

    /** Runs independently of AE2's adaptive processing scheduler, including paused and idle machines. */
    public void tickThermal(Level tickLevel, BlockPos pos, BlockState state) {
        if (tickLevel.isClientSide) return;
        var difficulty = LargeWorkstationThermal.difficulty();
        boolean ignoreCards = NEConfig.largeWorkstationIgnoreUpgradeCards;
        if (lastDifficulty != difficulty || lastIgnoreCards != ignoreCards) {
            lastDifficulty = difficulty;
            lastIgnoreCards = ignoreCards;
            if (isTemperatureEnabled()) {
                applyThermalState(thermalState());
            }
            if (formed && hasSmartCoolingModule()) {
                var hatch = cluster.getSmartCoolingController();
                hatch.setTargetTemperature(hatch.getTargetTemperatureKelvin());
            }
            settingsChanged();
            if (formed && !pendingBatches.isEmpty()) {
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
                if (overheated) temperature = LargeWorkstationThermal.overheatTemperature();
                setChanged();
                markForUpdate();
            }
            coolingProblemId = 0;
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
                double fraction = Math.min(1, (target - temperature)
                    * LargeWorkstationThermal.TICKS_PER_SECOND / LargeWorkstationThermal.preheatPerSecond(temperature));
                double required = LargeWorkstationThermal.PREHEAT_AE_PER_TICK * fraction;
                ProcessingEnergySource source = processingEnergySource(required);
                double paid = source.extractAEPower(required, Actionable.MODULATE, PowerMultiplier.CONFIG);
                source.recordUsage();
                recordUiEnergy(paid);
                preheatFraction = JdkCompat.clamp(paid / LargeWorkstationThermal.PREHEAT_AE_PER_TICK, 0, fraction);
            }
        }
        double rate = 0;
        coolingProblemId = 0;
        if (activeCooling && !preheating && temperature > LargeWorkstationThermal.MIN_TEMPERATURE) {
            CoolingRecipe holder = getCoolingRecipeForInput();
            if (!overheated || hasRecoveryFluid()) {
                CoolingTickPlan plan = prepareCoolingTick(holder);
                if (plan != null && consumeCoolingTick(plan)) {
                    rate = coolingRate(holder);
                }
            }
        }
        settleThermalTick(tickLevel.getGameTime(), processingLoad, preheatFraction, rate);
        if (preheating) {
            LargeWorkstationOverclock selected = LargeWorkstationOverclock.forCoolingTier(preheatTargetTier);
            if (selected != null && temperature >= selected.minimumTemperature()) {
                preheating = false;
                setChanged();
            }
        }
        if (tickLevel.getGameTime() % 20 == 0) markForUpdate();
    }

    private void tickSmartTemperature(double processingLoad) {
        smartCoolingCoolantDemand = 0;
        var before = thermalState();
        var result = LargeWorkstationThermal.step(before, processingLoad, 0, 0, false);
        preheating = false;
        coolingProblemId = PauseReason.NONE.ordinal();
        CoolingRecipe holder = getCoolingRecipeForInput();
        int coolingTier = coolingTierForRecipe(holder);
        if (!getMainNode().isActive()) {
            coolingProblemId = PauseReason.POWER_MISSING.ordinal();
        } else if (holder == null) {
            coolingProblemId = PauseReason.COOLANT_MISSING.ordinal();
        } else if (coolingTier == 0) {
            coolingProblemId = PauseReason.COOLANT_TIER_LOW.ordinal();
        } else if (overheated && !hasRecoveryFluid()) {
            coolingProblemId = PauseReason.COOLANT_TIER_LOW.ordinal();
        } else {
            var regulation = LargeWorkstationThermal.regulate(before, processingLoad,
                cluster.getSmartCoolingController().getTargetTemperatureKelvin(), coolingRate(holder),
                COOLANT_PER_PROCESSING_TICK * SMART_COOLING_COOLANT_MULTIPLIER);
            smartCoolingCoolantDemand = regulation.coolantAmount();
            // MEDIUM holds and heats without circulating coolant; EASY always circulates its minimum.
            boolean circulates = regulation.coolantAmount() > 0;
            CoolingTickPlan coolant = circulates ? prepareCoolingTick(holder, regulation.coolantAmount()) : null;
            if (!circulates || coolant != null) {
                double required = getSmartCoolingPower() + smartPreheatPower(before, regulation.result());
                ProcessingEnergySource source = processingEnergySource(required);
                if (!source.canPay()) {
                    coolingProblemId = PauseReason.POWER_MISSING.ordinal();
                } else {
                    var payment = source.pay(coolant);
                    if (payment == LargeWorkstationTickPayment.Result.PAID) {
                        result = regulation.result();
                        preheating = result.preheatHeat() > 0;
                    } else {
                        coolingProblemId = (payment == LargeWorkstationTickPayment.Result.POWER_MISSING
                            ? PauseReason.POWER_MISSING : PauseReason.COOLANT_OUTPUT_BLOCKED).ordinal();
                    }
                }
            }
        }
        uiThermalUsage.record(level.getGameTime(), before, result);
        applyThermalState(result.state());
        if (level.getGameTime() % 20 == 0) markForUpdate();
    }

    /** MEDIUM smart preheating pays the manual preheat price; EASY's flat operating power already covers it. */
    private double smartPreheatPower(LargeWorkstationThermal.State before, LargeWorkstationThermal.TickResult result) {
        if (!newtonSmartCooling() || result.preheatHeat() <= 0) return 0;
        double fullTick = LargeWorkstationThermal.preheatPerSecond(before.temperature()) / LargeWorkstationThermal.TICKS_PER_SECOND;
        return LargeWorkstationThermal.PREHEAT_AE_PER_TICK * Math.min(1, result.preheatHeat() / fullTick);
    }

    private void settleThermalTick(long tick, double processingLoad, double preheatFraction, double coolingRate) {
        var before = thermalState();
        var result = LargeWorkstationThermal.stepWithCooling(before, processingLoad, preheatFraction, coolingRate);
        uiThermalUsage.record(tick, before, result);
        applyThermalState(result.state());
    }

    @Nullable
    private CoolingTickPlan prepareLegacyCoolingTick(PendingBatch batch) {
        if (!activeCooling) {
            setPauseReason(PauseReason.COOLING_DISABLED);
            return null;
        }
        CoolingRecipe holder = getCoolingRecipeForInput();
        if (holder != null && (coolingTierForRecipe(holder) < batch.coolingTier
                || !getCoolantBatchProfile(holder).acceptsCraftCount(batch.craftCount))) {
            setPauseReason(PauseReason.COOLANT_TIER_LOW);
            return null;
        }
        CoolingTickPlan plan = prepareCoolingTick(holder);
        if (plan == null) {
            setPauseReason(PauseReason.values()[coolingProblemId]);
        }
        return plan;
    }

    @Nullable
    private CoolingTickPlan prepareCoolingTick(@Nullable CoolingRecipe holder) {
        return prepareCoolingTick(holder, getCoolantPerTick());
    }

    @Nullable
    private CoolingTickPlan prepareCoolingTick(@Nullable CoolingRecipe holder, int coolantPerTick) {
        if (holder == null) {
            coolingProblemId = PauseReason.COOLANT_MISSING.ordinal();
            return null;
        }
        CoolingRecipe recipe = holder;
        if (coolingTierForRecipe(recipe) == 0) {
            coolingProblemId = PauseReason.COOLANT_TIER_LOW.ordinal();
            return null;
        }
        if (getInputTank().getFluidAmount() < coolantPerTick) {
            coolingProblemId = PauseReason.COOLANT_INSUFFICIENT.ordinal();
            return null;
        }

        LargeWorkstationCoolingOutput.Plan output = coolingOutput.plan(
            holder.getId(), recipe.output(), recipe.inputAmount(), recipe.outputAmount(), coolantPerTick);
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
        return new CoolingTickPlan(cn.dancingsnow.neoecoae.platform.nbt.NEStacks.withAmount(getInputTank().getFluid(), coolantPerTick), output);
    }

    private boolean consumeCoolingTick(CoolingTickPlan plan) {
        int coolantPerTick = plan.input.getAmount();
        FluidStack drained = getInputTank().drain(coolantPerTick, IFluidHandler.FluidAction.EXECUTE);
        if (drained.getAmount() != coolantPerTick
            || !cn.dancingsnow.neoecoae.platform.nbt.NEStacks.sameFluid(drained, plan.input)) {
            if (!drained.isEmpty()) getInputTank().fill(drained, IFluidHandler.FluidAction.EXECUTE);
            return false;
        }

        FluidStack byproduct = plan.output.output();
        if (!byproduct.isEmpty()) {
            int filled = getOutputTank().fill(byproduct, IFluidHandler.FluidAction.EXECUTE);
            if (filled != byproduct.getAmount()) {
                if (filled > 0) getOutputTank().drain(filled, IFluidHandler.FluidAction.EXECUTE);
                getInputTank().fill(drained, IFluidHandler.FluidAction.EXECUTE);
                return false;
            }
        }
        coolingOutput.commit(plan.output);
        return true;
    }

    private void removeFirstBatch(PendingBatch batch) {
        if (pendingBatches.peekFirst() != batch) return;
        pendingOutputStackCount -= PendingBatch.countStackEntries(batch.pendingOutput);
        pendingBatches.removeFirst();
        PendingBatch next = pendingBatches.peekFirst();
        setProcessingTime(next == null ? 0 : next.progress);
        if (next != null) {
            setWorking(true);
        }
        cachedTask = null;
        requestCommunicationProviderUpdate();
    }

    private boolean deliverBatchOutputs(PendingBatch batch) {
        if (isCounterEmpty(batch.pendingOutput)) return true;
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            setOutputBlockedReason(OutputBlockedReason.NETWORK_UNAVAILABLE);
            return false;
        }

        MEStorage storage = grid.getStorageService().getInventory();
        Object craftingService = grid.getCraftingService();
        for (GenericStack stack : counterEntries(batch.pendingOutput)) {
            long requested = stack.amount();
            if (batch.craftingJobId != null && !ECOCraftingJobLifecycle.isTerminated(level, batch.craftingJobId)) {
                if (!(craftingService instanceof ECOCraftingOutputRouter ownerRouter)) {
                    setOutputBlockedReason(OutputBlockedReason.CPU_ROUTE);
                    return false;
                }
                long inserted = ownerRouter.neoecoae$insertIntoCpuForJob(
                    batch.craftingJobId, stack.what(), requested, Actionable.MODULATE);
                if (inserted < 0L || inserted > requested) {
                    throw new IllegalStateException(
                        "Invalid large workstation output insertion amount: " + inserted + " for " + requested);
                }
                if (inserted > 0L) removeBatchOutput(batch, stack.what(), inserted);
                requested -= inserted;
                if (requested == 0L) continue;
                // An external CPU can finish while accepting the final output. Its remaining
                // byproducts and surplus now belong in storage, including the rest of this stack.
                if (!ECOCraftingJobLifecycle.isTerminated(level, batch.craftingJobId)) {
                    setOutputBlockedReason(OutputBlockedReason.CPU_INSERT);
                    return false;
                }
            }
            long inserted = storage.insert(stack.what(), requested, Actionable.MODULATE, IActionSource.ofMachine(this));
            if (inserted < 0L || inserted > requested) {
                throw new IllegalStateException(
                    "Invalid large workstation output insertion amount: " + inserted + " for " + requested);
            }
            if (inserted > 0L) removeBatchOutput(batch, stack.what(), inserted);
            if (inserted < requested) {
                setOutputBlockedReason(OutputBlockedReason.NETWORK_INSERT);
                return false;
            }
        }
        boolean complete = isCounterEmpty(batch.pendingOutput);
        if (complete && batch.progress >= batch.processingTicks) notifyPatternResult(batch.unlockStack);
        return complete;
    }

    private void notifyPatternResult(@Nullable GenericStack result) {
        if (result == null || cluster == null) return;
        if (cluster.getCommunication() instanceof ECOLargeIntegratedWorkingStationInterfaceBlockEntity communication) {
            communication.getWorkstationProvider().onPatternResult(result);
        }
    }

    private void notifyPatternAborted(@Nullable GenericStack expectedResult) {
        if (expectedResult == null || cluster == null) return;
        if (cluster.getCommunication() instanceof ECOLargeIntegratedWorkingStationInterfaceBlockEntity communication) {
            communication.getWorkstationProvider().onPatternAborted(expectedResult);
        }
    }

    private void requestCommunicationProviderUpdate() {
        if (communicationUpdateDepth > 0) {
            communicationUpdatePending = true;
            return;
        }
        if (cluster != null && cluster.getCommunication() instanceof ECOLargeIntegratedWorkingStationInterfaceBlockEntity communication) {
            ICraftingProvider.requestUpdate(communication.getMainNode());
        }
    }

    private void finishCommunicationUpdates() {
        if (--communicationUpdateDepth == 0 && communicationUpdatePending) {
            communicationUpdatePending = false;
            requestCommunicationProviderUpdate();
        }
    }

    /** Partial extractions remain owned and persisted, so retries and cancellation cannot double-charge. */
    private boolean acquireExtraInputs(PendingBatch batch) {
        return acquireExtraInputs(batch, batch.segmented);
    }

    private boolean acquireExtraInputs(PendingBatch batch, boolean segmented) {
        if (isCounterEmpty(batch.missingExtras)) return true;
        IGrid grid = getMainNode().getGrid();
        if (grid == null) return false;
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource source = IActionSource.ofMachine(this);
        long count = segmented ? Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, batch.craftCount) : batch.craftCount;
        if (batch.recipeId != null && (getInstalledModule() == LargeWorkstationModule.LIGHTNING_TECH
            || getInstalledModuleDescription() != null)) {
            for (var entry : batch.missingExtras) {
                var pair = WorkstationLightningInputs.forExtreme(entry.getKey());
                if (pair == null || entry.getLongValue() <= 0) continue;
                var adapted = LargeWorkstationRecipes.getById(level, batch.recipeId);
                if (adapted == null || !adapted.sourceType().getNamespace().equals("ae2lt")) break;
                boolean mixed = adapted.sourceType().getPath().equals("overload_processing");
                if (!LargeWorkstationExtraInputs.prepareLightning(pair, mixed, batch.lightningSubstituted,
                    batch.missingExtras, batch.inputTotal, storage, source, count, batch.craftCount, () -> {
                        batch.lightningSubstituted = true;
                        setChanged();
                    })) return false;
                break;
            }
        }
        if (segmented) {
            boolean complete = true;
            var repriced = batch.lightningSubstituted ? inputPortion(batch, count) : null;
            for (GenericStack extra : counterEntries(batch.missingExtras)) {
                long owned = batch.inputTotal.get(extra.what());
                long target = repriced == null
                    ? LargeWorkstationExtraInputs.portionAmount(Math.addExact(owned, extra.amount()), count, batch.craftCount)
                    : repriced.get(extra.what());
                long requested = Math.max(0L, target - owned);
                if (requested == 0) continue;
                long extracted = storage.extract(extra.what(), requested, Actionable.MODULATE, source);
                if (extracted < 0 || extracted > requested) throw new IllegalStateException("Invalid extra input extraction");
                if (extracted > 0) {
                    batch.inputTotal.add(extra.what(), extracted);
                    batch.missingExtras.remove(extra.what(), extracted);
                    setChanged();
                }
                if (extracted < requested) complete = false;
            }
            return complete;
        }
        return LargeWorkstationExtraInputs.acquire(batch.missingExtras, batch.inputTotal, storage, source, this::setChanged);
    }

    private boolean recoverCounterToNetwork(KeyCounter counter) {
        if (isCounterEmpty(counter)) return true;
        IGrid grid = getMainNode().getGrid();
        if (grid == null) return false;
        return LargeWorkstationExtraInputs.returnOwned(
            counter, grid.getStorageService().getInventory(), IActionSource.ofMachine(this), this::setChanged);
    }

    private boolean returnBatchInputs(PendingBatch batch) {
        if (recoverCounterToNetwork(batch.inputTotal)) return true;
        batch.returningInputs = true;
        setChanged();
        return false;
    }

    @Nullable
    private PendingBatch createPendingBatch(
        IPatternDetails pattern,
        @Nullable KeyCounter[] holders,
        long craftCount,
        @Nullable UUID craftingJobId,
        @Nullable GenericStack unlockStack,
        boolean preferInstalledModule
    ) {
        if (!formed || level == null || pattern == null) return null;
        LargeWorkstationOverclock profile = getCurrentBatchProfile();
        if (!profile.acceptsCraftCount(craftCount) || craftCount > penalizedParallelism(profile)) return null;
        // AE2 may already have wrapped a duplicate key's total when condensing the sparse slots.
        if (pattern instanceof AEProcessingPattern processing
                && (!canSumSparseSlots(processing.getSparseInputs())
                        || !canSumSparseSlots(processing.getSparseOutputs()))) {
            return null;
        }

        // Inputs delivered by AE2 are retained in the workstation's unbounded ledger while
        // the batch runs. Recipe lookup is performed against one encoded pattern's actual input set,
        // while the owned ledger keeps the complete scaled amount for cancellation/refund.
        KeyCounter totalInputs = collectInputTotals(pattern, holders);
        if (totalInputs == null || isCounterEmpty(totalInputs)) return null;
        KeyCounter perCraftInputs = divideCounter(totalInputs, craftCount);
        if (perCraftInputs == null) return null;

        KeyCounter outputPerCraft = collectPatternOutputs(pattern);
        if (outputPerCraft == null) return null;
        var match = preferInstalledModule
            ? LargeWorkstationRecipes.findForModule(level, perCraftInputs, outputPerCraft, this) : null;
        boolean awaitingModule = preferInstalledModule && match == null;
        if (match == null) match = LargeWorkstationRecipes.findScaled(level, perCraftInputs, outputPerCraft);
        if (match == null) return null;

        KeyCounter remainderTotal = collectRemainderTotals(pattern, holders);
        if (remainderTotal == null) return null;
        KeyCounter outputTotal;
        try {
            outputTotal = addCountersExact(
                    ECOBatchMaterializer.scaleCounter(outputPerCraft, craftCount),
                    remainderTotal
            );
        } catch (ArithmeticException overflow) {
            return null;
        }
        if (isCounterEmpty(outputTotal)) return null;
        PendingBatch batch = new PendingBatch(
            craftCount, 0, profile.coolingTier(), profile.energyMultiplier(), totalInputs, outputTotal,
            craftingJobId, match.recipe().id(), match.recipe().display(), unlockStack, level.getGameTime());
        // Temporary runtime override; preserve recipe durations shown by JEI/EMI.
        batch.maxParallelism = profile.maxParallelism();
        batch.processingTicks = 1;
        batch.legacyTiming = false;
        if (awaitingModule) {
            batch.awaitingRecipeOutputs = outputPerCraft;
        } else if (!configureBatchRecipe(batch, perCraftInputs, match)) {
            return null;
        }
        return batch;
    }

    private boolean activateWaitingBatch(PendingBatch batch) {
        if (batch.returningInputs || level == null) return false;
        KeyCounter perCraftInputs = divideCounter(batch.inputTotal, batch.craftCount);
        if (perCraftInputs == null) return false;
        var match = LargeWorkstationRecipes.findForModule(level, perCraftInputs, batch.awaitingRecipeOutputs, this);
        if (match == null || !configureBatchRecipe(batch, perCraftInputs, match)) return false;
        batch.awaitingRecipeOutputs = null;
        setPauseReason(PauseReason.NONE);
        setChanged();
        return true;
    }

    private boolean configureBatchRecipe(PendingBatch batch, KeyCounter perCraftInputs,
            LargeWorkstationRecipes.PatternMatch match) {
        var adapted = match.recipe();
        long energyPerCraft;
        long fePerCraft;
        KeyCounter missingExtras = new KeyCounter();
        try {
            // craftCount counts encoded pattern executions. Each multiplied pattern must pay for
            // all of its base recipe operations, including extras absent from the encoded inputs.
            energyPerCraft = Math.multiplyExact(adapted.energy(), match.multiplier());
            fePerCraft = Math.multiplyExact(adapted.feEnergy(), match.multiplier());
            if (adapted.feAlternative()) {
                // Select the ledger once. Later priority changes only change who pays, never the saved price.
                if (fePreferred) energyPerCraft = 0;
                else fePerCraft = 0;
            }
            for (var extra : adapted.extraInputs()) {
                if (perCraftInputs.get(extra.what()) == 0) {
                    long perPattern = Math.multiplyExact(extra.amount(), match.multiplier());
                    long amount = Math.multiplyExact(perPattern, batch.craftCount);
                    Math.addExact(missingExtras.get(extra.what()), amount);
                    missingExtras.add(extra.what(), amount);
                }
            }
        } catch (ArithmeticException overflow) {
            return false;
        }
        batch.recipeId = adapted.id();
        batch.recipe = adapted.display();
        batch.energyPerCraft = energyPerCraft;
        batch.fePerCraft = fePerCraft;
        // Compatibility-only inputs (for example AE2LT lightning) are not represented by
        // ordinary AE2 pattern holders.  Keep them in the pending ledger so the actual
        // adapted recipe still charges them from the ME network before processing.
        batch.missingExtras.addAll(missingExtras);
        return true;
    }

    @Nullable
    private static IntegratedWorkingStationRecipe.Input createRecipeInput(KeyCounter perCraftInputs) {
        List<ItemStack> items = new ArrayList<>();
        FluidStack fluid = FluidStack.EMPTY;
        for (var entry : perCraftInputs) {
            AEKey key = entry.getKey();
            long amount = entry.getLongValue();
            if (key == null || amount <= 0L) return null;
            if (key instanceof AEItemKey itemKey) {
                ItemStack one = itemKey.toStack();
                if (one.isEmpty()) return null;
                int maxStackSize = Math.max(1, Math.min(64, one.getMaxStackSize()));
                while (amount > 0L) {
                    int count = (int) Math.min(amount, maxStackSize);
                    items.add(itemKey.toStack(count));
                    amount -= count;
                }
            } else if (key instanceof AEFluidKey fluidKey) {
                if (!fluid.isEmpty() || amount > Integer.MAX_VALUE) return null;
                fluid = fluidKey.toStack((int) amount);
            } else {
                return null;
            }
        }
        return new IntegratedWorkingStationRecipe.Input(items, fluid);
    }

    private static boolean canSumSparseSlots(GenericStack[] slots) {
        var totals = new KeyCounter();
        for (var stack : slots) {
            if (stack != null && !tryAddAmount(totals, stack.what(), stack.amount())) {
                return false;
            }
        }
        return true;
    }

    private static boolean tryAddAmount(KeyCounter totals, AEKey key, long amount) {
        long current = totals.get(key);
        long sum;
        try {
            sum = Math.addExact(current, amount);
        } catch (ArithmeticException overflow) {
            return false;
        }
        totals.set(key, sum);
        return true;
    }

    @Nullable
    private static KeyCounter collectInputTotals(IPatternDetails pattern, @Nullable KeyCounter[] holders) {
        var result = new KeyCounter();
        if (holders != null) {
            for (var holder : holders) {
                if (holder == null) {
                    continue;
                }
                for (var entry : holder) {
                    if (!tryAddAmount(result, entry.getKey(), entry.getLongValue())) {
                        return null;
                    }
                }
            }
            return result;
        }
        IPatternDetails.IInput[] inputs = pattern.getInputs();
        if (inputs == null) return null;
        for (IPatternDetails.IInput input : inputs) {
            if (input == null || input.getMultiplier() <= 0L) return null;
            GenericStack[] possible = input.getPossibleInputs();
            if (possible == null || possible.length == 0 || possible[0] == null
                || possible[0].what() == null || possible[0].amount() <= 0L) return null;
            long amount = Math.multiplyExact(possible[0].amount(), input.getMultiplier());
            if (!tryAddAmount(result, possible[0].what(), amount)) {
                return null;
            }
        }
        return result;
    }

    @Nullable
    private static KeyCounter divideCounter(KeyCounter total, long divisor) {
        KeyCounter result = new KeyCounter();
        for (var entry : total) {
            long amount = entry.getLongValue();
            if (amount <= 0L || amount % divisor != 0L) return null;
            result.add(entry.getKey(), amount / divisor);
        }
        return result;
    }

    @Nullable
    private static KeyCounter collectPatternOutputs(IPatternDetails pattern) {
        KeyCounter result = new KeyCounter();
        List<GenericStack> outputs = java.util.Arrays.asList(pattern.getOutputs());
        if (outputs == null || outputs.isEmpty()) return null;
        for (GenericStack output : outputs) {
            if (output == null || output.what() == null || output.amount() <= 0L) return null;
            if (!tryAddAmount(result, output.what(), output.amount())) {
                return null;
            }
        }
        return result;
    }

    @Nullable
    private static KeyCounter collectRemainderTotals(IPatternDetails pattern, @Nullable KeyCounter[] holders) {
        KeyCounter result = new KeyCounter();
        if (holders == null) return result;
        IPatternDetails.IInput[] inputs = pattern.getInputs();
        if (inputs == null || inputs.length != holders.length) return null;
        for (int slot = 0; slot < inputs.length; slot++) {
            IPatternDetails.IInput input = inputs[slot];
            KeyCounter holder = holders[slot];
            if (input == null || holder == null) return null;
            for (var entry : holder) {
                AEKey remainder = input.getRemainingKey(entry.getKey());
                if (remainder == null) continue;
                long templateAmount = templateAmount(input, entry.getKey());
                if (templateAmount <= 0L || entry.getLongValue() % templateAmount != 0L) return null;
                if (!tryAddAmount(result, remainder, entry.getLongValue() / templateAmount)) {
                    return null;
                }
            }
        }
        return result;
    }

    private static long templateAmount(IPatternDetails.IInput input, AEKey actual) {
        long exact = 0L;
        GenericStack[] possible = input.getPossibleInputs();
        if (possible == null) return 0L;
        for (GenericStack candidate : possible) {
            if (candidate != null && candidate.what() != null && candidate.what().equals(actual)) {
                if (exact != 0L && exact != candidate.amount()) return 0L;
                exact = candidate.amount();
            }
        }
        if (exact != 0L) return exact;
        for (GenericStack candidate : possible) {
            if (candidate != null && candidate.what() != null
                && candidate.what().getPrimaryKey().equals(actual.getPrimaryKey())) {
                if (exact != 0L && exact != candidate.amount()) return 0L;
                exact = candidate.amount();
            }
        }
        return exact;
    }

    private static boolean isCounterEmpty(KeyCounter counter) {
        for (var entry : counter) {
            if (entry.getLongValue() != 0L) return false;
        }
        return true;
    }

    private static List<GenericStack> counterEntries(KeyCounter counter) {
        List<GenericStack> result = new ArrayList<>();
        for (var entry : counter) {
            if (entry.getLongValue() > 0L) result.add(new GenericStack(entry.getKey(), entry.getLongValue()));
        }
        return result;
    }

    private void flushOutputs() {
        if (!getMainNode().isActive()) return;
        getMainNode().ifPresent((grid, node) -> {
            MEStorage storage = grid.getStorageService().getInventory();
            GenericStack item = ECOKeyFactory.fromItemStack(outputInv.getStackInSlot(0));
            if (item != null) {
                long inserted = storage.insert(item.what(), item.amount(), Actionable.MODULATE, IActionSource.ofMachine(this));
                if (inserted > 0) outputInv.extractItem(0, (int) inserted, false);
            }
        });
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        // The open-menu state can arrive before the client world's block update.
        BlockState state = holder != null && holder.blockState != null ? holder.blockState : getBlockState();
        if (!state.getValue(cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation.FORMED)) {
            return super.createUI(holder);
        }
        var menuModules = holder.player.level().isClientSide
            ? new LargeWorkstationModuleInventory(() -> {}) : moduleInventory;
        return LargeWorkstationUI.create(new LargeWorkstationUI.Config(
            getFluidCombined(), this::getUiSnapshot, () -> level.registryAccess(), this::returnTaskInputs,
            this::toggleOverclocked, this::toggleActiveCooling,
            this::togglePreheating, menuModules), holder.player, this::isFePreferred, this::togglePowerPriority);
    }

    /** Returns inputs still owned by incomplete batches to the ME network; retained for legacy callers. */
    @Deprecated(forRemoval = false)
    public void returnStoredInputs() {
        if (level == null || level.isClientSide) return;
        var batches = new ArrayList<>(pendingBatches);
        for (PendingBatch batch : batches) {
            if (batch.progress >= batch.processingTicks) continue;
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
            pendingOutputStackCount -= PendingBatch.countStackEntries(batch.pendingOutput);
            pendingBatches.remove(batch);
        }
        PendingBatch first = pendingBatches.peekFirst();
        setProcessingTime(first == null ? 0 : first.progress);
        setWorking(first != null);
        cachedTask = null;
        setPauseReason(PauseReason.NONE);
        setChanged();
        requestCommunicationProviderUpdate();
    }

    private void autoBuild(Player player) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
            || player.level() != level || player.distanceToSqr(worldPosition.getCenter()) > 64
            || isRemoved() || formed || !player.mayBuild() || !level.mayInteract(player, worldPosition)) return;
        var plan = MultiBlockPlacementService.preview(level, worldPosition, getBlockState(),
            NEMultiBlocks.LARGE_INTEGRATED_WORKING_STATION, 1, false);
        if (!plan.getConflictPositions().isEmpty()) {
            player.displayClientMessage(Component.translatable("gui.neoecoae.multiblock.status.conflicts_detected"), true);
            return;
        }
        if (!player.isCreative() && !MultiBlockPlacementService.hasRequiredItems(player, plan.getRequiredItems())) {
            player.displayClientMessage(Component.translatable("gui.neoecoae.multiblock.status.not_enough_items"), true);
            return;
        }
        if (!MultiBlockPlacementService.buildInstant(serverLevel, plan, serverPlayer)) return;
        rebuildMultiblock();
        if (formed) BlockUIMenuType.openUI(serverPlayer, worldPosition);
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        ItemStack card = moduleInventory.getStackInSlot(0);
        if (!card.isEmpty()) drops.add(card.copy());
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
        CPU_ROUTE("gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.cpu_route"),
        CPU_INSERT("gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.cpu_insert"),
        NETWORK_UNAVAILABLE("gui.neoecoae.large_integrated_working_station.pause.output_blocked.detail.network_unavailable"),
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
        private long craftCount;
        private long energyPerCraft;
        private int coolingTier;
        private final int energyMultiplier;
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
        private int maxParallelism;
        private int processingTicks = MAX_PROCESSING_STEPS;
        private long fePerCraft;
        private long feRemainder;
        private boolean legacyTiming = true;
        private int progress;
        /** Already-paid craft steps left over when a larger batch cannot express them as whole progress steps. */
        private long progressRemainder;
        private long thermalWorkMultiplier = 1;
        /** Temperature fallback uses 256-craft portions until this batch's overclock conditions recover. */
        private boolean segmented;
        private boolean lightningSubstituted;

        private PendingBatch(
            long craftCount,
            long energyPerCraft,
            int coolingTier,
            int energyMultiplier,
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
            this.coolingTier = coolingTier;
            this.energyMultiplier = energyMultiplier;
            this.inputTotal.addAll(inputTotal);
            this.outputTotal.addAll(outputTotal);
            this.craftingJobId = craftingJobId;
            this.recipeId = recipeId;
            this.recipe = recipe;
            this.unlockStack = unlockStack == null ? null : new GenericStack(unlockStack.what(), unlockStack.amount());
            this.createdTick = createdTick;
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("craftCount", craftCount);
            tag.putLong("energyPerCraft", energyPerCraft);
            tag.putInt("processingTicks", processingTicks);
            tag.putLong("fePerCraft", fePerCraft);
            tag.putLong("feRemainder", feRemainder);
            tag.putBoolean("legacyTiming", legacyTiming);
            tag.putInt("coolingTier", coolingTier);
            if (coolingTier > 0) {
                tag.putInt("maxParallelism", maxParallelism);
            }
            tag.putInt("energyMultiplier", energyMultiplier);
            tag.putInt("progress", progress);
            if (progressRemainder > 0) tag.putLong("progressRemainder", progressRemainder);
            if (segmented) tag.putBoolean("segmented", true);
            if (lightningSubstituted) tag.putBoolean("lightningSubstituted", true);
            tag.putLong("thermalWorkMultiplier", thermalWorkMultiplier);
            tag.putLong("createdTick", createdTick);
            if (craftingJobId != null) tag.putUUID("craftingJobId", craftingJobId);
            if (recipeId != null) tag.putString("recipeId", recipeId.toString());
            long saveStackCount = countStackEntries(inputTotal)
                + countStackEntries(outputTotal)
                + countStackEntries(pendingOutput)
                + countStackEntries(missingExtras)
                + (awaitingRecipeOutputs == null ? 0L : countStackEntries(awaitingRecipeOutputs))
                + (unlockStack == null ? 0L : 1L);
            if (saveStackCount > MAX_SAVE_STACKS) {
                if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error("Skipping oversized large workstation batch save at {}: {} stack entries",
                    createdTick, saveStackCount);
                tag.putBoolean("pendingStateTooLarge", true);
                return tag;
            }
            tag.put("inputTotal", ECOFastPathStacks.writeGenericStacks(ECOFastPathStacks.copyCounter(inputTotal)));
            tag.put("missingExtras", ECOFastPathStacks.writeGenericStacks(ECOFastPathStacks.copyCounter(missingExtras)));
            tag.put("outputTotal", ECOFastPathStacks.writeGenericStacks(ECOFastPathStacks.copyCounter(outputTotal)));
            tag.put("pendingOutput", ECOFastPathStacks.writeGenericStacks(ECOFastPathStacks.copyCounter(pendingOutput)));
            if (awaitingRecipeOutputs != null) {
                tag.put("awaitingRecipeOutputs", ECOFastPathStacks.writeGenericStacks(
                    ECOFastPathStacks.copyCounter(awaitingRecipeOutputs)));
            }
            if (returningInputs) tag.putBoolean("returningInputs", true);
            if (unlockStack != null) tag.put("unlockStack", GenericStack.writeTag(unlockStack));
            return tag;
        }

        @Nullable
        private static PendingBatch load(CompoundTag tag, long currentTick) {
            if (tag.getBoolean("pendingStateTooLarge")) {
                if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error("Discarding a large workstation batch whose persisted state exceeded the save limit");
                return null;
            }
            long craftCount = tag.getLong("craftCount");
            long energyPerCraft = tag.getLong("energyPerCraft");
            int processingTicks = tag.contains("processingTicks") ? tag.getInt("processingTicks") : MAX_PROCESSING_STEPS;
            long fePerCraft = tag.getLong("fePerCraft");
            long feRemainder = tag.getLong("feRemainder");
            boolean legacyTiming = !tag.contains("processingTicks") || tag.getBoolean("legacyTiming");
            int coolingTier = tag.contains("coolingTier", Tag.TAG_INT) ? tag.getInt("coolingTier") : 0;
            int energyMultiplier = tag.contains("energyMultiplier", Tag.TAG_INT) ? tag.getInt("energyMultiplier") : 1;
            int progress = tag.getInt("progress");
            long progressRemainder = tag.getLong("progressRemainder");
            boolean segmented = tag.getBoolean("segmented");
            LargeWorkstationOverclock profile = LargeWorkstationOverclock.fromPersisted(coolingTier, energyMultiplier);
            int savedParallelism = tag.getInt("maxParallelism");
            if (savedParallelism < 0) {
                return null;
            }
            if (profile != null && coolingTier > 0 && savedParallelism > 0) {
                profile = profile.withParallelism(savedParallelism);
            }
            // Grandfather already-owned normal batches accepted under the old 1,024 limit.
            long savedLimit = coolingTier == 0 ? 1_024 : profile == null ? 0 : profile.maxParallelism();
            if (processingTicks <= 0 || fePerCraft < 0 || feRemainder < 0 || feRemainder >= processingTicks
                || fePerCraft == 0 && feRemainder != 0 || progress == processingTicks && feRemainder != 0
                || profile == null || craftCount <= 0 || craftCount > savedLimit || energyPerCraft < 0
                || progress < 0 || progress > processingTicks
                || progressRemainder < 0 || progressRemainder >= craftCount
                || progress == processingTicks && progressRemainder != 0) {
                return null;
            }
            KeyCounter inputTotal = readCounter(tag, "inputTotal", false);
            KeyCounter outputTotal = readCounter(tag, "outputTotal", true);
            KeyCounter pendingOutput = readCounter(tag, "pendingOutput", false);
            KeyCounter missingExtras = readCounter(tag, "missingExtras", false);
            boolean awaitingModule = tag.contains("awaitingRecipeOutputs");
            KeyCounter awaitingRecipeOutputs = awaitingModule
                ? readCounter(tag, "awaitingRecipeOutputs", true) : null;
            if (inputTotal == null || outputTotal == null || pendingOutput == null || missingExtras == null
                || awaitingModule && (awaitingRecipeOutputs == null || progress != 0 || progressRemainder != 0
                    || energyPerCraft != 0 || fePerCraft != 0 || segmented
                    || !pendingOutput.isEmpty() || !missingExtras.isEmpty())
                || !segmented && (progress > 0 || progressRemainder > 0) && !missingExtras.isEmpty()
                || progress < processingTicks && inputTotal.isEmpty()
                || progress >= processingTicks && pendingOutput.isEmpty()) {
                return null;
            }
            UUID craftingJobId = tag.hasUUID("craftingJobId") ? tag.getUUID("craftingJobId") : null;
            ResourceLocation recipeId = tag.contains("recipeId", Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString("recipeId")) : null;
            GenericStack unlockStack = tag.contains("unlockStack", Tag.TAG_COMPOUND)
                ? ECOKeyFactory.readTag(tag.getCompound("unlockStack")) : null;
            long createdTick = tag.contains("createdTick", Tag.TAG_LONG)
                ? tag.getLong("createdTick") : currentTick;
            PendingBatch batch = new PendingBatch(
                craftCount, energyPerCraft, profile.coolingTier(), profile.energyMultiplier(), inputTotal, outputTotal,
                craftingJobId, recipeId, null, unlockStack, createdTick);
            batch.maxParallelism = profile.maxParallelism();
            batch.pendingOutput.addAll(pendingOutput);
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
            batch.lightningSubstituted = tag.getBoolean("lightningSubstituted");
            batch.thermalWorkMultiplier = tag.contains("thermalWorkMultiplier", Tag.TAG_LONG)
                ? Math.max(1, tag.getLong("thermalWorkMultiplier")) : 1;
            return batch;
        }

        private static long countStackEntries(KeyCounter counter) {
            long count = 0L;
            for (var entry : counter) {
                if (entry.getLongValue() > 0L) count++;
            }
            return count;
        }

        @Nullable
        private static KeyCounter readCounter(
            CompoundTag tag,
            String name,
            boolean requireNonEmpty
        ) {
            ListTag entries = tag.getList(name, Tag.TAG_COMPOUND);
            if (entries.size() > ECOBatchCraftingHelper.MAX_BATCH_STACK_ENTRIES
                || requireNonEmpty && entries.isEmpty()) return null;
            try {
                KeyCounter result = new KeyCounter();
                for (int i = 0; i < entries.size(); i++) {
                    GenericStack stack = ECOKeyFactory.readTag(entries.getCompound(i));
                    if (stack == null || stack.amount() <= 0
                        || stack.amount() > ECOBatchCraftingHelper.MAX_BATCH_STACK_AMOUNT) return null;
                    long total = result.get(stack.what());
                    if (total > ECOBatchCraftingHelper.MAX_BATCH_STACK_AMOUNT - stack.amount()) return null;
                    result.add(stack.what(), stack.amount());
                }
                return result;
            } catch (RuntimeException failure) {
                return null;
            }
        }
    }
}
