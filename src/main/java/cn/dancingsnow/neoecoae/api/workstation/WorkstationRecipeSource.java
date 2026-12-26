package cn.dancingsnow.neoecoae.api.workstation;

import cn.dancingsnow.neoecoae.recipe.LargeIntegratedWorkingStationRecipe;
import java.util.List;
import net.minecraft.server.level.ServerLevel;

/**
 * Extension SPI allowing a {@link WorkstationModule} to supply additional recipes executable by the
 * Large Integrated Working Station when that module is installed.
 */
@FunctionalInterface
public interface WorkstationRecipeSource {
    WorkstationRecipeSource EMPTY = level -> List.of();

    List<LargeIntegratedWorkingStationRecipe> collectRecipes(ServerLevel level);
}
