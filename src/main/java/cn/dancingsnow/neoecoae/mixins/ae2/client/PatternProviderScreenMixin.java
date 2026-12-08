package cn.dancingsnow.neoecoae.mixins.ae2.client;

import appeng.client.gui.AEBaseScreen;
import appeng.util.Icon;
import appeng.client.gui.implementations.PatternProviderScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.IconButton;
import appeng.core.network.serverbound.GuiActionPacket;
import appeng.menu.implementations.PatternProviderMenu;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderActions;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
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
        var button = new IconButton(pressed -> ClientPacketDistributor.sendToServer(
                new GuiActionPacket(menu.containerId, ECOProviderActions.OPEN_ADJACENT_MACHINE.name(), new byte[0]))) {
            @Override
            protected Icon getIcon() {
                return Icon.COG;
            }
        };
        button.setMessage(Component.translatable("gui.neoecoae.processing.action.open_machine"));
        addToLeftToolbar(button);
    }
}
