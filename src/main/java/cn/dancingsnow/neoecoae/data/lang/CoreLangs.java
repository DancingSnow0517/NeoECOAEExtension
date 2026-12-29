package cn.dancingsnow.neoecoae.data.lang;

import dev.anvilcraft.lib.v2.registrum.providers.RegistrumLangProvider;

/**
 * Core item tooltips, recipe categories, multiblock preview labels, guidebook labels, and Jade
 * plugin translations.
 */
final class CoreLangs {
    private CoreLangs() {
    }

    static void accept(RegistrumLangProvider provider) {
        // Smithing templates & shared item tooltips
        provider.add("item.neoecoae.smithing_template.aluminum_alloy.applies_to", "Aluminum Equipment");
        provider.add("item.neoecoae.smithing_template.aluminum_alloy.ingredients", "Aluminum Alloy Ingot");
        provider.add("item.neoecoae.smithing_template.aluminum_alloy.base_slot_description", "Add Aluminum weapon, or tool");
        provider.add("item.neoecoae.smithing_template.aluminum_alloy.additions_slot_description", "Add Aluminum Alloy Ingot");
        provider.add("item.neoecoae.smithing_template.black_tungsten_alloy.applies_to", "Tungsten Equipment");
        provider.add("item.neoecoae.smithing_template.black_tungsten_alloy.ingredients", "Black Tungsten Alloy Ingot");
        provider.add("item.neoecoae.smithing_template.black_tungsten_alloy.base_slot_description", "Add Tungsten weapon, or tool");
        provider.add("item.neoecoae.smithing_template.black_tungsten_alloy.additions_slot_description", "Add Black Tungsten Alloy Ingot");

        provider.add("tooltip.neoecoae.cell.priority", "Priority: %s");
        provider.add("tooltip.neoecoae.infinite_component.header", "L9 Infinite Storage Activation Core");
        provider.add("tooltip.neoecoae.infinite_component.components", "Insert 64 into an L9 Storage Subsystem Host");
        provider.add("tooltip.neoecoae.infinite_component.matrices", "Requires at least 12 empty standard L9 Storage Matrices");
        provider.add("tooltip.neoecoae.upload_pattern", "Upload Pattern into available ECO Crafting System");
        provider.add("tooltip.neoecoae.computation_cell", "Provides %s bytes of computation memory");
        provider.add("tooltip.neoecoae.computation_cell.install", "Install in an ECO - CD Crystal Matrix Drive");

        // XEI categories & GuideME labels
        provider.add("category.neoecoae.integrated_working_station", "Integrated Working Station");
        provider.add("category.neoecoae.large_integrated_working_station", "Large Integrated Working Station");
        provider.add("category.neoecoae.cooling", "Cooling");
        provider.add("category.neoecoae.cooling.coolant", "Coolant: %s");
        provider.add("category.neoecoae.cooling.max_overclock", "Max Overclock: %s");
        provider.add("category.neoecoae.multiblock", "ECO Multiblock Preview");
        provider.add("gui.neoecoae.guide.recipe_energy", "Energy: %s");
        provider.add("gui.neoecoae.guide.recipe_time", "Time: %s ticks (%s s)");

        // Multiblock preview
        provider.add("gui.neoecoae.multiblock.preview.length", "Length: %s blocks");
        provider.add("gui.neoecoae.multiblock.preview.length.tooltip", "Supported length: %s - %s blocks");
        provider.add("gui.neoecoae.multiblock.preview.layer.all", "Layer: All");
        provider.add("gui.neoecoae.multiblock.preview.layer", "Layer: %s / %s");
        provider.add("gui.neoecoae.multiblock.preview.layer.tooltip", "Slice the structure layer by layer");
        provider.add("gui.neoecoae.multiblock.preview.cycle_hint", "Left-click: Next | Right-click: Previous");
        provider.add("gui.neoecoae.multiblock.preview.formed.tooltip", "Toggle Formed Preview");
        provider.add("gui.neoecoae.multiblock.preview.smart_cooling.on", "Smart Cooling Controller: Included");
        provider.add("gui.neoecoae.multiblock.preview.smart_cooling.off", "Smart Cooling Controller: Standard Casing");
        provider.add("gui.neoecoae.multiblock.preview.smart_cooling.tooltip", "Click to toggle the optional Smart Cooling Controller");
        provider.add("gui.neoecoae.multiblock.preview.info.formed_on", "Showing formed multiblock visuals");
        provider.add("gui.neoecoae.multiblock.preview.info.formed_off", "Showing raw block placement");
        provider.add("gui.neoecoae.multiblock.preview.info.materials_scroll", "Scroll to view all required materials");
        provider.add("gui.neoecoae.multiblock.preview.info.scope", "Values reflect this preview's current length and tier");
        provider.add("gui.neoecoae.multiblock.preview.info.parallel", "Parallel");
        provider.add("gui.neoecoae.multiblock.preview.info.max_parallel", "Max Parallel");
        provider.add("gui.neoecoae.multiblock.preview.info.memory", "Memory");
        provider.add("gui.neoecoae.multiblock.preview.info.threads", "Threads");
        provider.add("gui.neoecoae.multiblock.preview.info.speed", "Speed");
        provider.add("gui.neoecoae.multiblock.preview.info.batch", "Batch");
        provider.add("gui.neoecoae.multiblock.preview.info.workers", "Workers");
        provider.add("gui.neoecoae.multiblock.preview.info.slots", "Drives");
        provider.add("gui.neoecoae.multiblock.preview.info.energy", "Energy");
        provider.add("gui.neoecoae.multiblock.preview.info.capacity", "Capacity");
        provider.add("gui.neoecoae.multiblock.preview.info.by_cells", "By Matrices");
        provider.add("gui.neoecoae.multiblock.preview.info.structure", "Size");
        provider.add("gui.neoecoae.multiblock.preview.info.blocks", "Blocks");
        provider.add("gui.neoecoae.multiblock.preview.info.materials", "Types");
        provider.add("gui.neoecoae.multiblock.preview.info.computation_help", "Total co-processors and CPU threads for this configuration");
        provider.add("gui.neoecoae.multiblock.preview.info.memory_help", "Max computation storage when filled with matching Flash Crystal Matrices");
        provider.add("gui.neoecoae.multiblock.preview.info.speed_help", "Estimated peak crafting throughput under active cooling and overclock");
        provider.add("gui.neoecoae.multiblock.preview.info.batch_help", "%s crafts per FX × %s FX workers");
        provider.add("gui.neoecoae.multiblock.preview.info.storage_help", "Install ECO Storage Matrices in drives to provide ME storage");
        provider.add("gui.neoecoae.multiblock.preview.info.energy_help", "Internal AE energy buffer provided by ECO Energy Cells");
        provider.add("gui.neoecoae.multiblock.preview.info.workstation_help", "Parallel crafting capacity scales with coolant/heat tier up to 262,144");

        // Jade plugin toggles & HUD lines
        provider.add("config.jade.plugin_neoecoae.eco_storage_system", "ECO Storage System");
        provider.add("config.jade.plugin_neoecoae.eco_drive", "ECO Storage Drive");
        provider.add("config.jade.plugin_neoecoae.eco_storage_interface", "ECO Storage Interface");
        provider.add("config.jade.plugin_neoecoae.eco_crafting_system", "ECO Crafting System");
        provider.add("config.jade.plugin_neoecoae.eco_crafting_worker", "ECO Crafting Worker");
        provider.add("config.jade.plugin_neoecoae.eco_computation_system", "ECO Computation System");
        provider.add("config.jade.plugin_neoecoae.eco_computation_drive", "ECO Computation Drive");
        provider.add("config.jade.plugin_neoecoae.large_workstation_core", "Large Workstation Core");
        provider.add("config.jade.plugin_neoecoae.large_workstation_active_tasks", "Large Workstation Tasks");
        provider.add("config.jade.plugin_neoecoae.smart_cooling_module", "Smart Cooling Controller");

        provider.add("jade.neoecoae.storage.infinite_enabled", "Infinite Storage Active");
        provider.add("jade.neoecoae.storage_matrix_tier_too_high", "Storage Matrix tier exceeds host");
        provider.add("jade.neoecoae.drive_mounted", "Drive Mounted");
        provider.add("jade.neoecoae.drive_unmounted", "Drive Unmounted");
        provider.add("jade.neoecoae.storage_interface.input", "Mode: Input");
        provider.add("jade.neoecoae.storage_interface.output", "Mode: Output");
        provider.add("jade.neoecoae.overclocked", "Overclock: Enabled");
        provider.add("jade.neoecoae.overclock_disabled", "Overclock: Disabled");
        provider.add("jade.neoecoae.active_cooling", "Active Cooling: Enabled");
        provider.add("jade.neoecoae.active_cooling_disabled", "Active Cooling: Disabled");
        provider.add("jade.neoecoae.coolant", "Coolant: %s");
        provider.add("jade.neoecoae.coolant_max_overclock", "Coolant Max Overclock: %s");
        provider.add("jade.neoecoae.coolant_max_overclock.none", "Coolant Max Overclock: None");
        provider.add("jade.neoecoae.normal_switch", "Standard");
        provider.add("jade.neoecoae.high_energy_switch", "High-Energy");
        provider.add("jade.neoecoae.network_composition", "Switches: %s %s / %s %s");
        provider.add("jade.neoecoae.total_crafting_capacity", "Total Batch Capacity: %s");
        provider.add("jade.neoecoae.crafting_capacity", "Per-FX Batch Capacity: %s");
        provider.add("jade.neoecoae.worker_capacity_formula", "Formula: %s");
        provider.add("jade.neoecoae.fast_planner.enabled", "Fast Planner: Enabled");
        provider.add("jade.neoecoae.fast_planner.disabled", "Fast Planner: Disabled");
        provider.add("jade.neoecoae.cycle_planning.enabled", "Cycle Planning: Enabled");
        provider.add("jade.neoecoae.cycle_planning.disabled", "Cycle Planning: Disabled");
        provider.add("jade.neoecoae.computation_cell_tier_too_high", "Flash Crystal Matrix tier exceeds host");
        provider.add("jade.neoecoae.computation_drive.bytes", "Computation Storage: %s");
        provider.add("jade.neoecoae.large_workstation.temperature", "Temperature: %s");
        provider.add("jade.neoecoae.large_workstation.recipe", "Current Output: %s");
        provider.add("jade.neoecoae.large_workstation.recipe.none", "Idle");
        provider.add("jade.neoecoae.large_workstation.parallel", "Parallelism: %s / %s");
        provider.add("jade.neoecoae.large_workstation.active_tasks", "Active Tasks");
        provider.add("jade.neoecoae.large_workstation.active_tasks.empty", "No active tasks");
        provider.add("jade.neoecoae.smart_cooling.target", "Target Temperature: %s");
    }
}
