package cn.dancingsnow.neoecoae.mixins.ae2ct.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.crafting.CraftConfirmScreen;
import cn.dancingsnow.neoecoae.api.client.ECOCraftingGraphClient;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = AEBaseScreen.class, remap = false)
public abstract class CraftingTreeSwitchMixin {
    @WrapMethod(method = "switchToScreen")
    private void neoecoae$openCraftingTree(AEBaseScreen<?> target, Operation<Void> original) {
        if ((Object) this instanceof CraftConfirmScreen parent
                && target.getClass().getName().equals("com.neuvillette.ae2ct.gui.CraftingTreeScreen")
                && ECOCraftingGraphClient.openThunderboltGraph(parent, parent.getMenu())) return;
        original.call(target);
    }
}
