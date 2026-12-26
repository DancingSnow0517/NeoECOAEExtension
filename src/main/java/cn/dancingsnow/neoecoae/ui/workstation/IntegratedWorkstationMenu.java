package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.upgrades.IUpgradeInventory;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType.BlockUI;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType.BlockUIHolder;
import com.lowdragmc.lowdraglib2.gui.factory.LDMenuTypes;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Server-side quick-move customization so Shift-clicking upgrade cards installs them before input slots.
 */
public final class IntegratedWorkstationMenu extends ModularUIContainerMenu {
    private final IUpgradeInventory upgrades;

    private IntegratedWorkstationMenu(int id, Inventory inventory, BlockUIHolder holder, IUpgradeInventory upgrades) {
        super(LDMenuTypes.BLOCK_UI.get(), id, inventory, holder);
        this.upgrades = upgrades;
    }

    public static BlockUIHolder holder(
        BlockUI block,
        Player player,
        BlockPos pos,
        BlockState state,
        IUpgradeInventory upgrades
    ) {
        return new BlockUIHolder(block, player, pos, state) {
            @Override
            public ModularUIContainerMenu createMenu(int id, Inventory inventory, Player menuPlayer) {
                return new IntegratedWorkstationMenu(id, inventory, this, upgrades);
            }
        };
    }

    @Override
    protected ItemStack performQuickMoveStack(ItemStack stack, boolean fromPlayerSide) {
        if (fromPlayerSide && upgrades.getMaxInstalled(stack.getItem()) > 0) {
            stack = upgrades.addItems(stack);
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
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
