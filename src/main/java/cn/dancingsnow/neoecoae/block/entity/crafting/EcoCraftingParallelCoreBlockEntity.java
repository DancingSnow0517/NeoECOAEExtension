package cn.dancingsnow.neoecoae.block.entity.crafting;

import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block entity for tiered ECO - FT Parallel Core blocks (L4 / L6 / L9).
 */
public final class EcoCraftingParallelCoreBlockEntity extends CraftingMemberBlockEntity {
    private final Supplier<EcoTierSpec> tierSupplier;

    public EcoCraftingParallelCoreBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState state,
        Supplier<EcoTierSpec> tierSupplier
    ) {
        super(type, pos, state);
        this.tierSupplier = tierSupplier;
        this.getMainNode().setIdlePowerUsage(tierSupplier.get().componentIdlePower());
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }
}
