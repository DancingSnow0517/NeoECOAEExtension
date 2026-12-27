package cn.dancingsnow.neoecoae.data.recipe;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;

/**
 * DataGen recipes for all ECO Computation Subsystem blocks and Flash Crystal Matrix items.
 */
public final class ComputationRecipeData {
    private ComputationRecipeData() {
    }

    public static void build(RegistrumRecipeProvider prov) {
        // Structural & Base Blocks
        IntegratedWorkingStationRecipe.builder()
            .require(CoreBlocks.ALUMINUM_ALLOY_CASING, 4)
            .require(AEBlocks.SKY_STONE_BLOCK, 2)
            .require(AEItems.CALCULATION_PROCESSOR, 2)
            .require(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 4)
            .itemOutput(ComputationContent.COMPUTATION_CASING, 4)
            .energy(32_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_casing"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 2)
            .require(AEBlocks.INTERFACE, 2)
            .require(AEItems.SINGULARITY, 2)
            .require(AEItems.CALCULATION_PROCESSOR, 2)
            .itemOutput(ComputationContent.COMPUTATION_INTERFACE)
            .energy(64_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_interface"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 2)
            .require(CoreItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 2)
            .require(AEBlocks.INTERFACE, 1)
            .require(AEItems.CALCULATION_PROCESSOR, 4)
            .itemOutput(ComputationContent.COMPUTATION_TRANSMITTER)
            .energy(64_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_transmitter"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 2)
            .require(AEBlocks.CRAFTING_MONITOR, 1)
            .require(AEBlocks.CRAFTING_UNIT, 2)
            .require(AEItems.CALCULATION_PROCESSOR, 4)
            .itemOutput(ComputationContent.COMPUTATION_DRIVE)
            .energy(96_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_drive"));

        // Flash Crystal Matrix items (CE4 / CE6 / CE9)
        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_16M, 1)
            .require(AEItems.CALCULATION_PROCESSOR, 4)
            .require(CoreItems.ENERGIZED_FLUIX_CRYSTAL, 4)
            .itemOutput(ComputationContent.ECO_COMPUTATION_CELL_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_computation_cell_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_64M, 1)
            .require(ComputationContent.ECO_COMPUTATION_CELL_L4, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 4)
            .itemOutput(ComputationContent.ECO_COMPUTATION_CELL_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_computation_cell_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 1)
            .require(ComputationContent.ECO_COMPUTATION_CELL_L6, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .itemOutput(ComputationContent.ECO_COMPUTATION_CELL_L9)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/eco_computation_cell_l9"));

        // Threading Cores (CT4 / CT6 / CT9)
        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 2)
            .require(AEBlocks.CRAFTING_UNIT, 4)
            .require(AEItems.CALCULATION_PROCESSOR, 8)
            .itemOutput(ComputationContent.COMPUTATION_THREADING_CORE_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_threading_core_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_THREADING_CORE_L4, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(AEItems.SINGULARITY, 2)
            .itemOutput(ComputationContent.COMPUTATION_THREADING_CORE_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_threading_core_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_THREADING_CORE_L6, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .require(AEItems.SINGULARITY, 4)
            .itemOutput(ComputationContent.COMPUTATION_THREADING_CORE_L9)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_threading_core_l9"));

        // Parallel Cores (CP4 / CP6 / CP9)
        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 2)
            .require(AEBlocks.CRAFTING_ACCELERATOR, 4)
            .require(AEItems.CALCULATION_PROCESSOR, 8)
            .itemOutput(ComputationContent.COMPUTATION_PARALLEL_CORE_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_parallel_core_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_PARALLEL_CORE_L4, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(AEBlocks.CRAFTING_ACCELERATOR, 8)
            .itemOutput(ComputationContent.COMPUTATION_PARALLEL_CORE_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_parallel_core_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_PARALLEL_CORE_L6, 2)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .require(AEItems.SINGULARITY, 4)
            .itemOutput(ComputationContent.COMPUTATION_PARALLEL_CORE_L9)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_parallel_core_l9"));

        // Cooling Controllers (CC4 / CC6 / CC9)
        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 4)
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 8)
            .require(AEItems.CALCULATION_PROCESSOR, 4)
            .itemOutput(ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_cooling_controller_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4, 1)
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 16)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 4)
            .itemOutput(ComputationContent.COMPUTATION_COOLING_CONTROLLER_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_cooling_controller_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_COOLING_CONTROLLER_L6, 1)
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 32)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 16)
            .itemOutput(ComputationContent.COMPUTATION_COOLING_CONTROLLER_L9)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_cooling_controller_l9"));

        // Computation Subsystem Hosts (C4 / C6 / C9)
        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_CASING, 4)
            .require(AEBlocks.CONTROLLER, 2)
            .require(AEBlocks.CRAFTING_UNIT, 4)
            .require(StorageContent.ECO_CELL_COMPONENT_16M, 1)
            .itemOutput(ComputationContent.COMPUTATION_SYSTEM_L4)
            .energy(128_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_system_l4"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_SYSTEM_L4, 1)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 8)
            .require(StorageContent.ECO_CELL_COMPONENT_64M, 1)
            .require(AEItems.SINGULARITY, 2)
            .itemOutput(ComputationContent.COMPUTATION_SYSTEM_L6)
            .energy(512_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_system_l6"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_SYSTEM_L6, 1)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .require(StorageContent.ECO_CELL_COMPONENT_256M, 1)
            .require(AEItems.SINGULARITY, 8)
            .itemOutput(ComputationContent.COMPUTATION_SYSTEM_L9)
            .energy(2_048_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_system_l9"));

        // L9 Network Switches
        IntegratedWorkingStationRecipe.builder()
            .require(AEItems.SINGULARITY, 2)
            .require(ComputationContent.COMPUTATION_CASING, 8)
            .require(AEBlocks.CELL_WORKBENCH, 4)
            .require(AEItems.CELL_COMPONENT_256K, 4)
            .itemOutput(ComputationContent.COMPUTATION_NETWORK_SWITCH)
            .energy(1_024_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_network_switch"));

        IntegratedWorkingStationRecipe.builder()
            .require(ComputationContent.COMPUTATION_NETWORK_SWITCH, 2)
            .require(AEItems.SINGULARITY, 8)
            .require(CoreItems.SUPERCONDUCTING_PROCESSOR, 32)
            .itemOutput(ComputationContent.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH)
            .energy(4_096_000)
            .save(prov, NeoECOAE.id("integrated_working_station/computation_high_energy_network_switch"));
    }
}
