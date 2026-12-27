package cn.dancingsnow.neoecoae.block;

import cn.dancingsnow.neoecoae.util.EcoDropSaved;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jspecify.annotations.Nullable;

/**
 * Shared base for ECO blocks backed by LDLib2-managed {@link BlockEntity} instances.
 *
 * <p>Automatically persists fields annotated with {@code @DropSaved} onto dropped block items via
 * {@link EcoDropSaved} and restores them on placement, short-circuiting cleanly with zero
 * {@code ItemStack} component pollution when a block entity declares no {@code @DropSaved} fields.
 */
public abstract class EcoEntityBlock extends Block implements EntityBlock {
    protected EcoEntityBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(
        Level level,
        BlockPos pos,
        BlockState state,
        @Nullable LivingEntity placer,
        ItemStack stack
    ) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel serverLevel) {
            BlockEntity be = serverLevel.getBlockEntity(pos);
            if (be != null && EcoDropSaved.loadFromItem(be, stack, serverLevel.registryAccess())) {
                be.setChanged();
                serverLevel.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be != null) {
            for (ItemStack drop : drops) {
                if (drop.is(asItem())) {
                    EcoDropSaved.saveToItem(be, drop, params.getLevel().registryAccess());
                    break;
                }
            }
        }
        return drops;
    }
}
