package cn.dancingsnow.neoecoae.mixins.ae2.menu;

import appeng.menu.slot.RestrictedInputSlot;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.menu.WithECORestrictedInputSlot;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RestrictedInputSlot.class, remap = false)
public abstract class RestrictedInputSlotMixin {
    // AE2 checks STORAGE_CELLS first and uses the same call again for TRASH.
    @ModifyExpressionValue(
            method = {
                    "mayPlace(Lnet/minecraft/world/item/ItemStack;)Z",
                    "m_5857_(Lnet/minecraft/world/item/ItemStack;)Z"
            },
            at = @At(
                    value = "INVOKE",
                    target = "Lappeng/api/storage/StorageCells;isCellHandled(Lnet/minecraft/world/item/ItemStack;)Z",
                    ordinal = 0
            ),
            require = 1,
            allow = 1
    )
    private boolean neoecoae$acceptEcoStorageCell(boolean original, ItemStack stack) {
        if (original) {
            return true;
        }
        return (Object) this instanceof WithECORestrictedInputSlot && ECOStorageCells.isCellHandled(stack);
    }
}
