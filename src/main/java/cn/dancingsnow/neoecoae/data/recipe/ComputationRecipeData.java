package cn.dancingsnow.neoecoae.data.recipe;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.NETags;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;

/**
 * DataGen recipes for all ECO Computation Subsystem blocks and Flash Crystal Matrix items
 * synchronized with 1.21.1.
 */
public final class ComputationRecipeData {
    private ComputationRecipeData() {
    }

    public static void build(RegistrumRecipeProvider prov) {
        // Structural & Base Blocks
        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_CASING)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("ABA")
            .define('A', CoreBlocks.ALUMINUM_ALLOY_CASING)
            .define('B', AEBlocks.SKY_STONE_BLOCK)
            .define('C', AEItems.CALCULATION_PROCESSOR)
            .define('D', NETags.Items.ENERGIZED_FLUIX_CRYSTAL_BLOCK)
            .unlockedBy("has_aluminum_alloy_casing", prov.has(CoreBlocks.ALUMINUM_ALLOY_CASING))
            .save(prov, recipeKey("crafting/computation_casing"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_DRIVE)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("AEA")
            .define('A', ComputationContent.COMPUTATION_CASING)
            .define('B', AEBlocks.CRAFTING_MONITOR)
            .define('C', AEBlocks.CRAFTING_UNIT)
            .define('D', AEBlocks.PATTERN_PROVIDER)
            .define('E', AEItems.CALCULATION_PROCESSOR)
            .unlockedBy("has_computation_casing", prov.has(ComputationContent.COMPUTATION_CASING))
            .save(prov, recipeKey("crafting/computation_drive"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_INTERFACE)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("ABA")
            .define('A', ComputationContent.COMPUTATION_CASING)
            .define('B', AEItems.CALCULATION_PROCESSOR)
            .define('C', AEItems.SINGULARITY)
            .define('D', AEBlocks.INTERFACE)
            .unlockedBy("has_computation_casing", prov.has(ComputationContent.COMPUTATION_CASING))
            .save(prov, recipeKey("crafting/computation_interface"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_TRANSMITTER)
            .pattern("ABA")
            .pattern("CDC")
            .pattern("AEA")
            .define('A', ComputationContent.COMPUTATION_CASING)
            .define('B', CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT)
            .define('C', NETags.Items.AE2_COVERED_DENSE_CABLE)
            .define('D', AEBlocks.INTERFACE)
            .define('E', AEItems.CALCULATION_PROCESSOR)
            .unlockedBy("has_computation_casing", prov.has(ComputationContent.COMPUTATION_CASING))
            .save(prov, recipeKey("crafting/computation_transmitter"));

        // Threading Cores (CT4 / CT6 / CT9)
        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_THREADING_CORE_L4)
            .pattern("ABA")
            .pattern("ACA")
            .pattern("ABA")
            .define('A', AEBlocks.CRAFTING_STORAGE_256K)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .define('C', ComputationContent.COMPUTATION_CASING)
            .unlockedBy("has_computation_casing", prov.has(ComputationContent.COMPUTATION_CASING))
            .save(prov, recipeKey("crafting/computation_threading_core_l4"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_THREADING_CORE_L6)
            .pattern("ABA")
            .pattern("ABA")
            .pattern("ABA")
            .define('A', ComputationContent.COMPUTATION_THREADING_CORE_L4)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_computation_threading_core_l4", prov.has(ComputationContent.COMPUTATION_THREADING_CORE_L4))
            .save(prov, recipeKey("crafting/computation_threading_core_l6"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_THREADING_CORE_L9)
            .pattern("ABA")
            .pattern("ABA")
            .pattern("ABA")
            .define('A', ComputationContent.COMPUTATION_THREADING_CORE_L6)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_computation_threading_core_l6", prov.has(ComputationContent.COMPUTATION_THREADING_CORE_L6))
            .save(prov, recipeKey("crafting/computation_threading_core_l9"));

        // Parallel Cores (CP4 / CP6 / CP9)
        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_PARALLEL_CORE_L4)
            .pattern("ABA")
            .pattern("ACA")
            .pattern("ABA")
            .define('A', AEBlocks.CRAFTING_ACCELERATOR)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .define('C', ComputationContent.COMPUTATION_CASING)
            .unlockedBy("has_computation_casing", prov.has(ComputationContent.COMPUTATION_CASING))
            .save(prov, recipeKey("crafting/computation_parallel_core_l4"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_PARALLEL_CORE_L6)
            .pattern("ABA")
            .pattern("ABA")
            .pattern("ABA")
            .define('A', ComputationContent.COMPUTATION_PARALLEL_CORE_L4)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_computation_parallel_core_l4", prov.has(ComputationContent.COMPUTATION_PARALLEL_CORE_L4))
            .save(prov, recipeKey("crafting/computation_parallel_core_l6"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_PARALLEL_CORE_L9)
            .pattern("ABA")
            .pattern("ABA")
            .pattern("ABA")
            .define('A', ComputationContent.COMPUTATION_PARALLEL_CORE_L6)
            .define('B', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_computation_parallel_core_l6", prov.has(ComputationContent.COMPUTATION_PARALLEL_CORE_L6))
            .save(prov, recipeKey("crafting/computation_parallel_core_l9"));

        // Cooling Controllers (CC4 / CC6 / CC9)
        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4)
            .pattern("ABA")
            .pattern("BCB")
            .pattern("ABA")
            .define('A', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .define('B', ComputationContent.COMPUTATION_CASING)
            .define('C', CoreItems.PHASE_CHANGE_AIR_COOLER)
            .unlockedBy("has_computation_casing", prov.has(ComputationContent.COMPUTATION_CASING))
            .save(prov, recipeKey("crafting/computation_cooling_controller_l4"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_COOLING_CONTROLLER_L6)
            .pattern("ABA")
            .pattern("DCD")
            .pattern("ABA")
            .define('A', CoreItems.CRYOTHEUM_CRYSTAL)
            .define('B', CoreItems.CRYSTAL_INGOT)
            .define('C', ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4)
            .define('D', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_computation_cooling_controller_l4", prov.has(ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4))
            .save(prov, recipeKey("crafting/computation_cooling_controller_l6"));

        prov.shaped(RecipeCategory.MISC, ComputationContent.COMPUTATION_COOLING_CONTROLLER_L9)
            .pattern("ABA")
            .pattern("DCD")
            .pattern("ABA")
            .define('A', CoreItems.CRYOTHEUM_CRYSTAL)
            .define('B', CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT)
            .define('C', ComputationContent.COMPUTATION_COOLING_CONTROLLER_L6)
            .define('D', CoreItems.SUPERCONDUCTING_PROCESSOR)
            .unlockedBy("has_computation_cooling_controller_l6", prov.has(ComputationContent.COMPUTATION_COOLING_CONTROLLER_L6))
            .save(prov, recipeKey("crafting/computation_cooling_controller_l9"));

        // Flash Crystal Matrix items (CE4 / CE6 / CE9)
        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_16M, 4)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 4)
            .require(CoreItems.CRYSTAL_MATRIX, 1)
            .itemOutput(ComputationContent.ECO_COMPUTATION_CELL_L4)
            .energy(64_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_computation_cell_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_64M, 4)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .require(CoreItems.CRYSTAL_MATRIX, 1)
            .itemOutput(ComputationContent.ECO_COMPUTATION_CELL_L6)
            .energy(256_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_computation_cell_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 4)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 64)
            .require(CoreItems.CRYSTAL_MATRIX, 1)
            .itemOutput(ComputationContent.ECO_COMPUTATION_CELL_L9)
            .energy(1_024_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_computation_cell_l9"));

        // Computation Subsystem Hosts (C4 / C6 / C9)
        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 4)
            .require(ComputationContent.COMPUTATION_PARALLEL_CORE_L4, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 16)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .itemOutput(ComputationContent.COMPUTATION_SYSTEM_L4)
            .energy(16_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_system_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_SYSTEM_L4, 1)
            .require(ComputationContent.COMPUTATION_PARALLEL_CORE_L6, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 32)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .itemOutput(ComputationContent.COMPUTATION_SYSTEM_L6)
            .energy(160_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_system_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_SYSTEM_L6, 1)
            .require(ComputationContent.COMPUTATION_PARALLEL_CORE_L9, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 64)
            .itemOutput(ComputationContent.COMPUTATION_SYSTEM_L9)
            .energy(640_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_system_l9"));

        // L9 Network Switches
        IntegratedWorkingStationRecipe.builder()
            .require(AEItems.SINGULARITY, 2)
            .require(AEItems.CALCULATION_PROCESSOR, 16)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 16)
            .require(ComputationContent.COMPUTATION_CASING, 8)
            .require(AEBlocks.CELL_WORKBENCH, 4)
            .require(AEItems.CELL_COMPONENT_256K, 4)
            .itemOutput(ComputationContent.COMPUTATION_NETWORK_SWITCH)
            .energy(2_000_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_network_switch"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_NETWORK_SWITCH, 2)
            .require(AEItems.SINGULARITY, 8)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
            .require(CoreBlocks.BLACK_TUNGSTEN_ALLOY_BLOCK, 16)
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 2)
            .require(AEItems.CELL_COMPONENT_256K, 64)
            .itemOutput(ComputationContent.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH)
            .energy(8_000_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_high_energy_network_switch"));
    }

    private static ResourceKey<Recipe<?>> recipeKey(String path) {
        return ResourceKey.create(Registries.RECIPE, NeoECOAE.id(path));
    }
}
