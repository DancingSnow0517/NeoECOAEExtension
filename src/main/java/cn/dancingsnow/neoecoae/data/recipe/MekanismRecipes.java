package cn.dancingsnow.neoecoae.data.recipe;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.all.NEItems;
import cn.dancingsnow.neoecoae.all.NETags;
import cn.dancingsnow.neoecoae.platform.recipe.ForgeRecipeOutputs;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import com.tterrag.registrate.util.entry.ItemEntry;
import mekanism.api.datagen.recipe.builder.ItemStackToItemStackRecipeBuilder;
import mekanism.api.recipes.ingredients.creator.IngredientCreatorAccess;
import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.crafting.conditions.ModLoadedCondition;

import java.util.function.Consumer;

public class MekanismRecipes {
    public static void init(RegistrateRecipeProvider provider) {
        var output = ForgeRecipeOutputs.withConditions(provider, new ModLoadedCondition("mekanism"));

        crush(output, "aluminum_dust", NETags.Items.ALUMINUM_INGOT, NEItems.ALUMINUM_DUST);
        crush(output, "tungsten_dust", NETags.Items.TUNGSTEN_INGOT, NEItems.TUNGSTEN_DUST);
        crush(output, "aluminum_alloy_dust", NETags.Items.ALUMINUM_ALLOY_INGOT, NEItems.ALUMINUM_ALLOY_DUST);
        crush(output, "black_tungsten_alloy_dust", NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT, NEItems.BLACK_TUNGSTEN_ALLOY_DUST);
        crush(output, "energized_crystal_dust", NETags.Items.ENERGIZED_CRYSTAL, NEItems.ENERGIZED_CRYSTAL_DUST);
        // The original recipe ID uses "flux"; the item and tag use "fluix".
        crush(output, "energized_flux_crystal_dust", NETags.Items.ENERGIZED_FLUIX_CRYSTAL, NEItems.ENERGIZED_FLUIX_CRYSTAL_DUST);

        enrichOre(output, NEItems.ALUMINUM_DUST, NETags.Items.ALUMINUM_ORE, NETags.Items.ALUMINUM_RAW,
            NETags.Items.RAW_ALUMINUM_STORAGE_BLOCK);
        enrichOre(output, NEItems.TUNGSTEN_DUST, NETags.Items.TUNGSTEN_ORE, NETags.Items.TUNGSTEN_RAW,
            NETags.Items.RAW_TUNGSTEN_STORAGE_BLOCK);
    }

    private static void crush(Consumer<FinishedRecipe> output, String name, TagKey<Item> input, ItemEntry<?> dust) {
        ItemStackToItemStackRecipeBuilder.crushing(IngredientCreatorAccess.item().from(input), dust.asStack())
            .build(output, NeoECOAE.id("crushing/" + name));
    }

    private static void enrichOre(Consumer<FinishedRecipe> output, ItemEntry<?> dust, TagKey<Item> ore,
                                  TagKey<Item> raw, TagKey<Item> rawBlock) {
        var items = IngredientCreatorAccess.item();
        String prefix = "enriching/" + dust.getId().getPath() + "_from_";
        ItemStackToItemStackRecipeBuilder.enriching(items.from(ore), dust.asStack(2))
            .build(output, NeoECOAE.id(prefix + "ore"));
        ItemStackToItemStackRecipeBuilder.enriching(items.from(raw, 3), dust.asStack(4))
            .build(output, NeoECOAE.id(prefix + "raw"));
        ItemStackToItemStackRecipeBuilder.enriching(items.from(rawBlock), dust.asStack(12))
            .build(output, NeoECOAE.id(prefix + "raw_block"));
    }
}
