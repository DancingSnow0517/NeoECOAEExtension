package cn.dancingsnow.neoecoae.block.crafting;

import cn.dancingsnow.neoecoae.block.EcoEntityBlock;
import cn.dancingsnow.neoecoae.block.entity.crafting.CraftingMemberBlockEntity;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jspecify.annotations.Nullable;

/**
 * Optional L9 Crafting Network Switch module (Normal ×2 or High-Energy ×8) installed beside the
 * crafting controller to logically pool 2-8 hosts on the same frequency and ME grid.
 */
public final class EcoCraftingNetworkSwitchBlock extends EcoEntityBlock {
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;

    private final boolean highEnergy;

    public EcoCraftingNetworkSwitchBlock(Properties properties, boolean highEnergy) {
        super(properties.noOcclusion());
        this.highEnergy = highEnergy;
        registerDefaultState(getStateDefinition().any().setValue(FORMED, false));
    }

    public boolean isHighEnergy() {
        return highEnergy;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORMED);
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
            EcoCraftingSystemBlock.tryFormAround(serverLevel, pos);
        }
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CraftingMemberBlockEntity(
            highEnergy
                ? CraftingContent.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH_BE.get()
                : CraftingContent.CRAFTING_NETWORK_SWITCH_BE.get(),
            pos,
            state
        );
    }
}
