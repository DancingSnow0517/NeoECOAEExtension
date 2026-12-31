package cn.dancingsnow.neoecoae.data.recipe;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.recipes.handlers.InscriberProcessType;
import appeng.recipes.handlers.InscriberRecipeBuilder;
import appeng.recipes.transform.TransformCircumstance;
import appeng.recipes.transform.TransformRecipeBuilder;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.NETags;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.core.CoreTools;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.data.recipes.SmithingTransformRecipeBuilder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;

/**
 * Generates core smelting/blasting, storage packing, tool crafting/smithing, casing, AE2
 * inscriber/transform, and workstation recipes synchronized with 1.21.1.
 */
final class CoreRecipeData {
    private CoreRecipeData() {
    }

    static void generate(RegistrumRecipeProvider prov) {
        generateSmelting(prov);
        generateStoragePacking(prov);
        generateToolsAndSmithing(prov);
        generateDustsAndMaterials(prov);
        generateCasingsAndCards(prov);
        generateAe2Recipes(prov);
        generateWorkstationRecipes(prov);
    }

    private static void generateSmelting(RegistrumRecipeProvider prov) {
        smeltAndBlastTag(prov, NETags.Items.ALUMINUM_ORE, CoreItems.ALUMINUM_INGOT, 0.8F, "aluminum_ingot_from_ore");
        smeltAndBlastTag(prov, NETags.Items.ALUMINUM_RAW, CoreItems.ALUMINUM_INGOT, 0.8F, "aluminum_ingot_from_raw");
        smeltAndBlastTag(prov, NETags.Items.ALUMINUM_DUST, CoreItems.ALUMINUM_INGOT, 0.8F, "aluminum_ingot_from_dust");

        smeltAndBlastTag(prov, NETags.Items.TUNGSTEN_ORE, CoreItems.TUNGSTEN_INGOT, 1.0F, "tungsten_ingot_from_ore");
        smeltAndBlastTag(prov, NETags.Items.TUNGSTEN_RAW, CoreItems.TUNGSTEN_INGOT, 1.0F, "tungsten_ingot_from_raw");
        smeltAndBlastTag(prov, NETags.Items.TUNGSTEN_DUST, CoreItems.TUNGSTEN_INGOT, 1.0F, "tungsten_ingot_from_dust");

        smeltAndBlastTag(prov, NETags.Items.ALUMINUM_ALLOY_DUST, CoreItems.ALUMINUM_ALLOY_INGOT, 1.0F, "aluminum_alloy_ingot_from_dust");
        smeltAndBlastTag(prov, NETags.Items.BLACK_TUNGSTEN_ALLOY_DUST, CoreItems.BLACK_TUNGSTEN_ALLOY_INGOT, 1.0F, "black_tungsten_alloy_ingot_from_dust");
        smeltAndBlastTag(prov, NETags.Items.IRON_DUST, Items.IRON_INGOT, 0.35F, "iron_ingot_from_dust");
    }

    private static void generateStoragePacking(RegistrumRecipeProvider prov) {
        ninePackUnpack(prov, CoreItems.RAW_ALUMINUM_ORE, NETags.Items.ALUMINUM_RAW, CoreBlocks.RAW_ALUMINUM_BLOCK, NETags.Items.RAW_ALUMINUM_STORAGE_BLOCK, "raw_aluminum");
        ninePackUnpack(prov, CoreItems.ALUMINUM_INGOT, NETags.Items.ALUMINUM_INGOT, CoreBlocks.ALUMINUM_BLOCK, NETags.Items.ALUMINUM_STORAGE_BLOCK, "aluminum");
        ninePackUnpack(prov, CoreItems.RAW_TUNGSTEN_ORE, NETags.Items.TUNGSTEN_RAW, CoreBlocks.RAW_TUNGSTEN_BLOCK, NETags.Items.RAW_TUNGSTEN_STORAGE_BLOCK, "raw_tungsten");
        ninePackUnpack(prov, CoreItems.TUNGSTEN_INGOT, NETags.Items.TUNGSTEN_INGOT, CoreBlocks.TUNGSTEN_BLOCK, NETags.Items.TUNGSTEN_STORAGE_BLOCK, "tungsten");
        ninePackUnpack(prov, CoreItems.ALUMINUM_ALLOY_INGOT, NETags.Items.ALUMINUM_ALLOY_INGOT, CoreBlocks.ALUMINUM_ALLOY_BLOCK, NETags.Items.ALUMINUM_ALLOY_STORAGE_BLOCK, "aluminum_alloy");
        ninePackUnpack(prov, CoreItems.BLACK_TUNGSTEN_ALLOY_INGOT, NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT, CoreBlocks.BLACK_TUNGSTEN_ALLOY_BLOCK, NETags.Items.BLACK_TUNGSTEN_ALLOY_STORAGE_BLOCK, "black_tungsten_alloy");

        prov.shaped(RecipeCategory.BUILDING_BLOCKS, CoreBlocks.ENERGIZED_SUPERCONDUCTIVE_BLOCK)
            .pattern("AAA")
            .pattern("AAA")
            .pattern("AAA")
            .define('A', CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT)
            .unlockedBy("has_superconductive", prov.has(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT))
            .save(prov, recipeKey("packing/energized_superconductive_block"));
        prov.shapeless(RecipeCategory.MISC, CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 9)
            .requires(CoreBlocks.ENERGIZED_SUPERCONDUCTIVE_BLOCK)
            .unlockedBy("has_superconductive_block", prov.has(CoreBlocks.ENERGIZED_SUPERCONDUCTIVE_BLOCK))
            .save(prov, recipeKey("unpacking/energized_superconductive_ingot"));

        fourPackUnpack(prov, CoreItems.ENERGIZED_CRYSTAL, NETags.Items.ENERGIZED_CRYSTAL, CoreBlocks.ENERGIZED_CRYSTAL_BLOCK, NETags.Items.ENERGIZED_CRYSTAL_BLOCK, "energized_crystal");
        fourPackUnpack(prov, CoreItems.ENERGIZED_FLUIX_CRYSTAL, NETags.Items.ENERGIZED_FLUIX_CRYSTAL, CoreBlocks.ENERGIZED_FLUIX_CRYSTAL_BLOCK, NETags.Items.ENERGIZED_FLUIX_CRYSTAL_BLOCK, "energized_fluix_crystal");
    }

    private static void generateToolsAndSmithing(RegistrumRecipeProvider prov) {
        shapedToolSet(prov, CoreTools.ALUMINUM, NETags.Items.ALUMINUM_INGOT, "aluminum");
        shapedToolSet(prov, CoreTools.TUNGSTEN, NETags.Items.TUNGSTEN_INGOT, "tungsten");

        smithingToolSet(
            prov,
            CoreTools.ALUMINUM,
            CoreTools.ALUMINUM_ALLOY,
            CoreItems.ALUMINUM_ALLOY_UPGRADE_SMITHING_TEMPLATE,
            NETags.Items.ALUMINUM_ALLOY_INGOT,
            "aluminum_alloy"
        );
        smithingToolSet(
            prov,
            CoreTools.TUNGSTEN,
            CoreTools.BLACK_TUNGSTEN_ALLOY,
            CoreItems.BLACK_TUNGSTEN_ALLOY_UPGRADE_SMITHING_TEMPLATE,
            NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT,
            "black_tungsten_alloy"
        );
    }

    private static void generateDustsAndMaterials(RegistrumRecipeProvider prov) {
        prov.shapeless(RecipeCategory.MISC, CoreItems.ALUMINUM_ALLOY_DUST)
            .requires(NETags.Items.IRON_DUST)
            .requires(NETags.Items.ALUMINUM_DUST)
            .requires(NETags.Items.CERTUS_QUARTZ_DUST)
            .requires(NETags.Items.CERTUS_QUARTZ_DUST)
            .unlockedBy("has_aluminum_dust", prov.has(NETags.Items.ALUMINUM_DUST))
            .save(prov, recipeKey("crafting/aluminum_alloy_dust"));

        prov.shapeless(RecipeCategory.MISC, CoreItems.BLACK_TUNGSTEN_ALLOY_DUST)
            .requires(NETags.Items.TUNGSTEN_DUST)
            .requires(NETags.Items.ALUMINUM_ALLOY_DUST)
            .requires(NETags.Items.FLUIX_DUST)
            .requires(NETags.Items.FLUIX_DUST)
            .unlockedBy("has_tungsten_dust", prov.has(NETags.Items.TUNGSTEN_DUST))
            .save(prov, recipeKey("crafting/black_tungsten_alloy_dust"));

        prov.shapeless(RecipeCategory.MISC, CoreItems.CRYOTHEUM)
            .requires(Items.ICE)
            .requires(NETags.Items.CERTUS_QUARTZ_DUST)
            .requires(NETags.Items.SKY_STONE_DUST)
            .requires(Items.SNOWBALL)
            .requires(NETags.Items.ENERGIZED_CRYSTAL_DUST)
            .requires(NETags.Items.ENERGIZED_CRYSTAL_DUST)
            .requires(NETags.Items.ENERGIZED_CRYSTAL_DUST)
            .requires(NETags.Items.ENERGIZED_CRYSTAL_DUST)
            .unlockedBy("has_energized_crystal_dust", prov.has(NETags.Items.ENERGIZED_CRYSTAL_DUST))
            .save(prov, recipeKey("crafting/cryotheum"));

        prov.shaped(RecipeCategory.MISC, CoreItems.CRYOTHEUM_CRYSTAL)
            .pattern("AAA")
            .pattern("ABA")
            .pattern("AAA")
            .define('A', NETags.Items.SKY_STONE_DUST)
            .define('B', CoreItems.CRYOTHEUM)
            .unlockedBy("has_cryotheum", prov.has(CoreItems.CRYOTHEUM))
            .save(prov, recipeKey("crafting/cryotheum_crystal"));

        prov.shaped(RecipeCategory.MISC, CoreItems.CRYSTAL_MATRIX)
            .pattern("A A")
            .pattern(" A ")
            .pattern("A A")
            .define('A', CoreItems.CRYSTAL_INGOT)
            .unlockedBy("has_crystal_ingot", prov.has(CoreItems.CRYSTAL_INGOT))
            .save(prov, recipeKey("crafting/crystal_matrix"));

        prov.shaped(RecipeCategory.MISC, CoreItems.SUPERCONDUCTING_PROCESSOR_PRESS)
            .pattern("AAA")
            .pattern("BCD")
            .pattern("AAA")
            .define('A', CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT)
            .define('B', AEItems.ENGINEERING_PROCESSOR_PRESS)
            .define('C', AEItems.CALCULATION_PROCESSOR_PRESS)
            .define('D', AEItems.LOGIC_PROCESSOR_PRESS)
            .unlockedBy("has_superconductive_ingot", prov.has(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT))
            .save(prov, recipeKey("crafting/superconducting_processor_press"));

        prov.shapeless(RecipeCategory.MISC, CoreItems.ALUMINUM_ALLOY_UPGRADE_SMITHING_TEMPLATE)
            .requires(NETags.Items.ALUMINUM_ALLOY_INGOT)
            .requires(NETags.Items.ENERGIZED_FLUIX_CRYSTAL)
            .unlockedBy("has_aluminum_alloy_ingot", prov.has(NETags.Items.ALUMINUM_ALLOY_INGOT))
            .save(prov, recipeKey("crafting/aluminum_alloy_upgrade_smithing_template"));

        prov.shapeless(RecipeCategory.MISC, CoreItems.BLACK_TUNGSTEN_ALLOY_UPGRADE_SMITHING_TEMPLATE)
            .requires(NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT)
            .requires(NETags.Items.ENERGIZED_FLUIX_CRYSTAL)
            .unlockedBy("has_black_tungsten_alloy_ingot", prov.has(NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT))
            .save(prov, recipeKey("crafting/black_tungsten_alloy_upgrade_smithing_template"));
    }

    private static void generateCasingsAndCards(RegistrumRecipeProvider prov) {
        prov.shaped(RecipeCategory.BUILDING_BLOCKS, CoreBlocks.ALUMINUM_ALLOY_CASING)
            .pattern("ABA")
            .pattern("BCB")
            .pattern("ABA")
            .define('A', NETags.Items.ALUMINUM_ALLOY_INGOT)
            .define('B', AEBlocks.QUARTZ_VIBRANT_GLASS)
            .define('C', CoreItems.CRYSTAL_INGOT)
            .unlockedBy("has_aluminum_alloy_ingot", prov.has(NETags.Items.ALUMINUM_ALLOY_INGOT))
            .save(prov, recipeKey("crafting/aluminum_alloy_casing"));

        prov.shaped(RecipeCategory.BUILDING_BLOCKS, CoreBlocks.BLACK_TUNGSTEN_ALLOY_CASING)
            .pattern("ABA")
            .pattern("BCB")
            .pattern("ABA")
            .define('A', NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT)
            .define('B', AEBlocks.QUARTZ_VIBRANT_GLASS)
            .define('C', CoreItems.CRYSTAL_INGOT)
            .unlockedBy("has_black_tungsten_alloy_ingot", prov.has(NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT))
            .save(prov, recipeKey("crafting/black_tungsten_alloy_casing"));

        prov.shaped(RecipeCategory.MISC, CoreItems.NETWORK_PULL_CARD)
            .pattern("AWA")
            .pattern("CSC")
            .pattern("APA")
            .define('A', CoreItems.ALUMINUM_ALLOY_INGOT)
            .define('W', AEItems.ADVANCED_CARD)
            .define('C', AEItems.WIRELESS_RECEIVER)
            .define('S', AEItems.SINGULARITY)
            .define('P', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_singularity", prov.has(AEItems.SINGULARITY))
            .save(prov, recipeKey("crafting/network_pull_card"));

        prov.shaped(RecipeCategory.MISC, WorkstationContent.INTEGRATED_WORKING_STATION)
            .pattern("ABC")
            .pattern("DEF")
            .pattern("GBH")
            .define('A', AEBlocks.MOLECULAR_ASSEMBLER)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .define('C', AEBlocks.CRAFTING_STORAGE_256K)
            .define('D', AEBlocks.CELL_WORKBENCH)
            .define('E', CoreBlocks.ALUMINUM_ALLOY_CASING)
            .define('F', AEBlocks.CONDENSER)
            .define('G', AEBlocks.INSCRIBER)
            .define('H', AEBlocks.CHARGER)
            .unlockedBy("has_superconducting_processor", prov.has(CoreItems.SUPERCONDUCTING_PROCESSOR))
            .save(prov, recipeKey("crafting/integrated_working_station"));
    }

    private static void generateAe2Recipes(RegistrumRecipeProvider prov) {
        var items = prov.getItems();

        // Budding energized crystal repair in water
        TransformRecipeBuilder.transform(
            prov,
            NeoECOAE.id("transform/damaged_budding_energized_crystal"),
            CoreBlocks.DAMAGED_BUDDING_ENERGIZED_CRYSTAL,
            1,
            TransformCircumstance.fluid(FluidTags.WATER),
            Ingredient.of(items.getOrThrow(NETags.Items.ENERGIZED_CRYSTAL_BLOCK)),
            Ingredient.of(items.getOrThrow(NETags.Items.ENERGIZED_CRYSTAL))
        );
        TransformRecipeBuilder.transform(
            prov,
            NeoECOAE.id("transform/chipped_budding_energized_crystal"),
            CoreBlocks.CHIPPED_BUDDING_ENERGIZED_CRYSTAL,
            1,
            TransformCircumstance.fluid(FluidTags.WATER),
            Ingredient.of(CoreBlocks.DAMAGED_BUDDING_ENERGIZED_CRYSTAL),
            Ingredient.of(items.getOrThrow(NETags.Items.ENERGIZED_CRYSTAL))
        );
        TransformRecipeBuilder.transform(
            prov,
            NeoECOAE.id("transform/flawed_budding_energized_crystal"),
            CoreBlocks.FLAWED_BUDDING_ENERGIZED_CRYSTAL,
            1,
            TransformCircumstance.fluid(FluidTags.WATER),
            Ingredient.of(CoreBlocks.CHIPPED_BUDDING_ENERGIZED_CRYSTAL),
            Ingredient.of(items.getOrThrow(NETags.Items.ENERGIZED_CRYSTAL))
        );

        // World transform recipes for energized fluix, crystal ingot, and superconductive ingot
        TransformRecipeBuilder.transform(
            prov,
            NeoECOAE.id("transform/energized_fluix_crystal"),
            CoreItems.ENERGIZED_FLUIX_CRYSTAL,
            1,
            TransformCircumstance.fluid(FluidTags.WATER),
            Ingredient.of(items.getOrThrow(NETags.Items.ENERGIZED_CRYSTAL_DUST)),
            Ingredient.of(items.getOrThrow(NETags.Items.FLUIX_CRYSTAL))
        );
        TransformRecipeBuilder.transform(
            prov,
            NeoECOAE.id("transform/crystal_ingot"),
            CoreItems.CRYSTAL_INGOT,
            1,
            TransformCircumstance.explosion(),
            Ingredient.of(items.getOrThrow(NETags.Items.CERTUS_QUARTZ_DUST)),
            Ingredient.of(items.getOrThrow(NETags.Items.FLUIX_DUST)),
            Ingredient.of(items.getOrThrow(NETags.Items.ENERGIZED_CRYSTAL_DUST)),
            Ingredient.of(items.getOrThrow(NETags.Items.CRYSTAL_INGOT_BASE))
        );
        TransformRecipeBuilder.transform(
            prov,
            NeoECOAE.id("transform/energized_superconductive_ingot"),
            CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT,
            1,
            TransformCircumstance.explosion(),
            Ingredient.of(items.getOrThrow(NETags.Items.ENERGIZED_FLUIX_CRYSTAL_DUST)),
            Ingredient.of(items.getOrThrow(NETags.Items.ALUMINUM_DUST)),
            Ingredient.of(items.getOrThrow(NETags.Items.SILICON)),
            Ingredient.of(items.getOrThrow(NETags.Items.SUPERCONDUCTIVE_INGOT_BASE))
        );

        // Inscriber grinding recipes for metal & energized crystal dusts
        inscribeDust(prov, items, NETags.Items.ALUMINUM_INGOT, CoreItems.ALUMINUM_DUST, "aluminum_dust");
        inscribeDust(prov, items, NETags.Items.ALUMINUM_ALLOY_INGOT, CoreItems.ALUMINUM_ALLOY_DUST, "aluminum_alloy_dust");
        inscribeDust(prov, items, NETags.Items.TUNGSTEN_INGOT, CoreItems.TUNGSTEN_DUST, "tungsten_dust");
        inscribeDust(prov, items, NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT, CoreItems.BLACK_TUNGSTEN_ALLOY_DUST, "black_tungsten_alloy_dust");
        inscribeDust(prov, items, Tags.Items.INGOTS_IRON, CoreItems.IRON_DUST, "iron_dust");
        inscribeDust(prov, items, NETags.Items.ENERGIZED_CRYSTAL, CoreItems.ENERGIZED_CRYSTAL_DUST, "energized_crystal_dust");
        inscribeDust(prov, items, NETags.Items.ENERGIZED_FLUIX_CRYSTAL, CoreItems.ENERGIZED_FLUIX_CRYSTAL_DUST, "energized_fluix_crystal_dust");

        // Superconducting processor inscriber chain (matches 1.21.1)
        InscriberRecipeBuilder.inscribe(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, CoreItems.SUPERCONDUCTING_PROCESSOR_PRINT, 1)
            .setTop(Ingredient.of(CoreItems.SUPERCONDUCTING_PROCESSOR_PRESS.get()))
            .setMode(InscriberProcessType.INSCRIBE)
            .save(prov, NeoECOAE.id("inscriber/superconducting_processor_print"));

        InscriberRecipeBuilder.inscribe(CoreItems.CRYSTAL_MATRIX, CoreItems.SUPERCONDUCTING_PROCESSOR, 1)
            .setTop(Ingredient.of(CoreItems.SUPERCONDUCTING_PROCESSOR_PRINT.get()))
            .setBottom(Ingredient.of(AEItems.SILICON_PRINT))
            .setMode(InscriberProcessType.PRESS)
            .save(prov, NeoECOAE.id("inscriber/superconducting_processor"));

        InscriberRecipeBuilder.inscribe(Ingredient.of(items.getOrThrow(NETags.Items.IRON_STORAGE_BLOCK)), CoreItems.SUPERCONDUCTING_PROCESSOR_PRESS, 1)
            .setTop(Ingredient.of(CoreItems.SUPERCONDUCTING_PROCESSOR_PRESS.get()))
            .setMode(InscriberProcessType.INSCRIBE)
            .save(prov, NeoECOAE.id("inscriber/superconducting_processor_press"));
    }

    private static void generateWorkstationRecipes(RegistrumRecipeProvider prov) {
        var waterTag = prov.lookup(Registries.FLUID).getOrThrow(FluidTags.WATER);
        var lavaTag = prov.lookup(Registries.FLUID).getOrThrow(FluidTags.LAVA);
        var items = prov.getItems();

        IntegratedWorkingStationRecipe.builder()
            .require(items, NETags.Items.CERTUS_QUARTZ_DUST, 4)
            .require(items, NETags.Items.FLUIX_DUST, 4)
            .require(items, NETags.Items.ENERGIZED_CRYSTAL_DUST, 4)
            .require(items, NETags.Items.CRYSTAL_INGOT_BASE, 4)
            .requireFluid(lavaTag, 2000)
            .itemOutput(CoreItems.CRYSTAL_INGOT, 4)
            .energy(200_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crystal_ingot"));

        IntegratedWorkingStationRecipe.builder()
            .require(items, NETags.Items.ENERGIZED_FLUIX_CRYSTAL_DUST, 4)
            .require(items, NETags.Items.ALUMINUM_DUST, 4)
            .require(items, NETags.Items.SILICON, 4)
            .require(items, NETags.Items.SUPERCONDUCTIVE_INGOT_BASE, 4)
            .requireFluid(lavaTag, 2000)
            .itemOutput(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 4)
            .energy(200_000)
            .save(prov, NeoECOAE.id("integrated_working_station/energized_superconductive_ingot"));

        IntegratedWorkingStationRecipe.builder()
            .require(CoreBlocks.ALUMINUM_ALLOY_CASING, 4)
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 8)
            .require(items, NETags.Items.ENERGIZED_CRYSTAL_DUST, 8)
            .requireFluid(CoreFluids.CRYOTHEUM_SOLUTION.get(), 2000)
            .itemOutput(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING)
            .energy(1_000)
            .save(prov, NeoECOAE.id("integrated_working_station/cryogenic_aluminum_alloy_casing"));

        IntegratedWorkingStationRecipe.builder()
            .require(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING, 8)
            .require(items, NETags.Items.ENERGIZED_CRYSTAL_DUST, 8)
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 8)
            .require(AEItems.ENGINEERING_PROCESSOR, 2)
            .require(AEBlocks.SKY_STONE_TANK, 1)
            .requireFluid(CoreFluids.CRYOTHEUM_SOLUTION.get(), 1000)
            .itemOutput(CoreItems.PHASE_CHANGE_AIR_COOLER)
            .energy(1_000)
            .save(prov, NeoECOAE.id("integrated_working_station/phase_change_air_cooler"));

        IntegratedWorkingStationRecipe.builder()
            .require(AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED, 4)
            .require(items, NETags.Items.ENERGIZED_CRYSTAL_DUST, 4)
            .requireFluid(waterTag, 250)
            .itemOutput(CoreItems.ENERGIZED_CRYSTAL, 8)
            .energy(62_500)
            .save(prov, NeoECOAE.id("integrated_working_station/energized_crystal"));

        IntegratedWorkingStationRecipe.builder()
            .require(items, NETags.Items.ENERGIZED_CRYSTAL_DUST, 8)
            .require(items, NETags.Items.FLUIX_CRYSTAL, 8)
            .requireFluid(waterTag, 250)
            .itemOutput(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 8)
            .energy(62_500)
            .save(prov, NeoECOAE.id("integrated_working_station/energized_fluix_crystal"));

        IntegratedWorkingStationRecipe.builder()
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 4)
            .require(items, NETags.Items.ENERGIZED_CRYSTAL, 2)
            .require(items, Tags.Items.DUSTS_REDSTONE, 2)
            .requireFluid(waterTag, 1000)
            .fluidOutput(CoreFluids.CRYOTHEUM_SOLUTION.get(), 1000)
            .energy(1_000)
            .save(prov, NeoECOAE.id("integrated_working_station/cryotheum_solution"));

        IntegratedWorkingStationRecipe.builder()
            .require(CoreBlocks.BLACK_TUNGSTEN_ALLOY_CASING, 4)
            .require(AEBlocks.SKY_STONE_BLOCK, 2)
            .require(AEItems.ENGINEERING_PROCESSOR, 2)
            .require(items, NETags.Items.ENERGIZED_FLUIX_CRYSTAL_BLOCK, 1)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 8)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(CoreItems.CRYSTAL_MATRIX, 8)
            .itemOutput(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING)
            .energy(256_000)
            .save(prov, NeoECOAE.id("integrated_working_station/large_integrated_working_station_casing"));

        IntegratedWorkingStationRecipe.builder()
            .require(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING, 4)
            .require(AEParts.IMPORT_BUS, 2)
            .require(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING, 4)
            .require(AEBlocks.SKY_STONE_TANK, 1)
            .require(AEBlocks.INTERFACE, 1)
            .require(StorageContent.ECO_FLUID_CELL_HOUSING, 1)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 2)
            .itemOutput(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/large_integrated_working_station_input_hatch"));

        IntegratedWorkingStationRecipe.builder()
            .require(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING, 4)
            .require(AEParts.EXPORT_BUS, 2)
            .require(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING, 4)
            .require(AEBlocks.SKY_STONE_TANK, 1)
            .require(AEBlocks.INTERFACE, 1)
            .require(StorageContent.ECO_FLUID_CELL_HOUSING, 1)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 2)
            .itemOutput(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/large_integrated_working_station_output_hatch"));

        IntegratedWorkingStationRecipe.builder()
            .require(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING, 4)
            .require(AEBlocks.INTERFACE, 1)
            .require(AEItems.SINGULARITY, 2)
            .require(StorageContent.ECO_CELL_COMPONENT_64M, 1)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 4)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 4)
            .itemOutput(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE)
            .energy(256_000)
            .save(prov, NeoECOAE.id("integrated_working_station/large_integrated_working_station_interface"));

        // Large Integrated Working Station exclusive recipes (12-input / high-energy)
        IntegratedWorkingStationRecipe.builder()
            .require(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING, 64)
            .require(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH, 16)
            .require(CoreItems.PHASE_CHANGE_AIR_COOLER, 16)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .require(CoreBlocks.ENERGIZED_SUPERCONDUCTIVE_BLOCK, 32)
            .require(AEBlocks.INTERFACE, 16)
            .require(CoreItems.CRYSTAL_MATRIX, 32)
            .require(CoreItems.NETWORK_PULL_CARD, 16)
            .require(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH, 16)
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 64)
            .require(AEItems.ENGINEERING_PROCESSOR, 32)
            .require(AEItems.CALCULATION_PROCESSOR, 32)
            .requireFluid(CoreFluids.CRYOTHEUM_SOLUTION.get(), 512_000)
            .itemOutput(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE)
            .energy(1_000)
            .saveLarge(prov, NeoECOAE.id("large_integrated_working_station/large_integrated_working_station_smart_cooling_module"));

        IntegratedWorkingStationRecipe.builder()
            .require(AEItems.ADVANCED_CARD, 1)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 4)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 2)
            .require(CoreItems.CRYSTAL_MATRIX, 2)
            .itemOutput(WorkstationContent.BLANK_UPGRADE_MODULE)
            .energy(16_384_000)
            .saveLarge(prov, NeoECOAE.id("large_integrated_working_station/blank_upgrade_module"));
    }

    private static void smeltAndBlastTag(
        RegistrumRecipeProvider prov,
        TagKey<Item> inputTag,
        ItemLike output,
        float xp,
        String suffix
    ) {
        Ingredient input = Ingredient.of(prov.getItems().getOrThrow(inputTag));
        SimpleCookingRecipeBuilder.smelting(input, RecipeCategory.MISC, CookingBookCategory.MISC, output, xp, 200)
            .unlockedBy("has_input", prov.has(inputTag))
            .save(prov, recipeKey("smelting/" + suffix));
        SimpleCookingRecipeBuilder.blasting(input, RecipeCategory.MISC, CookingBookCategory.MISC, output, xp, 100)
            .unlockedBy("has_input", prov.has(inputTag))
            .save(prov, recipeKey("blasting/" + suffix));
    }

    private static void ninePackUnpack(
        RegistrumRecipeProvider prov,
        ItemLike item,
        TagKey<Item> itemTag,
        ItemLike block,
        TagKey<Item> blockTag,
        String name
    ) {
        prov.shaped(RecipeCategory.BUILDING_BLOCKS, block)
            .pattern("AAA")
            .pattern("AAA")
            .pattern("AAA")
            .define('A', itemTag)
            .unlockedBy("has_" + name, prov.has(itemTag))
            .save(prov, recipeKey("packing/" + name + "_block"));
        prov.shapeless(RecipeCategory.MISC, item, 9)
            .requires(blockTag)
            .unlockedBy("has_" + name + "_block", prov.has(blockTag))
            .save(prov, recipeKey("unpacking/" + name));
    }

    private static void fourPackUnpack(
        RegistrumRecipeProvider prov,
        ItemLike item,
        TagKey<Item> itemTag,
        ItemLike block,
        TagKey<Item> blockTag,
        String name
    ) {
        prov.shaped(RecipeCategory.BUILDING_BLOCKS, block)
            .pattern("AA")
            .pattern("AA")
            .define('A', itemTag)
            .unlockedBy("has_" + name, prov.has(itemTag))
            .save(prov, recipeKey("packing/" + name + "_block"));
        prov.shapeless(RecipeCategory.MISC, item, 4)
            .requires(blockTag)
            .unlockedBy("has_" + name + "_block", prov.has(blockTag))
            .save(prov, recipeKey("unpacking/" + name));
    }

    private static void shapedToolSet(
        RegistrumRecipeProvider prov,
        CoreTools.ToolSet set,
        TagKey<Item> ingot,
        String prefix
    ) {
        prov.shaped(RecipeCategory.COMBAT, set.sword())
            .pattern("A")
            .pattern("A")
            .pattern("S")
            .define('A', ingot)
            .define('S', Items.STICK)
            .unlockedBy("has_" + prefix, prov.has(ingot))
            .save(prov, recipeKey("tools/" + prefix + "_sword"));

        prov.shaped(RecipeCategory.TOOLS, set.pickaxe())
            .pattern("AAA")
            .pattern(" S ")
            .pattern(" S ")
            .define('A', ingot)
            .define('S', Items.STICK)
            .unlockedBy("has_" + prefix, prov.has(ingot))
            .save(prov, recipeKey("tools/" + prefix + "_pickaxe"));

        prov.shaped(RecipeCategory.TOOLS, set.axe())
            .pattern("AA")
            .pattern("AS")
            .pattern(" S")
            .define('A', ingot)
            .define('S', Items.STICK)
            .unlockedBy("has_" + prefix, prov.has(ingot))
            .save(prov, recipeKey("tools/" + prefix + "_axe"));

        prov.shaped(RecipeCategory.TOOLS, set.shovel())
            .pattern("A")
            .pattern("S")
            .pattern("S")
            .define('A', ingot)
            .define('S', Items.STICK)
            .unlockedBy("has_" + prefix, prov.has(ingot))
            .save(prov, recipeKey("tools/" + prefix + "_shovel"));

        prov.shaped(RecipeCategory.TOOLS, set.hoe())
            .pattern("AA")
            .pattern(" S")
            .pattern(" S")
            .define('A', ingot)
            .define('S', Items.STICK)
            .unlockedBy("has_" + prefix, prov.has(ingot))
            .save(prov, recipeKey("tools/" + prefix + "_hoe"));
    }

    private static void smithingToolSet(
        RegistrumRecipeProvider prov,
        CoreTools.ToolSet base,
        CoreTools.ToolSet upgraded,
        ItemLike template,
        TagKey<Item> additionTag,
        String prefix
    ) {
        Ingredient templateIng = Ingredient.of(template);
        Ingredient additionIng = Ingredient.of(prov.getItems().getOrThrow(additionTag));
        smithingUpgrade(prov, templateIng, base.sword(), additionIng, upgraded.sword().get(), prefix + "_sword");
        smithingUpgrade(prov, templateIng, base.pickaxe(), additionIng, upgraded.pickaxe().get(), prefix + "_pickaxe");
        smithingUpgrade(prov, templateIng, base.axe(), additionIng, upgraded.axe().get(), prefix + "_axe");
        smithingUpgrade(prov, templateIng, base.shovel(), additionIng, upgraded.shovel().get(), prefix + "_shovel");
        smithingUpgrade(prov, templateIng, base.hoe(), additionIng, upgraded.hoe().get(), prefix + "_hoe");
    }

    private static void smithingUpgrade(
        RegistrumRecipeProvider prov,
        Ingredient template,
        ItemLike base,
        Ingredient addition,
        Item result,
        String name
    ) {
        SmithingTransformRecipeBuilder.smithing(template, Ingredient.of(base), addition, RecipeCategory.TOOLS, result)
            .unlocks("has_base", prov.has(base))
            .save(prov, recipeKey("smithing/" + name));
    }

    private static void inscribeDust(
        RegistrumRecipeProvider prov,
        HolderGetter<Item> items,
        TagKey<Item> inputTag,
        ItemLike output,
        String name
    ) {
        InscriberRecipeBuilder.inscribe(Ingredient.of(items.getOrThrow(inputTag)), output, 1)
            .setMode(InscriberProcessType.INSCRIBE)
            .save(prov, NeoECOAE.id("inscriber/" + name));
    }

    private static ResourceKey<Recipe<?>> recipeKey(String path) {
        return ResourceKey.create(Registries.RECIPE, NeoECOAE.id(path));
    }
}
