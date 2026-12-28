package cn.dancingsnow.neoecoae.multiblock.calculator;

import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationParallelCoreBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationThreadingCoreBlockEntity;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockParts;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationCoolingController;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationParallelCore;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationThreadingCore;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationCoolingControllerBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.network.NELogicalNetworkManager;
import cn.dancingsnow.neoecoae.multiblock.network.NENetworkSwitchUtil;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BiPredicate;

public class NEComputationClusterCalculator extends NEClusterCalculator<NEComputationCluster> {
    private @Nullable BoundingBox activeVerificationBounds;

    public NEComputationClusterCalculator(NEBlockEntity<NEComputationCluster, ?> t) {
        super(t);
    }

    @Override
    protected int maxLength() {
        return NEConfig.computationSystemMaxLength;
    }

    @Override
    protected java.util.function.Supplier<? extends Block> casing() {
        return NEBlocks.COMPUTATION_CASING;
    }

    @Override
    protected boolean allowsFallbackEndWallProbe() {
        return getClass() != NEComputationClusterCalculator.class;
    }

    @Override
    public NEComputationCluster createCluster(ServerLevel level, BlockPos min, BlockPos max) {
        return new NEComputationCluster(min, max);
    }

    @Override
    protected void onClusterAttached(NEComputationCluster cluster) {
        NELogicalNetworkManager.attach(cluster);
        // The AE2 crafting service may have already rebuilt its CPU list before the
        // multiblock calculator finished attaching all members. Publish the custom
        // CPU now so it cannot remain absent until a world reload.
        cluster.notifyGridCpuChange();
    }

    @Override
    public boolean checkMultiblockScale(BlockPos min, BlockPos max) {
        NEComputationClusterCalculator controller = candidateControllerCalculator(min, max);
        return controller != null && controller != this
            ? controller.checkMultiblockScale(min, max)
            : super.checkMultiblockScale(min, max);
    }

    private NEComputationClusterCalculator candidateControllerCalculator(BlockPos min, BlockPos max) {
        if (!(target.getLevel() instanceof ServerLevel level)) {
            return null;
        }
        return findCandidateController(level, min, max, ECOComputationSystemBlockEntity.class)
            .map(ECOComputationSystemBlockEntity::getCalculator)
            .filter(NEComputationClusterCalculator.class::isInstance)
            .map(NEComputationClusterCalculator.class::cast)
            .orElse(null);
    }

    private NEComputationClusterCalculator controllerCalculator(BlockPos min, BlockPos max) {
        if (!(target.getLevel() instanceof ServerLevel level)) {
            return null;
        }
        return findUniqueController(level, min, max, ECOComputationSystemBlockEntity.class)
            .map(context -> context.controller().getCalculator())
            .filter(NEComputationClusterCalculator.class::isInstance)
            .map(NEComputationClusterCalculator.class::cast)
            .orElse(null);
    }

    @Override
    public boolean verifyInternalStructure(ServerLevel level, BlockPos min, BlockPos max) {
        NEComputationClusterCalculator controllerCalculator = controllerCalculator(min, max);
        if (controllerCalculator != null && controllerCalculator != this) {
            return controllerCalculator.verifyInternalStructure(level, min, max);
        }
        Optional<ControllerContext<ECOComputationSystemBlockEntity>> contextResult = findUniqueController(
            level, min, max, ECOComputationSystemBlockEntity.class
        );
        if (contextResult.isEmpty()) return false;
        ControllerContext<ECOComputationSystemBlockEntity> context = contextResult.orElseThrow();
        ECOComputationSystemBlockEntity controller = context.controller();
        BlockPos controllerPos = context.position();
        IECOTier tier = controller.getTier();
        BlockState controllerState = context.state();
        Direction front = context.front();
        Direction back = context.back();
        Direction top = context.top();
        Direction down = context.down();
        Direction left = context.left();
        Direction right = context.right();
        BoundingBox bounds = BoundingBox.fromCorners(min, max);
        BoundingBox previousBounds = this.activeVerificationBounds;
        this.activeVerificationBounds = bounds;
        try {
            if (bounds.isInside(controllerPos.relative(back))
                    && expandsInside(min, max, controllerPos, left)
                    && verifyStructure(level, controllerPos, tier, front, back, top, down, right, left, right, false)) {
                controller.setMirrored(false);
                setCoolingControllersMirrored(level, min, max, false);
                syncNetworkSwitchState(level, controllerPos, controllerState, false);
                return true;
            }
            if (bounds.isInside(controllerPos.relative(back))
                    && expandsInside(min, max, controllerPos, right)
                    && verifyStructure(level, controllerPos, tier, front, back, top, down, left, right, left, true)) {
                controller.setMirrored(true);
                setCoolingControllersMirrored(level, min, max, true);
                syncNetworkSwitchState(level, controllerPos, controllerState, true);
                return true;
            }
            clearNetworkSwitchState(level, controllerPos, controllerState);
            controller.setMirrored(false);
            return false;
        } finally {
            this.activeVerificationBounds = previousBounds;
        }
    }

    private static void setCoolingControllersMirrored(ServerLevel level, BlockPos min, BlockPos max, boolean mirrored) {
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (level.getBlockEntity(pos) instanceof ECOComputationCoolingControllerBlockEntity cooler) {
                cooler.setMirrored(mirrored);
            }
        }
    }

    protected boolean verifyStructure(
        ServerLevel level,
        BlockPos controllerPos,
        IECOTier tier,
        Direction front,
        Direction back,
        Direction top,
        Direction down,
        Direction interfaceSide,
        Direction expandSide,
        Direction networkSwitchSide,
        boolean mirrored
    ) {
        if (!validateCasingOrNetworkSwitch(level, controllerPos, tier, top, down, networkSwitchSide)) return false;
        if (!validateCasing(level, controllerPos, top, down, interfaceSide == networkSwitchSide ? expandSide : interfaceSide)) return false;
        if (!validateCasing(level, controllerPos, top, down, back)) return false;
        if (!validateCasing(level, controllerPos.relative(back).relative(expandSide), top, down)) return false;
        BlockPos interfacePos = controllerPos.relative(back).relative(interfaceSide);
        if (!validateInterface(
            level,
            interfacePos,
            top,
            down,
            NEBlocks.COMPUTATION_INTERFACE,
            NEBlocks.COMPUTATION_CASING
        )) return false;
        BoundingBox bounds = this.activeVerificationBounds;
        BlockPos connectorStart = controllerPos.relative(expandSide).relative(expandSide);
        Optional<BlockPos> connectorEndResult = validateBlockLine(
            level,
            expandSide,
            connectorStart,
            withinBounds(
                bounds,
                matchingStateFacing(
                    NEBlocks.COMPUTATION_TRANSMITTER,
                    front
                )
            )
        );
        if (connectorEndResult.isEmpty()) {
            return false;
        }
        BlockPos connectorEnd = connectorEndResult.orElseThrow();

        BlockPos threadingCoreStart = connectorStart.relative(back);
        Optional<BlockPos> threadingCoreEndResult = validateBlockLine(
            level,
            expandSide,
            threadingCoreStart,
            withinBounds(bounds, matchingThreadingCore(level, tier, back))
        );
        if (threadingCoreEndResult.isEmpty()) {
            return false;
        }
        BlockPos threadingCoreEnd = threadingCoreEndResult.orElseThrow();

        BlockPos upperParallelCoreStart = threadingCoreStart.relative(top);
        Optional<BlockPos> upperParallelCoreEndResult = validateBlockLine(
            level,
            expandSide,
            upperParallelCoreStart,
            withinBounds(bounds, matchingParallelCore(level, tier, back))
        );
        if (upperParallelCoreEndResult.isEmpty()) {
            return false;
        }
        BlockPos upperParallelCoreEnd = upperParallelCoreEndResult.orElseThrow();

        BlockPos lowerParallelCoreStart = threadingCoreStart.relative(down);
        Optional<BlockPos> lowerParallelCoreEndResult = validateBlockLine(
            level,
            expandSide,
            lowerParallelCoreStart,
            withinBounds(bounds, matchingParallelCore(level, tier, back))
        );
        if (lowerParallelCoreEndResult.isEmpty()) {
            return false;
        }
        BlockPos lowerParallelCoreEnd = lowerParallelCoreEndResult.orElseThrow();

        BlockPos upperDriveStart = connectorStart.relative(top);
        Optional<BlockPos> upperDriveEndResult = validateBlockLine(
            level,
            expandSide,
            upperDriveStart,
            withinBounds(bounds, matchingStateFacing(NEBlocks.COMPUTATION_DRIVE, front))
        );
        if (upperDriveEndResult.isEmpty()) {
            return false;
        }
        BlockPos upperDriveEnd = upperDriveEndResult.orElseThrow();

        BlockPos lowerDriveStart = connectorStart.relative(down);
        Optional<BlockPos> lowerDriveEndResult = validateBlockLine(
            level,
            expandSide,
            lowerDriveStart,
            withinBounds(bounds, matchingStateFacing(NEBlocks.COMPUTATION_DRIVE, front))
        );
        if (lowerDriveEndResult.isEmpty()) {
            return false;
        }
        BlockPos lowerDriveEnd = lowerDriveEndResult.orElseThrow();

        List<BlockPos> tails = List.of(
            connectorEnd,
            threadingCoreEnd,
            upperDriveEnd,
            lowerDriveEnd,
            upperParallelCoreEnd,
            lowerParallelCoreEnd
        );

        if (!ensureSameSurface(tails)) {
            return false;
        }
        List<BlockPos> tailCasings = List.of(
            threadingCoreEnd.relative(expandSide),
            upperDriveEnd.relative(expandSide),
            lowerDriveEnd.relative(expandSide),
            upperParallelCoreEnd.relative(expandSide),
            lowerParallelCoreEnd.relative(expandSide)
        );
        BlockPos coolerPos = connectorEnd.relative(expandSide);
        if (!isEndWallAtBounds(bounds, coolerPos, expandSide)) {
            return false;
        }
        if (!validateBlock(
            level,
            coolerPos,
            matchingCoolingController(level, tier, expandSide),
            coolerPos
        )) {
            return false;
        }
        return validateBlocks(level, tailCasings, (candidateState, reference) -> candidateState.is(reference.get()), NEBlocks.COMPUTATION_CASING);
    }

    @Override
    public boolean isValidBlockEntity(BlockEntity te) {
        if (te instanceof cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationNetworkSwitchBlockEntity sw) {
            return sw.getLevel() instanceof ServerLevel level && isNetworkSwitchAt(level, sw.getBlockPos());
        }
        return (te instanceof NEBlockEntity<?,?> neBlockEntity && neBlockEntity.getCalculator() instanceof NEComputationClusterCalculator);
    }

    private static boolean isNetworkSwitchAt(ServerLevel level, BlockPos switchPos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = switchPos.relative(direction);
            if (level.hasChunkAt(neighbor) && level.getBlockEntity(neighbor) instanceof ECOComputationSystemBlockEntity controller
                && NENetworkSwitchUtil.canUseNetworkSwitch(controller.getTier())
                && NENetworkSwitchUtil.isSwitchPosition(switchPos, controller.getBlockPos(), controller.getBlockState())) return true;
        }
        return false;
    }

    private static void syncNetworkSwitchState(ServerLevel level, BlockPos controllerPos, BlockState controllerState, boolean mirrored) {
        BlockPos switchPos = NENetworkSwitchUtil.switchPosition(controllerPos, controllerState, mirrored);
        BlockState switchState = level.getBlockState(switchPos);
        boolean normal = switchState.is(NEBlocks.COMPUTATION_NETWORK_SWITCH.get());
        boolean highEnergy = switchState.is(NEBlocks.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH.get());
        NENetworkSwitchUtil.syncFormed(level, controllerPos, controllerState, mirrored);
        level.setBlock(controllerPos, level.getBlockState(controllerPos)
            .setValue(cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem.NETWORK_SWITCH, normal)
            .setValue(cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem.HIGH_ENERGY_NETWORK_SWITCH, highEnergy), Block.UPDATE_CLIENTS);
    }

    private static void clearNetworkSwitchState(ServerLevel level, BlockPos controllerPos, BlockState controllerState) {
        NENetworkSwitchUtil.clearFormed(level, controllerPos, controllerState);
        BlockState current = level.getBlockState(controllerPos);
        level.setBlock(controllerPos, current
            .setValue(cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem.NETWORK_SWITCH, false)
            .setValue(cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem.HIGH_ENERGY_NETWORK_SWITCH, false), Block.UPDATE_CLIENTS);
    }

    private boolean validateCasingOrNetworkSwitch(ServerLevel level, BlockPos controllerPos, IECOTier tier, Direction top, Direction down, Direction side) {
        BlockPos center = controllerPos.relative(side);
        if (activeVerificationBounds != null && !activeVerificationBounds.isInside(center)) return false;
        BlockState state = level.getBlockState(center);
        boolean sw = NENetworkSwitchUtil.isCompatibleSwitch(state, NEBlocks.COMPUTATION_CASING.getDefaultState());
        if (!state.is(NEBlocks.COMPUTATION_CASING.get()) && !sw) return false;
        if (sw && !NENetworkSwitchUtil.canUseNetworkSwitch(tier)) return false;
        return validateBlock(level, center.relative(top), (candidateState, reference) -> candidateState.is(reference.get()), NEBlocks.COMPUTATION_CASING)
            && validateBlock(level, center.relative(down), (candidateState, reference) -> candidateState.is(reference.get()), NEBlocks.COMPUTATION_CASING);
    }

    private BiPredicate<BlockState, BlockPos> matchingParallelCore(
        Level level,
        IECOTier tier,
        Direction facing
    ) {
        return (s, p) -> {
            var context = ECOMultiblockParts.context(level, p);
            return ECOMultiblockParts.matchesTiered(context, ECOMultiblockParts.Role.COMPUTATION_PARALLEL_CORE, tier,
                s.getBlock() instanceof ECOComputationParallelCore, facing, ECOComputationParallelCoreBlockEntity.class);
        };
    }

    private BiPredicate<BlockState, BlockPos> matchingThreadingCore(
        Level level,
        IECOTier tier,
        Direction facing
    ) {
        return (s, p) -> {
            var context = ECOMultiblockParts.context(level, p);
            return ECOMultiblockParts.matchesTiered(context, ECOMultiblockParts.Role.COMPUTATION_THREADING_CORE, tier,
                s.getBlock() instanceof ECOComputationThreadingCore, facing, ECOComputationThreadingCoreBlockEntity.class);
        };
    }

    private BiPredicate<BlockState, BlockPos> matchingCoolingController(
        Level level,
        IECOTier tier,
        Direction facing
    ) {
        return (s, p) -> {
            var context = ECOMultiblockParts.context(level, p);
            return ECOMultiblockParts.matchesTiered(context, ECOMultiblockParts.Role.COOLING_CONTROLLER, tier,
                s.getBlock() instanceof ECOComputationCoolingController, facing, ECOComputationCoolingControllerBlockEntity.class);
        };
    }

}
