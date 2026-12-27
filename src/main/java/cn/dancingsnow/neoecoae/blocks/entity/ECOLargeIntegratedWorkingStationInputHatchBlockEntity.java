package cn.dancingsnow.neoecoae.blocks.entity;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.storage.StorageHelper;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import java.util.EnumSet;
import java.util.Set;
import cn.dancingsnow.neoecoae.blocks.ECOLargeIntegratedWorkingStationSmartCoolingModule;
import cn.dancingsnow.neoecoae.gui.common.FluidHatchUI;
import cn.dancingsnow.neoecoae.gui.workstation.SmartCoolingModuleUI;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEIntegratedWorkingStationClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEIntegratedWorkingStationCluster;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class ECOLargeIntegratedWorkingStationInputHatchBlockEntity
    extends NEBlockEntity<NEIntegratedWorkingStationCluster, ECOLargeIntegratedWorkingStationInputHatchBlockEntity> {
    public static final int CAPACITY = 1_024_000;
    public static final int SMART_COOLING_CAPACITY = 16_384_000;
    public static final int SMART_COOLING_PULL_INTERVAL = 200;
    /** Default smart-cooling target in kelvin (75 °C). */
    public static final double DEFAULT_TARGET_TEMPERATURE = LargeWorkstationThermal.ZERO_CELSIUS + 75;
    private double targetTemperature = DEFAULT_TARGET_TEMPERATURE;
    private FluidStack markedCoolant = FluidStack.EMPTY;
    private boolean returnUnmarkedCoolant;
    private long nextCoolantPullTick;
    private final LargeWorkstationCoolantLookup coolantRecipes = new LargeWorkstationCoolantLookup();
    private final AdjacentFluidHandlers adjacentFluids = new AdjacentFluidHandlers();
    private NEIntegratedWorkingStationCluster fluidTopology;
    private int internalFluidFaces;

    public boolean isSmartCoolingModule() {
        return getBlockState().getBlock() instanceof ECOLargeIntegratedWorkingStationSmartCoolingModule;
    }

    /** Smart-cooling target in kelvin. */
    public double getTargetTemperature() {
        // A live change to EASY can lower the limit below the configured MEDIUM target.
        return Math.min(targetTemperature, LargeWorkstationThermal.maxTargetTemperature());
    }

    public void setTargetTemperature(double target) {
        if (!Double.isFinite(target)) return;
        double bounded = Math.clamp(target, LargeWorkstationThermal.MIN_TEMPERATURE,
            LargeWorkstationThermal.maxTargetTemperature());
        if (targetTemperature != bounded) {
            targetTemperature = bounded;
            setChanged();
            markForUpdate();
            notifyController();
        }
    }

    public FluidStack getMarkedCoolant() { return markedCoolant.copy(); }

    boolean acceptsManualCoolant(FluidStack fluid) {
        return !returnUnmarkedCoolant && (markedCoolant.isEmpty()
            || FluidStack.isSameFluidSameComponents(fluid, markedCoolant));
    }

    public void setMarkedCoolant(FluidStack fluid) {
        if (!fluid.isEmpty() && !isCoolant(fluid)) return;
        FluidStack selected = fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(1);
        if (FluidStack.matches(markedCoolant, selected)) return;
        markedCoolant = selected;
        returnUnmarkedCoolant = selected.isEmpty() && !tank.isEmpty();
        setChanged();
        markForUpdate();
    }

    public final FluidTank tank = new FluidTank(isSmartCoolingModule() ? SMART_COOLING_CAPACITY : CAPACITY, this::isCoolant) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            markForUpdate();
            notifyController();
        }
    };

    public ECOLargeIntegratedWorkingStationInputHatchBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState blockState
    ) {
        super(type, pos, blockState, NEIntegratedWorkingStationClusterCalculator::new);
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return formed && cluster != null ? cluster.getInternalConnections(this) : EnumSet.noneOf(Direction.class);
    }

    @Override
    public AECableType getCableConnectionType(Direction side) {
        return AECableType.NONE;
    }

    private boolean isCoolant(FluidStack fluid) {
        return level != null && coolantRecipes.find(level.getRecipeManager(), fluid) != null;
    }

    private void notifyController() {
        if (getCluster() != null && getCluster().getController() != null) {
            getCluster().getController().onChangeTankFromHatch();
        }
    }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (isSmartCoolingModule()) {
            long now = level.getGameTime();
            if (now >= nextCoolantPullTick) {
                nextCoolantPullTick = now + SMART_COOLING_PULL_INTERVAL;
                pullNetworkCoolant();
            }
            return;
        }
        if (tank.getSpace() <= 0) return;
        var cluster = getCluster();
        if (cluster != null && cluster.isDestroyed()) cluster = null;
        if (fluidTopology != cluster) {
            fluidTopology = cluster;
            internalFluidFaces = cluster == null ? 0 : AdjacentFluidHandlers.mask(cluster.getInternalConnections(this));
        }
        for (int faces = adjacentFluids.candidateFaces(serverLevel) & ~internalFluidFaces; faces != 0; faces &= faces - 1) {
            var face = AdjacentFluidHandlers.firstFace(faces);
            IFluidHandler source = adjacentFluids.get(serverLevel, pos, face);
            if (source != null
                && !FluidUtil.tryFluidTransfer(tank, source, tank.getCapacity(), true).isEmpty()) {
                return;
            }
        }
    }

    private void pullNetworkCoolant() {
        if (returnUnmarkedCoolant && tank.isEmpty()) {
            returnUnmarkedCoolant = false;
            setChanged();
        }
        if (markedCoolant.isEmpty() && !returnUnmarkedCoolant) return;
        var cluster = getCluster();
        if (cluster == null || cluster.getController() == null || !getMainNode().isActive()) return;
        var controller = cluster.getController();
        var grid = getMainNode().getGrid();
        if (grid == null) return;
        var inventory = grid.getStorageService().getInventory();
        if (!tank.isEmpty() && (returnUnmarkedCoolant
            || !FluidStack.isSameFluidSameComponents(tank.getFluid(), markedCoolant))) {
            // Return old stock before changing type, including when the mark was cleared.
            // A partial or rejected return must remain in the tank for the next attempt.
            long returned = inventory.insert(ECOKeyFactory.fluid(tank.getFluid()), tank.getFluidAmount(),
                Actionable.MODULATE, IActionSource.ofMachine(this));
            if (returned > 0) tank.drain((int) returned, IFluidHandler.FluidAction.EXECUTE);
            if (!tank.isEmpty()) return;
        }
        if (returnUnmarkedCoolant) {
            returnUnmarkedCoolant = false;
            setChanged();
        }
        if (markedCoolant.isEmpty() || !controller.isActiveCooling() || tank.getSpace() <= 0) return;
        int threshold = Math.clamp(cn.dancingsnow.neoecoae.config.NEConfig.smartCoolingRefillThresholdPercent, 1, 100);
        if ((long) tank.getFluidAmount() * 100 >= (long) tank.getCapacity() * threshold) return;
        AEFluidKey selected = ECOKeyFactory.fluid(markedCoolant);
        int space = tank.fill(selected.toStack(tank.getSpace()), IFluidHandler.FluidAction.SIMULATE);
        if (space <= 0) return;
        long extracted = StorageHelper.poweredExtraction(grid.getEnergyService(), inventory, selected,
            space, IActionSource.ofMachine(this));
        // The local tank cannot change during this server-thread operation; only commit the amount actually extracted.
        if (extracted > 0) tank.fill(selected.toStack((int) extracted), IFluidHandler.FluidAction.EXECUTE);
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        if (isSmartCoolingModule()) return SmartCoolingModuleUI.create(holder, this);
        return FluidHatchUI.createFluidHatchUI(
            holder, tank, "block.neoecoae.large_integrated_working_station_input_hatch", true, true);
    }

    @Override
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        tank.writeToNBT(registries, data);
        data.putDouble("targetKelvin", targetTemperature);
        data.put("markedCoolant", markedCoolant.saveOptional(registries));
        data.putBoolean("returnUnmarkedCoolant", returnUnmarkedCoolant);
    }

    @Override
    public void loadTag(CompoundTag data, HolderLookup.Provider registries) {
        super.loadTag(data, registries);
        tank.readFromNBT(registries, data);
        // Saves before the kelvin scale stored an integer 0–99 percentage under "targetTemperature".
        double target = data.contains("targetKelvin") ? data.getDouble("targetKelvin")
            : data.contains("targetTemperature") ? LargeWorkstationThermal.fromLegacyPercent(data.getInt("targetTemperature"))
            : DEFAULT_TARGET_TEMPERATURE;
        targetTemperature = Double.isFinite(target) ? Math.clamp(target, LargeWorkstationThermal.MIN_TEMPERATURE,
            LargeWorkstationThermal.maxTargetTemperature()) : DEFAULT_TARGET_TEMPERATURE;
        // Old saves keep their real buffer but require an explicit mark before any new extraction.
        markedCoolant = FluidStack.parseOptional(registries, data.getCompound("markedCoolant"));
        if (!markedCoolant.isEmpty()) markedCoolant.setAmount(1);
        returnUnmarkedCoolant = data.contains("returnUnmarkedCoolant") ? data.getBoolean("returnUnmarkedCoolant")
            : markedCoolant.isEmpty() && !tank.isEmpty();
        nextCoolantPullTick = 0;
    }
}
