package cn.dancingsnow.neoecoae.blocks.entity.computation;

import cn.dancingsnow.neoecoae.api.computation.ECOComputationCells;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationDrive;
import cn.dancingsnow.neoecoae.items.ECOComputationCellItem;
import cn.dancingsnow.neoecoae.util.CellHostItemHandler;
import cn.dancingsnow.neoecoae.util.ICellHost;
import cn.dancingsnow.neoecoae.util.ServerTaskUtil;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.RequireRerender;
import com.lowdragmc.lowdraglib2.syncdata.holder.blockentity.ISyncPersistRPCBlockEntity;
import com.lowdragmc.lowdraglib2.syncdata.storage.FieldManagedStorage;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockParts;

public class ECOComputationDriveBlockEntity
    extends cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity<cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster, ECOComputationDriveBlockEntity> implements ISyncPersistRPCBlockEntity, ICellHost {

    @Getter
    private final FieldManagedStorage syncStorage = new FieldManagedStorage(this);

    @DescSynced
    @Persisted
    @RequireRerender
    private ItemStack cellStack = ItemStack.EMPTY;

    @DescSynced
    @RequireRerender
    private boolean formedState;

    @Getter
    @Setter
    @DescSynced
    @RequireRerender
    private boolean isLowerDrive = false;

    @Setter
    @Getter
    @DescSynced
    @RequireRerender
    @Nullable
    private BlockPos ownerBlockPos;

    @Setter
    @Getter
    @DescSynced
    @Nullable
    private IECOTier tier = null;

    @Getter
    private final CellHostItemHandler itemHandler = new CellHostItemHandler(this);

    public ECOComputationDriveBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState, cn.dancingsnow.neoecoae.multiblock.calculator.NEComputationClusterCalculator::new);
    }

    @Override
    @Nullable
    public ItemStack getCellStack() {
        return cellStack == null || cellStack.isEmpty() ? null : cellStack;
    }

    @Override
    public void setCellStack(@Nullable ItemStack cellStack) {
        if (cellStack != null && !isItemValid(cellStack)) return;
        this.cellStack = cellStack == null ? ItemStack.EMPTY : cellStack;
        boolean hasCell = !this.cellStack.isEmpty();
        if (getLevel() != null) {
            getLevel().setBlockAndUpdate(getBlockPos(), getBlockState().setValue(ECOComputationDrive.HAS_CELL, hasCell));
        }
        if (this.cluster != null) {
            this.cluster.recalculateRemainingStorage();
        }
        setChanged();
    }

    @Override
    public void notifyPersistence() {
        if (level instanceof ServerLevel serverLevel) {
            ServerTaskUtil.executeIfServerRunning(serverLevel, () -> {
                setChanged();
                markForUpdate();
            });
        }
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        if (!cellStack.isEmpty()) {
            drops.add(cellStack);
        }
    }

    @Override
    public boolean isFormed() {
        return formedState;
    }

    @Override
    public void setFormed(boolean formed) {
        this.formedState = formed;
        setChanged();
    }

    public boolean resolveLowerDrive(Level level) {
        var context = ECOMultiblockParts.context(level, getBlockPos());
        var below = ECOMultiblockParts.context(level, getBlockPos().below());
        boolean transmitter = ECOMultiblockParts.matches(below,
            ECOMultiblockParts.Role.TRANSMITTER, below.state().is(NEBlocks.COMPUTATION_TRANSMITTER));
        return ECOMultiblockParts.driveRow(context, transmitter ? ECOMultiblockParts.DriveRow.UPPER
            : ECOMultiblockParts.DriveRow.LOWER) == ECOMultiblockParts.DriveRow.LOWER;
    }

    @Override
    public void updateState(boolean updateExposed) {
        if (isServerStopping() || isMultiblockReplacementInProgress()) {
            return;
        }
        super.updateState(updateExposed);
        formedState = cluster != null;
        if (cluster != null) {
            cluster.reclassifyDrive(this);
            ECOComputationSystemBlockEntity controller = cluster.getController();
            if (controller != null) {
                tier = controller.getTier();
                ownerBlockPos = controller.getBlockPos();
            } else {
                tier = null;
                ownerBlockPos = null;
            }
        } else {
            tier = null;
            ownerBlockPos = null;
        }
    }

    @Override
    public void disconnect(boolean update) {
        super.disconnect(update);
        isLowerDrive = false;
        setChanged();
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return ECOComputationCells.describe(stack) != null;
    }
}
