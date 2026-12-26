package cn.dancingsnow.neoecoae.util;

import appeng.core.definitions.AEBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Utility for converting AE2 budding certus quartz blocks within a 3x3x3 cube around a lightning
 * strike into energized crystal budding blocks, with chance decaying by Manhattan distance.
 */
public final class EnergizedCrystalConversion {
    public static final int BASE_DENOMINATOR = 2;

    private EnergizedCrystalConversion() {
    }

    /**
     * Returns the reciprocal conversion probability denominator ({@code 1 / denominator}) for a
     * relative offset {@code (dx, dy, dz)} from the strike center. Center is {@code 2} (50%),
     * decaying linearly with Manhattan distance up to {@code 5} (20%) at the corners.
     */
    public static int chanceDenominator(int dx, int dy, int dz) {
        return BASE_DENOMINATOR + Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
    }

    /**
     * Resolves the energized budding target for a certus budding block, or {@code null} if the
     * block is not convertible. Damaged certus intentionally upgrades to chipped energized.
     */
    public static @Nullable Block conversionTarget(Block source) {
        if (source == AEBlocks.FLAWLESS_BUDDING_QUARTZ.block()) {
            return CoreBlocks.FLAWLESS_BUDDING_ENERGIZED_CRYSTAL.get();
        }
        if (source == AEBlocks.FLAWED_BUDDING_QUARTZ.block()) {
            return CoreBlocks.FLAWED_BUDDING_ENERGIZED_CRYSTAL.get();
        }
        if (source == AEBlocks.CHIPPED_BUDDING_QUARTZ.block()
            || source == AEBlocks.DAMAGED_BUDDING_QUARTZ.block()) {
            return CoreBlocks.CHIPPED_BUDDING_ENERGIZED_CRYSTAL.get();
        }
        return null;
    }

    public static int onLightningStrike(Level level, BlockPos strikePos, @Nullable ServerPlayer cause) {
        if (level.isClientSide()) {
            return 0;
        }
        RandomSource random = level.getRandom();
        int converted = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos targetPos = strikePos.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(targetPos);
                    Block target = conversionTarget(state.getBlock());
                    if (target != null && random.nextInt(chanceDenominator(dx, dy, dz)) == 0) {
                        level.setBlockAndUpdate(targetPos, target.defaultBlockState());
                        converted++;
                    }
                }
            }
        }
        return converted;
    }
}
