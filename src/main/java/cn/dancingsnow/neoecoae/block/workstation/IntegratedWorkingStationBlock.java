package cn.dancingsnow.neoecoae.block.workstation;

import appeng.api.orientation.IOrientableBlock;
import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import cn.dancingsnow.neoecoae.block.EcoEntityBlock;
import cn.dancingsnow.neoecoae.block.entity.workstation.IntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationStructures;
import cn.dancingsnow.neoecoae.multiblock.MatchResult;
import cn.dancingsnow.neoecoae.multiblock.StructureMatcher;
import cn.dancingsnow.neoecoae.multiblock.world.LevelMultiblockRegistry;
import cn.dancingsnow.neoecoae.multiblock.world.LevelWorldView;
import cn.dancingsnow.neoecoae.ui.workstation.IntegratedWorkstationMenu;
import cn.dancingsnow.neoecoae.ui.workstation.IntegratedWorkstationPanel;
import cn.dancingsnow.neoecoae.ui.workstation.LargeWorkstationPanel;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import java.util.stream.Stream;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Integrated Working Station block hosting two strictly separate BlockEntity types depending on {@link #FORMED}:
 * <ul>
 *   <li>{@code FORMED = false}: {@link IntegratedWorkingStationBlockEntity} (standalone 9-slot machine)</li>
 *   <li>{@code FORMED = true}: {@link LargeIntegratedWorkingStationBlockEntity} (3x2x2 multiblock controller)</li>
 * </ul>
 */
public final class IntegratedWorkingStationBlock extends EcoEntityBlock
    implements IOrientableBlock, BlockUIMenuType.BlockUI {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty WORKING = BooleanProperty.create("working");
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    public static final BooleanProperty SMART_COOLING = BooleanProperty.create("smart_cooling");

    private static final VoxelShape SHAPE_NORTH = joinBoxes(
        Block.box(4, 4, 1, 12, 15, 12),
        Block.box(0, 0, 1, 16, 15, 16),
        Block.box(0, 0, 0, 16, 4, 1),
        Block.box(0, 4, 0, 4, 16, 1),
        Block.box(12, 4, 0, 16, 16, 1),
        Block.box(0, 15, 12, 16, 16, 16),
        Block.box(12, 15, 1, 16, 16, 12),
        Block.box(0, 15, 1, 4, 16, 12)
    );

    private static final VoxelShape SHAPE_EAST = joinBoxes(
        Block.box(4, 4, 4, 15, 15, 12),
        Block.box(0, 0, 0, 15, 15, 16),
        Block.box(15, 0, 0, 16, 4, 16),
        Block.box(15, 4, 0, 16, 16, 4),
        Block.box(15, 4, 12, 16, 16, 16),
        Block.box(0, 15, 0, 4, 16, 16),
        Block.box(4, 15, 12, 15, 16, 16),
        Block.box(4, 15, 0, 15, 16, 4)
    );

    private static final VoxelShape SHAPE_SOUTH = joinBoxes(
        Block.box(4, 4, 4, 12, 15, 15),
        Block.box(0, 0, 0, 16, 15, 15),
        Block.box(0, 0, 15, 16, 4, 16),
        Block.box(12, 4, 15, 16, 16, 16),
        Block.box(0, 4, 15, 4, 16, 16),
        Block.box(0, 15, 0, 16, 16, 4),
        Block.box(0, 15, 4, 4, 16, 15),
        Block.box(12, 15, 4, 16, 16, 15)
    );

    private static final VoxelShape SHAPE_WEST = joinBoxes(
        Block.box(1, 4, 4, 12, 15, 12),
        Block.box(1, 0, 0, 16, 15, 16),
        Block.box(0, 0, 0, 1, 4, 16),
        Block.box(0, 4, 12, 1, 16, 16),
        Block.box(0, 4, 0, 1, 16, 4),
        Block.box(12, 15, 0, 16, 16, 16),
        Block.box(1, 15, 0, 12, 16, 4),
        Block.box(1, 15, 12, 12, 16, 16)
    );

    public IntegratedWorkingStationBlock(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(getStateDefinition().any()
            .setValue(FACING, Direction.NORTH)
            .setValue(WORKING, false)
            .setValue(FORMED, false)
            .setValue(SMART_COOLING, false));
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WORKING, FORMED, SMART_COOLING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel
            && !oldState.is(state.getBlock())
            && !state.getValue(FORMED)
            && serverLevel.getChunkAt(pos).getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK) != null) {
            tryFormAtController(serverLevel, pos);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case EAST -> SHAPE_EAST;
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_NORTH;
        };
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (state.getValue(FORMED)) {
            return new LargeIntegratedWorkingStationBlockEntity(
                WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_BE.get(),
                pos,
                state
            );
        }
        return new IntegratedWorkingStationBlockEntity(
            WorkstationContent.INTEGRATED_WORKING_STATION_BE.get(),
            pos,
            state
        );
    }

    /**
     * Bounded scan of candidate controller positions within the 3x2x2 radius around a newly placed part.
     */
    public static void tryFormLargeAround(ServerLevel level, BlockPos changedPos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    cursor.set(changedPos.getX() + dx, changedPos.getY() + dy, changedPos.getZ() + dz);
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    BlockState candidate = level.getBlockState(cursor);
                    if (!candidate.is(WorkstationContent.INTEGRATED_WORKING_STATION.get())) {
                        continue;
                    }
                    BlockPos controllerPos = cursor.immutable();
                    if (candidate.getValue(FORMED)) {
                        if (level.getBlockEntity(controllerPos) instanceof LargeIntegratedWorkingStationBlockEntity large) {
                            large.recheckStructure(level);
                        }
                    } else {
                        tryFormAtController(level, controllerPos);
                    }
                }
            }
        }
    }

    public static boolean tryFormAtController(ServerLevel level, BlockPos controllerPos) {
        if (!level.isLoaded(controllerPos)) {
            return false;
        }
        BlockState state = level.getBlockState(controllerPos);
        if (!state.is(WorkstationContent.INTEGRATED_WORKING_STATION.get()) || state.getValue(FORMED)) {
            return false;
        }
        Direction front = state.getValue(FACING);
        var match = StructureMatcher.match(
            WorkstationStructures.largeWorkstation(),
            new LevelWorldView(level),
            LevelMultiblockRegistry.forLevel(level),
            controllerPos,
            front
        );
        if (match.status() != MatchResult.Status.FORMED) {
            return false;
        }
        morphToLarge(level, controllerPos);
        return true;
    }

    /**
     * Cleanly swaps {@link IntegratedWorkingStationBlockEntity} -> {@link LargeIntegratedWorkingStationBlockEntity}
     * by removing the old BE before {@code setBlock} (zero vanilla mismatch warnings, strict item/energy conservation).
     */
    public static void morphToLarge(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(WorkstationContent.INTEGRATED_WORKING_STATION.get()) || state.getValue(FORMED)) {
            return;
        }
        double carriedAe = 0.0;
        if (level.getBlockEntity(pos) instanceof IntegratedWorkingStationBlockEntity standalone) {
            carriedAe = standalone.prepareMorphToLarge(level);
        }
        level.removeBlockEntity(pos);
        BlockState nextState = state
            .setValue(FORMED, true)
            .setValue(WORKING, false)
            .setValue(SMART_COOLING, false);
        level.setBlock(pos, nextState, Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof LargeIntegratedWorkingStationBlockEntity large) {
            large.initializeFromMorph(carriedAe);
        }
        level.invalidateCapabilities(pos);
    }

    /**
     * Cleanly swaps {@link LargeIntegratedWorkingStationBlockEntity} -> {@link IntegratedWorkingStationBlockEntity}
     * on genuine multiblock disband.
     */
    public static void morphToStandalone(ServerLevel level, BlockPos pos, double carriedAe) {
        if (!level.isLoaded(pos)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (!state.is(WorkstationContent.INTEGRATED_WORKING_STATION.get()) || !state.getValue(FORMED)) {
            return;
        }
        level.removeBlockEntity(pos);
        BlockState nextState = state
            .setValue(FORMED, false)
            .setValue(WORKING, false)
            .setValue(SMART_COOLING, false);
        level.setBlock(pos, nextState, Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof IntegratedWorkingStationBlockEntity standalone) {
            standalone.acceptCarriedEnergyFromDisband(carriedAe);
        }
        level.invalidateCapabilities(pos);
    }

    @Override
    protected InteractionResult useWithoutItem(
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        BlockHitResult hitResult
    ) {
        BlockEntity be = level.getBlockEntity(pos);
        boolean valid = state.getValue(FORMED)
            ? be instanceof LargeIntegratedWorkingStationBlockEntity
            : be instanceof IntegratedWorkingStationBlockEntity;
        if (!valid) {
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
            && player.level().getBlockEntity(pos) instanceof IntegratedWorkingStationBlockEntity station) {
            return IntegratedWorkstationMenu.holder(this, player, pos, state, station.getUpgrades());
        }
        return BlockUIMenuType.BlockUI.super.createUIHolder(player, pos, state);
    }

    @Override
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        BlockEntity be = holder.player.level().getBlockEntity(holder.pos);
        if (be instanceof LargeIntegratedWorkingStationBlockEntity large) {
            return LargeWorkstationPanel.create(large, holder.player);
        }
        if (be instanceof IntegratedWorkingStationBlockEntity station) {
            return IntegratedWorkstationPanel.create(station, holder.player);
        }
        // Never return null: simultaneous break + right-click races can invoke createUI on the client after the BE is gone.
        return ModularUI.of(UI.empty(), holder.player);
    }

    private static VoxelShape joinBoxes(VoxelShape... shapes) {
        return Stream.of(shapes).reduce((a, b) -> Shapes.join(a, b, BooleanOp.OR)).orElse(Shapes.block());
    }
}
