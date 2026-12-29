package cn.dancingsnow.neoecoae.block.entity.crafting;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingThread;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * ECO - FX Worker and FX Monitor Core block entity.
 * Hosts one physical {@link EcoCraftingThread} execution lane ticking via AE2's sleep-aware
 * {@link IGridTickable}.
 */
public final class EcoCraftingWorkerBlockEntity extends CraftingMemberBlockEntity implements IGridTickable {
    private final EcoCraftingThread thread = new EcoCraftingThread();
    private final IActionSource actionSource = IActionSource.ofMachine(this);
    private final EcoCraftingThread.ExecutionContext executionContext = new WorkerExecutionContext();

    /**
     * Displayed item for {@code FX_MONITOR_CORE} BER rendering only; mutated solely on batch start/finish.
     */
    @DescSynced
    private ItemStack monitorDisplayItem = ItemStack.EMPTY;

    @DescSynced
    private long monitorDisplayAmount = 0L;

    public EcoCraftingWorkerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
            .setIdlePowerUsage(64.0D)
            .addService(IGridTickable.class, this);
    }

    public boolean isMonitor() {
        return getBlockState().getBlock() instanceof EcoCraftingWorkerBlock wb && wb.isMonitor();
    }

    public boolean isWorking() {
        return thread.isBusy();
    }

    public boolean isAvailableForDispatch() {
        if (isRemoved() || !thread.isFree()) {
            return false;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        return controller != null && controller.isMultiblockFormed() && controller.batchPerWorkerCapacity() > 0;
    }

    public long queuedCraftCount() {
        return thread.craftCount();
    }

    public @Nullable GenericStack displayedOutput() {
        return thread.displayedOutput();
    }

    public ItemStack monitorDisplayItem() {
        return monitorDisplayItem;
    }

    public long monitorDisplayAmount() {
        return monitorDisplayAmount;
    }

    public EcoCraftingThread.Snapshot threadSnapshot() {
        return thread.snapshot();
    }

    public boolean matchesPattern(IPatternDetails pattern) {
        return thread.matchesPattern(pattern);
    }

    public boolean pushPattern(IMolecularAssemblerSupportedPattern pattern, KeyCounter[] inputHolder) {
        if (!isAvailableForDispatch()) {
            return false;
        }
        return thread.pushPattern(pattern, inputHolder, executionContext);
    }

    public boolean startBatch(List<GenericStack> outputs, List<GenericStack> inputs, long count, boolean virtual) {
        return startBatch(null, outputs, inputs, count, virtual);
    }

    public boolean startBatch(
        @Nullable AEItemKey patternDefinition,
        List<GenericStack> outputs,
        List<GenericStack> inputs,
        long count,
        boolean virtual
    ) {
        if (!isAvailableForDispatch()) {
            return false;
        }
        return thread.startBatch(patternDefinition, outputs, inputs, count, virtual, executionContext);
    }

    private void syncVisualState() {
        if (level == null || level.isClientSide() || isRemoved()) {
            return;
        }
        boolean working = thread.isBusy();
        BlockState current = level.getBlockState(worldPosition);
        if (current.hasProperty(EcoCraftingWorkerBlock.WORKING)
            && current.getValue(EcoCraftingWorkerBlock.WORKING) != working) {
            level.setBlock(worldPosition, current.setValue(EcoCraftingWorkerBlock.WORKING, working), Block.UPDATE_CLIENTS);
        }

        if (isMonitor()) {
            GenericStack displayed = thread.displayedOutput();
            ItemStack nextItem = displayed != null && displayed.what() instanceof AEItemKey itemKey
                ? itemKey.toStack(1)
                : ItemStack.EMPTY;
            long nextAmount = displayed != null ? displayed.amount() : 0L;
            if (!ItemStack.isSameItemSameComponents(monitorDisplayItem, nextItem)
                || monitorDisplayAmount != nextAmount) {
                monitorDisplayItem = nextItem;
                monitorDisplayAmount = nextAmount;
                markForUpdate();
            }
        }
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 10, !thread.isBusy());
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!thread.isBusy()) {
            syncVisualState();
            return TickRateModulation.SLEEP;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller != null && controller.isMultiblockFormed()) {
            return thread.tick(executionContext, ticksSinceLastCall);
        }
        return thread.tickOutputOnly(executionContext);
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        drops.addAll(thread.drainDropsOnBreak());
    }

    @Override
    public void saveCustomPersistedData(ValueOutput out, boolean forDrop) {
        super.saveCustomPersistedData(out, forDrop);
        if (!forDrop) {
            thread.save(out);
        }
    }

    @Override
    public void loadCustomPersistedData(ValueInput in) {
        super.loadCustomPersistedData(in);
        thread.load(in);
    }

    @Override
    public void onReady() {
        super.onReady();
        syncVisualState();
        if (thread.isBusy()) {
            wakeGrid();
        }
    }

    private final class WorkerExecutionContext implements EcoCraftingThread.ExecutionContext {
        @Override
        public @Nullable Level level() {
            return EcoCraftingWorkerBlockEntity.this.level;
        }

        @Override
        public @Nullable MEStorage networkStorage() {
            IGrid grid = getMainNode().getGrid();
            return grid == null ? null : grid.getStorageService().getInventory();
        }

        @Override
        public @Nullable IEnergyService energyService() {
            IGrid grid = getMainNode().getGrid();
            return grid == null ? null : grid.getEnergyService();
        }

        @Override
        public IActionSource actionSource() {
            return actionSource;
        }

        @Override
        public boolean isActiveCooling() {
            EcoCraftingSystemBlockEntity controller = findController();
            return controller != null && controller.isActiveCooling();
        }

        @Override
        public boolean isFullVirtualCraftingMode() {
            EcoCraftingSystemBlockEntity controller = findController();
            return controller != null && controller.isFullVirtualCraftingMode();
        }

        @Override
        public int effectiveOverclock() {
            EcoCraftingSystemBlockEntity controller = findController();
            return controller == null ? 0 : controller.capabilitySnapshot().effectiveOverclock();
        }

        @Override
        public int executionOverclock() {
            EcoCraftingSystemBlockEntity controller = findController();
            return controller == null ? 0 : controller.capabilitySnapshot().executionOverclock();
        }

        @Override
        public int powerMultiplier() {
            EcoCraftingSystemBlockEntity controller = findController();
            if (controller != null && controller.isOverclocked() && !controller.isActiveCooling()) {
                return controller.tier().overclockedPowerMultiplier();
            }
            return 1;
        }

        @Override
        public boolean tryConsumeCoolant(int amount, int requiredOverclock) {
            EcoCraftingSystemBlockEntity controller = findController();
            return controller != null && controller.tryConsumeCoolant(amount, requiredOverclock);
        }

        @Override
        public boolean tryStartVirtualLaneTick() {
            EcoCraftingSystemBlockEntity controller = findController();
            return controller != null && controller.tryStartVirtualLaneTick();
        }

        @Override
        public void onThreadStateChanged() {
            setChanged();
        }

        @Override
        public void onBatchStarted() {
            syncVisualState();
            EcoCraftingSystemBlockEntity controller = findController();
            if (controller != null) {
                controller.onWorkerStateChanged();
            }
            wakeGrid();
        }

        @Override
        public void onBatchFinished() {
            syncVisualState();
            EcoCraftingSystemBlockEntity controller = findController();
            if (controller != null) {
                controller.onWorkerStateChanged();
            }
        }
    }
}
