package cn.dancingsnow.neoecoae.block;

import appeng.block.AEBaseBlock;
import appeng.decorative.solid.CertusQuartzClusterBlock;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

/**
 * Energized crystal budding block that grows buds/clusters on adjacent faces and optionally
 * degrades to a lower-quality budding block (or crystal block) after successful growth.
 */
public final class BuddingEnergizedCrystalBlock extends AEBaseBlock {
    public static final int GROWTH_CHANCE = 5;
    public static final int DECAY_CHANCE = 12;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final @Nullable Supplier<? extends Block> degradedTarget;

    public BuddingEnergizedCrystalBlock(Properties properties, @Nullable Supplier<? extends Block> degradedTarget) {
        super(properties);
        this.degradedTarget = degradedTarget;
    }

    @Override
    public PushReaction getPistonPushReaction(BlockState state) {
        return PushReaction.POPPED;
    }

    public static boolean canClusterGrowAt(BlockState state) {
        return state.isAir() || (state.is(Blocks.WATER) && state.getFluidState().getAmount() == 8);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(GROWTH_CHANCE) != 0) {
            return;
        }

        Direction direction = DIRECTIONS[random.nextInt(DIRECTIONS.length)];
        BlockPos targetPos = pos.relative(direction);
        BlockState targetState = level.getBlockState(targetPos);
        Block nextStage = nextGrowthStage(targetState, direction);
        if (nextStage == null) {
            return;
        }

        BlockState grown = nextStage.defaultBlockState()
            .setValue(CertusQuartzClusterBlock.FACING, direction)
            .setValue(CertusQuartzClusterBlock.WATERLOGGED, targetState.getFluidState().is(Fluids.WATER));
        level.setBlockAndUpdate(targetPos, grown);

        if (degradedTarget != null && random.nextInt(DECAY_CHANCE) == 0) {
            level.setBlockAndUpdate(pos, degradedTarget.get().defaultBlockState());
        }
    }

    private static @Nullable Block nextGrowthStage(BlockState targetState, Direction direction) {
        if (canClusterGrowAt(targetState)) {
            return CoreBlocks.SMALL_ENERGIZED_CRYSTAL_BUD.get();
        }
        if (targetState.is(CoreBlocks.SMALL_ENERGIZED_CRYSTAL_BUD.get())
            && targetState.getValue(CertusQuartzClusterBlock.FACING) == direction) {
            return CoreBlocks.MEDIUM_ENERGIZED_CRYSTAL_BUD.get();
        }
        if (targetState.is(CoreBlocks.MEDIUM_ENERGIZED_CRYSTAL_BUD.get())
            && targetState.getValue(CertusQuartzClusterBlock.FACING) == direction) {
            return CoreBlocks.LARGE_ENERGIZED_CRYSTAL_BUD.get();
        }
        if (targetState.is(CoreBlocks.LARGE_ENERGIZED_CRYSTAL_BUD.get())
            && targetState.getValue(CertusQuartzClusterBlock.FACING) == direction) {
            return CoreBlocks.ENERGIZED_CRYSTAL_CLUSTER.get();
        }
        return null;
    }
}
