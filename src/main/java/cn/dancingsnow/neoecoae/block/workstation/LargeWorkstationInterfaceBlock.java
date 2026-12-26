package cn.dancingsnow.neoecoae.block.workstation;

import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.workstation.LargeWorkstationInterfaceMenu;
import cn.dancingsnow.neoecoae.ui.workstation.LargeWorkstationInterfacePanel;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Smart Pattern Bus / ME Interface block for the 3x2x2 Large Integrated Working Station.
 */
public final class LargeWorkstationInterfaceBlock extends Block implements EntityBlock, BlockUIMenuType.BlockUI {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;

    public LargeWorkstationInterfaceBlock(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(getStateDefinition().any()
            .setValue(FACING, Direction.NORTH)
            .setValue(FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORMED);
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
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel && !oldState.is(state.getBlock())) {
            IntegratedWorkingStationBlock.tryFormLargeAround(serverLevel, pos);
        }
    }

    @Override
    protected void neighborChanged(
        BlockState state,
        Level level,
        BlockPos pos,
        Block neighborBlock,
        @Nullable Orientation orientation,
        boolean movedByPiston
    ) {
        if (level.getBlockEntity(pos) instanceof LargeWorkstationInterfaceBlockEntity iface) {
            iface.updateRedstoneState();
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
        if (!(level.getBlockEntity(pos) instanceof LargeWorkstationInterfaceBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BlockUIMenuType.openUI(serverPlayer, pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockUIMenuType.BlockUIHolder createUIHolder(Player player, BlockPos pos, BlockState state) {
        if (!player.level().isClientSide()
            && player.level().getBlockEntity(pos) instanceof LargeWorkstationInterfaceBlockEntity iface) {
            return LargeWorkstationInterfaceMenu.holder(
                this,
                player,
                pos,
                state,
                iface.getUpgrades(),
                iface.patternInventory(),
                iface::unlockedPatternSlots
            );
        }
        return BlockUIMenuType.BlockUI.super.createUIHolder(player, pos, state);
    }

    @Override
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        if (holder.player.level().getBlockEntity(holder.pos) instanceof LargeWorkstationInterfaceBlockEntity iface) {
            return LargeWorkstationInterfacePanel.create(iface, holder.player);
        }
        return ModularUI.of(UI.empty(), holder.player);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LargeWorkstationInterfaceBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE_BE.get(),
            pos,
            state
        );
    }
}
