package cn.dancingsnow.neoecoae.multiblock.world;

import cn.dancingsnow.neoecoae.multiblock.WorldView;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Chunk-load-safe {@link WorldView} adapter over a Minecraft {@link Level}.
 */
public final class LevelWorldView implements WorldView<BlockState> {
    private final Level level;

    public LevelWorldView(Level level) {
        this.level = Objects.requireNonNull(level, "level");
    }

    @Override
    public boolean isLoaded(BlockPos pos) {
        return level.isLoaded(pos);
    }

    @Override
    public BlockState get(BlockPos pos) {
        return level.getBlockState(pos);
    }
}
