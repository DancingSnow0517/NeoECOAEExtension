package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.storage.ITerminalHost;
import appeng.helpers.IPatternTerminalMenuHost;
import appeng.menu.guisync.ClientActionKey;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.RestrictedInputSlot;
import cn.dancingsnow.neoecoae.api.crafting.EcoPatternEncodingTermMenuAccess;
import cn.dancingsnow.neoecoae.api.crafting.IEcoPatternStorageService;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Registers the {@code neoecoae:uploadPattern} client action on AE2's {@link PatternEncodingTermMenu}
 * so players can one-click upload encoded crafting patterns into available ECO Crafting Systems.
 */
@Mixin(PatternEncodingTermMenu.class)
public abstract class PatternEncodingTermMenuMixin extends MEStorageMenu implements EcoPatternEncodingTermMenuAccess {
    @Unique
    private static final ClientActionKey<Void> NEOECOAE_ACTION_UPLOAD_PATTERN =
        new ClientActionKey<>("neoecoae:uploadPattern");

    @Shadow
    @Final
    private RestrictedInputSlot encodedPatternSlot;

    protected PatternEncodingTermMenuMixin(
        MenuType<?> menuType,
        int id,
        Inventory playerInventory,
        ITerminalHost host
    ) {
        super(menuType, id, playerInventory, host);
    }

    @Inject(
        method = "<init>(Lnet/minecraft/world/inventory/MenuType;ILnet/minecraft/world/entity/player/Inventory;Lappeng/helpers/IPatternTerminalMenuHost;Z)V",
        at = @At("TAIL")
    )
    private void neoecoae$registerUploadAction(
        MenuType<?> menuType,
        int id,
        Inventory ip,
        IPatternTerminalMenuHost host,
        boolean bindInventory,
        CallbackInfo ci
    ) {
        registerClientAction(NEOECOAE_ACTION_UPLOAD_PATTERN, this::neoecoae$uploadPattern);
    }

    @Override
    public void neoecoae$uploadPattern() {
        if (isClientSide()) {
            sendClientAction(NEOECOAE_ACTION_UPLOAD_PATTERN);
            return;
        }
        IGridNode node = getGridNode();
        if (node == null || !getLinkStatus().connected()) {
            return;
        }
        IGrid grid = node.getGrid();
        if (grid == null) {
            return;
        }
        IEcoPatternStorageService service = grid.getService(IEcoPatternStorageService.class);
        if (service == null) {
            return;
        }
        ItemStack stack = encodedPatternSlot.getItem();
        if (stack.isEmpty()) {
            return;
        }
        if (service.insertPattern(stack.copyWithCount(1))) {
            if (stack.getCount() <= 1) {
                encodedPatternSlot.clearStack();
            } else {
                stack.shrink(1);
                encodedPatternSlot.setChanged();
            }
        }
    }
}
