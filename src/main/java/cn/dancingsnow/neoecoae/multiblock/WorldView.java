package cn.dancingsnow.neoecoae.multiblock;

import net.minecraft.core.BlockPos;

/**
 * Minimal chunk-load-aware read abstraction over a block world.
 * Callers must check {@link #isLoaded(BlockPos)} before calling {@link #get(BlockPos)}.
 */
public interface WorldView<T> {
    boolean isLoaded(BlockPos pos);

    T get(BlockPos pos);
}
