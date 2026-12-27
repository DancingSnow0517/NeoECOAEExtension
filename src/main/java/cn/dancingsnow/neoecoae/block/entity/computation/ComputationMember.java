package cn.dancingsnow.neoecoae.block.entity.computation;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Common member contract for blocks participating in an ECO Computation Subsystem multiblock.
 */
public interface ComputationMember {
    @Nullable BlockPos controllerPos();

    void bindController(@Nullable BlockPos pos);
}
