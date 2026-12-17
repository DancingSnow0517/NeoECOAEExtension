package cn.dancingsnow.neoecoae.blocks.entity;

import cn.dancingsnow.neoecoae.gui.common.FluidHatchUI;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEIntegratedWorkingStationClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEIntegratedWorkingStationCluster;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import cn.dancingsnow.neoecoae.util.ECOSingleFluidHandler;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public class ECOLargeIntegratedWorkingStationOutputHatchBlockEntity
    extends NEBlockEntity<NEIntegratedWorkingStationCluster, ECOLargeIntegratedWorkingStationOutputHatchBlockEntity> {
    public static final int CAPACITY = 1_024_000;

    private final ECOSingleFluidHandler storage = new ECOSingleFluidHandler(CAPACITY, () -> {
        setChanged();
        markForUpdate();
        notifyController();
    });

    ResourceHandler<FluidResource> getInternalFluidHandler() { return storage; }

    public ResourceHandler<FluidResource> getFluidResourceHandler() { return storage.extractOnly(); }

    public ECOLargeIntegratedWorkingStationOutputHatchBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState blockState
    ) {
        super(type, pos, blockState, NEIntegratedWorkingStationClusterCalculator::new);
    }

    private void notifyController() {
        if (getCluster() != null && getCluster().getController() != null) {
            getCluster().getController().onChangeTankFromHatch();
        }
    }

    private final AdjacentFluidHandlers adjacentFluid = new AdjacentFluidHandlers();

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server) || storage.getAmountAsLong(0) == 0) return;
        var cluster = getCluster();
        for (Direction face : Direction.values()) {
            BlockPos neighborPos = pos.relative(face);
            if (!server.hasChunkAt(neighborPos) || cluster != null && cluster.containsBlockEntity(server.getBlockEntity(neighborPos))) {
                continue;
            }
            ResourceHandler<FluidResource> target = adjacentFluid.get(server, pos, face);
            if (target != null) {
                try (Transaction transaction = Transaction.openRoot()) {
                    if (ResourceHandlerUtil.move(storage.extractOnly(), target, fluid -> true, storage.getAmountAsInt(0), transaction) > 0) {
                        transaction.commit();
                        return;
                    }
                }
            }
        }
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        return FluidHatchUI.createFluidHatchUI(
            holder, getFluidResourceHandler(), "block.neoecoae.large_integrated_working_station_output_hatch", false, true);
    }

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
}
