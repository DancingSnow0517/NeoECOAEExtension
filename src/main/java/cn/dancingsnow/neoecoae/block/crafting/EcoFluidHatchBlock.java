package cn.dancingsnow.neoecoae.block.crafting;

import cn.dancingsnow.neoecoae.block.EcoEntityBlock;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoFluidInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoFluidOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Coolant fluid input / output hatch block for the ECO Crafting Subsystem.
 */
public final class EcoFluidHatchBlock extends EcoEntityBlock implements BlockUIMenuType.BlockUI {
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;

    public enum Kind {
        INPUT,
        OUTPUT
    }

    private final Kind kind;

    public EcoFluidHatchBlock(Properties properties, Kind kind) {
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
    protected InteractionResult useWithoutItem(
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        BlockHitResult hitResult
    ) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof EcoFluidInputHatchBlockEntity) && !(be instanceof EcoFluidOutputHatchBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BlockUIMenuType.openUI(serverPlayer, pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        BlockEntity be = holder.player.level().getBlockEntity(holder.pos);
        if (be instanceof EcoFluidInputHatchBlockEntity input) {
            return input.createUI(holder.player);
        }
        if (be instanceof EcoFluidOutputHatchBlockEntity output) {
            return output.createUI(holder.player);
        }
        return ModularUI.of(UI.empty(), holder.player);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return switch (kind) {
            case INPUT -> new EcoFluidInputHatchBlockEntity(CraftingContent.INPUT_HATCH_BE.get(), pos, state);
            case OUTPUT -> new EcoFluidOutputHatchBlockEntity(CraftingContent.OUTPUT_HATCH_BE.get(), pos, state);
        };
    }
}
