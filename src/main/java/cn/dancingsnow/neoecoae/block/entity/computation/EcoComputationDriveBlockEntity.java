package cn.dancingsnow.neoecoae.block.entity.computation;

import cn.dancingsnow.neoecoae.api.computation.IEcoComputationCellItem;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationTransmitterBlock;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.RequireRerender;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;
import org.jspecify.annotations.Nullable;

/**
 * Single-bay ECO Computation Drive holding one {@link IEcoComputationCellItem} Flash Crystal Matrix
 * backed by a NeoForge {@link ItemStackResourceHandler} exposed via {@code Capabilities.Item.BLOCK}.
 */
public final class EcoComputationDriveBlockEntity extends ComputationMemberBlockEntity {
    private ItemStack cellStack = ItemStack.EMPTY;

    @Persisted(key = "cell")
    @DescSynced
    @RequireRerender
    private final DriveCellHandler cellHandler = new DriveCellHandler();

    @DescSynced
    @RequireRerender
    private boolean lowerDrive = false;

    @DescSynced
    @RequireRerender
    private int hostTierLevel = 0;

    public EcoComputationDriveBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public ItemStackResourceHandler cellHandler() {
        return cellHandler;
    }

    public ItemStack cellStack() {
        return cellStack;
    }

    public boolean isLowerDrive() {
        return lowerDrive;
    }

    public int hostTierLevel() {
        return hostTierLevel;
    }

    public boolean isFormedMounted() {
        return controllerPos() != null && hostTierLevel > 0;
    }

    public void updateRenderMetadata(boolean lower, int tierLevel) {
        if (this.lowerDrive != lower || this.hostTierLevel != tierLevel) {
            this.lowerDrive = lower;
            this.hostTierLevel = tierLevel;
            markForUpdate();
        }
    }

    public boolean resolveIsLowerDrive() {
        if (level == null) {
            return lowerDrive;
        }
        return !(level.getBlockState(worldPosition.below()).getBlock() instanceof EcoComputationTransmitterBlock);
    }

    public boolean canInsertCell(ItemStack stack) {
        return cellStack.isEmpty() && !stack.isEmpty() && IEcoComputationCellItem.of(stack) != null;
    }

    public void setCellStack(ItemStack next) {
        this.cellStack = next.isEmpty() ? ItemStack.EMPTY : next.copyWithCount(1);
        onCellChanged();
    }

    public long computationBytes(@Nullable EcoTierSpec hostTier) {
        IEcoComputationCellItem cell = IEcoComputationCellItem.of(cellStack);
        if (cell == null) {
            return 0L;
        }
        if (hostTier != null && !hostTier.supportsComponentTier(cell.tier())) {
            return 0L;
        }
        return cell.computationBytes(cellStack);
    }

    public boolean hasMaxTierCell() {
        IEcoComputationCellItem cell = IEcoComputationCellItem.of(cellStack);
        return cell != null && cell.tier().level() >= 3;
    }

    @Override
    protected void onControllerChanged(@Nullable BlockPos previous, @Nullable BlockPos current) {
        if (current == null) {
            updateRenderMetadata(false, 0);
        }
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        if (!cellStack.isEmpty()) {
            drops.add(cellStack.copy());
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        cellStack = ItemStack.EMPTY;
    }

    private void onCellChanged() {
        setChanged();
        markForUpdate();
        EcoComputationSystemBlockEntity controller = findController();
        if (controller != null) {
            controller.onDriveContentsChanged();
        }
    }

    private final class DriveCellHandler extends ItemStackResourceHandler {
        @Override
        protected ItemStack getStack() {
            return cellStack;
        }

        @Override
        protected void setStack(ItemStack stack) {
            cellStack = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        }

        @Override
        protected int getCapacity(ItemResource resource) {
            return 1;
        }

        @Override
        public boolean isValid(ItemResource resource) {
            return !resource.isEmpty() && IEcoComputationCellItem.of(resource.toStack(1)) != null;
        }

        @Override
        protected void onRootCommit(ItemStack originalState) {
            onCellChanged();
        }
    }
}
