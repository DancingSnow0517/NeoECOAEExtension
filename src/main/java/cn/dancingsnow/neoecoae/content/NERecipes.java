package cn.dancingsnow.neoecoae.content;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeIntegratedWorkingStationRecipe;
import dev.anvilcraft.lib.v2.registrum.util.entry.RecipeEntry;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/**
 * Custom recipe types and serializers registered via {@code NERegistrum.recipe(...)}.
 */
public final class NERecipes {
    public static final RecipeEntry<CoolingRecipe> COOLING =
        REGISTRUM.recipe("cooling", CoolingRecipe.CODEC, CoolingRecipe.STREAM_CODEC);

    public static final RecipeEntry<IntegratedWorkingStationRecipe> INTEGRATED_WORKING_STATION =
        REGISTRUM.recipe(
            "integrated_working_station",
            IntegratedWorkingStationRecipe.CODEC,
            IntegratedWorkingStationRecipe.STREAM_CODEC
        );

    public static final RecipeEntry<LargeIntegratedWorkingStationRecipe> LARGE_INTEGRATED_WORKING_STATION =
        REGISTRUM.recipe(
            "large_integrated_working_station",
            LargeIntegratedWorkingStationRecipe.CODEC,
            LargeIntegratedWorkingStationRecipe.STREAM_CODEC
        );

    private NERecipes() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(OnDatapackSyncEvent.class, event -> event.sendRecipes(
            COOLING.type().get(),
            INTEGRATED_WORKING_STATION.type().get(),
            LARGE_INTEGRATED_WORKING_STATION.type().get()
        ));
    }
}
