package cn.dancingsnow.neoecoae.api.client;

import appeng.menu.me.crafting.CraftConfirmMenu;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCraftConfirmMenuMode;
import cn.dancingsnow.neoecoae.client.gui.graph.ECOCraftingGraphScreen;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ECOCraftingGraphClient {
    private ECOCraftingGraphClient() {}

    public static boolean open(Screen parent, CraftingGraphSnapshot snapshot, Component plannerLabel) {
        if (snapshot.rootNodeId() < 0 && snapshot.cycleGroups().isEmpty()) return false;
        Minecraft.getInstance().setScreen(new ECOCraftingGraphScreen(parent, snapshot, null, null, plannerLabel));
        return true;
    }

    public static boolean hasThunderboltGraph(CraftConfirmMenu menu) {
        return menu.getPlan() != null && (Object) menu instanceof ECOCraftConfirmMenuMode mode
            && mode.neoecoae$isThunderboltGraph() && mode.neoecoae$diagnosticsReady() && mode.neoecoae$graphReady()
            && mode.neoecoae$getCraftingGraphSnapshot().rootNodeId() >= 0;
    }

    public static boolean openThunderboltGraph(Screen parent, CraftConfirmMenu menu) {
        if (!hasThunderboltGraph(menu)) return false;
        return open(parent, ((ECOCraftConfirmMenuMode) (Object) menu).neoecoae$getCraftingGraphSnapshot(),
            Component.translatable("gui.neoecoae.crafting_graph.breadcrumb.thunderbolt"));
    }
}
