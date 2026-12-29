package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.stacks.AEKey;
import appeng.api.storage.ISubMenuHost;
import appeng.menu.AEBaseMenu;
import appeng.menu.locator.MenuHostLocator;
import appeng.menu.me.crafting.CraftAmountMenu;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Redirects {@link CraftAmountMenu#confirm(int, boolean, boolean)} to {@link EcoCraftConfirmMenu}
 * whenever the network has an active ECO fast planner host, preserving full {@code ISubMenu}
 * return-to-terminal behavior across all AE2 and third-party terminals.
 */
@Mixin(CraftAmountMenu.class)
public abstract class CraftAmountMenuMixin extends AEBaseMenu {
    @Shadow
    private @Nullable AEKey whatToCraft;

    @Shadow
    @Final
    private ISubMenuHost host;

    protected CraftAmountMenuMixin(MenuType<?> menuType, int id, Inventory playerInventory, Object host) {
        super(menuType, id, playerInventory, host);
    }

    @Inject(
        method = "confirm",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/menu/MenuOpener;open(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/world/entity/player/Player;Lappeng/menu/locator/MenuHostLocator;)Z"
        ),
        cancellable = true
    )
    private void neoecoae$openEcoCraftConfirm(
        int amount,
        boolean craftMissingAmount,
        boolean autoStart,
        CallbackInfo ci
    ) {
        if (whatToCraft == null || amount <= 0) {
            return;
        }
        MenuHostLocator locator = this.getLocator();
        Player player = this.getPlayer();
        if (locator == null || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        IGrid grid = null;
        if (this.host instanceof IActionHost actionHost) {
            IGridNode node = actionHost.getActionableNode();
            if (node != null) {
                grid = node.getGrid();
            }
        }
        if (!EcoCraftConfirmMenu.shouldUseEcoConfirm(grid)) {
            return;
        }
        if (EcoCraftConfirmMenu.openFromAmount(serverPlayer, locator, this.host, whatToCraft, amount, autoStart)) {
            ci.cancel();
        }
    }
}
