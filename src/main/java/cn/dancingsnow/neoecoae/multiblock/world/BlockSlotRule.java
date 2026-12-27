package cn.dancingsnow.neoecoae.multiblock.world;

import cn.dancingsnow.neoecoae.multiblock.SlotPredicate;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * {@link BlockState}-backed {@link SlotPredicate} carrying canonical placement state, orientation-aware
 * acceptance predicate, previewable alternative states, optional in-place upgrade predicate, and
 * required item for auto-building.
 */
public final class BlockSlotRule implements SlotPredicate<BlockState> {
    private static final StructureOrientation CANONICAL_ORIENTATION = StructureOrientation.of(Direction.NORTH, false);

    private final BlockState targetState;
    private final List<BlockState> previewStates;
    private final BiPredicate<BlockState, StructureOrientation> matcher;
    private final Predicate<BlockState> upgradeableFrom;
    private final Item requiredItem;

    private BlockSlotRule(
        BlockState targetState,
        List<BlockState> previewStates,
        BiPredicate<BlockState, StructureOrientation> matcher,
        Predicate<BlockState> upgradeableFrom,
        Item requiredItem
    ) {
        this.targetState = Objects.requireNonNull(targetState, "targetState");
        this.previewStates = List.copyOf(previewStates);
        this.matcher = Objects.requireNonNull(matcher, "matcher");
        this.upgradeableFrom = Objects.requireNonNull(upgradeableFrom, "upgradeableFrom");
        this.requiredItem = Objects.requireNonNull(requiredItem, "requiredItem");
    }

    public static BlockSlotRule exactBlock(Block block) {
        return exactState(block.defaultBlockState());
    }

    public static BlockSlotRule exactState(BlockState targetState) {
        Block block = targetState.getBlock();
        return new BlockSlotRule(
            targetState,
            List.of(targetState),
            (state, orientation) -> state.is(block) && matchesFacing(state, targetState, orientation),
            state -> false,
            block.asItem()
        );
    }

    public static BlockSlotRule of(
        BlockState targetState,
        Predicate<BlockState> matcher,
        Predicate<BlockState> upgradeableFrom,
        ItemLike requiredItem
    ) {
        Objects.requireNonNull(matcher, "matcher");
        return new BlockSlotRule(
            targetState,
            List.of(targetState),
            (state, orientation) -> matcher.test(state) && matchesFacing(state, targetState, orientation),
            upgradeableFrom,
            requiredItem.asItem()
        );
    }

    public BlockSlotRule accepting(Block alternative) {
        return accepting(alternative.defaultBlockState());
    }

    public BlockSlotRule accepting(BlockState alternativeState) {
        Block block = alternativeState.getBlock();
        List<BlockState> nextPreview = new ArrayList<>(previewStates.size() + 1);
        nextPreview.addAll(previewStates);
        nextPreview.add(alternativeState);
        return new BlockSlotRule(
            targetState,
            nextPreview,
            (state, orientation) -> matcher.test(state, orientation)
                || (state.is(block) && matchesFacing(state, alternativeState, orientation)),
            upgradeableFrom,
            requiredItem
        );
    }

    public BlockSlotRule upgradeableFrom(Block previous) {
        return new BlockSlotRule(
            targetState,
            previewStates,
            matcher,
            state -> upgradeableFrom.test(state) || state.is(previous),
            requiredItem
        );
    }

    public static boolean matchesFacing(
        BlockState actual,
        BlockState canonicalTarget,
        StructureOrientation orientation
    ) {
        if (canonicalTarget.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            if (!actual.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                return false;
            }
            Direction expected = orientation.transformDirection(
                canonicalTarget.getValue(BlockStateProperties.HORIZONTAL_FACING)
            );
            return actual.getValue(BlockStateProperties.HORIZONTAL_FACING) == expected;
        }
        if (canonicalTarget.hasProperty(BlockStateProperties.FACING)) {
            if (!actual.hasProperty(BlockStateProperties.FACING)) {
                return false;
            }
            Direction expected = orientation.transformDirection(
                canonicalTarget.getValue(BlockStateProperties.FACING)
            );
            return actual.getValue(BlockStateProperties.FACING) == expected;
        }
        return true;
    }

    public Item requiredItem() {
        return requiredItem;
    }

    /** Returns all canonical and alternative preview states rotated into the given world orientation. */
    public List<BlockState> previewStates(StructureOrientation orientation) {
        return previewStates.stream().map(orientation::transformState).toList();
    }

    /** Returns distinct non-air items accepted by this slot, for JEI cycling ingredients and recipe lookup. */
    public List<Item> acceptedItems() {
        Set<Item> items = new LinkedHashSet<>();
        if (requiredItem != Items.AIR) {
            items.add(requiredItem);
        }
        for (BlockState state : previewStates) {
            Item item = state.getBlock().asItem();
            if (item != Items.AIR) {
                items.add(item);
            }
        }
        return List.copyOf(items);
    }

    @Override
    public boolean matches(BlockState state) {
        return matcher.test(state, CANONICAL_ORIENTATION);
    }

    @Override
    public boolean matches(BlockState state, StructureOrientation orientation) {
        return matcher.test(state, orientation);
    }

    @Override
    public BlockState targetState() {
        return targetState;
    }

    @Override
    public boolean canUpgradeFrom(BlockState existingState) {
        return upgradeableFrom.test(existingState);
    }

    @Override
    public BlockState transformTarget(StructureOrientation orientation) {
        return orientation.transformState(targetState);
    }
}
