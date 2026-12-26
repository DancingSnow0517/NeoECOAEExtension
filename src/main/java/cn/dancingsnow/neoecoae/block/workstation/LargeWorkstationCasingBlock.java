package cn.dancingsnow.neoecoae.block.workstation;

import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationCasingBlockEntity;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Casing block for the 3x2x2 Large Integrated Working Station.
 * Hides its individual block model ({@link #FORMED}) once formed so the controller's unified 3x2x2 model
 * renders cleanly, while keeping full collision, selection, and top-corner AE/FE power pass-through.
 */
public final class LargeWorkstationCasingBlock extends Block implements EntityBlock {
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;

    public LargeWorkstationCasingBlock(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(getStateDefinition().any().setValue(FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORMED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(FORMED) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(FORMED) ? 1.0F : super.getShadeBrightness(state, level, pos);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return state.getValue(FORMED);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel && !oldState.is(state.getBlock())) {
            IntegratedWorkingStationBlock.tryFormLargeAround(serverLevel, pos);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        BlockHitResult hitResult
    ) {
        if (level.getBlockEntity(pos) instanceof LargeWorkstationCasingBlockEntity casing) {
            LargeIntegratedWorkingStationBlockEntity controller = casing.findController();
            if (controller != null) {
                if (player instanceof ServerPlayer serverPlayer) {
                    BlockUIMenuType.openUI(serverPlayer, controller.getBlockPos());
                    return InteractionResult.CONSUME;
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LargeWorkstationCasingBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING_BE.get(),
            pos,
            state
        );
    }
}
