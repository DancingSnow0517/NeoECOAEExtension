package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.helpers.ICraftingGridMenu;
import appeng.menu.locator.MenuHostLocator;
import appeng.menu.me.crafting.CraftConfirmMenu;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmMenu;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Redirects {@link CraftConfirmMenu#openWithCraftingList} (e.g. Shift-clicking missing ingredients
 * in a Crafting Terminal) to {@link EcoCraftConfirmMenu} when an ECO fast planner host is active.
 */
@Mixin(CraftConfirmMenu.class)
public final class CraftConfirmMenuMixin {
    @Inject(method = "openWithCraftingList", at = @At("HEAD"), cancellable = true)
    private static void neoecoae$openEcoCraftConfirmList(
        @Nullable IActionHost host,
        ServerPlayer player,
        @Nullable MenuHostLocator locator,
        List<ICraftingGridMenu.AutoCraftEntry> entries,
        CallbackInfo ci
    ) {
        if (host == null || locator == null || entries.isEmpty()) {
            return;
        }
        IGridNode node = host.getActionableNode();
        IGrid grid = node != null ? node.getGrid() : null;
        if (!EcoCraftConfirmMenu.shouldUseEcoConfirm(grid)) {
            return;
        }
        if (EcoCraftConfirmMenu.openWithCraftingList(host, player, locator, entries)) {
            ci.cancel();
        }
    }
}
