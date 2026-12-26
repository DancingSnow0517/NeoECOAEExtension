package cn.dancingsnow.neoecoae.block.entity.workstation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import org.jspecify.annotations.Nullable;

/**
 * Casing block entity for the Large Integrated Working Station.
 * Strictly rejects all external ME cable connections (ME access is exclusively through the Pattern Bus Interface),
 * while forwarding FE power input on the four upper corner casings (local {@code y == 0, x == +-1}).
 */
public final class LargeWorkstationCasingBlockEntity extends LargeWorkstationMemberBlockEntity {

    public LargeWorkstationCasingBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public @Nullable EnergyHandler getDelegatedEnergyHandler(@Nullable Direction side) {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return null;
        }
        return controller.getFeEnergyHandler(side);
    }
}
