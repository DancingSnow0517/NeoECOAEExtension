package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Reusable framed item slot grids and single slots styled via {@code eco.lss}.
 */
public final class EcoSlotGrid {
    private EcoSlotGrid() {
    }

    public static UIElement grid(ResourceHandler<ItemResource> handler, int startIndex, int rows, int cols) {
        UIElement inner = EcoLayout.column().addClass("panel_border");
        for (int row = 0; row < rows; row++) {
            UIElement rowEl = EcoLayout.row();
            for (int col = 0; col < cols; col++) {
                int index = startIndex + row + col * rows;
                ItemSlot slot = new ItemSlot(new ItemResourceHandlerSlot(handler, index));
                slot.layout(l -> l.width(18).height(18));
                rowEl.addChild(slot);
            }
            inner.addChild(rowEl);
        }
        UIElement outer = new UIElement().addClass("eco-input-group-frame");
        outer.addChild(inner);
        return outer;
    }

    public static UIElement single(Slot slot) {
        ItemSlot widget = new ItemSlot(slot);
        widget.layout(l -> l.width(18).height(18));
        return widget;
    }
}
