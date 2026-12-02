package cn.dancingsnow.neoecoae.multiblock.calculator;

import appeng.me.cluster.IAEMultiBlock;
import appeng.me.cluster.MBCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECluster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Validates ownership before attaching the members of a controller's footprint. */
public abstract class NEFootprintCalculator<T extends IAEMultiBlock<C>, C extends NECluster<C>> extends MBCalculator<T, C> {
    private static final ThreadLocal<BoundingBox> VERIFICATION_BOUNDS = new ThreadLocal<>();

    protected NEFootprintCalculator(T target) {
        super(target);
    }

    protected static boolean isWithinVerificationBounds(BlockPos pos) {
        BoundingBox bounds = VERIFICATION_BOUNDS.get();
        return bounds == null || bounds.isInside(pos);
    }

    protected static boolean isEndWallAtVerificationBounds(BlockPos endWallPos, Direction expandSide) {
        BoundingBox bounds = VERIFICATION_BOUNDS.get();
        return bounds == null
            || (bounds.isInside(endWallPos) && !bounds.isInside(endWallPos.relative(expandSide)));
    }

    @Override
    public void updateMultiblockAfterNeighborUpdate(ServerLevel level, BlockPos pos, BlockPos changedPos) {
        C current = target.getCluster();
        if (current == null || current.isDestroyed()
                || BoundingBox.fromCorners(current.getBoundsMin(), current.getBoundsMax()).isInside(changedPos)) {
            calculateMultiblock(level, pos);
        }
    }

    protected boolean validateFootprint(ServerLevel level, BoundingBox box) {
        BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
        BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
        C current = target.getCluster();
        if (isModificationInProgress() || !level.hasChunksAt(min, max) || !checkMultiblockScale(min, max)) return false;

        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            var block = level.getBlockEntity(pos);
            if (!(block instanceof IAEMultiBlock<?> member) || !member.isValid() || !isValidBlockEntity(block)
                    || member.getCluster() != current) return false;
        }
        BoundingBox previousBounds = VERIFICATION_BOUNDS.get();
        VERIFICATION_BOUNDS.set(box);
        boolean valid;
        try {
            valid = verifyInternalStructure(level, min, max);
        } finally {
            if (previousBounds == null) {
                VERIFICATION_BOUNDS.remove();
            } else {
                VERIFICATION_BOUNDS.set(previousBounds);
            }
        }
        if (!valid) return false;

        C cluster = current == null ? createCluster(level, min, max) : current;
        setModificationInProgress(cluster);
        try {
            if (current == null) updateBlockEntities(cluster, level, min, max);
            cluster.updateStatus(current == null);
        } finally {
            setModificationInProgress(null);
        }
        return true;
    }
}
