package cn.dancingsnow.neoecoae.client.gui.workstation;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.gui.workstation.LargeWorkstationUI;
import cn.dancingsnow.neoecoae.integration.jei.NeoECOAEJeiPlugin;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.holder.IModularUIHolder;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = NeoECOAE.MOD_ID, value = Dist.CLIENT)
public final class LargeWorkstationClientUI {
    private LargeWorkstationClientUI() {}

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> container
            && container.getMenu() instanceof IModularUIHolder holder
            && holder.getModularUI() != null) {
            LargeWorkstationUI.advanceFrame(holder.getModularUI());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!LDLib2.isJeiLoaded() || !(event.getScreen() instanceof AbstractContainerScreen<?> container)
            || !(container.getMenu() instanceof IModularUIHolder holder)) return;
        var ui = holder.getModularUI();
        if (ui == null) return;
        var minecraft = Minecraft.getInstance();
        var window = minecraft.getWindow();
        float mouseX = (float) (minecraft.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        float mouseY = (float) (minecraft.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        var recipeId = LargeWorkstationUI.taskRecipeAt(ui, mouseX, mouseY);
        if (recipeId != null && NeoECOAEJeiPlugin.openLargeWorkstationRecipe(recipeId,
            InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) event.setCanceled(true);
    }
}
