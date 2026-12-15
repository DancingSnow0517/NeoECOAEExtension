package cn.dancingsnow.neoecoae.multiblock.placement;

import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockParts;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockRequirements;

import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MultiBlockPlacementService {
    private static final int PLACEMENT_DELAY_TICKS = 1;
    public enum PlacementTickResult {
        WAITING,
        ADVANCED,
        COMPLETED,
        BLOCKED
    }

    private MultiBlockPlacementService() {
    }

    public static MultiBlockPlacementPlan preview(
        Level level,
        BlockPos controllerPos,
        BlockState controllerState,
        MultiBlockDefinition definition,
        int repeats,
        boolean mirrored
    ) {
        MultiBlockPlanContext context = new MultiBlockPlanContext(repeats);
        definition.createLevel(context);
        return plan(level, controllerPos, controllerState, definition, context.getPlannedBlocks(), Map.of(), mirrored);
    }

    /** Preserve unchanged formed parts and place the old end cap replacements last. */
    public static MultiBlockPlacementPlan previewExtension(
        Level level,
        BlockPos controllerPos,
        BlockState controllerState,
        MultiBlockDefinition definition,
        int currentRepeats,
        int repeats,
        boolean mirrored
    ) {
        Map<BlockPos, PlannedBlock> current = new HashMap<>();
        for (PlannedBlock plannedBlock : definition.requirements(currentRepeats)) {
            current.put(plannedBlock.relativePos(), plannedBlock);
        }

        return plan(level, controllerPos, controllerState, definition, definition.requirements(repeats), current, mirrored);
    }

    private static MultiBlockPlacementPlan plan(Level level, BlockPos controllerPos, BlockState controllerState,
            MultiBlockDefinition definition, List<PlannedBlock> target, Map<BlockPos, PlannedBlock> current,
            boolean mirrored) {
        Direction facing = controllerState.getOptionalValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)
            .orElse(Direction.NORTH);
        List<WorldPlannedBlock> allBlocks = new ArrayList<>();
        List<WorldPlannedBlock> missingBlocks = new ArrayList<>();
        List<WorldPlannedBlock> replacedBlocks = new ArrayList<>();
        List<BlockPos> conflictPositions = new ArrayList<>();
        List<RequiredItem> requiredItems = new ArrayList<>();
        int reusedBlockCount = 0;

        BlockPos switchPos = MultiBlockRotation.CONTROLLER_ANCHOR.east();
        boolean hasSwitch = definition == NEMultiBlocks.CRAFTING_L9_NORMAL || definition == NEMultiBlocks.CRAFTING_L9_HIGH_ENERGY
            || definition == NEMultiBlocks.COMPUTATION_L9_NORMAL || definition == NEMultiBlocks.COMPUTATION_L9_HIGH_ENERGY;
        for (PlannedBlock plannedBlock : target) {
            if (plannedBlock.relativePos().equals(MultiBlockRotation.CONTROLLER_ANCHOR)) {
                continue;
            }
            WorldPlannedBlock worldBlock = toWorld(plannedBlock, controllerPos, facing, mirrored);
            allBlocks.add(worldBlock);
            PlannedBlock old = current.get(plannedBlock.relativePos());
            boolean switchSlot = hasSwitch && plannedBlock.relativePos().equals(switchPos);
            if (!switchSlot && old != null && old.requirement().equals(plannedBlock.requirement())) {
                reusedBlockCount++;
                continue;
            }

            BlockState existingState = level.getBlockState(worldBlock.worldPos());
            if (switchSlot && canUpgradeSwitch(existingState, worldBlock.targetState())) {
                missingBlocks.add(worldBlock.replacingExisting(existingState));
                mergeItem(requiredItems, worldBlock.requiredItem());
                continue;
            }
            if (acceptsExisting(level, worldBlock, existingState)) {
                reusedBlockCount++;
                continue;
            }
            if (old != null && !switchSlot) {
                WorldPlannedBlock oldBlock = toWorld(old, controllerPos, facing, mirrored);
                if (acceptsExisting(level, oldBlock, existingState)) {
                    replacedBlocks.add(worldBlock.replacingExisting(existingState));
                    mergeItem(requiredItems, worldBlock.requiredItem());
                    continue;
                }
            } else if (existingState.isAir() || existingState.canBeReplaced()) {
                missingBlocks.add(worldBlock);
                mergeItem(requiredItems, worldBlock.requiredItem());
                continue;
            }
            conflictPositions.add(worldBlock.worldPos());
        }
        missingBlocks.addAll(replacedBlocks);

        return new MultiBlockPlacementPlan(allBlocks, missingBlocks, conflictPositions, requiredItems, reusedBlockCount);
    }

    private static boolean canUpgradeSwitch(BlockState existing, BlockState target) {
        if (target.is(NEBlocks.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH)) {
            return existing.is(NEBlocks.CRAFTING_CASING) || existing.is(NEBlocks.CRAFTING_NETWORK_SWITCH);
        }
        if (target.is(NEBlocks.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH)) {
            return existing.is(NEBlocks.COMPUTATION_CASING) || existing.is(NEBlocks.COMPUTATION_NETWORK_SWITCH);
        }
        return (target.is(NEBlocks.CRAFTING_NETWORK_SWITCH) && existing.is(NEBlocks.CRAFTING_CASING))
            || (target.is(NEBlocks.COMPUTATION_NETWORK_SWITCH) && existing.is(NEBlocks.COMPUTATION_CASING));
    }

    private static WorldPlannedBlock toWorld(PlannedBlock plannedBlock, BlockPos controllerPos, Direction facing, boolean mirrored) {
        return new WorldPlannedBlock(
            MultiBlockRotation.localToWorld(plannedBlock.relativePos(), controllerPos, facing, mirrored),
            MultiBlockRotation.rotateState(plannedBlock.targetState(), facing, mirrored),
            plannedBlock.requiredItem().copy(),
            plannedBlock.requirement().transform(state -> MultiBlockRotation.rotateState(state, facing, mirrored)));
    }

    public static boolean buildInstant(ServerLevel level, MultiBlockPlacementPlan plan, ServerPlayer player) {
        for (WorldPlannedBlock worldBlock : plan.getMissingBlocks()) {
            if (!placeBuildBlock(level, worldBlock, player)) return false;
        }
        return true;
    }

    public static MultiBlockBuildSession createBuildSession(ServerLevel level, MultiBlockPlacementPlan plan) {
        return new MultiBlockBuildSession(plan.getMissingBlocks(), PLACEMENT_DELAY_TICKS);
    }

    public static PlacementTickResult tickBuild(ServerLevel level, MultiBlockBuildSession session, ServerPlayer player) {
        if (session == null || session.isFinished()) {
            return PlacementTickResult.COMPLETED;
        }
        if (!session.tickDelay()) {
            return PlacementTickResult.WAITING;
        }

        if (!placeBuildBlock(level, session.getCurrentBlock(), player)) {
            return PlacementTickResult.BLOCKED;
        }
        session.advance(PLACEMENT_DELAY_TICKS);
        return session.isFinished() ? PlacementTickResult.COMPLETED : PlacementTickResult.ADVANCED;
    }

    private static boolean placeBuildBlock(ServerLevel level, WorldPlannedBlock worldBlock, ServerPlayer player) {
        if (!level.hasChunkAt(worldBlock.worldPos())
            || !level.getWorldBorder().isWithinBounds(worldBlock.worldPos())
            || !level.mayInteract(player, worldBlock.worldPos())) return false;
        BlockState existingState = level.getBlockState(worldBlock.worldPos());
        // Occupied or unavailable slots are left for the next incremental build.
        boolean replacing = worldBlock.replaces() != null
            && existingState.is(worldBlock.replaces().targetState().getBlock())
            && worldBlock.replaces().requirement().accepts(existingState);
        if (!replacing && acceptsExisting(level, worldBlock, existingState)) return true;
        if (!replacing && !existingState.isAir() && !existingState.canBeReplaced()) return true;
        if (!player.isCreative()
            && countMatchingItems(player, worldBlock.requiredItem()) < worldBlock.requiredItem().getCount()) return true;
        List<ItemStack> refunds = List.of();
        if (replacing) {
            var breakEvent = new BlockEvent.BreakEvent(level, worldBlock.worldPos(), existingState, player);
            if (NeoForge.EVENT_BUS.post(breakEvent).isCanceled()) return false;
            // Captured before the overwrite removes the block entity; creative placement consumes nothing either.
            if (!player.isCreative()) {
                refunds = Block.getDrops(existingState, level, worldBlock.worldPos(),
                    level.getBlockEntity(worldBlock.worldPos()), player, ItemStack.EMPTY);
            }
        }
        if (level.getBlockState(worldBlock.worldPos()) != existingState) return true;
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, worldBlock.worldPos(), Block.UPDATE_ALL);
        if (!placeWithPermissionCheck(level, worldBlock, player, snapshot)) return false;
        if (!player.isCreative() && !consumeRequiredItem(player, worldBlock.requiredItem())) {
            snapshot.restore();
            return false;
        }
        for (ItemStack refund : refunds) {
            player.getInventory().placeItemBackInInventory(refund);
        }
        playPlacementSound(level, worldBlock);
        return true;
    }

    public static boolean acceptsExisting(Level level, WorldPlannedBlock planned, BlockState actual) {
        var role = ECOMultiblockParts.acceptsExpected(
            ECOMultiblockParts.context(level, planned.worldPos()), planned.targetState());
        return ECOMultiblockRequirements.accepts(
            new ECOMultiblockRequirements.Context(
                level, planned.worldPos(), planned.targetState(), actual),
            role == null ? planned.requirement().accepts(actual) : role);
    }

    /** Validates the same alternatives used by previews/building without mutating the world. */
    public static boolean matches(Level level, BlockPos controllerPos, BlockState controllerState,
            MultiBlockDefinition definition, int repeats, boolean mirrored) {
        var plan = preview(level, controllerPos, controllerState, definition, repeats, mirrored);
        return plan.getConflictPositions().isEmpty() && plan.getMissingBlocks().isEmpty();
    }

    public static boolean hasRequiredItems(Player player, List<RequiredItem> requiredItems) {
        for (RequiredItem requiredItem : requiredItems) {
            if (countMatchingItems(player, requiredItem.stack()) < requiredItem.count()) {
                return false;
            }
        }
        return true;
    }

    public static int countMatchingItems(Player player, ItemStack target) {
        ReferenceSet<IItemHandler> visitedHandlers = new ReferenceOpenHashSet<>();
        return countMatchingItems(player.getInventory().items, target, visitedHandlers)
            + countMatchingItems(player.getInventory().offhand, target, visitedHandlers);
    }

    private static boolean consumeRequiredItem(Player player, ItemStack requiredItem) {
        ReferenceSet<IItemHandler> visitedHandlers = new ReferenceOpenHashSet<>();
        int remaining = requiredItem.getCount();
        remaining = consumeFromList(player.getInventory().items, requiredItem, remaining, visitedHandlers);
        if (remaining > 0) {
            remaining = consumeFromList(player.getInventory().offhand, requiredItem, remaining, visitedHandlers);
        }
        if (remaining > 0) {
            return false;
        }
        player.getInventory().setChanged();
        return true;
    }

    private static int countMatchingItems(List<ItemStack> stacks, ItemStack target, Set<IItemHandler> visitedHandlers) {
        int count = 0;
        for (ItemStack stack : stacks) {
            count += countMatchingItems(stack, target, visitedHandlers);
        }
        return count;
    }

    private static int countMatchingItems(ItemStack stack, ItemStack target, Set<IItemHandler> visitedHandlers) {
        if (stack.isEmpty()) {
            return 0;
        }

        int count = ItemStack.isSameItemSameComponents(stack, target) ? stack.getCount() : 0;
        IItemHandler itemHandler = stack.getCapability(Capabilities.ItemHandler.ITEM);
        if (itemHandler == null || !visitedHandlers.add(itemHandler)) {
            return count;
        }

        for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
            count += countMatchingItems(itemHandler.getStackInSlot(slot), target, visitedHandlers);
        }
        return count;
    }

    private static int consumeFromList(List<ItemStack> stacks, ItemStack target, int remaining, Set<IItemHandler> visitedHandlers) {
        for (ItemStack stack : stacks) {
            if (remaining <= 0) {
                return 0;
            }
            remaining = consumeFromStack(stack, target, remaining, visitedHandlers);
        }
        return remaining;
    }

    private static int consumeFromStack(ItemStack stack, ItemStack target, int remaining, Set<IItemHandler> visitedHandlers) {
        if (remaining <= 0 || stack.isEmpty()) {
            return remaining;
        }

        if (ItemStack.isSameItemSameComponents(stack, target)) {
            int taken = Math.min(stack.getCount(), remaining);
            stack.shrink(taken);
            remaining -= taken;
            if (remaining <= 0) {
                return 0;
            }
        }

        IItemHandler itemHandler = stack.getCapability(Capabilities.ItemHandler.ITEM);
        if (itemHandler == null || !visitedHandlers.add(itemHandler)) {
            return remaining;
        }

        for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
            if (remaining <= 0) {
                return 0;
            }

            ItemStack slotStack = itemHandler.getStackInSlot(slot);
            if (slotStack.isEmpty()) {
                continue;
            }
            if (ItemStack.isSameItemSameComponents(slotStack, target)) {
                int toExtract = Math.min(slotStack.getCount(), remaining);
                ItemStack extracted = itemHandler.extractItem(slot, toExtract, false);
                remaining -= extracted.getCount();
                if (remaining <= 0) {
                    return 0;
                }
            }

            remaining = consumeFromStack(itemHandler.getStackInSlot(slot), target, remaining, visitedHandlers);
        }
        return remaining;
    }

    private static void mergeItem(List<RequiredItem> requiredItems, ItemStack toAdd) {
        for (int i = 0; i < requiredItems.size(); i++) {
            RequiredItem requiredItem = requiredItems.get(i);
            if (ItemStack.isSameItemSameComponents(requiredItem.stack(), toAdd)) {
                requiredItems.set(i, requiredItem.grow(toAdd.getCount()));
                return;
            }
        }
        requiredItems.add(new RequiredItem(toAdd, toAdd.getCount()));
    }

    private static boolean placeWithPermissionCheck(ServerLevel level, WorldPlannedBlock worldBlock,
            ServerPlayer player, BlockSnapshot snapshot) {
        BlockPos pos = worldBlock.worldPos();
        BlockState placedAgainst = level.getBlockState(pos.below());
        if (!level.setBlock(pos, worldBlock.targetState(), Block.UPDATE_ALL)) {
            return false;
        }
        BlockEvent.EntityPlaceEvent event = new BlockEvent.EntityPlaceEvent(snapshot, placedAgainst, player);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            snapshot.restore();
            return false;
        }
        BlockState placedState = level.getBlockState(pos);
        if (!acceptsExisting(level, worldBlock, placedState)) {
            // Placement listeners may rotate the new block. Keep its derived state and only
            // restore planned directions; accepted alternative blocks already passed above.
            if (placedState.is(worldBlock.targetState().getBlock())) {
                BlockState correctedState = placedState;
                for (var property : worldBlock.targetState().getProperties()) {
                    if (property instanceof DirectionProperty directionProperty) {
                        correctedState = correctedState.setValue(directionProperty,
                            worldBlock.targetState().getValue(directionProperty));
                    }
                }
                if (correctedState != placedState) {
                    level.setBlock(pos, correctedState, Block.UPDATE_ALL);
                }
            }
            if (!acceptsExisting(level, worldBlock, level.getBlockState(pos))) {
                snapshot.restore();
                return false;
            }
        }
        return true;
    }

    private static void playPlacementSound(ServerLevel level, WorldPlannedBlock worldBlock) {
        SoundType soundType = worldBlock.targetState().getSoundType(level, worldBlock.worldPos(), null);
        level.playSound(
            null,
            worldBlock.worldPos(),
            soundType.getPlaceSound(),
            SoundSource.BLOCKS,
            (soundType.getVolume() + 1.0F) / 2.0F,
            soundType.getPitch() * 0.8F
        );
    }
}
