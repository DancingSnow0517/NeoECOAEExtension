package cn.dancingsnow.neoecoae.data.recipe;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;

/**
 * Generates native {@code neoecoae:cooling} recipes (water and cryotheum solution).
 */
final class CoolingRecipeData {
    private CoolingRecipeData() {
    }

    static void generate(RegistrumRecipeProvider prov) {
        CoolingRecipe.builder()
            .input(prov.lookup(Registries.FLUID).getOrThrow(FluidTags.WATER), 100)
            .coolant(1500)
            .maxOverclock(2)
            .save(prov, NeoECOAE.id("cooling/water"));

        CoolingRecipe.builder()
            .input(CoreFluids.CRYOTHEUM_SOLUTION.get(), 100)
            .coolant(12_000)
            .maxOverclock(9)
            .save(prov, NeoECOAE.id("cooling/cryotheum_solution"));
    }
}
