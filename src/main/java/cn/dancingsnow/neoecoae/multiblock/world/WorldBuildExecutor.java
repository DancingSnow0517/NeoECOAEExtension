package cn.dancingsnow.neoecoae.multiblock.world;

import cn.dancingsnow.neoecoae.multiblock.BuildPlan;
import cn.dancingsnow.neoecoae.multiblock.BuildSession;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * Atomic NeoForge 26.4 world placement executor for {@link BuildPlan} and {@link BuildSession}.
 *
 * <p>Consumes materials inside a {@link Transaction} that commits only after placement succeeds and
 * {@link BlockEvent.EntityPlaceEvent} is not cancelled, guaranteeing item conservation on failure.
 */
public final class WorldBuildExecutor {
    private static final int DEFAULT_DELAY_TICKS = 1;

    private WorldBuildExecutor() {
    }

    public static BuildSession<BlockState> startSession(BuildPlan<BlockState> plan) {
        return new BuildSession<>(plan, DEFAULT_DELAY_TICKS);
    }

    public static BuildSession.TickResult tickSession(
        ServerLevel level,
        BuildSession<BlockState> session,
        ServerPlayer player
    ) {
        StructureOrientation orientation = session.orientation();
        return session.tick(slot -> placeSlot(level, slot, orientation, player));
    }

    public static boolean buildInstant(ServerLevel level, BuildPlan<BlockState> plan, ServerPlayer player) {
        if (!plan.canBuild()) {
            return false;
        }
        StructureOrientation orientation = plan.orientation();
        for (BuildPlan.PlannedSlot<BlockState> slot : plan.placeQueue()) {
            if (!placeSlot(level, slot, orientation, player)) {
                return false;
            }
        }
        return true;
    }

    public static boolean placeSlot(
        ServerLevel level,
        BuildPlan.PlannedSlot<BlockState> slot,
        StructureOrientation orientation,
        ServerPlayer player
    ) {
        BlockPos pos = slot.worldPos();
        if (!level.isLoaded(pos)) {
            return false;
        }

        BlockState existing = level.getBlockState(pos);
        if (slot.rule().matches(existing, orientation)) {
            return true;
        }

        boolean allowedReplace = existing.isAir()
            || existing.canBeReplaced()
            || slot.rule().canUpgradeFrom(existing)
            || (slot.isReplacement()
                && slot.replacedState() != null
                && existing.is(slot.replacedState().getBlock()));
        if (!allowedReplace) {
            return false;
        }

        Item requiredItem = slot.rule() instanceof BlockSlotRule blockRule
            ? blockRule.requiredItem()
            : slot.targetState().getBlock().asItem();
        boolean creative = player.isCreative();

        try (Transaction tx = Transaction.openRoot()) {
            if (!creative && requiredItem != Items.AIR && !extractFromPlayerOrContainers(player, requiredItem, tx)) {
                return false;
            }

            BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
            BlockEvent.EntityPlaceEvent placeEvent = new BlockEvent.EntityPlaceEvent(snapshot, existing, player);
            NeoForge.EVENT_BUS.post(placeEvent);
            if (placeEvent.isCanceled()) {
                return false;
            }

            if (!level.setBlock(pos, slot.targetState(), Block.UPDATE_ALL)) {
                return false;
            }

            if (!creative && slot.isReplacement() && !existing.isAir()) {
                Item refund = existing.getBlock().asItem();
                if (refund != Items.AIR) {
                    PlayerInventoryWrapper.of(player).placeItemBackInInventory(ItemResource.of(refund), 1, tx);
                }
            }

            tx.commit();
        }

        BlockSoundSet sounds = slot.targetState().getSounds(level);
        sounds.placeSound().ifPresent(sound -> level.playSound(
            null,
            pos.getX() + 0.5,
            pos.getY() + 0.5,
            pos.getZ() + 0.5,
            sound,
            SoundSource.BLOCKS,
            (sounds.volume() + 1.0F) / 2.0F,
            sounds.pitch() * 0.8F
        ));
        return true;
    }

    private static boolean extractFromPlayerOrContainers(
        ServerPlayer player,
        Item requiredItem,
        TransactionContext tx
    ) {
        ItemResource resource = ItemResource.of(requiredItem);
        PlayerInventoryWrapper invWrapper = PlayerInventoryWrapper.of(player);
        if (invWrapper.extract(resource, 1, tx) == 1) {
            return true;
        }

        int containerSize = player.getInventory().getContainerSize();
        for (int slot = 0; slot < containerSize; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceHandler<ItemResource> nested =
                ItemAccess.forPlayerSlot(player, slot).getCapability(Capabilities.Item.ITEM);
            if (nested != null && nested.extract(resource, 1, tx) == 1) {
                return true;
            }
        }
        return false;
    }

    /**
     * Counts available copies of {@code item} in the player's inventory and any NeoForge item-handler
     * containers they carry (matching {@link #extractFromPlayerOrContainers}).
     */
    public static int countAvailable(Player player, Item item) {
        if (item == Items.AIR) {
            return Integer.MAX_VALUE;
        }
        int total = 0;
        int containerSize = player.getInventory().getContainerSize();
        for (int slot = 0; slot < containerSize; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(item)) {
                total += stack.getCount();
                continue;
            }
            ResourceHandler<ItemResource> nested =
                ItemAccess.forPlayerSlot(player, slot).getCapability(Capabilities.Item.ITEM);
            if (nested != null) {
                for (int i = 0; i < nested.size(); i++) {
                    ItemResource res = nested.getResource(i);
                    if (!res.isEmpty() && res.is(item)) {
                        total += nested.getAmountAsInt(i);
                    }
                }
            }
        }
        return total;
    }

    public static boolean hasAllMaterials(Player player, List<RequiredMaterial> materials) {
        if (player.isCreative()) {
            return true;
        }
        for (RequiredMaterial material : materials) {
            if (countAvailable(player, material.item()) < material.count()) {
                return false;
            }
        }
        return true;
    }
}
