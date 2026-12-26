package cn.dancingsnow.neoecoae.block.entity;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import cn.dancingsnow.neoecoae.config.NEServerConfig;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/**
 * Smart Cooling Controller for the Large Integrated Working Station.
 * Inherits external-cable rejection and internal AE2 grid linking from {@link LargeWorkstationMemberBlockEntity}.
 */
public final class LargeWorkstationSmartCoolingBlockEntity extends LargeWorkstationMemberBlockEntity {
    public static final double DEFAULT_TARGET_KELVIN = WorkstationThermal.ZERO_CELSIUS + 80.0;
    public static final int DEFAULT_CIRCULATION = WorkstationThermal.COOLANT_PER_TICK;

    private boolean enabled = true;
    private double targetKelvin = DEFAULT_TARGET_KELVIN;
    private int circulation = DEFAULT_CIRCULATION;
    private FluidResource markedCoolant = FluidResource.EMPTY;

    public LargeWorkstationSmartCoolingBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode().setIdlePowerUsage(1.0);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled != enabled) {
            this.enabled = enabled;
            saveChanges();
            wakeController();
        }
    }

    public double targetKelvin() {
        return targetKelvin;
    }

    public void setTargetKelvin(double kelvin) {
        double max = WorkstationThermal.maxTargetTemperature(WorkstationThermal.activeDifficulty());
        double clamped = Double.isFinite(kelvin)
            ? Math.clamp(kelvin, WorkstationThermal.MIN_TEMPERATURE, max)
            : DEFAULT_TARGET_KELVIN;
        if (Double.compare(this.targetKelvin, clamped) != 0) {
            this.targetKelvin = clamped;
            saveChanges();
            wakeController();
        }
    }

    public int circulation() {
        return circulation;
    }

    public void setCirculation(int circulation) {
        int clamped = Math.clamp(circulation, WorkstationThermal.COOLANT_PER_TICK, 16_000);
        if (this.circulation != clamped) {
            this.circulation = clamped;
            saveChanges();
            wakeController();
        }
    }

    public FluidResource markedCoolant() {
        return markedCoolant;
    }

    public void setMarkedCoolant(FluidResource fluid) {
        if (!this.markedCoolant.equals(fluid)) {
            this.markedCoolant = fluid;
            saveChanges();
            wakeController();
        }
    }

    public boolean needsRefill(@Nullable LargeWorkstationInputHatchBlockEntity inputHatch) {
        if (!enabled || markedCoolant.isEmpty() || inputHatch == null) {
            return false;
        }
        var tank = inputHatch.internalTank();
        FluidResource existing = tank.getResource(0);
        if (!existing.isEmpty() && !existing.equals(markedCoolant)) {
            return false;
        }
        long capacity = tank.getCapacityAsLong(0, markedCoolant);
        long thresholdAmount = capacity * NEServerConfig.smartCoolingRefillThresholdPercent() / 100L;
        return tank.getAmountAsLong(0) < thresholdAmount;
    }

    private void wakeController() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller != null) {
            controller.wakeGrid();
        }
    }

    /**
     * Pulls marked coolant from the controller's ME storage into {@code inputHatch} when below refill threshold.
     */
    public void tryRefillFromNetwork(
        IGrid grid,
        IActionSource source,
        LargeWorkstationInputHatchBlockEntity inputHatch
    ) {
        if (!enabled || markedCoolant.isEmpty()) {
            return;
        }
        var tank = inputHatch.internalTank();
        long capacity = tank.getCapacityAsLong(0, markedCoolant);
        long current = tank.getAmountAsLong(0);
        FluidResource existing = tank.getResource(0);
        if (!existing.isEmpty() && !existing.equals(markedCoolant)) {
            return;
        }
        int thresholdPct = NEServerConfig.smartCoolingRefillThresholdPercent();
        long thresholdAmount = capacity * thresholdPct / 100L;
        if (current >= thresholdAmount) {
            return;
        }

        int missing = (int) Math.min(Integer.MAX_VALUE, capacity - current);
        if (missing <= 0) {
            return;
        }
        AEFluidKey key = AEFluidKey.of(markedCoolant);
        long available = grid.getStorageService().getInventory()
            .extract(key, missing, Actionable.SIMULATE, source);
        if (available <= 0L) {
            return;
        }
        int toMove = (int) Math.min(missing, available);
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = tank.insert(0, markedCoolant, toMove, tx);
            if (inserted <= 0) {
                return;
            }
            long extracted = grid.getStorageService().getInventory()
                .extract(key, inserted, Actionable.MODULATE, source);
            if (extracted == inserted) {
                tx.commit();
            } else if (extracted > 0L) {
                // Conserve fluids: return partial extraction to ME storage if mismatch occurs.
                grid.getStorageService().getInventory().insert(key, extracted, Actionable.MODULATE, source);
            }
        }
    }

    @Override
    public void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("enabled", enabled);
        output.putDouble("target_kelvin", targetKelvin);
        output.putInt("circulation", circulation);
        if (!markedCoolant.isEmpty()) {
            output.store("marked_coolant", FluidResource.CODEC, markedCoolant);
        }
    }

    @Override
    public void loadTag(ValueInput input) {
        super.loadTag(input);
        enabled = input.getBooleanOr("enabled", true);
        setTargetKelvin(input.getDoubleOr("target_kelvin", DEFAULT_TARGET_KELVIN));
        setCirculation(input.getIntOr("circulation", DEFAULT_CIRCULATION));
        markedCoolant = input.read("marked_coolant", FluidResource.CODEC).orElse(FluidResource.EMPTY);
    }
}
