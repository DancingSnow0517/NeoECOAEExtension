package cn.dancingsnow.neoecoae.client;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoTextures;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only entrypoint registering UI resources and client render hooks.
 */
@Mod(value = NeoECOAE.MOD_ID, dist = Dist.CLIENT)
public final class NeoECOAEClient {
    public NeoECOAEClient(IEventBus modBus) {
        modBus.addListener(EcoTextures::onLoadBuiltinResource);
        NeoForge.EVENT_BUS.addListener(NeoECOAEClient::onScreenRenderBackground);
    }

    private static void onScreenRenderBackground(ScreenEvent.Render.Background event) {
        Screen screen = event.getScreen();
        ModularUI mui = null;
        if (screen instanceof ModularUIContainerScreen containerScreen) {
            mui = containerScreen.getMenu().getModularUI();
        } else if (screen instanceof ModularUIScreen uiScreen) {
            mui = uiScreen.getModularUI();
        }
        if (EcoModularUI.isEcoUI(mui)) {
            screen.extractTransparentBackground(event.getGuiGraphics());
        }
    }
}
