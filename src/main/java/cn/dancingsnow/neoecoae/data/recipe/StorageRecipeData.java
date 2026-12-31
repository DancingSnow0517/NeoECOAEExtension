package cn.dancingsnow.neoecoae.data.recipe;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.NETags;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;

/**
 * Generates ECO Storage System component, housing, matrix assembly/disassembly,
 * and multiblock structure block recipes synchronized with 1.21.1.
 */
final class StorageRecipeData {
    private StorageRecipeData() {
    }

    static void generate(RegistrumRecipeProvider prov) {
        generateComponentsAndHousings(prov);
        generateCells(prov);
        generateMultiblockBlocks(prov);
    }

    private static void generateComponentsAndHousings(RegistrumRecipeProvider prov) {
        IntegratedWorkingStationRecipe.builder()
            .require(AEItems.CELL_COMPONENT_256K, 12)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 32)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 4)
            .require(CoreItems.CRYSTAL_INGOT, 1)
            .itemOutput(StorageContent.ECO_CELL_COMPONENT_16M)
            .energy(16_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_cell_component_16m"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_16M, 3)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 48)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .require(CoreItems.CRYSTAL_INGOT, 1)
            .itemOutput(StorageContent.ECO_CELL_COMPONENT_64M)
            .energy(48_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_cell_component_64m"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_64M, 3)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 64)
            .require(CoreItems.CRYSTAL_INGOT, 1)
            .itemOutput(StorageContent.ECO_CELL_COMPONENT_256M)
            .energy(144_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_cell_component_256m"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 64)
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 64)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 64)
            .require(AEItems.SINGULARITY, 64)
            .require(CoreItems.CRYSTAL_MATRIX, 16)
            .require(StorageContent.STORAGE_SYSTEM_L9, 2)
            .require(AEBlocks.DRIVE, 16)
            .requireFluid(CoreFluids.CRYOTHEUM_SOLUTION.get(), 64_000)
            .itemOutput(StorageContent.ECO_INFINITE_CELL_COMPONENT)
            .energy(1_000_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_infinite_cell_component"));

        prov.shaped(RecipeCategory.MISC, StorageContent.ECO_ITEM_CELL_HOUSING)
            .pattern("ABA")
            .pattern("B B")
            .pattern("CCC")
            .define('A', CoreItems.CRYSTAL_MATRIX)
            .define('B', Tags.Items.DUSTS_REDSTONE)
            .define('C', NETags.Items.ALUMINUM_INGOT)
            .unlockedBy("has_crystal_matrix", prov.has(CoreItems.CRYSTAL_MATRIX))
            .save(prov, recipeKey("crafting/eco_item_cell_housing"));

        prov.shaped(RecipeCategory.MISC, StorageContent.ECO_FLUID_CELL_HOUSING)
            .pattern("ABA")
            .pattern("B B")
            .pattern("CCC")
            .define('A', CoreItems.CRYSTAL_MATRIX)
            .define('B', Tags.Items.DUSTS_REDSTONE)
            .define('C', NETags.Items.ALUMINUM_ALLOY_INGOT)
            .unlockedBy("has_crystal_matrix", prov.has(CoreItems.CRYSTAL_MATRIX))
            .save(prov, recipeKey("crafting/eco_fluid_cell_housing"));
    }

    private static void generateCells(RegistrumRecipeProvider prov) {
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_ITEM_CELL_16M.get(), StorageContent.ECO_ITEM_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_16M, "eco_item_storage_cell_16m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_ITEM_CELL_64M.get(), StorageContent.ECO_ITEM_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_64M, "eco_item_storage_cell_64m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_ITEM_CELL_256M.get(), StorageContent.ECO_ITEM_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_256M, "eco_item_storage_cell_256m");

        cellAssemblyAndDisassembly(prov, StorageContent.ECO_FLUID_CELL_16M.get(), StorageContent.ECO_FLUID_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_16M, "eco_fluid_storage_cell_16m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_FLUID_CELL_64M.get(), StorageContent.ECO_FLUID_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_64M, "eco_fluid_storage_cell_64m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_FLUID_CELL_256M.get(), StorageContent.ECO_FLUID_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_256M, "eco_fluid_storage_cell_256m");

        IntegratedWorkingStationRecipe.builder()
            .require(Items.WATER_BUCKET, 1)
            .require(Items.LAVA_BUCKET, 1)
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 1)
            .require(CoreItems.CRYSTAL_MATRIX, 1)
            .itemOutput(StorageContent.ECO_INFINITE_ITEM_CELL)
            .energy(144_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_infinite_item_cell"));
    }

    private static void generateMultiblockBlocks(RegistrumRecipeProvider prov) {
        prov.shaped(RecipeCategory.MISC, StorageContent.STORAGE_CASING)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("ABA")
            .define('A', CoreBlocks.ALUMINUM_ALLOY_CASING)
            .define('B', AEBlocks.SKY_STONE_BLOCK)
            .define('C', AEItems.LOGIC_PROCESSOR)
            .define('D', NETags.Items.ENERGIZED_FLUIX_CRYSTAL_BLOCK)
            .unlockedBy("has_aluminum_alloy_casing", prov.has(CoreBlocks.ALUMINUM_ALLOY_CASING))
            .save(prov, recipeKey("crafting/storage_casing"));

        prov.shaped(RecipeCategory.MISC, StorageContent.STORAGE_INTERFACE)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("ABA")
            .define('A', StorageContent.STORAGE_CASING)
            .define('B', AEItems.LOGIC_PROCESSOR)
            .define('C', AEItems.SINGULARITY)
            .define('D', AEBlocks.INTERFACE)
            .unlockedBy("has_storage_casing", prov.has(StorageContent.STORAGE_CASING))
            .save(prov, recipeKey("crafting/storage_interface"));

        prov.shaped(RecipeCategory.MISC, StorageContent.STORAGE_VENT)
            .pattern("ABA")
            .pattern("BCB")
            .pattern("ABA")
            .define('A', StorageContent.STORAGE_CASING)
            .define('B', CoreBlocks.ENERGIZED_SUPERCONDUCTIVE_BLOCK)
            .define('C', CoreItems.PHASE_CHANGE_AIR_COOLER)
            .unlockedBy("has_storage_casing", prov.has(StorageContent.STORAGE_CASING))
            .save(prov, recipeKey("crafting/storage_vent"));

        prov.shaped(RecipeCategory.MISC, StorageContent.ECO_DRIVE)
            .pattern("ADA")
            .pattern("BCB")
            .pattern("ADA")
            .define('A', StorageContent.STORAGE_CASING)
            .define('B', NETags.Items.AE2_SMART_DENSE_CABLE)
            .define('C', AEBlocks.DRIVE)
            .define('D', AEItems.LOGIC_PROCESSOR)
            .unlockedBy("has_storage_casing", prov.has(StorageContent.STORAGE_CASING))
            .save(prov, recipeKey("crafting/eco_drive"));

        prov.shaped(RecipeCategory.MISC, StorageContent.ENERGY_CELL_L4)
            .pattern("AAA")
            .pattern("ABA")
            .pattern("AAA")
            .define('A', AEBlocks.DENSE_ENERGY_CELL)
            .define('B', StorageContent.STORAGE_CASING)
            .unlockedBy("has_storage_casing", prov.has(StorageContent.STORAGE_CASING))
            .save(prov, recipeKey("crafting/energy_cell_l4"));

        prov.shaped(RecipeCategory.MISC, StorageContent.ENERGY_CELL_L6)
            .pattern("AAA")
            .pattern("ABA")
            .pattern("AAA")
            .define('A', StorageContent.ENERGY_CELL_L4)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_energy_cell_l4", prov.has(StorageContent.ENERGY_CELL_L4))
            .save(prov, recipeKey("crafting/energy_cell_l6"));

        prov.shaped(RecipeCategory.MISC, StorageContent.ENERGY_CELL_L9)
            .pattern("AAA")
            .pattern("ABA")
            .pattern("AAA")
            .define('A', StorageContent.ENERGY_CELL_L6)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_energy_cell_l6", prov.has(StorageContent.ENERGY_CELL_L6))
            .save(prov, recipeKey("crafting/energy_cell_l9"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_CASING, 4)
            .require(AEBlocks.DRIVE, 4)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 16)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .itemOutput(StorageContent.STORAGE_SYSTEM_L4)
            .energy(16_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_system_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_SYSTEM_L4, 1)
            .require(AEBlocks.DRIVE, 8)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 32)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .itemOutput(StorageContent.STORAGE_SYSTEM_L6)
            .energy(160_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_system_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_SYSTEM_L6, 1)
            .require(AEBlocks.DRIVE, 16)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 64)
            .itemOutput(StorageContent.STORAGE_SYSTEM_L9)
            .energy(640_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_system_l9"));
    }

    private static void cellAssemblyAndDisassembly(
        RegistrumRecipeProvider prov,
        Item cell,
        ItemLike housing,
        ItemLike component,
        String id
    ) {
        prov.shapeless(RecipeCategory.MISC, cell)
            .requires(housing)
            .requires(component)
            .unlockedBy("has_component", prov.has(component))
            .save(prov, recipeKey("cells/" + id));

        StorageCellDisassemblyRecipe disassembly = new StorageCellDisassemblyRecipe(
            cell,
            List.of(new ItemStackTemplate(housing.asItem()), new ItemStackTemplate(component.asItem()))
        );
        prov.accept(recipeKey("cells/disassembly/" + id), disassembly, null);
    }

    private static ResourceKey<Recipe<?>> recipeKey(String path) {
        return ResourceKey.create(Registries.RECIPE, NeoECOAE.id(path));
    }
}
