package cn.dancingsnow.neoecoae.api.client;

import cn.dancingsnow.neoecoae.client.gui.graph.ECOCraftingGraphScreen;
import cn.dancingsnow.neoecoae.crafting.planner.snapshot.CraftingGraphSnapshot;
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

}
