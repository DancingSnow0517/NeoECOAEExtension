package cn.dancingsnow.neoecoae.block.entity.crafting;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Common contract for block entities belonging to a formed ECO Crafting Subsystem multiblock.
 */
public interface CraftingMember {
    @Nullable BlockPos controllerPos();

    void bindController(@Nullable BlockPos controllerPos);
}
