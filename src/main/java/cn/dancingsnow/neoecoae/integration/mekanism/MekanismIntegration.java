package cn.dancingsnow.neoecoae.integration.mekanism;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.integration.EcoIntegration;
import cn.dancingsnow.neoecoae.api.integration.EcoIntegrationContext;
import cn.dancingsnow.neoecoae.api.integration.IEcoIntegration;
import cn.dancingsnow.neoecoae.content.NETags;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import mekanism.api.datagen.recipe.builder.ItemStackToItemStackRecipeBuilder;
import mekanism.api.recipes.ingredients.ItemStackIngredient;
import mekanism.api.recipes.ingredients.creator.IngredientCreatorAccess;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.tags.MekanismTags;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;

/**
 * Optional integration for Mekanism ({@code mekanism}), providing conditional Crusher,
 * Enrichment Chamber, and Cooling (water->steam, sodium->superheated sodium) recipes.
 */
@EcoIntegration("mekanism")
public final class MekanismIntegration implements IEcoIntegration {
    @Override
    public void registerCommon(EcoIntegrationContext context) {
        context.modBus().addListener(MekanismCraftingProgress::onRegisterCapabilities);
        REGISTRUM.addDataGenerator(ProviderType.RECIPE, MekanismIntegration::generateRecipes);
    }

    private static void generateRecipes(RegistrumRecipeProvider prov) {
        ModLoadedCondition hasMekanism = new ModLoadedCondition("mekanism");
        RecipeOutput mekanismLoaded = prov.withConditions(hasMekanism);
        var fluids = prov.lookup(Registries.FLUID);

        // Cooling recipes with Mekanism fluids (mirrors 1.21.1 CoolingRecipes)
        CoolingRecipe.builder()
            .input(fluids.getOrThrow(FluidTags.WATER), 100)
            .output(MekanismFluids.STEAM.get(), 100)
            .coolant(1500)
            .maxOverclock(2)
            .save(mekanismLoaded, NeoECOAE.id("cooling/water_with_steam"));

        CoolingRecipe.builder()
            .input(fluids.getOrThrow(MekanismTags.Fluids.SODIUM), 100)
            .output(MekanismFluids.SUPERHEATED_SODIUM.get(), 100)
            .coolant(5000)
            .maxOverclock(6)
            .save(mekanismLoaded, NeoECOAE.id("cooling/sodium"));

        // Aluminum
        crushing(prov, hasMekanism, NETags.Items.ALUMINUM_INGOT, CoreItems.ALUMINUM_DUST, 1, "aluminum_dust");
        enriching(prov, hasMekanism, NETags.Items.ALUMINUM_ORE, 1, CoreItems.ALUMINUM_DUST, 2, "aluminum_dust_from_ore");
        enriching(prov, hasMekanism, NETags.Items.ALUMINUM_RAW, 3, CoreItems.ALUMINUM_DUST, 4, "aluminum_dust_from_raw");
        enriching(prov, hasMekanism, NETags.Items.RAW_ALUMINUM_STORAGE_BLOCK, 1, CoreItems.ALUMINUM_DUST, 12, "aluminum_dust_from_raw_block");

        // Tungsten
        crushing(prov, hasMekanism, NETags.Items.TUNGSTEN_INGOT, CoreItems.TUNGSTEN_DUST, 1, "tungsten_dust");
        enriching(prov, hasMekanism, NETags.Items.TUNGSTEN_ORE, 1, CoreItems.TUNGSTEN_DUST, 2, "tungsten_dust_from_ore");
        enriching(prov, hasMekanism, NETags.Items.TUNGSTEN_RAW, 3, CoreItems.TUNGSTEN_DUST, 4, "tungsten_dust_from_raw");
        enriching(prov, hasMekanism, NETags.Items.RAW_TUNGSTEN_STORAGE_BLOCK, 1, CoreItems.TUNGSTEN_DUST, 12, "tungsten_dust_from_raw_block");

        // Alloys & energized crystals
        crushing(prov, hasMekanism, NETags.Items.ALUMINUM_ALLOY_INGOT, CoreItems.ALUMINUM_ALLOY_DUST, 1, "aluminum_alloy_dust");
        crushing(prov, hasMekanism, NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT, CoreItems.BLACK_TUNGSTEN_ALLOY_DUST, 1, "black_tungsten_alloy_dust");
        crushing(prov, hasMekanism, NETags.Items.ENERGIZED_CRYSTAL, CoreItems.ENERGIZED_CRYSTAL_DUST, 1, "energized_crystal_dust");
        crushing(prov, hasMekanism, NETags.Items.ENERGIZED_FLUIX_CRYSTAL, CoreItems.ENERGIZED_FLUIX_CRYSTAL_DUST, 1, "energized_fluix_crystal_dust");
    }

    private static void crushing(
        RegistrumRecipeProvider prov,
        ModLoadedCondition condition,
        TagKey<Item> inputTag,
        ItemLike output,
        int outputCount,
        String name
    ) {
        ItemStackIngredient input = IngredientCreatorAccess.item().from(prov.tag(inputTag), 1);
        ItemStackToItemStackRecipeBuilder.crushing(input, new ItemStackTemplate(output.asItem(), outputCount))
            .addCondition(condition)
            .ignoreUnlockCriteria()
            .save(prov, NeoECOAE.id("compat/mekanism/crushing/" + name));
    }

    private static void enriching(
        RegistrumRecipeProvider prov,
        ModLoadedCondition condition,
        TagKey<Item> inputTag,
        int inputCount,
        ItemLike output,
        int outputCount,
        String name
    ) {
        ItemStackIngredient input = IngredientCreatorAccess.item().from(prov.tag(inputTag), inputCount);
        ItemStackToItemStackRecipeBuilder.enriching(input, new ItemStackTemplate(output.asItem(), outputCount))
            .addCondition(condition)
            .ignoreUnlockCriteria()
            .save(prov, NeoECOAE.id("compat/mekanism/enriching/" + name));
    }
}
