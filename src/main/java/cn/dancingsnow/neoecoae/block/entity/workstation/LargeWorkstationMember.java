package cn.dancingsnow.neoecoae.block.entity.workstation;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Common controller-binding contract implemented by all 3x2x2 Large Integrated Working Station member BEs.
 */
public interface LargeWorkstationMember {
    @Nullable BlockPos controllerPos();

    void bindController(@Nullable BlockPos controllerPos);
}
