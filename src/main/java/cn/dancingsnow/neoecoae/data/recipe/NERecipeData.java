package cn.dancingsnow.neoecoae.data.recipe;

import cn.dancingsnow.neoecoae.NeoECOAE;
import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;

/**
 * Registers all NeoECOAE recipe Datagen routines on {@link NeoECOAE#REGISTRUM}.
 */
public final class NERecipeData {
    private NERecipeData() {
    }

    public static void init() {
        NeoECOAE.REGISTRUM.addDataGenerator(ProviderType.RECIPE, NERecipeData::generate);
    }

    private static void generate(RegistrumRecipeProvider prov) {
        CoolingRecipeData.generate(prov);
        CoreRecipeData.generate(prov);
        StorageRecipeData.generate(prov);
        CraftingRecipeData.generate(prov);
        ComputationRecipeData.build(prov);
    }
}
