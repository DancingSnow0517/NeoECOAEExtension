package cn.dancingsnow.neoecoae.blocks.crafting;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import cn.dancingsnow.neoecoae.blocks.NEBlock;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.ModularUI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public class ECOCraftingSystem extends NEBlock<ECOCraftingSystemBlockEntity> implements BlockUIMenuType.BlockUI {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty MIRRORED = BooleanProperty.create("mirrored");
    public static final BooleanProperty NETWORK_SWITCH = BooleanProperty.create("network_switch");
    public static final BooleanProperty HIGH_ENERGY_NETWORK_SWITCH = BooleanProperty.create("high_energy_network_switch");

    public ECOCraftingSystem(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any()
            .setValue(FORMED, false)
            .setValue(FACING, Direction.NORTH)
            .setValue(MIRRORED, false)
            .setValue(NETWORK_SWITCH, false)
            .setValue(HIGH_ENERGY_NETWORK_SWITCH, false)
        );
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MIRRORED, NETWORK_SWITCH, HIGH_ENERGY_NETWORK_SWITCH);
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!isPlayerCloseEnough(level, pos, player)) {
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BlockUIMenuType.openUI(serverPlayer, pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        if (stillValid(holder)
                && holder.player.level().getBlockEntity(holder.pos) instanceof ECOCraftingSystemBlockEntity be) {
            return be.createUI(holder);
        }
        return null;
    }

    @Override
    public boolean stillValid(BlockUIMenuType.BlockUIHolder holder) {
        var level = holder.player.level();
        // The opening flag is only a client hint. The server checks its own menu binding.
        if (level.isClientSide && holder.menuData().getBoolean(ECOCraftingSystemBlockEntity.REMOTE_MENU)) {
            return level.hasChunkAt(holder.pos) && level.getBlockState(holder.pos).getBlock() == this;
        }
        return BlockUIMenuType.BlockUI.super.stillValid(holder)
                && isPlayerCloseEnough(level, holder.pos, holder.player);
    }

    public static boolean isPlayerCloseEnough(Level level, BlockPos pos, Player player) {
        return player.level() == level
            && level.getBlockState(pos).getBlock() instanceof ECOCraftingSystem
            && (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D
                // Opened from the crafting status page; the exemption ends with the menu it produced.
                || cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECORemoteMachineReach.allows(player, pos));
    }
}
