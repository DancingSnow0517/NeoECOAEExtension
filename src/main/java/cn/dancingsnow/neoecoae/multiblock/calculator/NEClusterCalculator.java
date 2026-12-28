package cn.dancingsnow.neoecoae.multiblock.calculator;

import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockParts;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockReplacement;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockRequirements;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.api.orientation.RelativeSide;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECluster;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockBuildController;
import cn.dancingsnow.neoecoae.util.MultiBlockUtil;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings("BooleanMethodIsAlwaysInverted")
public abstract class NEClusterCalculator<C extends NECluster<C>> extends NEFootprintCalculator<NEBlockEntity<C, ?>, C> {

    public NEClusterCalculator(NEBlockEntity<C, ?> t) {
        super(t);
    }

    @Override
    public void calculateMultiblock(ServerLevel level, BlockPos pos) {
        if (isModificationInProgress() || target.isRemoved() || ECOMultiblockReplacement.isActive(level, pos)) return;
        C current = target.getCluster();
        if (current != null) {
            if (current.isDestroyed()) {
                target.updateCluster(null);
            } else {
                if (!validateFootprint(level,
                        BoundingBox.fromCorners(current.getBoundsMin(), current.getBoundsMax()))) disconnect();
                return;
            }
        }
        if (target instanceof MultiBlockBuildController.Host) {
            formFromController(level, pos);
            return;
        }

        // A late-loaded or newly placed part can trigger formation from any row.
        int scanLimit = maxLength();
        Set<BlockPos> triedHosts = null;
        for (Direction along : Direction.Plane.HORIZONTAL) {
            Direction across = along.getClockWise();
            BlockPos row = pos;
            for (int distance = 0; distance < scanLimit; distance++, row = row.relative(along)) {
                if (!level.hasChunkAt(row)) break;
                var part = level.getBlockEntity(row);
                if (!(part instanceof NEBlockEntity<?, ?> member) || member.getCluster() != null
                        || !isValidBlockEntity(part)) break;
                if (distance == 0 && (along == Direction.SOUTH || along == Direction.WEST)) continue;
                for (BlockPos candidate : BlockPos.betweenClosed(row.below().relative(across),
                        row.above().relative(across.getOpposite()))) {
                    if (!level.hasChunkAt(candidate)) continue;
                    var block = level.getBlockEntity(candidate);
                    if (block instanceof NEBlockEntity<?, ?> host && host instanceof MultiBlockBuildController.Host
                            && host.getCluster() == null && isValidBlockEntity(host)) {
                        if (triedHosts == null) triedHosts = new HashSet<>();
                        if (!triedHosts.add(host.getBlockPos())) continue;
                        if (host.getCalculator().formFromController(level, pos)) return;
                    }
                }
            }
        }
    }

    protected boolean isEndWallCandidate(ServerLevel level, BlockPos capPos, Direction expandSide) {
        return validateBlock(level, capPos, (candidateState, reference) -> candidateState.is(reference.get()), casing());
    }

    protected boolean allowsFallbackEndWallProbe() {
        return true;
    }

    private boolean formFromController(ServerLevel level, BlockPos member) {
        BlockPos origin = target.getBlockPos();
        if (ECOMultiblockReplacement.isActive(level, origin)) return false;
        Direction front = target.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        Direction back = front.getOpposite();
        for (Direction end : List.of(front.getClockWise(), front.getCounterClockWise())) {
            BlockPos fixedEnd = origin.relative(end.getOpposite());
            BlockPos port = fixedEnd.relative(back);
            if (!level.hasChunkAt(port)) continue;
            var portEntity = level.getBlockEntity(port);
            if (!(portEntity instanceof NEBlockEntity<?, ?> portMember) || portMember.getCluster() != null
                    || !isValidBlockEntity(portEntity)) continue;

            // Prefer end-wall candidates matching casing()/custom predicates first.
            // Custom calculator subclasses that use non-casing end walls fall back to probing
            // remaining unowned offsets in ascending length order so touching unformed machines
            // still form at their own end wall instead of overshooting into the neighbor.
            BlockPos cap = origin.relative(end, 2).above();
            List<BlockPos> fallbackCaps = null;
            for (int offset = 2; offset < maxLength() - 1; offset++, cap = cap.relative(end)) {
                if (!level.hasChunkAt(cap)) break;
                var capEntity = level.getBlockEntity(cap);
                if (!(capEntity instanceof NEBlockEntity<?, ?> capMember) || capMember.getCluster() != null
                        || !isValidBlockEntity(capEntity)) break;
                if (isEndWallCandidate(level, cap, end)) {
                    var bounds = BoundingBox.fromCorners(fixedEnd.below().relative(back), cap);
                    if (bounds.isInside(member) && validateFootprint(level, bounds)) return true;
                } else if (allowsFallbackEndWallProbe()) {
                    if (fallbackCaps == null) fallbackCaps = new ArrayList<>();
                    fallbackCaps.add(cap);
                }
            }
            if (fallbackCaps != null) {
                for (BlockPos fallbackCap : fallbackCaps) {
                    var bounds = BoundingBox.fromCorners(fixedEnd.below().relative(back), fallbackCap);
                    if (bounds.isInside(member) && validateFootprint(level, bounds)) return true;
                }
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void updateBlockEntities(C c, ServerLevel level, BlockPos min, BlockPos max) {
        for (BlockPos blockPos : BlockPos.betweenClosed(min, max)) {
            BlockEntity candidate = level.getBlockEntity(blockPos);
            if (!(candidate instanceof NEBlockEntity<?, ?>) || !isValidBlockEntity(candidate)) {
                this.disconnect();
                return;
            }
            NEBlockEntity<C, ?> blockEntity = (NEBlockEntity<C, ?>) candidate;
            c.addBlockEntity(blockEntity);
        }
        c.getBlockEntities().forEachRemaining(it -> {
            if (it instanceof NEBlockEntity<?, ?> blockEntity) {
                updateClusterUnchecked(blockEntity, c);
            }
        });
        c.updateFormed(true);
        this.onClusterAttached(c);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void updateClusterUnchecked(NEBlockEntity<?, ?> blockEntity, NECluster<?> cluster) {
        ((NEBlockEntity) blockEntity).updateCluster(cluster);
    }

    protected void onClusterAttached(C cluster) {
    }

    @Override
    public boolean checkMultiblockScale(BlockPos min, BlockPos max) {
        int sizeX = max.getX() - min.getX() + 1;
        int sizeY = max.getY() - min.getY() + 1;
        int sizeZ = max.getZ() - min.getZ() + 1;

        if (sizeX > sizeZ) {
            return sizeX <= maxLength() && sizeY == 3 && sizeZ == 2;
        } else {
            return sizeZ <= maxLength() && sizeY == 3 && sizeX == 2;
        }
    }

    protected abstract int maxLength();

    protected abstract java.util.function.Supplier<? extends Block> casing();

    protected static boolean expandsInside(BlockPos min, BlockPos max, BlockPos controller, Direction expansion) {
        return BoundingBox.fromCorners(min, max).isInside(controller.relative(expansion, 2));
    }

    protected static BiPredicate<BlockState, BlockPos> withinBounds(
        @Nullable BoundingBox bounds,
        BiPredicate<BlockState, BlockPos> predicate
    ) {
        if (bounds == null) {
            return predicate;
        }
        return (state, pos) -> bounds.isInside(pos) && predicate.test(state, pos);
    }

    protected static boolean isEndWallAtBounds(
        @Nullable BoundingBox bounds,
        BlockPos endWallPos,
        Direction expandSide
    ) {
        return bounds == null
            || (bounds.isInside(endWallPos) && !bounds.isInside(endWallPos.relative(expandSide)));
    }

    @FunctionalInterface
    public interface Factory<C extends NECluster<C>> {
        NEClusterCalculator<C> create(NEBlockEntity<C, ?> blockEntity);
    }

    public static boolean validateBlock(Level level, BlockPos pos, Predicate<BlockState> fn) {
        return fn.test(level.getBlockState(pos));
    }

    public static <T> boolean validateBlock(Level level, BlockPos pos, BiPredicate<BlockState, T> fn, T value) {
        BlockState actual = level.getBlockState(pos);
        boolean accepted = fn.test(actual, value);
        Block block = value instanceof Block direct ? direct
            : value instanceof java.util.function.Supplier<?> supplier && supplier.get() instanceof Block held ? held : null;
        if (block == null) {
            return accepted;
        }
        BlockState expected = block.defaultBlockState();
        var role = ECOMultiblockParts.acceptsExpected(
            ECOMultiblockParts.context(level, pos), expected);
        return ECOMultiblockRequirements.accepts(
            new ECOMultiblockRequirements.Context(level, pos.immutable(), expected, actual),
            role == null ? accepted : role);
    }

    public static BlockPos expandTowards(Level level, Direction direction, BlockPos start, java.util.function.Supplier<? extends Block> type) {
        return expandTowards(level, direction, start, type.get());
    }

    public static BlockPos expandTowards(Level level, Direction direction, BlockPos start, Block type) {
        BlockPos.MutableBlockPos mutable = start.mutable();
        // Reuse the mutable cursor while probing long structures to avoid one allocation per block.
        BlockPos pos = mutable.relative(direction);
        while (level.hasChunkAt(pos) && level.getBlockState(pos).is(type)) {
            mutable.move(direction);
            pos = mutable.relative(direction);
        }
        return mutable.immutable();
    }

    public static BlockPos expandTowards(Level level, Direction direction, BlockPos start, Predicate<BlockState> fn) {
        BlockPos.MutableBlockPos mutable = start.mutable();
        BlockPos pos = mutable.relative(direction);
        while (level.hasChunkAt(pos) && fn.test(level.getBlockState(pos))) {
            mutable.move(direction);
            pos = mutable.relative(direction);
        }
        return mutable.immutable();
    }

    public static BlockPos expandTowards(Level level, Direction direction, BlockPos start, BiPredicate<BlockState, BlockPos> fn) {
        BlockPos.MutableBlockPos mutable = start.mutable();
        BlockPos pos = mutable.relative(direction);
        while (level.hasChunkAt(pos) && fn.test(level.getBlockState(pos), pos)) {
            mutable.move(direction);
            pos = mutable.relative(direction);
        }
        return mutable.immutable();
    }

    public static boolean validateBlocks(Level level, BlockPos from, BlockPos to, Predicate<BlockState> fn) {
        for (BlockPos blockPos : BlockPos.betweenClosed(from, to)) {
            if (!validateBlock(level, blockPos, fn)) {
                return false;
            }
        }
        return true;
    }

    public static <T> boolean validateBlocks(Level level, Iterable<BlockPos> iterable, BiPredicate<BlockState, T> fn, T value) {
        for (BlockPos blockPos : iterable) {
            if (!fn.test(level.getBlockState(blockPos), value)) {
                return false;
            }
        }
        return true;
    }

    public static <T> boolean validateBlocks(Level level, BlockPos from, BlockPos to, BiPredicate<BlockState, T> fn, T value) {
        return validateBlocks(level, BlockPos.betweenClosed(from, to), fn, value);
    }

    protected final boolean validateCasing(
        ServerLevel level,
        BlockPos centerPos,
        Direction top,
        Direction down,
        java.util.function.Supplier<? extends Block> casing
    ) {
        if (!validateBlock(level, centerPos, (candidateState, reference) -> candidateState.is(reference.get()), casing)) {
            return false;
        }
        if (!validateBlock(level, centerPos.relative(top), (candidateState, reference) -> candidateState.is(reference.get()), casing)) {
            return false;
        }
        return validateBlock(level, centerPos.relative(down), (candidateState, reference) -> candidateState.is(reference.get()), casing);
    }

    protected final boolean validateCasing(
        ServerLevel level,
        BlockPos centerPos,
        Direction top,
        Direction down
    ) {
        return validateCasing(level, centerPos, top, down, casing());
    }

    protected final boolean validateCasing(
        ServerLevel level,
        BlockPos origin,
        Direction top,
        Direction down,
        Direction direction
    ) {
        return validateCasing(level, origin.relative(direction), top, down);
    }

    protected boolean validateInterface(
        ServerLevel level,
        BlockPos interfacePos,
        Direction top,
        Direction down,
        java.util.function.Supplier<? extends Block> interfaceType,
        java.util.function.Supplier<? extends Block> casingType
    ) {
        if (!validateBlock(level, interfacePos, (candidateState, reference) -> candidateState.is(reference.get()), interfaceType)) {
            return false;
        }
        if (!validateBlock(level, interfacePos.relative(top), (candidateState, reference) -> candidateState.is(reference.get()), casingType)) {
            return false;
        }
        return validateBlock(level, interfacePos.relative(down), (candidateState, reference) -> candidateState.is(reference.get()), casingType);
    }

    protected static boolean ensureSameSurface(List<BlockPos> list) {
        int x = cn.dancingsnow.neoecoae.platform.JdkCompat.first(list).getX();
        int y = cn.dancingsnow.neoecoae.platform.JdkCompat.first(list).getY();
        int z = cn.dancingsnow.neoecoae.platform.JdkCompat.first(list).getZ();
        boolean sameX = true;
        boolean sameY = true;
        boolean sameZ = true;
        for (BlockPos blockPos : list) {
            if (blockPos.getX() != x) {
                sameX = false;
            }
            if (blockPos.getY() != y) {
                sameY = false;
            }
            if (blockPos.getZ() != z) {
                sameZ = false;
            }
            x = blockPos.getX();
            y = blockPos.getY();
            z = blockPos.getZ();
        }
        return sameX || sameY || sameZ;
    }

    protected static Optional<BlockPos> validateBlockLine(
        Level level,
        Direction expandDirection,
        BlockPos start,
        BiPredicate<BlockState, BlockPos> blockPredicate
    ) {
        if (!validateBlock(
            level,
            start,
            it -> blockPredicate.test(it, start)
        )) {
            return Optional.empty();
        }
        BlockPos end = expandTowards(
            level,
            expandDirection,
            start,
            blockPredicate
        );
        return Optional.of(end);
    }

    protected final <T extends NEBlockEntity<?, ?>> Optional<ControllerContext<T>> findUniqueController(
        ServerLevel level,
        BlockPos min,
        BlockPos max,
        Class<T> controllerType
    ) {
        Set<BlockPos> validControllerPositions = MultiBlockUtil.allPossibleController(min, max);
        Optional<T> controller = findUnique(
            BlockPos.betweenClosed(min, max),
            pos -> controllerType.isInstance(level.getBlockEntity(pos))
                ? controllerType.cast(level.getBlockEntity(pos))
                : null
        );
        if (controller.isEmpty()) {
            return Optional.empty();
        }

        T blockEntity = controller.orElseThrow();
        if (!validControllerPositions.contains(blockEntity.getBlockPos())) {
            return Optional.empty();
        }
        BlockState state = blockEntity.getBlockState();
        IOrientationStrategy strategy = OrientationStrategies.horizontalFacing();
        Direction back = strategy.getSide(state, RelativeSide.BACK);
        Direction top = strategy.getSide(state, RelativeSide.TOP);
        Direction left = strategy.getSide(state, RelativeSide.LEFT);
        return Optional.of(new ControllerContext<>(
            blockEntity,
            blockEntity.getBlockPos(),
            state,
            back.getOpposite(),
            back,
            top,
            top.getOpposite(),
            left,
            left.getOpposite()
        ));
    }

    protected final <T extends NEBlockEntity<?, ?>> Optional<T> findCandidateController(
        ServerLevel level, BlockPos min, BlockPos max, Class<T> controllerType
    ) {
        return findUnique(MultiBlockUtil.allPossibleController(min, max), pos -> {
            BlockEntity candidate = level.getBlockEntity(pos);
            return controllerType.isInstance(candidate) ? controllerType.cast(candidate) : null;
        });
    }

    static <T> Optional<T> findUnique(Iterable<BlockPos> positions, Function<BlockPos, T> finder) {
        T found = null;
        for (BlockPos pos : positions) {
            T candidate = finder.apply(pos);
            if (candidate == null) {
                continue;
            }
            if (found != null) {
                return Optional.empty();
            }
            found = candidate;
        }
        return Optional.ofNullable(found);
    }

    protected static BiPredicate<BlockState, BlockPos> matchingStateFacing(
        java.util.function.Supplier<? extends Block> block,
        Direction facing
    ) {
        BlockState expected = block.get().defaultBlockState();
        if (expected.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            expected = expected.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        BlockState wanted = expected;
        return (state, pos) -> {
            var role = ECOMultiblockParts.acceptsExpected(
                new ECOMultiblockParts.Context(null, pos.immutable(), state, null), wanted);
            return ECOMultiblockRequirements.accepts(
                new ECOMultiblockRequirements.Context(null, pos.immutable(), wanted, state),
                role == null ? state.is(block.get()) && state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(facing) == facing : role);
        };
    }

    protected record ControllerContext<T extends NEBlockEntity<?, ?>>(
        T controller,
        BlockPos position,
        BlockState state,
        Direction front,
        Direction back,
        Direction top,
        Direction down,
        Direction left,
        Direction right
    ) {
    }
}
