package cn.dancingsnow.neoecoae.integration.emi;

import appeng.api.stacks.AEKey;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiFavorites;
import dev.emi.emi.screen.EmiScreenManager;

import java.util.List;

/** Adds missing crafting materials to EMI's favorites list when JEI bookmarks are unavailable. */
public final class EmiBookmarkAccess {
    private EmiBookmarkAccess() {}

    public static void addMissingToBookmarks(List<? extends AEKey> keys) {
        int added = 0;
        for (AEKey key : keys) {
            EmiStack stack = NeoECOAEEmiPlugin.Ingredients.stack(key);
            if (!stack.isEmpty()) {
                EmiFavorites.addFavorite(stack);
                added++;
            }
        }
        if (added > 0) {
            EmiScreenManager.repopulatePanels(SidebarType.FAVORITES);
        }
    }
}
