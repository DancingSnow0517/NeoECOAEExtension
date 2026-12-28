package cn.dancingsnow.neoecoae.multiblock.placement;

import org.jetbrains.annotations.Nullable;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockRequirements;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockParts;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.network.NENetworkSwitchUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.level.BlockEvent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class MultiBlockPlacementService {
    private static final int PLACEMENT_DELAY_TICKS = 1;
    public enum PlacementTickResult {
        WAITING,
        ADVANCED,
        COMPLETED,
        MISSING_ITEMS,
        BLOCKED
    }

    private MultiBlockPlacementService() {
    }
    /** Terminal dismantling uses ordinary block loot/removal so packed recovery and addons keep their hooks. */
    public static boolean dismantle(ServerLevel level,cn.dancingsnow.neoecoae.multiblock.INEMultiblockBuildHost host,ServerPlayer player){
        if(!(host instanceof cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity<?,?> controller)||controller.getCluster()==null)return false;
        var positions=new ArrayList<BlockPos>();controller.getCluster().getBlockEntities().forEachRemaining(be->{if(!be.getBlockPos().equals(host.getHostPos()))positions.add(be.getBlockPos().immutable());});
        for(var pos:positions)if(!level.hasChunkAt(pos)||!level.mayInteract(player,pos))return false;
        boolean changed=false;
        for(var pos:positions){
            if(net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(level,player.gameMode.getGameModeForPlayer(),player,pos)==-1)continue;
            var before=java.util.Collections.newSetFromMap(new IdentityHashMap<net.minecraft.world.entity.item.ItemEntity,Boolean>());
            var box=new net.minecraft.world.phys.AABB(pos).inflate(1);
            before.addAll(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box));
            if(level.destroyBlock(pos,true,player)){
                changed=true;
                for(var entity:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box))if(!before.contains(entity)){
                    var stack=entity.getItem();player.getInventory().add(stack);if(stack.isEmpty())entity.discard();else entity.setItem(stack);
                }
            }
        }
        controller.rebuildMultiblock();return changed;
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
            if (!isBuildPositionAvailable(level, worldBlock.worldPos())) {
                conflictPositions.add(worldBlock.worldPos());
                continue;
            }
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
            if (acceptsExisting(level, worldBlock, existingState)
                    || (plannedBlock.relativePos().equals(switchPos)
                    && (definition == NEMultiBlocks.CRAFTING_SYSTEM_L9 || definition == NEMultiBlocks.COMPUTATION_SYSTEM_L9)
                    && NENetworkSwitchUtil.isCompatibleSwitch(existingState, worldBlock.targetState()))) {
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
        // Leave the existing end wall intact while the extension has unresolved conflicts.
        if (conflictPositions.isEmpty()) {
            missingBlocks.addAll(replacedBlocks);
        }

        return new MultiBlockPlacementPlan(allBlocks, missingBlocks, conflictPositions, requiredItems, reusedBlockCount);
    }

    private static boolean canUpgradeSwitch(BlockState existing, BlockState target) {
        if (target.is(NEBlocks.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH.get())) {
            return existing.is(NEBlocks.CRAFTING_CASING.get()) || existing.is(NEBlocks.CRAFTING_NETWORK_SWITCH.get());
        }
        if (target.is(NEBlocks.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH.get())) {
            return existing.is(NEBlocks.COMPUTATION_CASING.get()) || existing.is(NEBlocks.COMPUTATION_NETWORK_SWITCH.get());
        }
        return (target.is(NEBlocks.CRAFTING_NETWORK_SWITCH.get()) && existing.is(NEBlocks.CRAFTING_CASING.get()))
            || (target.is(NEBlocks.COMPUTATION_NETWORK_SWITCH.get()) && existing.is(NEBlocks.COMPUTATION_CASING.get()));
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

        WorldPlannedBlock current = session.getCurrentBlock();
        if (current.replaces() != null && !canUpgradeSwitch(current.replaces().targetState(), current.targetState())) {
            if (session.getSkippedBlockCount() > 0) {
                return PlacementTickResult.MISSING_ITEMS;
            }
            var failure = checkRemainingWall(level, session, player);
            if (failure != null) {
                return failure;
            }
        }
        if (!isBuildPositionAvailable(level, current.worldPos()) || !level.mayInteract(player, current.worldPos())) {
            return PlacementTickResult.BLOCKED;
        }
        if (!player.isCreative() && !acceptsExisting(level, current, level.getBlockState(current.worldPos()))
                && countMatchingItems(player, current.requiredItem()) < current.requiredItem().getCount()) {
            return PlacementTickResult.MISSING_ITEMS;
        }
        if (!placeBuildBlock(level, current, player)) {
            return PlacementTickResult.BLOCKED;
        }
        session.advance(PLACEMENT_DELAY_TICKS);
        return session.isFinished() ? PlacementTickResult.COMPLETED : PlacementTickResult.ADVANCED;
    }

    /** An extension can leave new columns incomplete, but must not open the old wall on a known shortage. */
    @Nullable
    private static PlacementTickResult checkRemainingWall(ServerLevel level, MultiBlockBuildSession session,
                                                         ServerPlayer player) {
        var materials = new ArrayList<RequiredItem>();
        for (var block : session.remainingBlocks()) {
            var old = block.replaces();
            if (old == null || !isBuildPositionAvailable(level, block.worldPos())
                || !level.mayInteract(player, block.worldPos())) {
                return PlacementTickResult.BLOCKED;
            }
            var actual = level.getBlockState(block.worldPos());
            if (acceptsExisting(level, block, actual)) {
                continue;
            }
            if (!actual.is(old.targetState().getBlock()) || !old.requirement().accepts(actual)) {
                return PlacementTickResult.BLOCKED;
            }
            mergeItem(materials, block.requiredItem());
        }
        return player.isCreative() || hasRequiredItems(player, materials)
            ? null : PlacementTickResult.MISSING_ITEMS;
    }

    private static boolean placeBuildBlock(ServerLevel level, WorldPlannedBlock worldBlock, ServerPlayer player) {
        if (player.level() != level || !isBuildPositionAvailable(level, worldBlock.worldPos())
            || !level.mayInteract(player, worldBlock.worldPos())) {
            return false;
        }
        BlockState existingState = level.getBlockState(worldBlock.worldPos());
        // Occupied or unavailable slots are left for the next incremental build.
        boolean replacing = worldBlock.replaces() != null
            && existingState.is(worldBlock.replaces().targetState().getBlock())
            && worldBlock.replaces().requirement().accepts(existingState);
        if (!replacing && acceptsExisting(level, worldBlock, existingState)) {
            return true;
        }
        if (!replacing && (worldBlock.replaces() != null || !existingState.isAir() && !existingState.canBeReplaced())) {
            return false;
        }
        if (worldBlock.requiredItem().isEmpty() && !player.isCreative()) {
            return false;
        }
        if (!player.isCreative()
            && countMatchingItems(player, worldBlock.requiredItem()) < worldBlock.requiredItem().getCount()) {
            return false;
        }
        List<ItemStack> refunds = List.of();
        if (replacing) {
            var breakEvent = new BlockEvent.BreakEvent(level, worldBlock.worldPos(), existingState, player);
            if (MinecraftForge.EVENT_BUS.post(breakEvent)) {
                return false;
            }
            // Captured before the overwrite removes the block entity; creative placement consumes nothing either.
            if (!player.isCreative()) {
                refunds = Block.getDrops(existingState, level, worldBlock.worldPos(),
                    level.getBlockEntity(worldBlock.worldPos()), player, ItemStack.EMPTY);
            }
        }
        if (level.getBlockState(worldBlock.worldPos()) != existingState) {
            return false;
        }
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, worldBlock.worldPos(), Block.UPDATE_ALL);
        if (!placeWithPermissionCheck(level, worldBlock, player, snapshot)) {
            return false;
        }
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

    private static boolean isBuildPositionAvailable(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos)
            && level.getWorldBorder().isWithinBounds(pos);
    }

    public static boolean hasRequiredItems(Player player, List<RequiredItem> requiredItems) {
        for (RequiredItem requiredItem : requiredItems) {
            if (countMatchingItems(player, requiredItem.stack()) < requiredItem.count()) {
                return false;
            }
        }
        return true;
    }

    /** Uses the same nested-inventory lookup as admission and consumption. */
    public static Component missingItemsMessage(Player player, List<RequiredItem> requiredItems) {
        var missing = Component.empty();
        for (RequiredItem required : requiredItems) {
            int shortage = required.count() - countMatchingItems(player, required.stack());
            if (shortage <= 0) continue;
            if (!missing.getSiblings().isEmpty()) missing.append(Component.literal(", "));
            missing.append(Component.translatable("gui.neoecoae.multiblock.build_missing_item",
                required.stack().getHoverName(), shortage));
        }
        return Component.translatable("gui.neoecoae.multiblock.status.not_enough_items")
            .append(Component.literal(": ")).append(missing);
    }

    /** Shared interruption feedback for the host UI and retained terminal build route. */
    public static Component placementFailureMessage(Player player, PlacementTickResult result, WorldPlannedBlock block) {
        if (result == PlacementTickResult.MISSING_ITEMS) {
            return missingItemsMessage(player, List.of(new RequiredItem(block.requiredItem(), block.requiredItem().getCount())));
        }
        BlockPos pos = block.worldPos();
        return Component.translatable("gui.neoecoae.multiblock.build_space_blocked", pos.getX(), pos.getY(), pos.getZ());
    }

    public static int countMatchingItems(Player player, ItemStack target) {
        Set<IItemHandler> visitedHandlers = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        return countMatchingItems(player.getInventory().items, target, visitedHandlers)
            + countMatchingItems(player.getInventory().offhand, target, visitedHandlers);
    }

    private static boolean consumeRequiredItem(Player player, ItemStack requiredItem) {
        Set<IItemHandler> visitedHandlers = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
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

        int count = ItemStack.isSameItemSameTags(stack, target) ? stack.getCount() : 0;
        IItemHandler itemHandler = stack.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
        if (itemHandler == null || !visitedHandlers.add(itemHandler)) {
            return count;
        }

        for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
            var nested = itemHandler.getStackInSlot(slot);
            if (ItemStack.isSameItemSameTags(nested, target)) {
                var available = itemHandler.extractItem(slot, nested.getCount(), true);
                if (ItemStack.isSameItemSameTags(available, target)) {
                    count += Math.min(available.getCount(), nested.getCount());
                }
            } else {
                count += countMatchingItems(nested, target, visitedHandlers);
            }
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

        if (ItemStack.isSameItemSameTags(stack, target)) {
            int taken = Math.min(stack.getCount(), remaining);
            stack.shrink(taken);
            remaining -= taken;
            if (remaining <= 0) {
                return 0;
            }
        }

        IItemHandler itemHandler = stack.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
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
            if (ItemStack.isSameItemSameTags(slotStack, target)) {
                int toExtract = Math.min(slotStack.getCount(), remaining);
                ItemStack extracted = itemHandler.extractItem(slot, toExtract, false);
                remaining -= extracted.getCount();
                if (remaining <= 0) {
                    return 0;
                }
            }

            // A slot that refused extraction must not be mutated through its borrowed stack.
            if (!ItemStack.isSameItemSameTags(slotStack, target)) {
                remaining = consumeFromStack(itemHandler.getStackInSlot(slot), target, remaining, visitedHandlers);
            }
        }
        return remaining;
    }

    private static void mergeItem(List<RequiredItem> requiredItems, ItemStack toAdd) {
        for (int i = 0; i < requiredItems.size(); i++) {
            RequiredItem requiredItem = requiredItems.get(i);
            if (ItemStack.isSameItemSameTags(requiredItem.stack(), toAdd)) {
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
        MinecraftForge.EVENT_BUS.post(event);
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
