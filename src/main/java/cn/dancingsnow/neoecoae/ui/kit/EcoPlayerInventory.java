package cn.dancingsnow.neoecoae.ui.kit;

import appeng.core.localization.GuiText;
import appeng.items.contents.NetworkToolMenuHost;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Reusable player inventory slots (with optional locked network-tool slot) and 3x3 AE2 network toolbox.
 * Visual styling is provided by {@code eco.lss} classes.
 */
public final class EcoPlayerInventory {
    private EcoPlayerInventory() {
    }

    public static InventorySlots createPlayerInventory(@Nullable Inventory inventory, @Nullable Integer lockedSlot) {
        InventorySlots slots = new InventorySlots() {
            @Override
            protected void onModularUIChanged(UIEvent event) {
                var mui = getModularUI();
                if (inventory == null || mui == null || event.customData == mui || mui.getMenu() == null || mui.player == null) {
                    return;
                }
                for (int row = 0; row < rows.length; row++) {
                    for (int col = 0; col < rows[row].slots.length; col++) {
                        int invIndex = row * 9 + col + 9;
                        rows[row].slots[col].bind(makePlayerSlot(inventory, invIndex, lockedSlot, Slot.Section.INVENTORY));
                    }
                }
                for (int col = 0; col < hotbar.slots.length; col++) {
                    hotbar.slots[col].bind(makePlayerSlot(inventory, col, lockedSlot, Slot.Section.HOTBAR));
                }
            }
        };
        slots.hotbar.layout(l -> l.marginTop(4));
        return slots;
    }

    public static UIElement createNetworkToolbox(NetworkToolMenuHost<?> networkTool) {
        var handler = networkTool.getInventory().toResourceHandler();
        UIElement grid = EcoLayout.column().addClass("panel_border");

        for (int row = 0; row < 3; row++) {
            UIElement rowEl = EcoLayout.row();
            for (int col = 0; col < 3; col++) {
                int slotIndex = row * 3 + col;
                ItemSlot slot = new ItemSlot(new ItemResourceHandlerSlot(handler, slotIndex));
                // Server-side quick-move behavior flags (LDLib server does not evaluate client LSS).
                slot.slotStyle(s -> s.isPlayerSlot(true).quickMovePriority(1));
                slot.addClass("eco-toolbox-slot");
                slot.layout(layout -> layout.width(18).height(18));
                rowEl.addChild(slot);
            }
            grid.addChild(rowEl);
        }

        // Width = 0 (left pad) + 54 (3x18 slots) + 5 (right pad) = 59; dock at right(-57) for 2px flush overlap,
        // aligning the 3x3 grid's left white border directly with the main panel's right white border (x = W - 2).
        // Align 3x3 grid vertically with 3x9 main inventory: root bottom(10) + hotbar(18) + gap(4) - padBottom(7) = 25.
        UIElement panel = new UIElement()
            .addClass("eco-toolbox-panel")
            .layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .right(-57)
                .bottom(25));
        // Matches AE2's ToolboxPanel: shown on empty toolbox slots and panel padding; filled slots stop propagation.
        Component toolbeltName = networkTool.getItemStack().getHoverName();
        panel.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            toolbeltName,
            GuiText.UpgradeToolbelt.text().plainCopy().withStyle(ChatFormatting.GRAY)
        ));
        panel.addChild(grid);
        return panel;
    }

    private static Slot makePlayerSlot(
        Inventory inventory,
        int slotIndex,
        @Nullable Integer lockedSlot,
        Slot.Section section
    ) {
        if (lockedSlot == null || lockedSlot != slotIndex) {
            return new Slot(inventory, slotIndex, 0, 0, section);
        }
        return new Slot(inventory, slotIndex, 0, 0, section) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return false;
            }
        };
    }
}
