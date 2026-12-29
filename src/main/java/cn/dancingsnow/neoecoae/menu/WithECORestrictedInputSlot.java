package cn.dancingsnow.neoecoae.menu;

import appeng.api.inventories.InternalInventory;
import appeng.menu.slot.RestrictedInputSlot;
import net.minecraft.world.item.ItemStack;

public class WithECORestrictedInputSlot extends RestrictedInputSlot {
    public WithECORestrictedInputSlot(PlacableItemType valid, InternalInventory inv, int invSlot) {
        super(valid, inv, invSlot);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        // RestrictedInputSlotMixin extends the cell check after AE2 has validated the slot.
        return super.mayPlace(stack);
    }
}
