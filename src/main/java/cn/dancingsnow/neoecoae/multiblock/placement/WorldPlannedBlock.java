package cn.dancingsnow.neoecoae.multiblock.placement;

import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockRequirement;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * @param replaces when extending a formed structure, the slot of the current structure that this block
 *                 overwrites (its old end cap); null for slots that must be empty before placement.
 */
public record WorldPlannedBlock(
    BlockPos worldPos,
    BlockState targetState,
    ItemStack requiredItem,
    ECOMultiblockRequirement requirement,
    @Nullable WorldPlannedBlock replaces
) {
    public WorldPlannedBlock(BlockPos worldPos, BlockState targetState, ItemStack requiredItem,
                             ECOMultiblockRequirement requirement) {
        this(worldPos, targetState, requiredItem, requirement, null);
    }

    public WorldPlannedBlock(BlockPos worldPos, BlockState targetState, ItemStack requiredItem) {
        this(worldPos, targetState, requiredItem, ECOMultiblockRequirement.of(targetState));
    }

    public WorldPlannedBlock replacing(WorldPlannedBlock replaced) {
        return new WorldPlannedBlock(worldPos, targetState, requiredItem, requirement, replaced);
    }
}
