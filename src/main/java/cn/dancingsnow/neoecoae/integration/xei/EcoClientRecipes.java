package cn.dancingsnow.neoecoae.integration.xei;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

/**
 * Shared client-side cache of NeoForge-synced custom recipes for XEI viewers (JEI, future EMI/REI).
 */
public final class EcoClientRecipes {
    private static volatile RecipeMap synced = RecipeMap.EMPTY;

    private EcoClientRecipes() {
    }

    public static void onRecipesReceived(RecipesReceivedEvent event) {
        synced = event.getRecipeMap();
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        synced = RecipeMap.EMPTY;
    }

    public static <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> byType(RecipeType<T> type) {
        var found = synced.byType(type);
        if (!found.isEmpty()) {
            return List.copyOf(found);
        }
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server != null) {
            return List.copyOf(server.getRecipeManager().recipeMap().byType(type));
        }
        return List.of();
    }
}
