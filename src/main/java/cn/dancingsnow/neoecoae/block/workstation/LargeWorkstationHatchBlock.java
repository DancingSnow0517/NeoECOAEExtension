package cn.dancingsnow.neoecoae.block.workstation;

import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationMemberBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationOutputHatchBlockEntity;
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
 * Fluid/coolant input or output hatch block for the Large Integrated Working Station.
 */
public final class LargeWorkstationHatchBlock extends Block implements EntityBlock {
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;

    public enum Kind {
        INPUT,
        OUTPUT
    }

    private final Kind kind;

    public LargeWorkstationHatchBlock(Properties properties, Kind kind) {
        super(properties.noOcclusion());
        this.kind = kind;
        registerDefaultState(getStateDefinition().any().setValue(FORMED, false));
    }

    public Kind kind() {
        return kind;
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
        if (level.getBlockEntity(pos) instanceof LargeWorkstationMemberBlockEntity member) {
            LargeIntegratedWorkingStationBlockEntity controller = member.findController();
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
        return switch (kind) {
            case INPUT -> new LargeWorkstationInputHatchBlockEntity(
                WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH_BE.get(),
                pos,
                state
            );
            case OUTPUT -> new LargeWorkstationOutputHatchBlockEntity(
                WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH_BE.get(),
                pos,
                state
            );
        };
    }
}
