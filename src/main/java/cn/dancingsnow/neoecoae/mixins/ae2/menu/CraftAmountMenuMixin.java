package cn.dancingsnow.neoecoae.mixins.ae2.menu;

import appeng.api.stacks.AEKey;
import appeng.menu.AEBaseMenu;
import appeng.menu.me.crafting.CraftAmountMenu;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlannerOptions;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ECOCraftingPlannerService;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CraftAmountMenu.class, remap = false)
public abstract class CraftAmountMenuMixin extends AEBaseMenu {
    protected CraftAmountMenuMixin(MenuType<?> type, int id, Inventory inventory, Object host) {
        super(type, id, inventory, host);
    }

    // The initial amount is int in AE2 and long in Cosmolite. Prewarming only needs the key.
    @Inject(method = "setWhatToCraft", at = @At("TAIL"))
    private void neoecoae$warmStructure(CallbackInfo ci, @Local(argsOnly = true) AEKey goal) {
        if (!isServerSide()) {
            return;
        }
        var host = getActionHost();
        var node = host == null ? null : host.getActionableNode();
        if (node == null || !node.isActive()) {
            return;
        }
        var service = node.getGrid().getCraftingService();
        if (service instanceof ECOCraftingNetworkSettings settings && settings.neoecoae$isFastPlannerEnabled()
                && settings.neoecoae$hasComputationHost(getActionSource())) {
            ECOCraftingPlannerService.INSTANCE.prewarm(service, goal, ECOPlannerOptions.from(settings, getActionSource()));
        }
    }
}
