package cn.dancingsnow.neoecoae.data.recipe;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.tags.FluidTags;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;
import net.neoforged.neoforge.common.conditions.NotCondition;

/**
 * Generates native {@code neoecoae:cooling} recipes (fallback water without Mekanism, and
 * cryotheum solution). Mekanism-enabled steam and sodium cooling recipes are generated in
 * {@code MekanismIntegration}.
 */
final class CoolingRecipeData {
    private CoolingRecipeData() {
    }

    static void generate(RegistrumRecipeProvider prov) {
        RecipeOutput notMekanism = prov.withConditions(new NotCondition(new ModLoadedCondition("mekanism")));

        CoolingRecipe.builder()
            .input(prov.lookup(Registries.FLUID).getOrThrow(FluidTags.WATER), 100)
            .coolant(1500)
            .maxOverclock(2)
            .save(notMekanism, NeoECOAE.id("cooling/water"));

        CoolingRecipe.builder()
            .input(CoreFluids.CRYOTHEUM_SOLUTION.get(), 100)
            .coolant(12_000)
            .maxOverclock(9)
            .save(prov, NeoECOAE.id("cooling/cryotheum_solution"));
    }
}
