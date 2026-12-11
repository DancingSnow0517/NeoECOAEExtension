package cn.dancingsnow.neoecoae.data.recipe;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.all.NEFluids;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.platform.recipe.ForgeRecipeOutputs;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.tags.MekanismTags;
import net.minecraftforge.common.crafting.conditions.ModLoadedCondition;
import net.minecraftforge.common.crafting.conditions.NotCondition;
import net.minecraft.tags.FluidTags;

public class CoolingRecipes {
    public static void init(RegistrateRecipeProvider provider) {
        var mek = new ModLoadedCondition("mekanism");
        var withMek = ForgeRecipeOutputs.withConditions(provider, mek);
        CoolingRecipe.builder().input(FluidTags.WATER, 100).coolant(1500).maxOverclock(2)
            .save(ForgeRecipeOutputs.withConditions(provider, new NotCondition(mek)), NeoECOAE.id("cooling/water"));
        CoolingRecipe.builder().input(FluidTags.WATER, 100).output(MekanismFluids.STEAM.getStillFluid(), 100)
            .coolant(1500).maxOverclock(2).save(withMek, NeoECOAE.id("cooling/water_with_steam"));
        CoolingRecipe.builder().input(MekanismTags.Fluids.SODIUM, 100).output(MekanismFluids.SUPERHEATED_SODIUM.getStillFluid(), 100)
            .coolant(5000).maxOverclock(6).save(withMek, NeoECOAE.id("cooling/sodium"));
        CoolingRecipe.builder().input(NEFluids.CRYOTHEUM_SOLUTION.getSource(), 100).coolant(12000).maxOverclock(9)
            .save(provider, NeoECOAE.id("cooling/cryotheum_solution"));
    }
}
