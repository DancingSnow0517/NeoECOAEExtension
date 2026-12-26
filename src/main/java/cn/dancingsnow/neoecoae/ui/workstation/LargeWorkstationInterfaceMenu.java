package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.util.inv.AppEngInternalInventory;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType.BlockUI;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType.BlockUIHolder;
import com.lowdragmc.lowdraglib2.gui.factory.LDMenuTypes;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Server-side quick-move menu for the Large Workstation Smart Pattern Bus:
 * Shift-clicking Capacity Cards installs them into upgrades, and Shift-clicking encoded patterns fills unlocked slots.
 */
public final class LargeWorkstationInterfaceMenu extends ModularUIContainerMenu {
    private final IUpgradeInventory upgrades;
    private final AppEngInternalInventory patterns;
    private final IntSupplier unlockedSlots;

    private LargeWorkstationInterfaceMenu(
        int id,
        Inventory inventory,
        BlockUIHolder holder,
        IUpgradeInventory upgrades,
        AppEngInternalInventory patterns,
        IntSupplier unlockedSlots
    ) {
        super(LDMenuTypes.BLOCK_UI.get(), id, inventory, holder);
        this.upgrades = upgrades;
        this.patterns = patterns;
        this.unlockedSlots = unlockedSlots;
    }

    public static BlockUIHolder holder(
        BlockUI block,
        Player player,
        BlockPos pos,
        BlockState state,
        IUpgradeInventory upgrades,
        AppEngInternalInventory patterns,
        IntSupplier unlockedSlots
    ) {
        return new BlockUIHolder(block, player, pos, state) {
            @Override
            public ModularUIContainerMenu createMenu(int id, Inventory inventory, Player menuPlayer) {
                return new LargeWorkstationInterfaceMenu(id, inventory, this, upgrades, patterns, unlockedSlots);
            }
        };
    }

    @Override
    protected ItemStack performQuickMoveStack(ItemStack stack, boolean fromPlayerSide) {
        if (fromPlayerSide) {
            if (upgrades.getMaxInstalled(stack.getItem()) > 0) {
                stack = upgrades.addItems(stack);
                if (stack.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
            if (PatternDetailsHelper.isEncodedPattern(stack)) {
                int limit = unlockedSlots.getAsInt();
                for (int i = 0; i < limit && !stack.isEmpty(); i++) {
                    if (patterns.getStackInSlot(i).isEmpty()) {
                        ItemStack single = stack.split(1);
                        patterns.setItemDirect(i, single);
                    }
                }
                if (stack.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
        }
        return super.performQuickMoveStack(stack, fromPlayerSide);
    }

    @Override
    protected boolean isPlayerSideSlot(Slot slot) {
        if (slot.container == inventory) {
            return true;
        }
        var widget = asModularUIHolderMenu().getItemSlot(slot);
        return widget != null && Boolean.TRUE.equals(widget.getSlotStyle().getValueImmediate(PropertyRegistry.IS_PLAYER_SLOT));
    }

    @Override
    protected int getQuickMovePriority(Slot slot) {
        var widget = asModularUIHolderMenu().getItemSlot(slot);
        if (widget == null) {
            return 0;
        }
        Integer priority = widget.getSlotStyle().getValueImmediate(PropertyRegistry.QUICK_MOVE_PRIORITY);
        return priority == null ? 0 : priority;
    }
}
