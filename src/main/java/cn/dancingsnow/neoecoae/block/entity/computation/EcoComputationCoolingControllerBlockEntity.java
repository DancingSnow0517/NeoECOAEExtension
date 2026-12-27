package cn.dancingsnow.neoecoae.block.entity.computation;

import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tail-cap ECO Computation Cooling Controller block entity.
 */
public final class EcoComputationCoolingControllerBlockEntity extends ComputationMemberBlockEntity {
    private final Supplier<EcoTierSpec> tierSupplier;

    public EcoComputationCoolingControllerBlockEntity(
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
