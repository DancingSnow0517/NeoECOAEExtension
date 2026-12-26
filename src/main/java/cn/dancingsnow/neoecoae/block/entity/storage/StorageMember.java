package cn.dancingsnow.neoecoae.block.entity.storage;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Common contract for block entities belonging to a formed ECO Storage Subsystem multiblock.
 */
public interface StorageMember {
    @Nullable BlockPos controllerPos();

    void bindController(@Nullable BlockPos controllerPos);
}
