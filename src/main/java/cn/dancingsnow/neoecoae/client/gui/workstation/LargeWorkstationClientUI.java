package cn.dancingsnow.neoecoae.client.gui.workstation;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.gui.workstation.LargeWorkstationUI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIContainer;
import cn.dancingsnow.neoecoae.integration.jei.NeoECOAEJeiPlugin;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.RetainedUIGuiContainer;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;

@EventBusSubscriber(modid = NeoECOAE.MOD_ID, value = Dist.CLIENT)
public final class LargeWorkstationClientUI {
    private LargeWorkstationClientUI() {}

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> container
            && container.getMenu() instanceof ModularUIContainer menu) {
            ModularUI ui = ModularUI.from(menu);
            if (ui != null) LargeWorkstationUI.advanceFrame(ui);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!ModList.get().isLoaded("jei") || !(event.getScreen() instanceof RetainedUIGuiContainer container)) return;
        var ui = ModularUI.from(container.getMenu());
        if (ui == null) return;
        var minecraft = Minecraft.getInstance();
        var window = minecraft.getWindow();
        float mouseX = (float) (minecraft.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        float mouseY = (float) (minecraft.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        var recipeId = LargeWorkstationUI.taskRecipeAt(ui, (float) container.toLogical(mouseX), (float) container.toLogical(mouseY));
        if (recipeId != null && NeoECOAEJeiPlugin.openLargeWorkstationRecipe(recipeId,
            InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) event.setCanceled(true);
    }
}
