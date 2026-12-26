package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import net.minecraft.world.inventory.Slot;

/**
 * Reusable large output slot component: 26x26 themed visual frame with a centered 18x18 interactive {@link ItemSlot}.
 */
public final class EcoOutputSlot {
    private static final int OUTER_SIZE = 26;
    private static final int INTERACTIVE_SIZE = 18;

    private EcoOutputSlot() {
    }

    public static UIElement create(Slot slot) {
        ItemSlot interactive = new ItemSlot(slot);
        interactive.addClass("eco-output-slot-inner");
        interactive.layout(l -> l.width(INTERACTIVE_SIZE).height(INTERACTIVE_SIZE));

        UIElement box = new UIElement()
            .addClass("eco-output-slot")
            .layout(l -> l
                .width(OUTER_SIZE)
                .height(OUTER_SIZE)
                .alignItems(AlignItems.CENTER)
                .justifyContent(AlignContent.CENTER));
        box.addChild(interactive);
        return box;
    }
}
