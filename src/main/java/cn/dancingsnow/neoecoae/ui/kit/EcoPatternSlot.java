package cn.dancingsnow.neoecoae.ui.kit;

import appeng.crafting.pattern.EncodedPatternItem;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * {@link ItemSlot} specialization that renders AE2 encoded patterns using their primary output item
 * icon (matching AE2's pattern slots) while keeping the underlying pattern item, tooltip, and
 * container interactions intact. Styled via {@code .eco-pattern-slot} / {@code .eco-pattern-slot-locked}
 * class rules in {@code eco.lss}.
 */
public class EcoPatternSlot extends ItemSlot {
    private ItemStack cachedPattern = ItemStack.EMPTY;
    private ItemStack cachedOutput = ItemStack.EMPTY;

    public EcoPatternSlot(Slot slot) {
        super(slot);
    }

    @Override
    protected void drawItemStack(IGUIContext guiContext, ItemStack itemStack) {
        if (itemStack.getItem() instanceof EncodedPatternItem<?> patternItem) {
            if (!ItemStack.matches(cachedPattern, itemStack)) {
                cachedPattern = itemStack.copy();
                ItemStack output = patternItem.getOutput(itemStack);
                cachedOutput = output.isEmpty() ? ItemStack.EMPTY : output.copyWithCount(1);
            }
            if (!cachedOutput.isEmpty()) {
                super.drawItemStack(guiContext, cachedOutput);
                return;
            }
        }
        super.drawItemStack(guiContext, itemStack);
    }
}
