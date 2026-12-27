package cn.dancingsnow.neoecoae.data.recipe;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;

/**
 * Generates Phase 4 ECO Crafting Subsystem block recipes.
 */
final class CraftingRecipeData {
    private CraftingRecipeData() {
    }

    static void generate(RegistrumRecipeProvider prov) {
        IntegratedWorkingStationRecipe.builder()
            .require(CoreBlocks.ALUMINUM_ALLOY_CASING, 4)
            .require(AEBlocks.SKY_STONE_BLOCK, 2)
            .require(AEItems.ENGINEERING_PROCESSOR, 2)
            .itemOutput(CraftingContent.CRAFTING_CASING, 4)
            .energy(32_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_casing"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 1)
            .require(CoreItems.PHASE_CHANGE_AIR_COOLER, 2)
            .itemOutput(CraftingContent.CRAFTING_VENT)
            .energy(32_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_vent"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 2)
            .require(AEBlocks.INTERFACE, 2)
            .require(AEItems.SINGULARITY, 2)
            .require(AEItems.ENGINEERING_PROCESSOR, 2)
            .itemOutput(CraftingContent.CRAFTING_INTERFACE)
            .energy(64_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_interface"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 2)
            .require(AEParts.IMPORT_BUS, 2)
            .require(AEBlocks.INTERFACE, 1)
            .itemOutput(CraftingContent.INPUT_HATCH)
            .energy(48_000)
            .save(prov, NeoECOAE.id("integrated_working_station/input_hatch"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 2)
            .require(AEParts.EXPORT_BUS, 2)
            .require(AEBlocks.INTERFACE, 1)
            .itemOutput(CraftingContent.OUTPUT_HATCH)
            .energy(48_000)
            .save(prov, NeoECOAE.id("integrated_working_station/output_hatch"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 2)
            .require(AEBlocks.MOLECULAR_ASSEMBLER, 4)
            .require(AEBlocks.CRAFTING_STORAGE_256K, 2)
            .require(CraftingContent.CRAFTING_VENT, 1)
            .itemOutput(CraftingContent.CRAFTING_WORKER)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_worker"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_WORKER, 1)
            .require(AEBlocks.CRAFTING_MONITOR, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 2)
            .itemOutput(CraftingContent.FX_MONITOR_CORE)
            .energy(256_000)
            .save(prov, NeoECOAE.id("integrated_working_station/fx_monitor_core"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 2)
            .require(AEBlocks.PATTERN_PROVIDER, 4)
            .require(AEItems.ENGINEERING_PROCESSOR, 2)
            .itemOutput(CraftingContent.CRAFTING_PATTERN_BUS)
            .energy(96_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_pattern_bus"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 2)
            .require(AEBlocks.CRAFTING_ACCELERATOR, 4)
            .require(CoreItems.ALUMINUM_ALLOY_INGOT, 4)
            .itemOutput(CraftingContent.CRAFTING_PARALLEL_CORE_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_parallel_core_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_PARALLEL_CORE_L4, 2)
            .require(CoreItems.CRYSTAL_INGOT, 4)
            .require(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 4)
            .itemOutput(CraftingContent.CRAFTING_PARALLEL_CORE_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_parallel_core_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_PARALLEL_CORE_L6, 2)
            .require(CoreItems.BLACK_TUNGSTEN_ALLOY_INGOT, 4)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 4)
            .itemOutput(CraftingContent.CRAFTING_PARALLEL_CORE_L9)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_parallel_core_l9"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 4)
            .require(CraftingContent.CRAFTING_WORKER, 2)
            .require(CoreItems.ENERGIZED_CRYSTAL, 8)
            .require(CoreItems.ALUMINUM_ALLOY_INGOT, 8)
            .itemOutput(CraftingContent.CRAFTING_SYSTEM_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_system_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_SYSTEM_L4, 1)
            .require(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING, 4)
            .require(CoreItems.CRYSTAL_INGOT, 8)
            .require(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 8)
            .itemOutput(CraftingContent.CRAFTING_SYSTEM_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_system_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_SYSTEM_L6, 1)
            .require(CoreBlocks.BLACK_TUNGSTEN_ALLOY_CASING, 4)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 8)
            .itemOutput(CraftingContent.CRAFTING_SYSTEM_L9)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_system_l9"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_CASING, 8)
            .require(AEBlocks.CRAFTING_STORAGE_256K, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 4)
            .itemOutput(CraftingContent.CRAFTING_NETWORK_SWITCH)
            .energy(1_024_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_network_switch"));

        IntegratedWorkingStationRecipe.builder()
            .require(CraftingContent.CRAFTING_NETWORK_SWITCH, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 8)
            .require(CoreItems.CRYSTAL_MATRIX, 8)
            .itemOutput(CraftingContent.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH)
            .energy(4_096_000)
            .save(prov, NeoECOAE.id("integrated_working_station/crafting_high_energy_network_switch"));
    }
}
