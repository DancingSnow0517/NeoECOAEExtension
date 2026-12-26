package cn.dancingsnow.neoecoae.data.recipe;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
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

/**
 * Generates Phase 3 ECO Storage System component, housing, matrix assembly/disassembly,
 * and multiblock structure block recipes.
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
            .require(CoreItems.ALUMINUM_ALLOY_INGOT, 4)
            .require(CoreItems.ENERGIZED_CRYSTAL, 4)
            .itemOutput(StorageContent.ECO_CELL_COMPONENT_16M)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_cell_component_16m"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_16M, 3)
            .require(CoreItems.CRYSTAL_INGOT, 4)
            .require(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 4)
            .itemOutput(StorageContent.ECO_CELL_COMPONENT_64M)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_cell_component_64m"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_64M, 3)
            .require(CoreItems.BLACK_TUNGSTEN_ALLOY_INGOT, 4)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 4)
            .itemOutput(StorageContent.ECO_CELL_COMPONENT_256M)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_cell_component_256m"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 64)
            .require(StorageContent.STORAGE_SYSTEM_L9, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 16)
            .require(CoreItems.CRYSTAL_MATRIX, 16)
            .itemOutput(StorageContent.ECO_INFINITE_CELL_COMPONENT)
            .energy(16_000_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_infinite_cell_component"));

        IntegratedWorkingStationRecipe.builder()
            .require(CoreItems.ALUMINUM_ALLOY_INGOT, 4)
            .require(AEItems.ITEM_CELL_HOUSING, 2)
            .require(AEBlocks.QUARTZ_GLASS, 4)
            .itemOutput(StorageContent.ECO_ITEM_CELL_HOUSING)
            .energy(32_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_item_cell_housing"));

        IntegratedWorkingStationRecipe.builder()
            .require(CoreItems.ALUMINUM_ALLOY_INGOT, 4)
            .require(AEItems.FLUID_CELL_HOUSING, 2)
            .require(AEBlocks.QUARTZ_GLASS, 4)
            .itemOutput(StorageContent.ECO_FLUID_CELL_HOUSING)
            .energy(32_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_fluid_cell_housing"));
    }

    private static void generateCells(RegistrumRecipeProvider prov) {
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_ITEM_CELL_16M.get(), StorageContent.ECO_ITEM_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_16M, "eco_item_storage_cell_16m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_ITEM_CELL_64M.get(), StorageContent.ECO_ITEM_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_64M, "eco_item_storage_cell_64m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_ITEM_CELL_256M.get(), StorageContent.ECO_ITEM_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_256M, "eco_item_storage_cell_256m");

        cellAssemblyAndDisassembly(prov, StorageContent.ECO_FLUID_CELL_16M.get(), StorageContent.ECO_FLUID_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_16M, "eco_fluid_storage_cell_16m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_FLUID_CELL_64M.get(), StorageContent.ECO_FLUID_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_64M, "eco_fluid_storage_cell_64m");
        cellAssemblyAndDisassembly(prov, StorageContent.ECO_FLUID_CELL_256M.get(), StorageContent.ECO_FLUID_CELL_HOUSING, StorageContent.ECO_CELL_COMPONENT_256M, "eco_fluid_storage_cell_256m");

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_ITEM_CELL_HOUSING, 1)
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 1)
            .require(Items.WATER_BUCKET, 2)
            .require(Items.LAVA_BUCKET, 2)
            .require(Items.COBBLESTONE, 64)
            .itemOutput(StorageContent.ECO_INFINITE_ITEM_CELL)
            .energy(1_024_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_infinite_item_cell"));
    }

    private static void generateMultiblockBlocks(RegistrumRecipeProvider prov) {
        IntegratedWorkingStationRecipe.builder()
            .require(CoreBlocks.ALUMINUM_ALLOY_CASING, 4)
            .require(AEBlocks.QUARTZ_GLASS, 4)
            .itemOutput(StorageContent.STORAGE_CASING, 4)
            .energy(32_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_casing"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_CASING, 1)
            .require(CoreItems.PHASE_CHANGE_AIR_COOLER, 2)
            .itemOutput(StorageContent.STORAGE_VENT)
            .energy(32_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_vent"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_CASING, 1)
            .require(AEBlocks.INTERFACE, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 2)
            .itemOutput(StorageContent.STORAGE_INTERFACE)
            .energy(64_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_interface"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_CASING, 1)
            .require(AEBlocks.DRIVE, 2)
            .require(CoreItems.ENERGIZED_CRYSTAL, 4)
            .itemOutput(StorageContent.ECO_DRIVE)
            .energy(64_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_drive"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_CASING, 2)
            .require(AEBlocks.DENSE_ENERGY_CELL, 2)
            .require(CoreItems.ALUMINUM_ALLOY_INGOT, 4)
            .itemOutput(StorageContent.ENERGY_CELL_L4)
            .energy(64_000)
            .save(prov, NeoECOAE.id("integrated_working_station/energy_cell_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ENERGY_CELL_L4, 2)
            .require(CoreItems.CRYSTAL_INGOT, 4)
            .require(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 4)
            .itemOutput(StorageContent.ENERGY_CELL_L6)
            .energy(256_000)
            .save(prov, NeoECOAE.id("integrated_working_station/energy_cell_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ENERGY_CELL_L6, 2)
            .require(CoreItems.BLACK_TUNGSTEN_ALLOY_INGOT, 4)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 4)
            .itemOutput(StorageContent.ENERGY_CELL_L9)
            .energy(1_024_000)
            .save(prov, NeoECOAE.id("integrated_working_station/energy_cell_l9"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_CASING, 4)
            .require(StorageContent.ECO_DRIVE, 2)
            .require(CoreItems.ENERGIZED_CRYSTAL, 8)
            .require(CoreItems.ALUMINUM_ALLOY_INGOT, 8)
            .itemOutput(StorageContent.STORAGE_SYSTEM_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_system_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_SYSTEM_L4, 1)
            .require(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING, 4)
            .require(CoreItems.CRYSTAL_INGOT, 8)
            .require(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 8)
            .itemOutput(StorageContent.STORAGE_SYSTEM_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/storage_system_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.STORAGE_SYSTEM_L6, 1)
            .require(CoreBlocks.BLACK_TUNGSTEN_ALLOY_CASING, 4)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 8)
            .itemOutput(StorageContent.STORAGE_SYSTEM_L9)
            .energy(2_048_000)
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
