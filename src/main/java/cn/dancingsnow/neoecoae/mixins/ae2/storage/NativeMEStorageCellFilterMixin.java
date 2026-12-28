package cn.dancingsnow.neoecoae.mixins.ae2.storage;

import cn.dancingsnow.neoecoae.api.storage.INativeMEStorageRestrictedItem;
import appeng.api.inventories.InternalInventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents ECO storage cells from being inserted into AE2's native ME chest and drive. */
@Mixin(targets = {
        "appeng.blockentity.storage.ChestBlockEntity$CellInventoryFilter",
        "appeng.blockentity.storage.DriveBlockEntity$CellValidInventoryFilter"
}, remap = false)
public abstract class NativeMEStorageCellFilterMixin {
    @Inject(method = "allowInsert", at = @At("HEAD"), cancellable = true)
    private void neoecoae$rejectEcoStorageCells(InternalInventory inventory, int slot, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (!stack.isEmpty() && stack.getItem() instanceof INativeMEStorageRestrictedItem restricted
            && restricted.isNativeMEStorageRestricted(stack)) {
            cir.setReturnValue(false);
        }
    }
}
