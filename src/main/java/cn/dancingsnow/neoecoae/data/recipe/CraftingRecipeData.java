package cn.dancingsnow.neoecoae.data.recipe;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.NETags;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;

/**
 * Generates ECO Crafting Subsystem block recipes synchronized with 1.21.1.
 */
final class CraftingRecipeData {
    private CraftingRecipeData() {
    }

    static void generate(RegistrumRecipeProvider prov) {
        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_CASING)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("ABA")
            .define('A', CoreBlocks.BLACK_TUNGSTEN_ALLOY_CASING)
            .define('B', AEBlocks.SKY_STONE_BLOCK)
            .define('C', AEItems.ENGINEERING_PROCESSOR)
            .define('D', NETags.Items.ENERGIZED_FLUIX_CRYSTAL_BLOCK)
            .unlockedBy("has_black_tungsten_alloy_casing", prov.has(CoreBlocks.BLACK_TUNGSTEN_ALLOY_CASING))
            .save(prov, recipeKey("crafting/crafting_casing"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_INTERFACE)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("ABA")
            .define('A', CraftingContent.CRAFTING_CASING)
            .define('B', AEItems.ENGINEERING_PROCESSOR)
            .define('C', AEItems.SINGULARITY)
            .define('D', AEBlocks.INTERFACE)
            .unlockedBy("has_crafting_casing", prov.has(CraftingContent.CRAFTING_CASING))
            .save(prov, recipeKey("crafting/crafting_interface"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_PATTERN_BUS)
            .pattern("ABA")
            .pattern("BCB")
            .pattern("ADA")
            .define('A', CraftingContent.CRAFTING_CASING)
            .define('B', AEBlocks.PATTERN_PROVIDER)
            .define('C', AEBlocks.INTERFACE)
            .define('D', AEItems.ENGINEERING_PROCESSOR)
            .unlockedBy("has_crafting_casing", prov.has(CraftingContent.CRAFTING_CASING))
            .save(prov, recipeKey("crafting/crafting_pattern_bus"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_VENT)
            .pattern("ABA")
            .pattern("BCB")
            .pattern("ABA")
            .define('A', CraftingContent.CRAFTING_CASING)
            .define('B', CoreBlocks.ENERGIZED_SUPERCONDUCTIVE_BLOCK)
            .define('C', CoreItems.PHASE_CHANGE_AIR_COOLER)
            .unlockedBy("has_crafting_casing", prov.has(CraftingContent.CRAFTING_CASING))
            .save(prov, recipeKey("crafting/crafting_vent"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_WORKER)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("AEA")
            .define('A', AEBlocks.CRAFTING_STORAGE_256K)
            .define('B', AEBlocks.INTERFACE)
            .define('C', AEBlocks.CONTROLLER)
            .define('D', CraftingContent.CRAFTING_CASING)
            .define('E', CraftingContent.CRAFTING_VENT)
            .unlockedBy("has_crafting_casing", prov.has(CraftingContent.CRAFTING_CASING))
            .save(prov, recipeKey("crafting/crafting_worker"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.FX_MONITOR_CORE)
            .pattern("AB")
            .define('A', CraftingContent.CRAFTING_WORKER)
            .define('B', AEParts.STORAGE_MONITOR)
            .unlockedBy("has_crafting_worker", prov.has(CraftingContent.CRAFTING_WORKER))
            .save(prov, recipeKey("crafting/fx_monitor_core"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.INPUT_HATCH)
            .pattern("ABA")
            .pattern("ACA")
            .pattern("ABA")
            .define('A', CraftingContent.CRAFTING_CASING)
            .define('B', AEParts.IMPORT_BUS)
            .define('C', AEBlocks.INTERFACE)
            .unlockedBy("has_crafting_casing", prov.has(CraftingContent.CRAFTING_CASING))
            .save(prov, recipeKey("crafting/input_hatch"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.OUTPUT_HATCH)
            .pattern("ABA")
            .pattern("ACA")
            .pattern("ABA")
            .define('A', CraftingContent.CRAFTING_CASING)
            .define('B', AEParts.EXPORT_BUS)
            .define('C', AEBlocks.INTERFACE)
            .unlockedBy("has_crafting_casing", prov.has(CraftingContent.CRAFTING_CASING))
            .save(prov, recipeKey("crafting/output_hatch"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_PARALLEL_CORE_L4)
            .pattern("AAA")
            .pattern("ABA")
            .pattern("AAA")
            .define('A', AEBlocks.CRAFTING_ACCELERATOR)
            .define('B', CraftingContent.CRAFTING_CASING)
            .unlockedBy("has_crafting_casing", prov.has(CraftingContent.CRAFTING_CASING))
            .save(prov, recipeKey("crafting/crafting_parallel_core_l4"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_PARALLEL_CORE_L6)
            .pattern("AAA")
            .pattern("ABA")
            .pattern("AAA")
            .define('A', CraftingContent.CRAFTING_PARALLEL_CORE_L4)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_crafting_parallel_core_l4", prov.has(CraftingContent.CRAFTING_PARALLEL_CORE_L4))
            .save(prov, recipeKey("crafting/crafting_parallel_core_l6"));

        prov.shaped(RecipeCategory.MISC, CraftingContent.CRAFTING_PARALLEL_CORE_L9)
            .pattern("AAA")
            .pattern("ABA")
            .pattern("AAA")
            .define('A', CraftingContent.CRAFTING_PARALLEL_CORE_L6)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_crafting_parallel_core_l6", prov.has(CraftingContent.CRAFTING_PARALLEL_CORE_L6))
            .save(prov, recipeKey("crafting/crafting_parallel_core_l9"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 4)
            .require(CraftingContent.CRAFTING_PARALLEL_CORE_L4, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 16)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .itemOutput(CraftingContent.CRAFTING_SYSTEM_L4)
            .energy(16_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_system_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_SYSTEM_L4, 1)
            .require(CraftingContent.CRAFTING_PARALLEL_CORE_L6, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 32)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .itemOutput(CraftingContent.CRAFTING_SYSTEM_L6)
            .energy(160_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_system_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_SYSTEM_L6, 1)
            .require(CraftingContent.CRAFTING_PARALLEL_CORE_L9, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 64)
            .itemOutput(CraftingContent.CRAFTING_SYSTEM_L9)
            .energy(640_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_system_l9"));

        IntegratedWorkingStationRecipe.builder()
            .require(AEItems.SINGULARITY, 2)
            .require(AEItems.ENGINEERING_PROCESSOR, 16)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 16)
            .require(CraftingContent.CRAFTING_CASING, 8)
            .require(AEBlocks.MOLECULAR_ASSEMBLER, 4)
            .require(AEBlocks.CRAFTING_STORAGE_256K, 2)
            .itemOutput(CraftingContent.CRAFTING_NETWORK_SWITCH)
            .energy(2_000_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_network_switch"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_NETWORK_SWITCH, 2)
            .require(AEItems.SINGULARITY, 8)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreBlocks.BLACK_TUNGSTEN_ALLOY_BLOCK, 16)
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 2)
            .require(CoreItems.CRYSTAL_MATRIX, 4)
            .require(AEItems.CELL_COMPONENT_256K, 64)
            .itemOutput(CraftingContent.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH)
            .energy(8_000_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_high_energy_network_switch"));
    }

    private static ResourceKey<Recipe<?>> recipeKey(String path) {
        return ResourceKey.create(Registries.RECIPE, NeoECOAE.id(path));
    }
}
