package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.orientation.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Clean read/command boundary between {@code IntegratedWorkingStationBlockEntity} and its LDLib2 panel.
 */
public interface IntegratedWorkstationViewModel {
    BlockPos blockPosition();

    Direction frontFacing();

    void tryFormLargeMultiblock();

    ResourceHandler<FluidResource> inputFluid();

    ResourceHandler<FluidResource> outputFluid();

    ResourceHandler<ItemResource> items();

    ResourceHandler<ItemResource> upgrades();

    int displayProgress();

    int maxDisplayProgress();

    void clearInputFluid();

    void clearOutputFluid();

    boolean isAutoExportEnabled();

    void setAutoExportEnabled(boolean enabled);

    void syncClientAutoExport(boolean enabled);

    boolean isOutputAllowed(RelativeSide side);

    void toggleOutputSide(RelativeSide side);

    void syncClientOutputSide(RelativeSide side, boolean enabled);

    ItemStack adjacentBlockIcon(RelativeSide side);
}
