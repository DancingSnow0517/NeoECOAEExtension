package cn.dancingsnow.neoecoae.data.recipe;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.all.NEItems;
import cn.dancingsnow.neoecoae.platform.recipe.ForgeRecipeOutputs;
import com.glodblock.github.extendedae.recipe.CircuitCutterRecipeBuilder;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import net.minecraftforge.common.crafting.conditions.ModLoadedCondition;

public class EAERecipes {
    public static void init(RegistrateRecipeProvider provider) {
        var extended = ForgeRecipeOutputs.withConditions(provider, new ModLoadedCondition("expatternprovider"));
        CircuitCutterRecipeBuilder.cut(NEItems.SUPERCONDUCTING_PROCESSOR_PRINT, 9)
            .input(NEBlocks.ENERGIZED_SUPERCONDUCTIVE_BLOCK)
            .save(extended, NeoECOAE.id("circuit_cutter/superconducting_processor_print"));
    }
}
