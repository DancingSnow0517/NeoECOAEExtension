package cn.dancingsnow.neoecoae.blocks.entity;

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
import cn.dancingsnow.neoecoae.achievement.ECOAdvancementService;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputRouter;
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
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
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
import net.minecraft.core.registries.BuiltInRegistries;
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
    private final LargeWorkstationModuleInventory moduleInventory = new LargeWorkstationModuleInventory(this::moduleChanged);
    /** Accepted ordinary-path batches, bounded by MAX_PENDING_BATCHES backpressure. */
    private final Deque<PendingBatch> pendingBatches = new ArrayDeque<>();
    private long taskPageRevision;
    private long pendingOutputStackCount;
    private final LargeWorkstationCoolantLookup coolantRecipes = new LargeWorkstationCoolantLookup();
    private int lastParallelLimit = -1;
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
    private boolean smartCoolingPowerPaid;
    private long smartCoolingPowerPaidTick;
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
            if (level != null) level.invalidateCapabilities(worldPosition);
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
        if (canUpdateMultiblock()) updateParallelLimit();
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
    public int getProcessingTime() {
        if (!formed) return super.getProcessingTime();
        var batch = pendingBatches.peekFirst();
        return batch == null ? 0 : batch.progress;
    }

    @Override
    public void setProcessingTime(int value) {
        if (!formed) super.setProcessingTime(value);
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
    private RecipeHolder<CoolingRecipe> getCoolingRecipeForInput() {
        return coolantRecipes.find(level, getInputTank().getFluid());
    }

    private LargeWorkstationOverclock getCurrentBatchProfile() {
        if (!overclocked) return LargeWorkstationOverclock.NORMAL;
        if (!isTemperatureEnabled()) {
            if (!activeCooling) return LargeWorkstationOverclock.NORMAL;
            RecipeHolder<CoolingRecipe> holder = getCoolingRecipeForInput();
            return LargeWorkstationOverclock.forCoolant(overclocked, activeCooling,
                holder == null ? 0 : holder.value().maxOverclock());
        }
        return LargeWorkstationOverclock.forTemperature(overclocked, temperature);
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
        double target = hasSmartCoolingModule() ? cluster.getSmartCoolingController().getTargetTemperature()
            : ECOLargeIntegratedWorkingStationInputHatchBlockEntity.DEFAULT_TARGET_TEMPERATURE;
        return Component.translatable(temperature < target ? "gui.neoecoae.smart_cooling.heating"
            : temperature > target ? "gui.neoecoae.smart_cooling.cooling" : "gui.neoecoae.smart_cooling.holding");
    }

    /** True while smart cooling is blocked by a supply problem or overheating; read-only for UI state. */
    public boolean hasSmartCoolingProblem() {
        return coolingProblemId > 0 || overheated;
    }

    private double smartCoolingOperatingPower() {
        if (!hasSmartCoolingModule() || smartCoolingPowerPaid && smartCoolingPowerPaidTick == level.getGameTime()) return 0;
        return getSmartCoolingPower();
    }

    /** Smart-cooling operating power in AE per tick at the current circulation, excluding module preheating. */
    public double getSmartCoolingPower() {
        if (!newtonSmartCooling()) return SMART_COOLING_AE_PER_TICK;
        // Pump power grows with the square of the circulation relative to the standard smart flow.
        double flow = (double) smartCoolingCoolantDemand / (COOLANT_PER_PROCESSING_TICK * SMART_COOLING_COOLANT_MULTIPLIER);
        return SMART_COOLING_AE_PER_TICK * flow * flow;
    }

    private void recordSmartCoolingPayment(double amount) {
        if (amount <= 0) return;
        smartCoolingPowerPaid = true;
        smartCoolingPowerPaidTick = level.getGameTime();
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
    @Deprecated(since = "21.3.1", forRemoval = false)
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
        if (level == null || level.isClientSide) return;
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
        RecipeHolder<CoolingRecipe> holder = getCoolingRecipeForInput();
        CoolingRecipe recipe = holder == null ? null : holder.value();
        LargeWorkstationOverclock profile = recipe == null
            ? null : LargeWorkstationOverclock.forCoolingTier(recipe.maxOverclock());
        String tier = profile == null ? "none" : switch (profile.coolingTier()) {
            case 2 -> "water";
            case 6 -> "sodium";
            case 9 -> "cryotheum";
            default -> "none";
        };
        return Component.translatable(
            "gui.neoecoae.large_integrated_working_station.coolant_tier",
            Component.translatable("gui.neoecoae.large_integrated_working_station.tier." + tier));
    }

    public Component getBatchSettingsText() {
        PendingBatch batch = pendingBatches.peekFirst();
        LargeWorkstationOverclock profile = batch != null && batch.segmented
            ? LargeWorkstationOverclock.NORMAL : batch != null
            ? LargeWorkstationOverclock.fromPersisted(batch.coolingTier, batch.energyMultiplier)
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
            reason = Component.empty();
        } else if (matches && batch.awaitingRecipeOutputs != null) {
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
        if (!isTemperatureEnabled()) updateParallelLimit();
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
        if (level != null && !level.isClientSide) moduleAppearanceId = getInstalledModuleId();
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
        if (hasSmartCoolingModule()) snapshot.putDouble("coolingTarget", cluster.getSmartCoolingController().getTargetTemperature());
        snapshot.putBoolean("temperatureEnabled", isTemperatureEnabled());
        snapshot.putBoolean("preheating", isTemperatureEnabled() && preheating);
        snapshot.putBoolean("overheated", isTemperatureEnabled() && overheated);
        snapshot.putInt("recoveryTicks", isTemperatureEnabled() ? recoveryTicks : 0);
        snapshot.putBoolean("ignoreUpgradeCards", NEConfig.largeWorkstationIgnoreUpgradeCards);
        snapshot.putInt("currentTier", isTemperatureEnabled()
            ? LargeWorkstationOverclock.forTemperature(true, temperature).coolingTier() : getCurrentBatchProfile().coolingTier());
        snapshot.putInt("coolantTier", getCoolingTierId());
        snapshot.putInt("coolantPerTick", getCoolantPerTick());
        snapshot.putDouble("temperature", isTemperatureEnabled() ? temperature : LargeWorkstationThermal.MIN_TEMPERATURE);
        snapshot.putDouble("energyMultiplier", penaltyEnergyMultiplier());
        snapshot.putDouble("speedMultiplier", penaltySpeed());
        snapshot.putDouble("parallelMultiplier", isTemperatureEnabled() ? LargeWorkstationThermal.parallelMultiplier(parallelPenaltyStep) : 1);
        var thermalRates = isTemperatureEnabled()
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
        snapshot.putLong("parallelUsed", head == null || head.awaitingRecipeOutputs != null ? 0 : head.segmented
            ? Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, head.craftCount) : head.craftCount);
        snapshot.putLong("parallelCapacity", getMaxBatchParallelism());
        var recipe = head == null || head.recipeId == null || level == null ? null
            : LargeWorkstationRecipes.getById(level, head.recipeId);
        var module = recipe == null ? LargeWorkstationModule.REGULAR : LargeWorkstationModule.fromSourceType(recipe.sourceType());
        snapshot.putString("recipeModule", module.getSerializedName());
        if (recipe != null) snapshot.putString("recipeModuleId",
            ECOWorkstationModules.fromSourceType(recipe.sourceType()).id().toString());
        snapshot.putString("module", getInstalledModule().getSerializedName());
        snapshot.putString("moduleId", getInstalledModuleId().toString());
        snapshot.putBoolean("moduleInstalled", !moduleInventory.getStackInSlot(0).isEmpty());
        snapshot.putString("pause", pauseTranslationKey());
        snapshot.putString("coolingProblem", PauseReason.values()[Math.clamp(coolingProblemId, 0, PauseReason.values().length - 1)].translationKey);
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
            if (!rebuild && progress == headProgress && status.equals(headStatus) && detail == headDetail) return snapshot;

            var entries = new ListTag();
            if (rebuild) {
                int index = 0;
                for (PendingBatch batch : pendingBatches) {
                    if (index++ < taskOffset) continue;
                    if (entries.size() >= LargeWorkstationUI.SNAPSHOT_SIZE) break;
                    entries.add(encodeUiTask(batch, batch == head));
                }
            } else {
                entries.addAll(snapshot.getList("tasks", Tag.TAG_COMPOUND));
                if (head != null) entries.set(0, encodeUiTask(head, true));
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
        if (batch.recipeId != null) entry.putString("recipeId", batch.recipeId.toString());
        entry.putInt("progress", (int) ((long) batch.progress * 200 / batch.processingTicks));
        entry.putInt("elapsedTicks", batch.progress);
        entry.putInt("processingTicks", batch.processingTicks);
        entry.putBoolean("returnable", batch.progress < batch.processingTicks);
        entry.putBoolean("current", current);
        String status = !current ? "gui.neoecoae.workstation.task_queued"
            : batch.progress >= batch.processingTicks ? "gui.neoecoae.workstation.task_output"
            : pauseTranslationKey();
        if (!current && (batch.returningInputs || batch.awaitingRecipeOutputs != null)) {
            status = (batch.returningInputs ? PauseReason.INPUT_RETURN_BLOCKED : PauseReason.MODULE_MISMATCH).translationKey;
        }
        entry.putString("status", status);
        if (current && (pauseReasonId == PauseReason.OUTPUT_BLOCKED.ordinal()
            || pauseReasonId == PauseReason.INPUT_RETURN_BLOCKED.ordinal())) {
            entry.putString("detail", OutputBlockedReason.values()[Math.clamp(outputBlockedReasonId,
                0, OutputBlockedReason.values().length - 1)].translationKey);
        }
        var source = batch.recipeId == null || level == null ? null : LargeWorkstationRecipes.getById(level, batch.recipeId);
        entry.putString("module", (source == null ? LargeWorkstationModule.REGULAR
            : LargeWorkstationModule.fromSourceType(source.sourceType())).getSerializedName());
        if (source != null) entry.putString("moduleId",
            ECOWorkstationModules.fromSourceType(source.sourceType()).id().toString());
        GenericStack output = firstPositive(batch.outputTotal);
        if (output != null) {
            entry.putLong("amount", output.amount());
            if (output.what() instanceof AEItemKey item && level != null) {
                // The icon is one stack; the batch's exact long count is synchronized separately.
                // ItemStack's codec rejects counts above 99 even when a recipe batch is much larger.
                Tag saved = item.toStack(1).saveOptional(level.registryAccess());
                if (saved instanceof CompoundTag compound) entry.put("item", compound);
            } else if (output.what() instanceof AEFluidKey fluid && level != null) {
                Tag saved = fluid.toStack(1).saveOptional(level.registryAccess());
                if (saved instanceof CompoundTag compound) entry.put("fluid", compound);
            }
        }
        return entry;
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

    private int getCoolingTierId() {
        RecipeHolder<CoolingRecipe> holder = getCoolingRecipeForInput();
        return holder == null ? 0 : holder.value().maxOverclock();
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
        if (holder == null) return null;
        batch.recipeId = holder.id();
        taskPageRevision++;
        batch.recipe = holder.value();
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
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        data.putLong("processingFeBuffer", processingFeBuffer);
        data.putDouble("processingFeCredit", processingFeCredit);
        data.putBoolean("fePreferred", fePreferred);
        data.put("workstationModule", moduleInventory.serializeNBT(registries));
        CompoundTag thermal = new CompoundTag();
        LargeWorkstationThermal.save(thermalState(), thermal);
        data.put("largeWorkstationThermal", thermal);
        if (pendingPowerRefund > 0.0D) data.putDouble("pendingPowerRefund", pendingPowerRefund);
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
        if (overheated) preheating = false;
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
        if (task == null) return Component.translatable("gui.neoecoae.large_integrated_working_station.recipe_empty");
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
        if (!formed) return super.tickingRequest(node, ticksSinceLastCall);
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
                if (entry.getLongValue() > 0L && patternInputs.contains(key.dropSecondary())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Validate the entire input/output contract before taking ownership of CPU inputs. */
    public boolean acceptPattern(IPatternDetails pattern, KeyCounter[] holders, boolean commit) {
        if (commit && !canAcceptPattern()) return false;
        PendingBatch batch = createPendingBatch(pattern, holders, 1L, null, pattern.getPrimaryOutput(), commit);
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
            pattern.getPrimaryOutput(),
            true);
        if (batch == null) return false;
        enqueueBatch(batch, inputTotal);
        return true;
    }

    private void enqueueBatch(PendingBatch batch, @Nullable KeyCounter[] consumedInputs) {
        ECOCraftingJobLifecycle.retainForRecovery(level, batch.craftingJobId);
        pendingBatches.addLast(batch);
        taskPageRevision++;
        if (consumedInputs != null) {
            for (KeyCounter counter : consumedInputs) {
                if (counter != null) counter.clear();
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
            // A partially refunded batch no longer owns its full input contract; it may only finish refunding.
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
            if (thermal && (locked == null || !locked.isTemperatureReady(temperature))) {
                // Keep one ownership ledger and spend its already-paid work on 256-craft portions.
                batch.segmented = true;
                setChanged();
            }
        }

        boolean restoreBatch = batch.segmented && batch.coolingTier > 0
            && getCurrentBatchProfile().coolingTier() >= batch.coolingTier;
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
            DevWorkstationProbe.speedSkip(this, temperature);
            setPauseReason(PauseReason.NONE);
            return TickRateModulation.URGENT;
        }

        CoolingTickPlan legacyCooling = null;
        if (!thermal && batch.coolingTier > 0 && !batch.segmented) {
            legacyCooling = prepareLegacyCoolingTick(batch.coolingTier);
            if (legacyCooling == null) return TickRateModulation.SLOWER;
        }

        long completedWork = batch.progress * batch.craftCount + batch.progressRemainder;
        long portionCount = Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, batch.craftCount);
        long portionWork = portionCount * batch.processingTicks;
        long work = batch.segmented
            ? Math.min(Math.max(0L, portionWork - completedWork), (batch.legacyTiming ? (long) getParallelism() : 1L) * portionCount)
            : (long) advance * batch.craftCount - batch.progressRemainder;
        double energyPerCraft = batch.energyPerCraft * penaltyEnergyMultiplier();
        double operatingPower = smartCoolingOperatingPower();
        double required = energyPerCraft * work / batch.processingTicks + operatingPower;
        IEnergySource source = processingEnergySource(required);

        double available = source.extractAEPower(required, Actionable.SIMULATE, PowerMultiplier.CONFIG);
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
            paymentSource = processingEnergySource(required, billedFlux);
            required = paymentSource.requiredAE;
        } catch (IllegalArgumentException | ArithmeticException invalidConversion) {
            setPauseReason(PauseReason.POWER_MISSING);
            return TickRateModulation.SLOWER;
        }
        if (!Double.isFinite(required)
            || paymentSource.extractAEPower(required, Actionable.SIMULATE, PowerMultiplier.CONFIG) + 0.001D < required) {
            setPauseReason(PauseReason.POWER_MISSING);
            return TickRateModulation.SLOWER;
        }
        CoolingTickPlan coolantPayment = legacyCooling;
        LargeWorkstationTickPayment.Result payment = LargeWorkstationTickPayment.commit(
            paymentSource,
            required,
            () -> coolantPayment == null || consumeCoolingTick(coolantPayment),
            amount -> refundProcessingPower(paymentSource, amount)
        );
        if (payment != LargeWorkstationTickPayment.Result.PAID) {
            setPauseReason(payment == LargeWorkstationTickPayment.Result.POWER_MISSING
                ? PauseReason.POWER_MISSING : PauseReason.COOLANT_OUTPUT_BLOCKED);
            return TickRateModulation.SLOWER;
        }

        DevWorkstationProbe.processing(this, temperature, batch.energyPerCraft * work / batch.processingTicks,
            energyPerCraft * work / batch.processingTicks, operatingPower, smartCoolingCoolantDemand, flux.amount(), billedFlux,
            required, paymentSource.networkPaid + paymentSource.localPaid, paymentSource.fluxPaid, batch.craftCount,
            penalizedParallelism(getCurrentBatchProfile()), getCurrentBatchProfile().maxParallelism(), parallelPenaltyStep,
            thermal && overclocked ? work : 0);
        batch.feRemainder = flux.remainder();
        if (thermal) spendSpeedCredit();
        paymentSource.recordUsage();
        recordUiEnergy(required);
        recordSmartCoolingPayment(operatingPower);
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
            setPauseReason(PauseReason.NONE);
            if (!isCounterEmpty(batch.pendingOutput) && deliverBatchOutputs(batch)
                && batch.progress >= batch.processingTicks) removeFirstBatch(batch);
            setChanged();
            return TickRateModulation.URGENT;
        }
        batch.progress += advance;
        batch.progressRemainder = 0;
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
            double ratio = PowerUnit.AE.convertTo(PowerUnit.FE, PowerMultiplier.CONFIG.multiply(1));
            if (!Double.isFinite(ratio) || ratio <= 0) throw new IllegalArgumentException("Invalid FE conversion");
            requiredFe = BigDecimal.valueOf(ae).multiply(BigDecimal.valueOf(ratio)).add(BigDecimal.valueOf(fe));
            requiredAE = ae + WorkstationEnergy.aeEquivalent(fe).doubleValue();
            IGrid grid = getMainNode().getGrid();
            network = grid == null ? null : grid.getEnergyService();
            storage = grid == null || !WorkstationFluxEnergy.available() ? null : grid.getStorageService().getInventory();
        }

        @Override
        public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
            if (!Double.isFinite(amount) || amount <= 0) return 0;
            // All workstation callers use CONFIG. Keep the source contract valid for other multipliers as well.
            BigDecimal ratio = BigDecimal.valueOf(PowerUnit.AE.convertTo(PowerUnit.FE, multiplier.multiply(1)));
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
                : Math.clamp(WorkstationFluxEnergy.extract(storage, missing, mode, IActionSource.ofMachine(ECOLargeIntegratedWorkingStationBlockEntity.this)), 0, missing);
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
            if (level != null) uiFluxUsage.record(level.getGameTime(), fluxPaid + PowerUnit.AE.convertTo(PowerUnit.FE, localPaid));
        }
    }

    /** Fill from ready, equivalent owned work within the same job without replaying paid progress. */
    private void refillPendingBatch(PendingBatch batch) {
        if (batch.segmented) return;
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
            if (!consecutive && !canPowerRefilledStep(batch, batch.craftCount + taken)) continue;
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
                inputPortion = scaleCounter(inputsPerCraft, taken);
                outputPortion = scaleCounter(outputsPerCraft, taken);
                ownedInputs = addCountersExact(batch.inputTotal, inputPortion);
                ownedOutputs = addCountersExact(batch.outputTotal, outputPortion);
            } catch (ArithmeticException overflow) {
                break;
            }
            // Compatibility inputs must be fully owned before any of this task joins progressed work.
            // A partial withdrawal stays on its original queued task and is saved/refunded there.
            if (!acquireExtraInputs(next)) break;
            // Matrix substitution can change the physical input contract while acquiring extras.
            // Keep that task separate instead of merging the previously calculated EHV portion.
            if (!sameCounter(inputsPerCraft, divideCounter(next.inputTotal, next.craftCount))) break;

            long completedWork = batch.progress * batch.craftCount + batch.progressRemainder;
            batch.craftCount += taken;
            batch.coolingTier = profile.coolingTier();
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
                for (var entry : inputPortion) next.inputTotal.remove(entry.getKey(), entry.getLongValue());
                for (var entry : outputPortion) next.outputTotal.remove(entry.getKey(), entry.getLongValue());
            }
            changed = true;
        }
        if (changed) {
            cachedTask = null;
            taskPageRevision++;
            setChanged();
        }
    }

    /** Read-only admission for out-of-order refills: preserve a runnable head when its larger step cannot be paid. */
    private boolean canPowerRefilledStep(PendingBatch batch, long count) {
        long paidWork = batch.progress * batch.craftCount + batch.progressRemainder;
        int progress = (int) (paidWork / count);
        int advance = Math.min(batch.legacyTiming ? getParallelism() : 1, batch.processingTicks - progress);
        long work = (long) advance * count - paidWork % count;
        double required = batch.energyPerCraft * penaltyEnergyMultiplier() * work / batch.processingTicks
            + smartCoolingOperatingPower();
        try {
            long flux = penalizedFlux(LargeWorkstationProcessing.fluxPayment(batch.fePerCraft, work,
                batch.processingTicks, batch.feRemainder).amount());
            var source = processingEnergySource(required, flux);
            return Double.isFinite(source.requiredAE) && source.extractAEPower(source.requiredAE,
                Actionable.SIMULATE, PowerMultiplier.CONFIG) + 0.001D >= source.requiredAE;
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
        KeyCounter inputs = counterPortion(addCountersExact(batch.inputTotal, batch.missingExtras), count, batch.craftCount);
        KeyCounter outputs = counterPortion(batch.outputTotal, count, batch.craftCount);
        for (var entry : inputs) batch.inputTotal.remove(entry.getKey(), entry.getLongValue());
        for (var entry : outputs) batch.outputTotal.remove(entry.getKey(), entry.getLongValue());
        taskPageRevision++;
        addBatchOutputs(batch, outputs);
        batch.craftCount -= count;
        batch.progress = (int) (remainingPaidWork / batch.craftCount);
        batch.progressRemainder = remainingPaidWork % batch.craftCount;
        cachedTask = null;
    }

    private static long portionAmount(long amount, long count, long totalCount) {
        // Avoid multiplying a possibly long-sized ingredient total by the portion size.
        return amount / totalCount * count + amount % totalCount * count / totalCount;
    }

    private static KeyCounter counterPortion(KeyCounter total, long count, long totalCount) {
        KeyCounter result = new KeyCounter();
        for (var entry : total) {
            long amount = portionAmount(entry.getLongValue(), count, totalCount);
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

    private void refundProcessingPower(IEnergySource source, double amount) {
        if (source instanceof ProcessingEnergySource payment) {
            payment.refund();
            return;
        }
        refundRawPower(source, PowerMultiplier.CONFIG.multiply(amount));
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
        boolean changed = temperature != next.temperature() || overheated != next.overheated()
            || recoveryTicks != next.recoveryTicks();
        temperature = next.temperature();
        overheated = next.overheated();
        recoveryTicks = next.recoveryTicks();
        parallelPenaltyStep = LargeWorkstationThermal.parallelStep(parallelPenaltyStep, temperature);
        if (overheated) preheating = false;
        if (changed) setChanged();
        if (formed) updateParallelLimit();
    }

    /** Runs independently of AE2's adaptive processing scheduler, including paused and idle machines. */
    public void tickThermal(Level tickLevel, BlockPos pos, BlockState state) {
        if (tickLevel.isClientSide) return;
        long probe = DevWorkstationProbe.start(this);
        tickThermalBody(tickLevel);
        DevWorkstationProbe.tickTime(this, true, probe);
    }

    private void tickThermalBody(Level tickLevel) {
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
            }
            coolingProblemId = 0;
            if (formed) updateParallelLimit();
            return;
        }
        if (!formed) {
            settleThermalTick(tickLevel.getGameTime(), 0, 0, 0, false);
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
                preheatFraction = Math.clamp(paid / LargeWorkstationThermal.PREHEAT_AE_PER_TICK, 0, fraction);
            }
        }
        int coolingTier = 0;
        boolean consumed = false;
        coolingProblemId = 0;
        if (activeCooling && !preheating && temperature > LargeWorkstationThermal.MIN_TEMPERATURE) {
            RecipeHolder<CoolingRecipe> holder = getCoolingRecipeForInput();
            // Only the real cryotheum fluid can clear the safety latch, even with custom cooling recipes.
            boolean recoveryFluid = ResourceLocation.fromNamespaceAndPath("neoecoae", "cryotheum_solution")
                .equals(BuiltInRegistries.FLUID.getKey(getInputTank().getFluid().getFluid()));
            if (!overheated || recoveryFluid) {
                CoolingTickPlan plan = prepareCoolingTick(holder);
                if (plan != null && consumeCoolingTick(plan)) {
                    coolingTier = overheated ? 9 : holder.value().maxOverclock();
                    consumed = true;
                }
            }
        }
        settleThermalTick(tickLevel.getGameTime(), processingLoad, preheatFraction, coolingTier, consumed);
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
        var result = LargeWorkstationThermal.step(before, processingLoad, 0, 0, false);
        boolean regulated = false;
        double regulatedTarget = Double.NaN;
        int regulatedTier = 0;
        int regulatedCoolant = -1;
        preheating = false;
        coolingProblemId = PauseReason.NONE.ordinal();
        RecipeHolder<CoolingRecipe> holder = getCoolingRecipeForInput();
        if (!getMainNode().isActive()) {
            coolingProblemId = PauseReason.POWER_MISSING.ordinal();
        } else if (holder == null) {
            coolingProblemId = PauseReason.COOLANT_MISSING.ordinal();
        } else if (LargeWorkstationOverclock.forCoolingTier(holder.value().maxOverclock()) == null) {
            coolingProblemId = PauseReason.COOLANT_TIER_LOW.ordinal();
        } else if (overheated && !ResourceLocation.fromNamespaceAndPath("neoecoae", "cryotheum_solution")
            .equals(BuiltInRegistries.FLUID.getKey(getInputTank().getFluid().getFluid()))) {
            coolingProblemId = PauseReason.COOLANT_TIER_LOW.ordinal();
        } else {
            var regulation = LargeWorkstationThermal.regulate(before, processingLoad,
                cluster.getSmartCoolingController().getTargetTemperature(), holder.value().maxOverclock(),
                COOLANT_PER_PROCESSING_TICK * SMART_COOLING_COOLANT_MULTIPLIER);
            smartCoolingCoolantDemand = regulation.coolantAmount();
            // MEDIUM holds and heats without circulating coolant; EASY always circulates its minimum.
            boolean circulates = regulation.coolantAmount() > 0;
            CoolingTickPlan coolant = circulates ? prepareCoolingTick(holder, regulation.coolantAmount()) : null;
            if (!circulates || coolant != null) {
                double required = smartCoolingOperatingPower() + smartPreheatPower(before, regulation.result());
                ProcessingEnergySource source = processingEnergySource(required);
                if (source.extractAEPower(required, Actionable.SIMULATE, PowerMultiplier.CONFIG) + 0.001D < required) {
                    coolingProblemId = PauseReason.POWER_MISSING.ordinal();
                } else {
                    var payment = LargeWorkstationTickPayment.commit(source, required,
                        () -> coolant == null || consumeCoolingTick(coolant), amount -> refundProcessingPower(source, amount));
                    if (payment == LargeWorkstationTickPayment.Result.PAID) {
                        source.recordUsage();
                        recordUiEnergy(required);
                        recordSmartCoolingPayment(required);
                        result = regulation.result();
                        preheating = result.preheatHeat() > 0;
                        regulated = true;
                        regulatedTarget = cluster.getSmartCoolingController().getTargetTemperature();
                        regulatedTier = holder.value().maxOverclock();
                        regulatedCoolant = regulation.coolantAmount();
                    } else {
                        coolingProblemId = (payment == LargeWorkstationTickPayment.Result.POWER_MISSING
                            ? PauseReason.POWER_MISSING : PauseReason.COOLANT_OUTPUT_BLOCKED).ordinal();
                    }
                }
            }
        }
        DevWorkstationProbe.smartThermal(this, before, processingLoad, regulated, regulatedTarget, regulatedTier,
            regulatedCoolant, result.state());
        uiThermalUsage.record(level.getGameTime(), before, result);
        applyThermalState(result.state());
    }

    /** MEDIUM smart preheating pays the manual preheat price; EASY's flat operating power already covers it. */
    private double smartPreheatPower(LargeWorkstationThermal.State before, LargeWorkstationThermal.TickResult result) {
        if (!newtonSmartCooling() || result.preheatHeat() <= 0) return 0;
        double fullTick = LargeWorkstationThermal.preheatPerSecond(before.temperature()) / LargeWorkstationThermal.TICKS_PER_SECOND;
        return LargeWorkstationThermal.PREHEAT_AE_PER_TICK * Math.min(1, result.preheatHeat() / fullTick);
    }

    private void settleThermalTick(long tick, double processingLoad, double preheatFraction, int coolingTier, boolean consumed) {
        var before = thermalState();
        var result = LargeWorkstationThermal.step(before, processingLoad, preheatFraction, coolingTier, consumed);
        DevWorkstationProbe.manualThermal(this, before, processingLoad, preheatFraction, coolingTier, consumed, result.state());
        uiThermalUsage.record(tick, before, result);
        applyThermalState(result.state());
    }

    @Nullable
    private CoolingTickPlan prepareLegacyCoolingTick(int requiredTier) {
        if (!activeCooling) {
            setPauseReason(PauseReason.COOLING_DISABLED);
            return null;
        }
        RecipeHolder<CoolingRecipe> holder = getCoolingRecipeForInput();
        if (holder != null && holder.value().maxOverclock() < requiredTier) {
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
    private CoolingTickPlan prepareCoolingTick(@Nullable RecipeHolder<CoolingRecipe> holder) {
        return prepareCoolingTick(holder, getCoolantPerTick());
    }

    @Nullable
    private CoolingTickPlan prepareCoolingTick(@Nullable RecipeHolder<CoolingRecipe> holder, int coolantPerTick) {
        if (holder == null) {
            coolingProblemId = PauseReason.COOLANT_MISSING.ordinal();
            return null;
        }
        CoolingRecipe recipe = holder.value();
        LargeWorkstationOverclock current = LargeWorkstationOverclock.forCoolingTier(recipe.maxOverclock());
        if (current == null) {
            coolingProblemId = PauseReason.COOLANT_TIER_LOW.ordinal();
            return null;
        }
        if (getInputTank().getFluidAmount() < coolantPerTick) {
            coolingProblemId = PauseReason.COOLANT_INSUFFICIENT.ordinal();
            return null;
        }

        LargeWorkstationCoolingOutput.Plan output = coolingOutput.plan(
            holder.id(), recipe.output(), recipe.inputAmount(), recipe.outputAmount(), coolantPerTick);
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
        DevWorkstationProbe.coolant(this, drained.getFluid(), coolantPerTick);
        return true;
    }

    private void removeFirstBatch(PendingBatch batch) {
        if (pendingBatches.peekFirst() != batch) return;
        pendingBatches.removeFirst();
        taskPageRevision++;
        if (!pendingBatches.isEmpty()) {
            setWorking(true);
        }
        cachedTask = null;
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
        if (getInstalledModule() == LargeWorkstationModule.LIGHTNING_TECH) {
            LargeWorkstationExtraInputs.prepareLightningSubstitution(batch.missingExtras, batch.inputTotal, storage, source,
                segmented ? Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, batch.craftCount) : batch.craftCount,
                batch.craftCount, this::setChanged);
        }
        if (segmented) {
            boolean complete = true;
            for (GenericStack extra : counterEntries(batch.missingExtras)) {
                long owned = batch.inputTotal.get(extra.what());
                long target = portionAmount(Math.addExact(owned, extra.amount()),
                    Math.min(LargeWorkstationOverclock.BASE_PARALLELISM, batch.craftCount), batch.craftCount);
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
        return LargeWorkstationExtraInputs.acquire(batch.missingExtras, batch.inputTotal,
            storage, source, this::setChanged);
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
        if (!batch.returningInputs) {
            batch.returningInputs = true;
            taskPageRevision++;
        }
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
        if (!formed || level == null) return null;
        LargeWorkstationOverclock profile = preferInstalledModule ? getCurrentBatchProfile() : LargeWorkstationOverclock.NORMAL;
        if (!profile.acceptsCraftCount(craftCount) || craftCount > penalizedParallelism(profile)) return null;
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
            ? LargeWorkstationRecipes.findScaled(level, perCraftInputs, outputPerCraft, getInstalledModuleId()) : null;
        boolean awaitingModule = preferInstalledModule && match == null;
        if (match == null) match = LargeWorkstationRecipes.findScaled(level, perCraftInputs, outputPerCraft);
        if (match == null) return null;

        KeyCounter remainderTotal = collectRemainderTotals(pattern, holders);
        if (remainderTotal == null) return null;
        KeyCounter outputTotal;
        try {
            outputTotal = addCountersExact(scaleCounter(outputPerCraft, craftCount), remainderTotal);
        } catch (ArithmeticException overflow) {
            return null;
        }
        if (isCounterEmpty(outputTotal)) return null;
        PendingBatch batch = new PendingBatch(
            craftCount, 0, profile.coolingTier(), profile.energyMultiplier(), totalInputs, outputTotal,
            craftingJobId, match.recipe().id(), match.recipe().display(), unlockStack, level.getGameTime());
        // Temporary runtime override; preserve recipe durations shown by JEI/EMI.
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
        var match = LargeWorkstationRecipes.findScaled(level, perCraftInputs, batch.awaitingRecipeOutputs,
            getInstalledModuleId());
        if (match == null || !configureBatchRecipe(batch, perCraftInputs, match)) return false;
        batch.awaitingRecipeOutputs = null;
        taskPageRevision++;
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
            if (amount <= 0L) return null;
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

    @Nullable
    private static KeyCounter collectInputTotals(IPatternDetails pattern, @Nullable KeyCounter[] holders) {
        KeyCounter result = new KeyCounter();
        if (holders != null) {
            for (KeyCounter holder : holders) {
                if (holder != null) result.addAll(holder);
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
            result.add(possible[0].what(), Math.multiplyExact(possible[0].amount(), input.getMultiplier()));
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
        List<GenericStack> outputs = pattern.getOutputs();
        if (outputs == null || outputs.isEmpty()) return null;
        for (GenericStack output : outputs) {
            if (output == null || output.what() == null || output.amount() <= 0L) return null;
            result.add(output.what(), output.amount());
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
                result.add(remainder, entry.getLongValue() / templateAmount);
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

    private static KeyCounter scaleCounter(KeyCounter source, long multiplier) {
        KeyCounter result = new KeyCounter();
        for (var entry : source) {
            result.add(entry.getKey(), Math.multiplyExact(entry.getLongValue(), multiplier));
        }
        return result;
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
            pendingBatches.remove(batch);
            taskPageRevision++;
        }
        refreshAfterBatchReturn();
        setPauseReason(PauseReason.NONE);
        setChanged();
    }

    private void refreshAfterBatchReturn() {
        if (!formed) return;
        setWorking(!pendingBatches.isEmpty());
        cachedTask = null;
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

        private CompoundTag save(HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            tag.putLong("craftCount", craftCount);
            tag.putLong("energyPerCraft", energyPerCraft);
            tag.putInt("processingTicks", processingTicks);
            tag.putLong("fePerCraft", fePerCraft);
            tag.putLong("feRemainder", feRemainder);
            tag.putBoolean("legacyTiming", legacyTiming);
            tag.putInt("coolingTier", coolingTier);
            tag.putInt("energyMultiplier", energyMultiplier);
            tag.putInt("progress", progress);
            if (progressRemainder > 0) tag.putLong("progressRemainder", progressRemainder);
            if (segmented) tag.putBoolean("segmented", true);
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
            tag.put("inputTotal", ECOFastPathStacks.writeGenericStacks(registries, ECOFastPathStacks.copyCounter(inputTotal)));
            tag.put("missingExtras", ECOFastPathStacks.writeGenericStacks(registries, ECOFastPathStacks.copyCounter(missingExtras)));
            tag.put("outputTotal", ECOFastPathStacks.writeGenericStacks(registries, ECOFastPathStacks.copyCounter(outputTotal)));
            tag.put("pendingOutput", ECOFastPathStacks.writeGenericStacks(registries, ECOFastPathStacks.copyCounter(pendingOutput)));
            if (awaitingRecipeOutputs != null) {
                tag.put("awaitingRecipeOutputs", ECOFastPathStacks.writeGenericStacks(registries,
                    ECOFastPathStacks.copyCounter(awaitingRecipeOutputs)));
            }
            if (returningInputs) tag.putBoolean("returningInputs", true);
            if (unlockStack != null) tag.put("unlockStack", GenericStack.writeTag(registries, unlockStack));
            return tag;
        }

        @Nullable
        private static PendingBatch load(CompoundTag tag, HolderLookup.Provider registries, long currentTick) {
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
            KeyCounter inputTotal = readCounter(registries, tag, "inputTotal", false);
            KeyCounter outputTotal = readCounter(registries, tag, "outputTotal", true);
            KeyCounter pendingOutput = readCounter(registries, tag, "pendingOutput", false);
            KeyCounter missingExtras = readCounter(registries, tag, "missingExtras", false);
            boolean awaitingModule = tag.contains("awaitingRecipeOutputs");
            KeyCounter awaitingRecipeOutputs = awaitingModule
                ? readCounter(registries, tag, "awaitingRecipeOutputs", true) : null;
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
                ? ECOKeyFactory.readTag(registries, tag.getCompound("unlockStack")) : null;
            long createdTick = tag.contains("createdTick", Tag.TAG_LONG)
                ? tag.getLong("createdTick") : currentTick;
            PendingBatch batch = new PendingBatch(
                craftCount, energyPerCraft, profile.coolingTier(), profile.energyMultiplier(), inputTotal, outputTotal,
                craftingJobId, recipeId, null, unlockStack, createdTick);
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
            HolderLookup.Provider registries,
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
                    GenericStack stack = ECOKeyFactory.readTag(registries, entries.getCompound(i));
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
