package cn.dancingsnow.neoecoae.block.entity.storage;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.events.GridPowerStorageStateChanged;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.storage.EcoEnergyCellBlock;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

/**
 * Tiered ECO Energy Cell block entity exposing {@link IAEPowerStorage} to the connected ME grid
 * when formed inside an ECO Storage Subsystem.
 */
public final class EcoEnergyCellBlockEntity extends StorageMemberBlockEntity
    implements IAEPowerStorage, IGridTickable {

    private final Supplier<EcoTierSpec> tierSupplier;

    @Persisted(key = "stored_ae")
    private double storedAe = 0.0D;

    private boolean levelSyncPending = false;

    public EcoEnergyCellBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState state,
        Supplier<EcoTierSpec> tierSupplier
    ) {
        super(type, pos, state);
        this.tierSupplier = tierSupplier;
        this.getMainNode()
            .addService(IAEPowerStorage.class, this)
            .addService(IGridTickable.class, this);
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    private boolean isFormed() {
        BlockState state = getBlockState();
        return state.hasProperty(EcoEnergyCellBlock.FORMED) && state.getValue(EcoEnergyCellBlock.FORMED);
    }

    @Override
    public double injectAEPower(double amt, Actionable mode) {
        if (!isFormed() || amt <= 0.0D) {
            return amt;
        }
        double max = getAEMaxPower();
        double space = Math.max(0.0D, max - storedAe);
        double accepted = Math.min(amt, space);
        if (mode == Actionable.MODULATE && accepted > 0.0D) {
            boolean wasEmpty = storedAe <= 0.0D;
            storedAe += accepted;
            onEnergyChanged(wasEmpty, storedAe >= max);
        }
        return amt - accepted;
    }

    @Override
    public double extractAEPower(double amt, Actionable mode, PowerMultiplier pm) {
        if (!isFormed() || amt <= 0.0D) {
            return 0.0D;
        }
        double needed = pm.multiply(amt);
        double extracted = Math.min(needed, storedAe);
        if (mode == Actionable.MODULATE && extracted > 0.0D) {
            boolean wasFull = storedAe >= getAEMaxPower();
            storedAe -= extracted;
            onEnergyChanged(storedAe <= 0.0D, wasFull);
        }
        return pm.divide(extracted);
    }

    @Override
    public double getAEMaxPower() {
        return tier().powerStorageSize();
    }

    @Override
    public double getAECurrentPower() {
        return storedAe;
    }

    @Override
    public boolean isAEPublicPowerStorage() {
        return isFormed();
    }

    @Override
    public AccessRestriction getPowerFlow() {
        return isFormed() ? AccessRestriction.READ_WRITE : AccessRestriction.NO_ACCESS;
    }

    @Override
    public int getPriority() {
        return 0;
    }

    private void onEnergyChanged(boolean notifyEmptyToggle, boolean notifyFullToggle) {
        saveChanges();
        if (notifyEmptyToggle) {
            getMainNode().ifPresent(grid -> grid.postEvent(
                new GridPowerStorageStateChanged(this, GridPowerStorageStateChanged.PowerEventType.PROVIDE_POWER)));
        }
        if (notifyFullToggle) {
            getMainNode().ifPresent(grid -> grid.postEvent(
                new GridPowerStorageStateChanged(this, GridPowerStorageStateChanged.PowerEventType.RECEIVE_POWER)));
        }
        if (!levelSyncPending) {
            levelSyncPending = true;
            getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
        }
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(4, 20, !levelSyncPending);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        levelSyncPending = false;
        updateFillLevelState();
        return TickRateModulation.SLEEP;
    }

    public void updateFillLevelState() {
        if (level == null || level.isClientSide()) {
            return;
        }
        double max = getAEMaxPower();
        int displayLevel = max <= 0.0D ? 0 : Math.clamp((int) Math.round(4.0D * storedAe / max), 0, 4);
        BlockState state = getBlockState();
        if (state.hasProperty(EcoEnergyCellBlock.LEVEL) && state.getValue(EcoEnergyCellBlock.LEVEL) != displayLevel) {
            level.setBlock(worldPosition, state.setValue(EcoEnergyCellBlock.LEVEL, displayLevel), Block.UPDATE_ALL);
        }
    }

    @Override
    public void onReady() {
        super.onReady();
        updateFillLevelState();
    }

    @Override
    public void loadCustomPersistedData(ValueInput input) {
        storedAe = Double.isFinite(storedAe) ? Math.clamp(storedAe, 0.0D, getAEMaxPower()) : 0.0D;
    }
}
