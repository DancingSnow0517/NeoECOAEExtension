package cn.dancingsnow.neoecoae.multiblock.world;

import cn.dancingsnow.neoecoae.multiblock.SlotPredicate;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * {@link BlockState}-backed {@link SlotPredicate} carrying canonical placement state, acceptance predicate,
 * previewable alternative states, optional in-place upgrade predicate, and required item for auto-building.
 */
public final class BlockSlotRule implements SlotPredicate<BlockState> {
    private final BlockState targetState;
    private final List<BlockState> previewStates;
    private final Predicate<BlockState> matcher;
    private final Predicate<BlockState> upgradeableFrom;
    private final Item requiredItem;

    private BlockSlotRule(
        BlockState targetState,
        List<BlockState> previewStates,
        Predicate<BlockState> matcher,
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
            state -> state.is(block),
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
        return new BlockSlotRule(targetState, List.of(targetState), matcher, upgradeableFrom, requiredItem.asItem());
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
            state -> matcher.test(state) || state.is(block),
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
        return matcher.test(state);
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
