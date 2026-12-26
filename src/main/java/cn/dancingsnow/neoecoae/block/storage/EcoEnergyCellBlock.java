package cn.dancingsnow.neoecoae.block.storage;

import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoEnergyCellBlockEntity;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jspecify.annotations.Nullable;

/**
 * Tiered ECO Energy Cell block (L4: 10M AE, L6: 100M AE, L9: 1G AE) for the ECO Storage Subsystem.
 */
public final class EcoEnergyCellBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 4);

    private final Supplier<EcoTierSpec> tierSupplier;
    private final Supplier<BlockEntityType<EcoEnergyCellBlockEntity>> beTypeSupplier;

    public EcoEnergyCellBlock(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<BlockEntityType<EcoEnergyCellBlockEntity>> beTypeSupplier
    ) {
        super(properties);
        this.tierSupplier = tierSupplier;
        this.beTypeSupplier = beTypeSupplier;
        registerDefaultState(getStateDefinition().any()
            .setValue(FACING, Direction.NORTH)
            .setValue(FORMED, false)
            .setValue(LEVEL, 0));
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORMED, LEVEL);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel && !oldState.is(state.getBlock())) {
            EcoStorageSystemBlock.tryFormAround(serverLevel, pos);
        }
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EcoEnergyCellBlockEntity(beTypeSupplier.get(), pos, state, tierSupplier);
    }
}
