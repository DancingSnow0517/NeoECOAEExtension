package cn.dancingsnow.neoecoae.block.computation;

import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.EcoEntityBlock;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import java.util.function.Supplier;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Tiered ECO Computation Subsystem Host controller block (L4 / L6 / L9).
 */
public final class EcoComputationSystemBlock extends EcoEntityBlock implements BlockUIMenuType.BlockUI {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;
    public static final BooleanProperty MIRRORED = BooleanProperty.create("mirrored");
    public static final BooleanProperty NETWORK_SWITCH = BooleanProperty.create("network_switch");
    public static final BooleanProperty HIGH_ENERGY_NETWORK_SWITCH = BooleanProperty.create("high_energy_network_switch");

    private final Supplier<EcoTierSpec> tierSupplier;
    private final Supplier<BlockEntityType<EcoComputationSystemBlockEntity>> beTypeSupplier;

    public EcoComputationSystemBlock(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<BlockEntityType<EcoComputationSystemBlockEntity>> beTypeSupplier
    ) {
        super(properties);
        this.tierSupplier = tierSupplier;
        this.beTypeSupplier = beTypeSupplier;
        registerDefaultState(getStateDefinition().any()
            .setValue(FACING, Direction.NORTH)
            .setValue(FORMED, false)
            .setValue(MIRRORED, false)
            .setValue(NETWORK_SWITCH, false)
            .setValue(HIGH_ENERGY_NETWORK_SWITCH, false));
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORMED, MIRRORED, NETWORK_SWITCH, HIGH_ENERGY_NETWORK_SWITCH);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FORMED) ? Shapes.empty() : super.getVisualShape(state, level, pos, context);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(FORMED) ? 1.0F : super.getShadeBrightness(state, level, pos);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return state.getValue(FORMED) || super.propagatesSkylightDown(state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel
            && !oldState.is(state.getBlock())
            && serverLevel.getChunkAt(pos).getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK)
                instanceof EcoComputationSystemBlockEntity host) {
            host.recheckStructure(serverLevel);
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
        if (!(level.getBlockEntity(pos) instanceof EcoComputationSystemBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BlockUIMenuType.openUI(serverPlayer, pos);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        if (holder.player.level().getBlockEntity(holder.pos) instanceof EcoComputationSystemBlockEntity host) {
            return host.createUI(holder.player);
        }
        return ModularUI.of(UI.empty(), holder.player);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EcoComputationSystemBlockEntity(beTypeSupplier.get(), pos, state, tierSupplier);
    }

    /**
     * Triggers structure re-validation on any nearby unformed Computation Host when a member is placed.
     */
    public static void tryFormAround(ServerLevel level, BlockPos changedPos) {
        for (int dx = -15; dx <= 15; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -15; dz <= 15; dz++) {
                    BlockPos probe = changedPos.offset(dx, dy, dz);
                    if (!level.isLoaded(probe)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(probe);
                    if (state.getBlock() instanceof EcoComputationSystemBlock
                        && !state.getValue(FORMED)
                        && level.getBlockEntity(probe) instanceof EcoComputationSystemBlockEntity host) {
                        host.recheckStructure(level);
                    }
                }
            }
        }
    }
}
