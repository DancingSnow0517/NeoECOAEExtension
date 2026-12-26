package cn.dancingsnow.neoecoae.mixins.ae2.crafting;

import cn.dancingsnow.neoecoae.integration.ae2.ECOItemSlotSimulation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "appeng.me.storage.ExternalStorageFacade$ItemHandlerFacade", remap = false)
public abstract class ItemHandlerFacadeMixin {
    @WrapOperation(
            method = "insertExternal",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/items/IItemHandler;"
                    + "insertItem(ILnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;")
    )
    private ItemStack neoecoae$reserveSlot(
            IItemHandler handler,
            int slot,
            ItemStack stack,
            boolean simulate,
            Operation<ItemStack> original
    ) {
        var slots = simulate ? ECOItemSlotSimulation.current() : null;
        if (slots == null) {
            return original.call(handler, slot, stack, simulate);
        }

        return slots.insert(handler, slot, stack, probe -> original.call(handler, slot, probe, true));
    }
}
