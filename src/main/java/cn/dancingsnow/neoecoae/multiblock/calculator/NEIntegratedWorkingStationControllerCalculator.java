package cn.dancingsnow.neoecoae.multiblock.calculator;

import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEIntegratedWorkingStationCluster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** MBCalculator target for the powered large workstation controller. */
public class NEIntegratedWorkingStationControllerCalculator
    extends NEFootprintCalculator<ECOLargeIntegratedWorkingStationBlockEntity, NEIntegratedWorkingStationCluster> {

    public NEIntegratedWorkingStationControllerCalculator(ECOLargeIntegratedWorkingStationBlockEntity target) {
        super(target);
    }

    static BoundingBox footprint(ECOLargeIntegratedWorkingStationBlockEntity controller) {
        Direction front = controller.getBlockState().getValue(ECOIntegratedWorkingStation.FACING);
        BlockPos origin = controller.getBlockPos();
        return BoundingBox.fromCorners(origin.below().relative(front.getCounterClockWise()),
            origin.relative(front.getClockWise()).relative(front.getOpposite()));
    }

    @Override
    public void calculateMultiblock(ServerLevel level, BlockPos pos) {
        if (isModificationInProgress() || target.isRemoved()) return;
        if (!validateFootprint(level, footprint(target))) disconnect();
    }

    @Override
    public boolean checkMultiblockScale(BlockPos min, BlockPos max) {
        int sizeX = max.getX() - min.getX() + 1;
        int sizeY = max.getY() - min.getY() + 1;
        int sizeZ = max.getZ() - min.getZ() + 1;
        return sizeY == 2 && ((sizeX == 3 && sizeZ == 2) || (sizeX == 2 && sizeZ == 3));
    }

    @Override
    public NEIntegratedWorkingStationCluster createCluster(ServerLevel level, BlockPos min, BlockPos max) {
        return new NEIntegratedWorkingStationCluster(min, max);
    }

    @Override
    public boolean verifyInternalStructure(ServerLevel level, BlockPos min, BlockPos max) {
        BlockPos controller = target.getBlockPos();
        if (!footprint(target).equals(BoundingBox.fromCorners(min, max))) return false;
        Direction front = target.getBlockState().getValue(ECOIntegratedWorkingStation.FACING);
        Direction back = front.getOpposite();
        Direction left = front.getCounterClockWise();
        Direction right = left.getOpposite();
        if (!is(level, controller.relative(left), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING)
            || !is(level, controller.relative(right), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING)) return false;
        BlockPos lowerCenter = controller.below();
        if (!is(level, lowerCenter, NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING)
            || !is(level, lowerCenter.relative(left), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING)
            || !is(level, lowerCenter.relative(right), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING)) {
            return false;
        }

        BlockPos functionalCenter = lowerCenter.relative(back);
        if (!is(level, functionalCenter, NEBlocks.LARGE_INTEGRATED_WORKING_STATION_INTERFACE)
            || !is(level, functionalCenter.relative(left), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH)
            || !is(level, functionalCenter.relative(right), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH)) {
            return false;
        }

        BlockPos upperFunctionalCenter = controller.relative(back);
        return (is(level, upperFunctionalCenter, NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING)
                || is(level, upperFunctionalCenter, NEBlocks.LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE))
            && is(level, upperFunctionalCenter.relative(left), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING)
            && is(level, upperFunctionalCenter.relative(right), NEBlocks.LARGE_INTEGRATED_WORKING_STATION_CASING);
    }

    @Override
    public void updateBlockEntities(
        NEIntegratedWorkingStationCluster cluster,
        ServerLevel level,
        BlockPos min,
        BlockPos max
    ) {
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity == null || !isValidBlockEntity(blockEntity)) {
                disconnect();
                return;
            }
            cluster.addBlockEntity(blockEntity);
        }
        for (BlockEntity blockEntity : snapshot(cluster)) {
            if (blockEntity instanceof NEBlockEntity<?, ?> member) {
                updateClusterUnchecked(member, cluster);
            } else if (blockEntity instanceof ECOLargeIntegratedWorkingStationBlockEntity member) {
                member.updateCluster(cluster);
            }
        }
        cluster.updateFormed(true);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void updateClusterUnchecked(NEBlockEntity<?, ?> member, NEIntegratedWorkingStationCluster cluster) {
        ((NEBlockEntity) member).updateCluster(cluster);
    }

    private static java.util.List<BlockEntity> snapshot(NEIntegratedWorkingStationCluster cluster) {
        java.util.List<BlockEntity> result = new java.util.ArrayList<>();
        cluster.getBlockEntities().forEachRemaining(result::add);
        return result;
    }

    @Override
    public boolean isValidBlockEntity(BlockEntity blockEntity) {
        return blockEntity instanceof ECOLargeIntegratedWorkingStationBlockEntity
            || (blockEntity instanceof NEBlockEntity<?, ?> member
                && member.getCalculator() instanceof NEIntegratedWorkingStationClusterCalculator);
    }

    private static boolean is(ServerLevel level, BlockPos pos, java.util.function.Supplier<? extends Block> block) {
        return level.getBlockState(pos).is(block.get());
    }
}
