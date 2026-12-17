package cn.dancingsnow.neoecoae.blocks.entity;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEFluidKey;
import appeng.api.storage.StorageHelper;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.all.NERecipeTypes;
import cn.dancingsnow.neoecoae.blocks.ECOLargeIntegratedWorkingStationSmartCoolingModule;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.gui.common.FluidHatchUI;
import cn.dancingsnow.neoecoae.gui.workstation.SmartCoolingModuleUI;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEIntegratedWorkingStationClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEIntegratedWorkingStationCluster;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import cn.dancingsnow.neoecoae.util.ECOLongFluidResourceHandler;
import cn.dancingsnow.neoecoae.util.ECOSingleFluidHandler;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.EnumSet;
import java.util.Set;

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

    public boolean isSmartCoolingModule() {
        return getBlockState().getBlock() instanceof ECOLargeIntegratedWorkingStationSmartCoolingModule;
    }

    /** Smart-cooling target in kelvin. */
    public double getTargetTemperature() { return targetTemperature; }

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
        returnUnmarkedCoolant = selected.isEmpty() && storage.getAmountAsLong(0) > 0;
        setChanged();
        markForUpdate();
    }

    private final ECOSingleFluidHandler storage = new ECOSingleFluidHandler(
        isSmartCoolingModule() ? SMART_COOLING_CAPACITY : CAPACITY, this::onFluidChanged) {
        @Override
        public boolean isValid(int index, FluidResource resource) {
            return !resource.isEmpty() && isCoolant(resource.toStack(1));
        }
    };

    private void onFluidChanged() {
        setChanged();
        markForUpdate();
        notifyController();
    }

    ResourceHandler<FluidResource> getInternalFluidHandler() { return storage; }

    public ResourceHandler<FluidResource> getFluidResourceHandler() { return storage; }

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
        if (level == null || fluid.isEmpty()) return false;
        for (var holder : appeng.crafting.RecipeAccess.byType(level, NERecipeTypes.COOLING.get())) {
            if (holder.value().input().ingredient().test(fluid)) return true;
        }
        return false;
    }

    private void notifyController() {
        if (getCluster() != null && getCluster().getController() != null) {
            getCluster().getController().onChangeTankFromHatch();
        }
    }

    private final AdjacentFluidHandlers adjacentFluid = new AdjacentFluidHandlers();

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        if (isSmartCoolingModule()) {
            long now = level.getGameTime();
            if (now >= nextCoolantPullTick) {
                nextCoolantPullTick = now + SMART_COOLING_PULL_INTERVAL;
                pullNetworkCoolant();
            }
            return;
        }
        int space = CAPACITY - storage.getAmountAsInt(0);
        if (space <= 0) return;
        var cluster = getCluster();
        for (Direction face : Direction.values()) {
            BlockPos neighborPos = pos.relative(face);
            if (!server.hasChunkAt(neighborPos) || cluster != null && cluster.containsBlockEntity(server.getBlockEntity(neighborPos))) {
                continue;
            }
            ResourceHandler<FluidResource> source = adjacentFluid.get(server, pos, face);
            if (source != null) {
                try (Transaction transaction = Transaction.openRoot()) {
                    if (ResourceHandlerUtil.move(source, storage, fluid -> true, space, transaction) > 0) {
                        transaction.commit();
                        return;
                    }
                }
            }
        }
    }

    private void pullNetworkCoolant() {
        if (returnUnmarkedCoolant && storage.getAmountAsLong(0) == 0) {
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
        var source = IActionSource.ofMachine(this);
        var current = storage.getResource(0);
        if (!current.isEmpty() && (returnUnmarkedCoolant || !current.matches(markedCoolant))) {
            // Return old stock before changing type, including when the mark was cleared.
            // A partial or rejected return must remain in the tank for the next attempt.
            int offered = storage.getAmountAsInt(0);
            long returned = inventory.insert(AEFluidKey.of(current), offered, Actionable.MODULATE, source);
            if (returned == 0) return;
            try (var transaction = Transaction.openRoot()) {
                if (returned < 0 || returned > offered || storage.extract(0, current, (int) returned, transaction) != returned) {
                    throw new IllegalStateException("Cannot reconcile AE2 coolant return: " + returned + " of " + offered);
                }
                transaction.commit();
            }
            if (storage.getAmountAsLong(0) > 0) return;
        }
        if (returnUnmarkedCoolant) {
            returnUnmarkedCoolant = false;
            setChanged();
        }
        if (markedCoolant.isEmpty() || !controller.isActiveCooling()) return;
        int threshold = Math.clamp(NEConfig.smartCoolingRefillThresholdPercent, 1, 100);
        if (storage.getAmountAsLong(0) * 100 >= (long) SMART_COOLING_CAPACITY * threshold) return;
        AEFluidKey selected = ECOKeyFactory.fluid(markedCoolant);
        var resource = selected.toResource();
        int space;
        try (var simulation = Transaction.openRoot()) {
            space = storage.insert(0, resource, SMART_COOLING_CAPACITY, simulation);
        }
        if (space <= 0) return;
        long extracted = StorageHelper.poweredExtraction(grid.getEnergyService(), inventory, selected, space, source);
        if (extracted == 0) return;
        try (var transaction = Transaction.openRoot()) {
            if (extracted < 0 || extracted > space || storage.insert(0, resource, (int) extracted, transaction) != extracted) {
                throw new IllegalStateException("Cannot reconcile AE2 coolant extraction: " + extracted + " of " + space);
            }
            transaction.commit();
        }
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        if (isSmartCoolingModule()) return SmartCoolingModuleUI.create(holder, this);
        return FluidHatchUI.createFluidHatchUI(
            holder, getFluidResourceHandler(), "block.neoecoae.large_integrated_working_station_input_hatch", true, true);
    }

    @Override
    public void saveAdditional(ValueOutput data) {
        super.saveAdditional(data);
        storage.serialize(data);
        data.putDouble("targetKelvin", targetTemperature);
        data.store("markedCoolant", FluidStack.OPTIONAL_CODEC, markedCoolant);
        data.putBoolean("returnUnmarkedCoolant", returnUnmarkedCoolant);
    }

    @Override
    public void loadTag(ValueInput input) {
        super.loadTag(input);
        var marked = ECOLongFluidResourceHandler.readOptionalFluid(input, "markedCoolant");
        storage.deserialize(input);
        var keys = input.keySet();
        // Saves before the kelvin scale stored an integer 0–99 percentage under "targetTemperature".
        double target = keys.contains("targetKelvin") ? input.getDoubleOr("targetKelvin", 0.0)
            : keys.contains("targetTemperature") ? LargeWorkstationThermal.fromLegacyPercent(input.getIntOr("targetTemperature", 0))
            : DEFAULT_TARGET_TEMPERATURE;
        targetTemperature = Double.isFinite(target) ? Math.clamp(target, LargeWorkstationThermal.MIN_TEMPERATURE,
            LargeWorkstationThermal.maxTargetTemperature()) : DEFAULT_TARGET_TEMPERATURE;
        // Old saves keep their real buffer but require an explicit mark before any new extraction.
        markedCoolant = marked.isEmpty() ? FluidStack.EMPTY : marked.copyWithAmount(1);
        returnUnmarkedCoolant = input.getBooleanOr("returnUnmarkedCoolant",
            markedCoolant.isEmpty() && storage.getAmountAsLong(0) > 0);
        nextCoolantPullTick = 0;
    }
}
