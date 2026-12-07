package cn.dancingsnow.neoecoae.mixins.ae2.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.implementations.PatternProviderScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.IconButton;
import appeng.menu.implementations.PatternProviderMenu;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderActions;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PatternProviderScreen.class)
public abstract class PatternProviderScreenMixin extends AEBaseScreen<PatternProviderMenu> {
    protected PatternProviderScreenMixin(PatternProviderMenu menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void neoecoae$addOpenMachineButton(CallbackInfo ci) {
        var button = new IconButton(pressed -> ((ECOProviderActions.MachineMenu) (Object) menu).neoecoae$openAdjacentMachine()) {
            @Override
            protected Icon getIcon() {
                return Icon.WRENCH;
            }
        };
        button.setMessage(Component.translatable("gui.neoecoae.processing.action.open_machine"));
        addToLeftToolbar(button);
    }
}
