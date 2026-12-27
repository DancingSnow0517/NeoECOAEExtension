package cn.dancingsnow.neoecoae.block.crafting;

import cn.dancingsnow.neoecoae.block.EcoEntityBlock;
import cn.dancingsnow.neoecoae.block.entity.crafting.CraftingMemberBlockEntity;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Structural casing block for the ECO Crafting Subsystem.
 * Head casings covered by the formed 3x3x2 controller model set {@link #INVISIBLE} to {@code true}
 * and use {@code MultiblockPartModel.hiddenVariant} so mining cracks still render on each block.
 */
public final class EcoCraftingCasingBlock extends EcoEntityBlock {
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;
    public static final BooleanProperty INVISIBLE = BooleanProperty.create("invisible");

    public EcoCraftingCasingBlock(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(getStateDefinition().any()
            .setValue(FORMED, false)
            .setValue(INVISIBLE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORMED, INVISIBLE);
    }

    private static boolean isHidden(BlockState state) {
        return state.getValue(FORMED) && state.getValue(INVISIBLE);
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction direction) {
        return isHidden(state) || super.skipRendering(state, adjacentState, direction);
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isHidden(state) ? Shapes.empty() : super.getVisualShape(state, level, pos, context);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return isHidden(state) ? 1.0F : super.getShadeBrightness(state, level, pos);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return isHidden(state);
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
        return new CraftingMemberBlockEntity(CraftingContent.CRAFTING_CASING_BE.get(), pos, state);
    }
}
