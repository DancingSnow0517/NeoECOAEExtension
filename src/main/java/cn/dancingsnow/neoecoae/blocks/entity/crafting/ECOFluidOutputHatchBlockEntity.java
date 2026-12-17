package cn.dancingsnow.neoecoae.blocks.entity.crafting;

import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.gui.common.FluidHatchUI;
import cn.dancingsnow.neoecoae.multiblock.calculator.NECraftingClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import cn.dancingsnow.neoecoae.util.ECOSingleFluidHandler;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public class ECOFluidOutputHatchBlockEntity extends NEBlockEntity<NECraftingCluster, ECOFluidOutputHatchBlockEntity> {

    public static int MAX_CAPACITY = 16000;

    private final ECOSingleFluidHandler storage = new ECOSingleFluidHandler(MAX_CAPACITY, () -> {
        setChanged();
        markForUpdate();
    });
    private final FluidTank addonView = new ECOFluidTankView(storage.extractOnly());

    public ECOFluidOutputHatchBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState, NECraftingClusterCalculator::new);
    }

    /** Stable addon handler view. */
    public FluidTank getFluidTankHandler() { return addonView; }

    ECOSingleFluidHandler getInternalFluidHandler() { return storage; }

    /** 26.1 fluid capability ({@code Capabilities.Fluid.BLOCK}): drain-only view of the tank. */
    public ResourceHandler<FluidResource> getFluidResourceHandler() { return storage.extractOnly(); }

    @Override
    public void saveAdditional(ValueOutput data) {
        super.saveAdditional(data);
        storage.serialize(data);
    }

    @Override
    public void loadTag(ValueInput data) {
        super.loadTag(data);
        storage.deserialize(data);
    }

    private final AdjacentFluidHandlers adjacentFluid = new AdjacentFluidHandlers();

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server) || storage.getAmountAsLong(0) == 0) {
            return;
        }
        for (Direction face : Direction.values()) {
            ResourceHandler<FluidResource> targetHandler = adjacentFluid.get(server, pos, face);
            if (targetHandler != null) {
                try (Transaction transaction = Transaction.openRoot()) {
                    int moved = ResourceHandlerUtil.move(storage.extractOnly(), targetHandler, fluid -> true, storage.getAmountAsInt(0), transaction);
                    if (moved > 0) {
                        transaction.commit();
                        return;
                    }
                }
            }
        }
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        return FluidHatchUI.createFluidHatchUI(holder, getFluidResourceHandler(), "block.neoecoae.output_hatch", false, true);
    }

}
