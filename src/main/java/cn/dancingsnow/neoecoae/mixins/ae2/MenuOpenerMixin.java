package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.storage.ISubMenuHost;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuHostLocator;
import appeng.menu.me.crafting.CraftingStatusMenu;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftingStatusMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Redirects AE2's {@link CraftingStatusMenu} openings through {@link MenuOpener} to
 * {@link EcoCraftingStatusMenu} whenever the connected grid has an active ECO Computation Host.
 */
@Mixin(MenuOpener.class)
public final class MenuOpenerMixin {
    @Inject(
        method = "open(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/world/entity/player/Player;Lappeng/menu/locator/MenuHostLocator;Z)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void neoecoae$openEcoCraftingStatus(
        MenuType<?> menuType,
        Player player,
        MenuHostLocator locator,
        boolean fromSubMenu,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (menuType != CraftingStatusMenu.TYPE
            || !(player instanceof ServerPlayer serverPlayer)
            || locator == null) {
            return;
        }
        ISubMenuHost subHost = locator.locate(serverPlayer, ISubMenuHost.class);
        IActionHost actionHost = subHost instanceof IActionHost ah
            ? ah
            : locator.locate(serverPlayer, IActionHost.class);
        IGrid grid = null;
        if (actionHost != null) {
            IGridNode node = actionHost.getActionableNode();
            if (node != null) {
                grid = node.getGrid();
            }
        }
        if (!EcoCraftingStatusMenu.shouldUseEcoStatus(grid)) {
            return;
        }
        if (EcoCraftingStatusMenu.open(serverPlayer, locator, subHost, actionHost, null)) {
            cir.setReturnValue(true);
        }
    }
}
