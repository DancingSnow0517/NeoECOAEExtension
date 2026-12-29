package cn.dancingsnow.neoecoae.blocks.computation;

import cn.dancingsnow.neoecoae.api.computation.ECOComputationCells;
import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import cn.dancingsnow.neoecoae.blocks.NEBlock;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationDriveBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public class ECOComputationDrive extends NEBlock<ECOComputationDriveBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public ECOComputationDrive(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any()
            .setValue(FORMED, false)
            .setValue(FACING, Direction.NORTH)
        );
    }

    @Override
    protected InteractionResult useItemOn(
            ItemStack heldItem,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit
    ) {
        if (ECOComputationCells.describe(heldItem) == null
                || !(level.getBlockEntity(pos) instanceof ECOComputationDriveBlockEntity drive)
                || drive.getCellStack() != null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!drive.tryInsertCell(heldItem)) {
            return InteractionResult.FAIL;
        }

        if (!player.isCreative()) {
            heldItem.shrink(1);
            if (heldItem.isEmpty()) {
                player.setItemInHand(hand, ItemStack.EMPTY);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (!(level.getBlockEntity(pos) instanceof ECOComputationDriveBlockEntity drive)) {
            return InteractionResult.PASS;
        }
        var cell = drive.getCellStack();
        if (cell == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!drive.canExtractCell()) {
            return InteractionResult.FAIL;
        }

        drive.setCellStack(null);
        if (drive.getCellStack() != null) {
            return InteractionResult.FAIL;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, cell);
        return InteractionResult.CONSUME;
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }
}
