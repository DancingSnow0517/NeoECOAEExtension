package cn.dancingsnow.neoecoae.data.lang;

import dev.anvilcraft.lib.v2.registrum.providers.RegistrumLangProvider;

/**
 * GUI, tooltip, builder, and subsystem screen translations across Workstation, Storage, Crafting,
 * and Computation subsystems.
 */
final class GuiLangs {
    private GuiLangs() {
    }

    static void accept(RegistrumLangProvider provider) {
        workstationAndCommon(provider);
        storage(provider);
        crafting(provider);
        computation(provider);
    }

    private static void workstationAndCommon(RegistrumLangProvider provider) {
        provider.add("gui.neoecoae.integrated_working_station.allow_outputs", "Auto-Export Sides");
        provider.add("gui.neoecoae.integrated_working_station.allow_outputs.enabled", "Output Enabled");
        provider.add("gui.neoecoae.integrated_working_station.allow_outputs.disabled", "Output Disabled");
        provider.add("gui.neoecoae.relative_side.top", "Top");
        provider.add("gui.neoecoae.relative_side.bottom", "Bottom");
        provider.add("gui.neoecoae.relative_side.front", "Front");
        provider.add("gui.neoecoae.relative_side.back", "Back");
        provider.add("gui.neoecoae.relative_side.left", "Left");
        provider.add("gui.neoecoae.relative_side.right", "Right");

        provider.add("gui.neoecoae.common.enabled", "Enabled");
        provider.add("gui.neoecoae.common.disabled", "Disabled");

        provider.add("gui.neoecoae.tooltip.used", "Used");
        provider.add("gui.neoecoae.tooltip.capacity", "Capacity");
        provider.add("gui.neoecoae.tooltip.limit", "Limit");
        provider.add("gui.neoecoae.tooltip.free", "Free");
        provider.add("gui.neoecoae.tooltip.usage", "Usage");
        provider.add("gui.neoecoae.tooltip.overflow", "Overflow");
        provider.add("gui.neoecoae.tooltip.overclock", "Overclock");
        provider.add("gui.neoecoae.tooltip.batch_speed", "Speed");
        provider.add("gui.neoecoae.tooltip.active_fx", "Active FX");
        provider.add("gui.neoecoae.tooltip.stored_energy", "Stored");
        provider.add("gui.neoecoae.tooltip.energy_drain", "Drain");
        provider.add("gui.neoecoae.tooltip.energy_mult", "Energy Mult");
        provider.add("gui.neoecoae.tooltip.types", "Types");
        provider.add("gui.neoecoae.tooltip.bytes", "Bytes");
        provider.add("gui.neoecoae.tooltip.total_bytes", "Total Bytes");
        provider.add("gui.neoecoae.tooltip.infinite_supply", "Infinite");
        provider.add("gui.neoecoae.tooltip.running", "Running");
        provider.add("gui.neoecoae.tooltip.multiplier", "Multiplier");
        provider.add("gui.neoecoae.tooltip.temperature", "Temperature");
        provider.add("gui.neoecoae.tooltip.thermal_band", "Heat Zone");
        provider.add("gui.neoecoae.tooltip.active_cooling", "Active Cooling");
        provider.add("gui.neoecoae.tooltip.passive_cooling", "Passive Cooling");
        provider.add("gui.neoecoae.tooltip.coolant", "Coolant");
        provider.add("gui.neoecoae.tooltip.channel", "Channel");
        provider.add("gui.neoecoae.tooltip.network", "Network");
        provider.add("gui.neoecoae.tooltip.count", "Count");
        provider.add("gui.neoecoae.tooltip.progress", "Progress");
        provider.add("gui.neoecoae.tooltip.paused", "Paused");

        provider.add("gui.neoecoae.large_workstation.title", "Large Integrated Working Station");
        provider.add("gui.neoecoae.large_workstation.queue_heading", "Task Queue");
        provider.add("gui.neoecoae.large_workstation.empty_task", "No Tasks");
        provider.add("gui.neoecoae.large_workstation.queue_empty_hint", "Waiting for patterns");
        provider.add("gui.neoecoae.large_workstation.task_count", "Tasks: %s");
        provider.add("gui.neoecoae.large_workstation.return_task", "Cancel Task");
        provider.add("gui.neoecoae.large_workstation.parallel_title", "Batch Parallel");
        provider.add("gui.neoecoae.large_workstation.controls_heading", "Controls");
        provider.add("gui.neoecoae.large_workstation.overclock_short", "OC");
        provider.add("gui.neoecoae.large_workstation.cooling_short", "Cool");
        provider.add("gui.neoecoae.large_workstation.coolant_mode", "Coolant");
        provider.add("gui.neoecoae.large_workstation.current_band", "Heat Zone: %s");
        provider.add("gui.neoecoae.large_workstation.band_regular", "Regular");
        provider.add("gui.neoecoae.large_workstation.module_slot", "Upgrade Module");
        provider.add("gui.neoecoae.large_workstation.module_empty", "No Card");
        provider.add("gui.neoecoae.large_workstation.module_installed", "Installed");
        provider.add("gui.neoecoae.large_workstation.thermal_short", "Heat");
        provider.add("gui.neoecoae.large_workstation.energy_short", "AE");
        provider.add("gui.neoecoae.large_workstation.input_short", "In");
        provider.add("gui.neoecoae.large_workstation.output_short", "Out");
        provider.add("gui.neoecoae.large_workstation.temp_short", "Heat %s");
        provider.add("gui.neoecoae.large_workstation.no_coolant", "No Coolant");
        provider.add("gui.neoecoae.large_workstation.cooling_water", "Water");
        provider.add("gui.neoecoae.large_workstation.cooling_sodium", "Sodium");
        provider.add("gui.neoecoae.large_workstation.cooling_cryotheum", "Cryotheum");
        provider.add("gui.neoecoae.large_workstation.overclock_on", "OC: On");
        provider.add("gui.neoecoae.large_workstation.overclock_off", "OC: Off");
        provider.add("gui.neoecoae.large_workstation.parallel_cap_short", "Max %s");
        provider.add("gui.neoecoae.large_workstation.overclock", "Overclock");
        provider.add("gui.neoecoae.large_workstation.overclock_hint", "Left: Toggle OC | Right: Preheat");
        provider.add("gui.neoecoae.large_workstation.preheat", "Preheat");
        provider.add("gui.neoecoae.large_workstation.preheat_active", "Preheating to Tier %s");
        provider.add("gui.neoecoae.large_workstation.preheat_idle", "Click to preheat to next tier");
        provider.add("gui.neoecoae.large_workstation.active_cooling", "Active Cooling");
        provider.add("gui.neoecoae.large_workstation.temp_unit", "Heat Unit");
        provider.add("gui.neoecoae.large_workstation.machine_status", "Machine Status");
        provider.add("gui.neoecoae.large_workstation.status_idle", "Idle");
        provider.add("gui.neoecoae.large_workstation.status_running", "Running");
        provider.add("gui.neoecoae.large_workstation.status_overheated", "Overheated");
        provider.add("gui.neoecoae.large_workstation.temp_tooltip", "Heat: %s");
        provider.add("gui.neoecoae.large_workstation.coolant_tooltip", "Coolant: %s");
        provider.add("gui.neoecoae.large_workstation.cooling_rate_tooltip", "Cooling Rate: %s");
        provider.add("gui.neoecoae.large_workstation.passive_cooling_tooltip", "Passive Cooling: %s");
        provider.add("gui.neoecoae.large_workstation.parallel_limit_tooltip", "Parallel Limit: %s");
        provider.add("gui.neoecoae.large_workstation.energy_mult_tooltip", "Energy Multiplier: x%s");
        provider.add("gui.neoecoae.large_workstation.energy_tooltip", "Stored Energy: %s / %s %s");

        provider.add("gui.neoecoae.smart_cooling.title", "Smart Cooling Controller");
        provider.add("gui.neoecoae.smart_cooling.temperature_info", "Heat");
        provider.add("gui.neoecoae.smart_cooling.coolant_info", "Coolant");
        provider.add("gui.neoecoae.smart_cooling.current_label", "Current");
        provider.add("gui.neoecoae.smart_cooling.target_label", "Target");
        provider.add("gui.neoecoae.smart_cooling.filter_label", "Filter");
        provider.add("gui.neoecoae.smart_cooling.rate", "%s mB/t");
        provider.add("gui.neoecoae.smart_cooling.status_active", "Smart Cooling Active");
        provider.add("gui.neoecoae.smart_cooling.status_disabled", "Smart Cooling Disabled");
        provider.add("gui.neoecoae.smart_cooling.marked_coolant", "Coolant Filter: %s");
        provider.add("gui.neoecoae.smart_cooling.marked_coolant_hint", "Click with a fluid container to mark, or right-click/empty to clear");

        provider.add("gui.neoecoae.large_workstation_interface.title", "Workstation Pattern Bus");

        provider.add("gui.neoecoae.builder.title", "Multiblock Builder");
        provider.add("gui.neoecoae.builder.open_hint", "Preview and build the Large Integrated Working Station");
        provider.add("gui.neoecoae.builder.close", "Close Builder");
        provider.add("gui.neoecoae.builder.length", "Length: %s");
        provider.add("gui.neoecoae.builder.fixed_size", "Size: 3x2x2");
        provider.add("gui.neoecoae.builder.mirror", "Mirror");
        provider.add("gui.neoecoae.builder.optional_module", "Cooler");
        provider.add("gui.neoecoae.builder.variant.standard", "Standard Casing");
        provider.add("gui.neoecoae.builder.variant.standard_desc", "Uses a standard workstation casing at the top-back slot");
        provider.add("gui.neoecoae.builder.variant.smart_cooling", "Smart Cooling Controller");
        provider.add("gui.neoecoae.builder.variant.smart_cooling_desc", "Installs the optional Smart Cooling Controller at the top-back slot");
        provider.add("gui.neoecoae.builder.variant_hint", "Click to switch optional component");
        provider.add("gui.neoecoae.builder.status.ready", "Ready to build");
        provider.add("gui.neoecoae.builder.status.complete", "Structure ready");
        provider.add("gui.neoecoae.builder.status.conflicts", "Conflicts detected");
        provider.add("gui.neoecoae.builder.status.missing_items", "Not enough items");
        provider.add("gui.neoecoae.builder.conflicts", "Blocked: %s conflicts, %s unloaded");
        provider.add("gui.neoecoae.builder.click_highlight", "Click to highlight conflicting blocks in world");
        provider.add("gui.neoecoae.builder.complete", "Structure complete!");
        provider.add("gui.neoecoae.builder.summary", "Missing: %s | Reused: %s");
        provider.add("gui.neoecoae.builder.materials", "Need %s blocks (%s types)");
        provider.add("gui.neoecoae.builder.material_required", "Required: %s");
        provider.add("gui.neoecoae.builder.material_enough", "Enough items available");
        provider.add("gui.neoecoae.builder.material_missing", "Have %s / %s");
        provider.add("gui.neoecoae.builder.refresh", "Refresh");
        provider.add("gui.neoecoae.builder.build", "Build");
    }

    private static void storage(RegistrumLangProvider provider) {
        provider.add("gui.neoecoae.storage.status_formed", "Formed: %s Drives, %s Energy Cells");
        provider.add("gui.neoecoae.storage.status_unformed", "Unformed (use Auto-Builder to assemble)");
        provider.add("gui.neoecoae.storage.host.title", "Storage Controller");
        provider.add("gui.neoecoae.storage.host.drive_page", "%s Drives (%s/%s)");
        provider.add("gui.neoecoae.storage.host.drive_empty", "Empty Drive Bay");
        provider.add("gui.neoecoae.storage.host.drive_empty_hint", "Click with an ECO Storage Matrix to install");
        provider.add("gui.neoecoae.storage.host.cell_bytes", "Bytes: %s / %s");
        provider.add("gui.neoecoae.storage.host.cell_types", "Types: %s / %s");
        provider.add("gui.neoecoae.storage.host.cell_priority_tooltip", "Priority: %s (Effective: %s)");
        provider.add("gui.neoecoae.storage.host.cell_middle_click_hint", "Middle-click to edit priority");
        provider.add("gui.neoecoae.storage.host.energy_short", "Energy stored: %s / %s AE");
        provider.add("gui.neoecoae.storage.host.drain_short", "Total energy: %s AE/t");
        provider.add("gui.neoecoae.storage.host.energy_tooltip", "Energy stored: %s / %s AE");
        provider.add("gui.neoecoae.storage.host.drain_tooltip", "Total energy: %s AE/t");
        provider.add("gui.neoecoae.storage.host.bytes_short", "Total bytes: %s / %s");
        provider.add("gui.neoecoae.storage.host.bytes_tooltip", "Total bytes: %s / %s");
        provider.add("gui.neoecoae.storage.host.usage_tooltip", "Usage: %s");
        provider.add("gui.neoecoae.storage.host.resource_distribution", "Resource distribution");
        provider.add("gui.neoecoae.storage.host.resource_share", "%s: %s B (%s)");
        provider.add("gui.neoecoae.storage.host.unknown_channel", "Unknown");
        provider.add("itemGroup.neoecoae.section.materials", "Materials & Blocks");
        provider.add("itemGroup.neoecoae.section.materials.desc", "Ores, alloys, casings, energized crystals, processors, and coolants");
        provider.add("itemGroup.neoecoae.section.workstation", "Integrated Workstation");
        provider.add("itemGroup.neoecoae.section.workstation.desc", "Integrated Working Station and Large Workstation multiblock modules");
        provider.add("itemGroup.neoecoae.section.storage", "Storage Subsystem");
        provider.add("itemGroup.neoecoae.section.storage.desc", "ECO Storage Subsystems, drives, energy cells, components, and storage matrices");
        provider.add("itemGroup.neoecoae.section.crafting", "Crafting Subsystem");
        provider.add("itemGroup.neoecoae.section.crafting.desc", "ECO Crafting Subsystems, parallel cores, pattern buses, workers, and hatches");
        provider.add("itemGroup.neoecoae.section.computation", "Computation Subsystem");
        provider.add("itemGroup.neoecoae.section.computation.desc", "ECO Computation Subsystems, threading & parallel cores, cooling, and cells");
        provider.add("itemGroup.neoecoae.section.tools", "Tools");
        provider.add("itemGroup.neoecoae.section.tools.desc", "Aluminum, Aluminum Alloy, Tungsten, and Black Tungsten Alloy tools");
        provider.add("gui.neoecoae.storage.host.domain_normal", "Storage Domain: Normal");
        provider.add("gui.neoecoae.storage.host.domain_infinite", "Storage Domain: Infinite");
        provider.add("gui.neoecoae.storage.host.missing_components", "Need %s more Infinite Storage Components");
        provider.add("gui.neoecoae.storage.host.missing_disks", "Need %s more empty L9 Storage Matrices");
        provider.add("gui.neoecoae.storage.host.infinite_member_hint", "Active member of L9 Infinite Storage Domain");
        provider.add("gui.neoecoae.storage.host.priority_line", "Host Priority: %s");
        provider.add("gui.neoecoae.storage.host.mode_line", "Mode: %s");
        provider.add("gui.neoecoae.storage.host.builder_hint", "Preview, mirror and build the Storage Subsystem");
        provider.add("gui.neoecoae.storage.host.infinite_slot_title", "Infinite Storage Component Slot");
        provider.add("gui.neoecoae.storage.host.infinite_card_name", "Infinite");
        provider.add("gui.neoecoae.storage.host.infinite_card_title", "Infinite Resources (%s)");
        provider.add("gui.neoecoae.storage.host.infinite_card_more", "... and %s more");
        provider.add("gui.neoecoae.storage.host.infinite_card_hint", "Click to view all");
        provider.add("gui.neoecoae.storage.host.channel_infinite_supplied", "Infinite supplied: %s");
        provider.add("gui.neoecoae.storage.host.infinite_window.title", "Infinite Resources");
        provider.add("gui.neoecoae.storage.host.infinite_window.close", "Close");
        provider.add("gui.neoecoae.storage.host.infinite_window.footer", "%s infinite resources");
        provider.add("gui.neoecoae.storage.host.infinite_window.footer_range", "Showing %s-%s of %s");
        provider.add("gui.neoecoae.storage.host.infinite_supply_line", "∞ Infinite Supply (%s)");
        provider.add("gui.neoecoae.storage.host.singularity_amount", "Stored: %s");
        provider.add("gui.neoecoae.storage.host.singularity_empty", "No items stored");
        provider.add("gui.neoecoae.storage.host.singularity_card_hint", "Click to view all singularity entries");
        provider.add("gui.neoecoae.storage.host.singularity_window.footer", "%s singularity entries");
        provider.add("gui.neoecoae.storage_priority.close", "Close Priority");
        provider.add("gui.neoecoae.storage.cell.priority.title", "Matrix Priority");
        provider.add("gui.neoecoae.storage_interface.title", "Storage Subsystem I/O Port");
        provider.add("gui.neoecoae.storage_interface.mode.storage", "Storage");
        provider.add("gui.neoecoae.storage_interface.mode.input", "Input");
        provider.add("gui.neoecoae.storage_interface.mode.output", "Output");
        provider.add("gui.neoecoae.storage_interface.structure", "Infinite");
        provider.add("gui.neoecoae.storage_interface.infinite_ready", "Ready");
        provider.add("gui.neoecoae.storage_interface.infinite_unavailable", "Not ready");
        provider.add("gui.neoecoae.storage_interface.network", "Network");
        provider.add("gui.neoecoae.storage_interface.connected", "Online");
        provider.add("gui.neoecoae.storage_interface.disconnected", "Offline");
        provider.add("gui.neoecoae.storage_interface.transfer", "Transfer: %s/tick");
        provider.add("gui.neoecoae.storage_interface.filter.title", "Resource Filters");
        provider.add("gui.neoecoae.storage_interface.filter.hint", "Left-click: Set | Right-click: Clear");
        provider.add(
            "gui.neoecoae.storage_interface.filter.edit",
            "Left-click with a sample to set; right-click to clear. Fluid containers select the fluid; Shift selects the item."
        );
        provider.add(
            "gui.neoecoae.storage_interface.filter.rule",
            "Input/output: an empty list allows all resources; otherwise only exact matches pass. Storage mode does not use this filter."
        );
        provider.add(
            "gui.neoecoae.storage_interface.filter.unavailable",
            "This saved resource is unavailable. Clear or replace the filter to change it."
        );
        provider.add("gui.neoecoae.storage_interface.ignore_creative.on", "Ignore creative cell input: On");
        provider.add("gui.neoecoae.storage_interface.ignore_creative.off", "Ignore creative cell input: Off");
        provider.add(
            "gui.neoecoae.storage_interface.ignore_creative.description",
            "Input mode only: skip resources whose stored amount does not change after extraction"
        );
        provider.add("gui.neoecoae.storage_interface.exclude_storage_bus.on", "Exclude storage bus containers: On");
        provider.add("gui.neoecoae.storage_interface.exclude_storage_bus.off", "Exclude storage bus containers: Off");
        provider.add(
            "gui.neoecoae.storage_interface.exclude_storage_bus.description",
            "Input and output modes: skip storage exposed through ME storage buses"
        );
    }

    private static void crafting(RegistrumLangProvider provider) {
        provider.add("gui.neoecoae.crafting.title", "Crafting Controller");
        provider.add("gui.neoecoae.crafting.overclock", "Overclock");
        provider.add("gui.neoecoae.crafting.active_cooling", "Active Cooling");
        provider.add("gui.neoecoae.crafting.mode_switch_blocked", "Stop running crafts before switching modes");
        provider.add("gui.neoecoae.crafting.frequency", "Network Frequency: CH #%s");
        provider.add("gui.neoecoae.crafting.frequency_hint", "Left-click: Next channel | Right-click: Previous channel");
        provider.add("gui.neoecoae.crafting.builder_hint", "Preview, mirror and build the Crafting Subsystem");
        provider.add("gui.neoecoae.crafting.host.status_formed", "Formed: %s FX Workers");
        provider.add("gui.neoecoae.crafting.host.status_unformed", "Unformed (use Auto-Builder to assemble)");
        provider.add("gui.neoecoae.crafting.ui.unformed_short", "Unformed");
        provider.add("gui.neoecoae.crafting.ui.controls", "Controls");
        provider.add("gui.neoecoae.crafting.ui.cool_short", "Cool");
        provider.add("gui.neoecoae.crafting.ui.oc_short", "OC");
        provider.add("gui.neoecoae.crafting.ui.queue", "Queue");
        provider.add("gui.neoecoae.crafting.ui.parallel", "Parallel");
        provider.add("gui.neoecoae.crafting.ui.energy_short", "AE");
        provider.add("gui.neoecoae.crafting.ui.coolant_short", "Cool");
        provider.add("gui.neoecoae.crafting.ui.output_short", "Out");
        provider.add("gui.neoecoae.crafting.ui.queue_count_short", "Qty %s");
        provider.add("gui.neoecoae.crafting.ui.queue_capacity_short", "Cap %s");
        provider.add("gui.neoecoae.crafting.ui.queue_used_short", "Use %s");
        provider.add("gui.neoecoae.crafting.ui.parallel_count_short", "FT %s");
        provider.add("gui.neoecoae.crafting.ui.parallel_limit_short", "Max %s");
        provider.add("gui.neoecoae.crafting.ui.parallel_overflow_short", "Ovr %s");
        provider.add("gui.neoecoae.crafting.ui.parallel_overflow_percent_short", "Pct %s");
        provider.add("gui.neoecoae.crafting.ui.virtual_short", "Virtual");
        provider.add("gui.neoecoae.crafting.ui.switch_none", "No Switch");
        provider.add("gui.neoecoae.crafting.ui.network_channel_short", "Net #%s");
        provider.add("gui.neoecoae.crafting.ui.switch_normal_short", "Std x%s");
        provider.add("gui.neoecoae.crafting.ui.switch_he_short", "HE x%s");
        provider.add("gui.neoecoae.crafting.ui.coolant_oc_short", "OC ≤ %s");
        provider.add("gui.neoecoae.crafting.ui.fx_slot_title", "FX #%s");
        provider.add("gui.neoecoae.crafting.ui.fx_slot_idle", "Idle");
        provider.add("gui.neoecoae.crafting.ui.fx_slot_amount", "Amount: %s");
        provider.add("gui.neoecoae.crafting.ui.fx_slot_cores", "Parallel Cores: %s / %s");
        provider.add("gui.neoecoae.crafting.tooltip.network_multiplier", "Exchange Multiplier: x%s");
        provider.add("gui.neoecoae.crafting.tooltip.network_standalone", "Standalone (No Switch)");
        provider.add("gui.neoecoae.crafting.tooltip.queue_detail", "Queued Crafts: %s / %s");
        provider.add("gui.neoecoae.crafting.tooltip.fx_active", "Active FX Workers: %s / %s");
        provider.add("gui.neoecoae.crafting.tooltip.parallel_detail", "FT Parallel: %s (Limit: %s)");
        provider.add("gui.neoecoae.crafting.tooltip.overclock_detail", "Overclock: %s/%s (%s ticks/batch)");
        provider.add("gui.neoecoae.crafting.tooltip.energy_usage", "Power Draw: %s AE/t");
        provider.add("gui.neoecoae.crafting.status.virtual_active", "Virtual Crafting Mode Active");
        provider.add("gui.neoecoae.crafting.status.normal_active", "Crafting Subsystem Online (%s FX)");
        provider.add("gui.neoecoae.crafting.status.virtual_hint", "Pool %s max-length F9 hosts with High-Energy Switches, OC & Cooling ON for Virtual Mode");
        provider.add("gui.neoecoae.crafting.builder.variant_standard", "Standard Casing");
        provider.add("gui.neoecoae.crafting.builder.variant_standard_desc", "Standalone F9 Crafting Subsystem without logical networking");
        provider.add("gui.neoecoae.crafting.builder.variant_switch", "Network Switch (x2)");
        provider.add("gui.neoecoae.crafting.builder.variant_switch_desc", "Installs a Network Switch Module for x2 pooled exchange scaling");
        provider.add("gui.neoecoae.crafting.builder.variant_he_switch", "High-Energy Switch (x8)");
        provider.add("gui.neoecoae.crafting.builder.variant_he_switch_desc", "Installs a High-Energy Switch Module for x8 scaling and Virtual Mode");
        provider.add("gui.neoecoae.crafting.pattern_manager.title", "Smart Pattern Manager");
        provider.add("gui.neoecoae.crafting.pattern_manager.search", "Search patterns...");
        provider.add("gui.neoecoae.crafting.pattern_bus.title", "Smart Pattern Bus");
        provider.add("gui.neoecoae.crafting.input_hatch.title", "ECO Fluid Input Hatch");
        provider.add("gui.neoecoae.crafting.input_hatch.mode_adjacent", "Mode: Adjacent Auto-Pull");
        provider.add("gui.neoecoae.crafting.input_hatch.mode_network", "Mode: ME Network Stocking");
        provider.add("gui.neoecoae.crafting.input_hatch.adjacent_hint", "Install a Network Pull Card to stock coolant directly from the ME network.");
        provider.add("gui.neoecoae.crafting.input_hatch.filter", "Fluid:");
        provider.add("gui.neoecoae.crafting.input_hatch.filter_hint", "Click with fluid container to mark; right-click to clear");
        provider.add("gui.neoecoae.crafting.input_hatch.target", "Stock:");
        provider.add("gui.neoecoae.crafting.input_hatch.set", "Set");
        provider.add("gui.neoecoae.crafting.output_hatch.title", "ECO Fluid Output Hatch");
        provider.add("gui.neoecoae.crafting.output_hatch.hint", "Auto-ejects heated coolant to adjacent fluid handlers.");
    }

    private static void computation(RegistrumLangProvider provider) {
        provider.add("gui.neoecoae.computation.title", "Computation Controller");
        provider.add("gui.neoecoae.computation.interface.title", "ECO Computation Interface");
        provider.add("gui.neoecoae.computation.builder_hint", "Preview, mirror and build the Computation Subsystem");
        provider.add("gui.neoecoae.computation.host.status_formed", "Formed: %s Columns");
        provider.add("gui.neoecoae.computation.host.status_unformed", "Unformed (use Auto-Builder to assemble)");
        provider.add("gui.neoecoae.computation.ui.controls", "Controls");
        provider.add("gui.neoecoae.computation.ui.cpu", "CPU");
        provider.add("gui.neoecoae.computation.ui.storage", "Memory");
        provider.add("gui.neoecoae.computation.ui.threads", "Threads");
        provider.add("gui.neoecoae.computation.ui.parallel", "Parallel");
        provider.add("gui.neoecoae.computation.ui.switch.depth", "Depth");
        provider.add("gui.neoecoae.computation.ui.switch.cycle", "Cycle");
        provider.add("gui.neoecoae.computation.ui.switch.fast", "Fast");
        provider.add("gui.neoecoae.computation.ui.switch.depth_title", "Deep Pattern Substitution");
        provider.add("gui.neoecoae.computation.ui.switch.depth_desc", "Allow crafting planner to evaluate fuzzy / substitute pattern inputs");
        provider.add("gui.neoecoae.computation.ui.switch.cycle_title", "Cycle Planning");
        provider.add("gui.neoecoae.computation.ui.switch.cycle_desc", "Allow recursive and cyclic catalyst recipes during planning");
        provider.add("gui.neoecoae.computation.ui.switch.fast_title", "Fast Planner");
        provider.add("gui.neoecoae.computation.ui.switch.fast_desc", "Prioritize high-throughput batch scheduling over minimal byte overhead");
        provider.add("gui.neoecoae.computation.ui.switch.on", "Enabled");
        provider.add("gui.neoecoae.computation.ui.switch.off", "Disabled");
        provider.add("gui.neoecoae.computation.ui.stat.used", "Used");
        provider.add("gui.neoecoae.computation.ui.stat.cap", "Cap");
        provider.add("gui.neoecoae.computation.ui.stat.free", "Free");
        provider.add("gui.neoecoae.computation.ui.stat.run", "Run");
        provider.add("gui.neoecoae.computation.ui.stat.tot", "Tot");
        provider.add("gui.neoecoae.computation.ui.stat.par", "Par");
        provider.add("gui.neoecoae.computation.ui.stat.mult", "Mult");
        provider.add("gui.neoecoae.computation.ui.stat.thr", "Thr");
        provider.add("gui.neoecoae.computation.ui.jobs_title", "Active Crafting Jobs");
        provider.add("gui.neoecoae.computation.ui.processors_header", "Processors (%s)");
        provider.add("gui.neoecoae.computation.ui.jobs_empty", "No active crafting jobs");
        provider.add("gui.neoecoae.computation.ui.jobs_toggle", "Active CPU Jobs");
        provider.add("gui.neoecoae.computation.ui.jobs_toggle_hint", "Show or hide active jobs on this computation host");
        provider.add("gui.neoecoae.computation.ui.job_pause", "Pause Job");
        provider.add("gui.neoecoae.computation.ui.job_resume", "Resume Job");
        provider.add("gui.neoecoae.computation.ui.job_cancel", "Cancel Job");
        provider.add("gui.neoecoae.computation.ui.job_controls_hint", "Left-click: Pause/Resume | Right-click: Cancel");
        provider.add("gui.neoecoae.computation.status.endgame_active", "Endgame Mode Active (Unbounded CPU)");
        provider.add("gui.neoecoae.computation.status.endgame_hint", "Pool 8 max-length C9 hosts with High-Energy Switches & all CE9 matrices");
        provider.add("gui.neoecoae.computation.builder.variant_standard", "Standard Casing");
        provider.add("gui.neoecoae.computation.builder.variant_standard_desc", "Standalone C9 Computation Subsystem");
        provider.add("gui.neoecoae.computation.builder.variant_switch", "Network Switch (x2)");
        provider.add("gui.neoecoae.computation.builder.variant_switch_desc", "Installs a Network Switch Module for x2 pooled scaling");
        provider.add("gui.neoecoae.computation.builder.variant_he_switch", "High-Energy Switch (x8)");
        provider.add("gui.neoecoae.computation.builder.variant_he_switch_desc", "Installs a High-Energy Switch Module for x8 scaling and Endgame Mode");
        provider.add("gui.neoecoae.craft_confirm.title", "Crafting Plan");
        provider.add("gui.neoecoae.craft_confirm.title_bytes", "Crafting Plan - %s");
        provider.add("gui.neoecoae.craft_confirm.title_partial", "Plan (%s/%s) - %s");
        provider.add("gui.neoecoae.craft_confirm.calculating", "Calculating Crafting Plan...");
        provider.add("gui.neoecoae.craft_confirm.meta_cycles", "Cycles: %s · %s");
        provider.add("gui.neoecoae.craft_confirm.cpu_btn", "Crafting CPU: %s");
        provider.add("gui.neoecoae.craft_confirm.cpu_none", "None");
        provider.add("gui.neoecoae.craft_confirm.cpu_eco_tier", "ECO-%s Cluster");
        provider.add("gui.neoecoae.craft_confirm.cpu_vanilla", "AE2 CPU");
        provider.add("gui.neoecoae.craft_confirm.cpu_auto", "Auto (%s)");
        provider.add("gui.neoecoae.craft_confirm.cpu_status", "Bytes: %s · Parallel: %s");
        provider.add("gui.neoecoae.craft_confirm.cpu_tooltip_title", "Selected Crafting CPU");
        provider.add("gui.neoecoae.craft_confirm.cpu_coprocessors", "Co-Processors");
        provider.add("gui.neoecoae.craft_confirm.cpu_cycle_hint", "Left/Right click or scroll to switch CPU");
        provider.add("gui.neoecoae.craft_confirm.cancel", "Cancel");
        provider.add("gui.neoecoae.craft_confirm.start", "Start");
        provider.add("gui.neoecoae.craft_confirm.status_undecided", "Planner timed out or exceeded graph budget");
        provider.add("gui.neoecoae.craft_confirm.error.borrowed_seed_eco_only", "Borrowed seeds require an ECO Computation CPU");
        provider.add("gui.neoecoae.craft_confirm.error.cancelled", "Calculation cancelled");
        provider.add("gui.neoecoae.craft_confirm.error.failed", "Crafting calculation failed");
        provider.add("gui.neoecoae.craft_confirm.error.incomplete", "Missing required ingredients");
        provider.add("gui.neoecoae.craft_confirm.error.no_cpu", "No crafting CPUs available");
        provider.add("gui.neoecoae.craft_confirm.error.no_suitable_cpu", "No suitable crafting CPU available");
        provider.add("gui.neoecoae.craft_confirm.error.cpu_busy", "Selected crafting CPU is busy");
        provider.add("gui.neoecoae.craft_confirm.error.cpu_offline", "Selected crafting CPU is offline");
        provider.add("gui.neoecoae.craft_confirm.error.cpu_too_small", "Crafting CPU storage is too small");
        provider.add("gui.neoecoae.craft_confirm.error.missing_ingredient", "Missing ingredient: %s");
        provider.add("gui.neoecoae.craft_confirm.cell.missing_seed", "Seed -%s");
        provider.add("gui.neoecoae.craft_confirm.cell.missing", "Miss: %s");
        provider.add("gui.neoecoae.craft_confirm.cell.borrowed", "Loan: %s");
        provider.add("gui.neoecoae.craft_confirm.cell.cycle", "Cycle: %s");
        provider.add("gui.neoecoae.craft_confirm.cell.craft", "Craft: %s");
        provider.add("gui.neoecoae.craft_confirm.cell.emitted", "Emit: %s");
        provider.add("gui.neoecoae.craft_confirm.cell.stored", "Stored: %s");
        provider.add("gui.neoecoae.craft_confirm.cell.return_seed", "Keep: %s");
        provider.add("gui.neoecoae.craft_confirm.badge.missing_seed", "Missing Seed");
        provider.add("gui.neoecoae.craft_confirm.badge.missing", "Missing");
        provider.add("gui.neoecoae.craft_confirm.badge.self_amplifying", "Self-Amplifying");
        provider.add("gui.neoecoae.craft_confirm.badge.cycle", "Cycle");
        provider.add("gui.neoecoae.craft_confirm.badge.borrowed", "Borrowed Seed");
        provider.add("gui.neoecoae.craft_confirm.badge.emitted", "Emitted");
        provider.add("gui.neoecoae.craft_confirm.badge.craft", "To Craft");
        provider.add("gui.neoecoae.craft_confirm.badge.stored", "Stored");
        provider.add("gui.neoecoae.craft_confirm.tip.missing", "Missing");
        provider.add("gui.neoecoae.craft_confirm.tip.stored", "From Storage");
        provider.add("gui.neoecoae.craft_confirm.tip.borrowed", "Borrowed from Active CPU");
        provider.add("gui.neoecoae.craft_confirm.tip.cycle_craft", "Cyclic Craft");
        provider.add("gui.neoecoae.craft_confirm.tip.craft", "To Craft");
        provider.add("gui.neoecoae.craft_confirm.tip.emitted", "ME Level Emitter");
        provider.add("gui.neoecoae.craft_confirm.tip.return_seed", "Returned Seed");

        provider.add("gui.neoecoae.craft_status.title", "Crafting Status");
        provider.add("gui.neoecoae.craft_status.title_crafting", "Crafting - %s");
        provider.add("gui.neoecoae.craft_status.title_idle", "Crafting Status - Idle");
        provider.add("gui.neoecoae.craft_status.cpu_header", "CPUs (%s)");
        provider.add("gui.neoecoae.craft_status.cpu_numbered", "Crafting CPU #%s");
        provider.add("gui.neoecoae.craft_status.suspend", "Suspend");
        provider.add("gui.neoecoae.craft_status.resume", "Resume");
        provider.add("gui.neoecoae.craft_status.cancel", "Cancel");
        provider.add("gui.neoecoae.craft_status.idle", "Idle");
        provider.add("gui.neoecoae.craft_status.suspended", "Suspended");
        provider.add("gui.neoecoae.craft_status.cant_store", "Storage Full");
        provider.add("gui.neoecoae.craft_status.return_terminal", "Return to Terminal");
        provider.add("gui.neoecoae.craft_status.dispatch_header", "Dispatches (%s)");
        provider.add("gui.neoecoae.craft_status.dispatch_summary", "%s Dispatches");
        provider.add("gui.neoecoae.craft_status.clear_filter", "Clear");
        provider.add("gui.neoecoae.craft_status.dispatch_toggle", "Dispatch Progress Drawer");
        provider.add("gui.neoecoae.craft_status.drawer_on", "Open");
        provider.add("gui.neoecoae.craft_status.drawer_off", "Closed");
        provider.add("gui.neoecoae.craft_status.active_dispatches", "Active Dispatches");
        provider.add("gui.neoecoae.craft_status.dispatch_toggle_hint", "Click to toggle per-machine dispatch progress panel");
        provider.add("gui.neoecoae.craft_status.cell.active", "Craft: %s");
        provider.add("gui.neoecoae.craft_status.cell.pending", "Sched: %s");
        provider.add("gui.neoecoae.craft_status.cell.waiting_seed", "Wait: %s");
        provider.add("gui.neoecoae.craft_status.badge.active", "In Progress");
        provider.add("gui.neoecoae.craft_status.badge.pending", "Scheduled");
        provider.add("gui.neoecoae.craft_status.badge.waiting_seed", "Waiting Seed");
        provider.add("gui.neoecoae.craft_status.tip.active", "In Progress");
        provider.add("gui.neoecoae.craft_status.tip.pending", "Scheduled");
        provider.add("gui.neoecoae.craft_status.tip.waiting_seed", "Waiting Borrowed Seed");
        provider.add("gui.neoecoae.craft_status.dispatch.waiting_output", "Waiting Output");
        provider.add("gui.neoecoae.craft_status.dispatch.stalled", "Stalled");
        provider.add("gui.neoecoae.craft_status.dispatch.stalled_no_recipe", "No recipe");
        provider.add("gui.neoecoae.craft_status.dispatch.stalled_no_power", "No power");
        provider.add("gui.neoecoae.craft_status.dispatch.stalled_blocked", "Target blocked");
        provider.add("gui.neoecoae.craft_status.dispatch.stalled_output_conflict", "Output conflict");
        provider.add("gui.neoecoae.craft_status.dispatch.stalled_missing_input", "Missing input");
        provider.add("gui.neoecoae.craft_status.dispatch.reduced_power", "Low power");
        provider.add("gui.neoecoae.craft_status.dispatch.partial_issue", "%s lane(s) blocked");
        provider.add("gui.neoecoae.craft_status.dispatch.partial_issue_short", "!%s");
        provider.add("gui.neoecoae.craft_status.dispatch.more_lanes", "+%s more");
        provider.add("gui.neoecoae.craft_status.dispatch.machine_count", "%s ×%s");
        provider.add("gui.neoecoae.craft_status.dispatch.mixed_machines", "%s Machines");
        provider.add("gui.neoecoae.craft_status.dispatch.virtual_mode", "Virtual Parallel Mode");
        provider.add("gui.neoecoae.craft_status.dispatch.overclock", "Overclock Tier %s");
        provider.add("gui.neoecoae.craft_status.dispatch.crafting_network", "%s #%s");
        provider.add("gui.neoecoae.craft_status.dispatch.unknown_machine", "Machine");
        provider.add("gui.neoecoae.craft_status.dispatch.elapsed", "Running %s");
        provider.add("gui.neoecoae.craft_status.dispatch.state.running", "Running");
        provider.add("gui.neoecoae.craft_status.dispatch.state.partial_issue", "Partial Issue");
        provider.add("gui.neoecoae.craft_status.dispatch.state.queued", "Queued");
        provider.add("gui.neoecoae.craft_status.dispatch.state.waiting_output", "Output Blocked");
        provider.add("gui.neoecoae.craft_status.dispatch.state.stalled", "Stalled");
        provider.add("gui.neoecoae.craft_status.dispatch.state.unknown", "In Flight");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.machine", "Machine");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.completed", "Completed");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.dispatched", "Active Batches");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.in_flight", "In Flight");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.pending", "Pending");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.lanes", "Active Lanes");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.parallel", "Parallel Batch");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.remaining", "Est. Remaining");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.throughput", "Throughput");
        provider.add("gui.neoecoae.craft_status.dispatch.tip.elapsed", "Elapsed");
    }
}
