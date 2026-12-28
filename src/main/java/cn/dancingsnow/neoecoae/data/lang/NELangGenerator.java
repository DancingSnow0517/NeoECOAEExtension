package cn.dancingsnow.neoecoae.data.lang;

import com.tterrag.registrate.providers.RegistrateLangProvider;

public class NELangGenerator {
    public static void accept(RegistrateLangProvider provider) {
        provider.add("command.neoecoae.storage_recover.invalid_host", "Right-click a formed L9 storage host.");
        provider.add("command.neoecoae.storage_recover.invalid_members", "Recovery refused: member matrices are missing, invalid, duplicated, foreign, or still migrating.");
        provider.add("command.neoecoae.storage_recover.not_enough_matrices", "Recovery requires %s eligible matrices. Found %s.");
        provider.add("command.neoecoae.storage_recover.mounted", "Recovery refused: the domain is claimed by another loaded host.");
        provider.add("command.neoecoae.storage_recover.migrating", "Recovery refused: the host or an inserted matrix is still migrating.");
        provider.add("command.neoecoae.storage_recover.previous_not_empty", "Recovery refused: the current domain %s is not empty.");
        provider.add("command.neoecoae.storage_recover.restore_blocked", "Recovery refused: a pending restore has failed or has no exact saved plan. Reconcile it before taking over.");
        provider.add("command.neoecoae.storage_recover.restore_targets_missing", "Recovery refused: move all original restore target matrices to this host.");
        provider.add("command.neoecoae.storage_recover.previous_binding", " Replaced empty domain %s.");
        provider.add("command.neoecoae.storage_recover.retained_cells", " %s non-empty matrices remain mounted as ordinary storage.");
        provider.add("command.neoecoae.storage_recover.revoked", "This host lost its binding to domain %s after a forced recovery.");
        provider.add("command.neoecoae.storage_recover.not_found", "No saved infinite storage domain exists for UUID %s.");
        provider.add("command.neoecoae.storage_recover.occupied", "Recovery refused: the host must have a healthy domain with no pending transfers. To switch UUIDs, empty the current domain first.");
        provider.add("command.neoecoae.storage_recover.select_host", "Right-click a formed L9 storage host to recover the domain.");
        provider.add("command.neoecoae.storage_recover.success", "Infinite storage recovered: %s");
        provider.add("command.neoecoae.storage_recover.unhealthy", "Recovery refused: resolve storage data, persistence, or unfinished transfer problems and retry.");
        provider.add("command.neoecoae.storage_force_recover.select_host", "Right-click a formed L9 storage host to recover the domain.");
        provider.add("command.neoecoae.storage_force_recover.success", "Infinite storage force recovered: %s");
        provider.add("command.neoecoae.storage_force_recover.invalid_host", "Specify or right-click a formed L9 storage host.");
        provider.add(
                "command.neoecoae.workstation.settings",
                "Large workstation temperature = %s, ignore upgrade cards = %s"
        );
        provider.add(
                "command.neoecoae.workstation.save_failed",
                "Could not save large workstation settings. Check the server log."
        );

        provider.add("item.neoecoae.dev_resource_generator", "Dev Random Resource Generator / Cell");
        provider.add("neoecoae.configuration.keyReuse", "AE key reuse");
        provider.add("neoecoae.configuration.keyReuse.tooltip", "Local cache settings. Value equality and saved inventories remain compatible.");
        provider.add("neoecoae.configuration.keyReuse.enabled", "Reuse keys without extra data");
        provider.add("neoecoae.configuration.keyReuse.enabled.tooltip", "Reuse immutable keys for resources without extra components or NBT. Resources with additional data keep their original factory behavior.");

        provider.add("gui.neoecoae.smart_cooling.target", "Target temperature (0-99%)");
        provider.add("gui.neoecoae.smart_cooling.control", "Automatic temperature control, target %s%%; configure by right-clicking the controller");
        provider.add("gui.neoecoae.smart_cooling.status", "Temperature: %s%% | %s");
        provider.add("gui.neoecoae.smart_cooling.running", "Automatic cooling requested");
        provider.add("gui.neoecoae.smart_cooling.standby", "Standby");
        provider.add("gui.neoecoae.smart_cooling.heating", "Heating to target");
        provider.add("gui.neoecoae.smart_cooling.cooling", "Cooling to target");
        provider.add("gui.neoecoae.smart_cooling.holding", "Holding target");
        provider.add("gui.neoecoae.smart_cooling.unformed", "Waiting for a formed workstation");
        provider.add("gui.neoecoae.smart_cooling.coolant_mode", "Coolant mode: pipe or ME supply");
        provider.add("gui.neoecoae.smart_cooling.title", "Smart Cooling Controller");
        provider.add("gui.neoecoae.smart_cooling.temperature_info", "Temperature");
        provider.add("gui.neoecoae.smart_cooling.coolant_info", "Coolant");
        provider.add("gui.neoecoae.smart_cooling.current_label", "Current");
        provider.add("gui.neoecoae.smart_cooling.target_short", "Target");
        provider.add("gui.neoecoae.smart_cooling.buffer_label", "Buffer");
        provider.add("gui.neoecoae.smart_cooling.use_label", "Usage");
        provider.add("gui.neoecoae.workstation.power_priority.ae", "Power priority: AE, then FE");
        provider.add("gui.neoecoae.workstation.power_priority.fe", "Power priority: FE, then AE");
        provider.add("gui.neoecoae.workstation.power_priority.title", "Power priority");
        provider.add("gui.neoecoae.workstation.interface_title", "Workstation");
        provider.add("gui.neoecoae.workstation.power_priority.peak", "Peak usage");
        provider.add("gui.neoecoae.workstation.power_priority.network_fe", "Network FE total");
        provider.add("gui.neoecoae.workstation.power_priority.network_ae", "Network AE total");
        provider.add("gui.neoecoae.workstation.power_priority.primary", "Primary");
        provider.add("gui.neoecoae.workstation.power_priority.backup", "Backup");
        provider.add("gui.neoecoae.workstation.power_priority.fallback_hint", "Use the selected source first; the backup automatically covers any shortfall.");
        provider.add("gui.neoecoae.workstation.power_priority.switch_hint", "Left-click to switch");
        provider.add("gui.neoecoae.workstation.power_priority.hint", "Left-click to switch. The other source covers any shortfall. All four top sockets accept AE2 connections and FE input.");
        provider.add("gui.neoecoae.smart_cooling.subtitle", "Workstation Thermal Control");
        provider.add("gui.neoecoae.smart_cooling.badge.offline", "Offline");
        provider.add("gui.neoecoae.smart_cooling.badge.disabled", "Off");
        provider.add("gui.neoecoae.smart_cooling.badge.active", "Active");
        provider.add("gui.neoecoae.smart_cooling.badge.alert", "Alert");
        provider.add("gui.neoecoae.smart_cooling.target_label", "Target temperature");
        provider.add("gui.neoecoae.smart_cooling.target_range", "Range %s–%s");
        provider.add("gui.neoecoae.smart_cooling.range_min", "%s · Min");
        provider.add("gui.neoecoae.smart_cooling.range_max", "%s · Max");
        provider.add("gui.neoecoae.smart_cooling.target_value", "Target: %s");
        provider.add("gui.neoecoae.smart_cooling.current", "Current: %s");
        provider.add("gui.neoecoae.smart_cooling.decrease", "Lower target");
        provider.add("gui.neoecoae.smart_cooling.increase", "Raise target");
        provider.add("gui.neoecoae.smart_cooling.step_hint", "Click: ±1, Shift-click: ±10");
        provider.add("gui.neoecoae.smart_cooling.bar_hint", "Click or drag to set the target");
        provider.add("gui.neoecoae.smart_cooling.status_title", "Status");
        provider.add("gui.neoecoae.smart_cooling.disabled", "Temperature control off");
        provider.add("gui.neoecoae.smart_cooling.unformed_hint", "Runs once the structure forms");
        provider.add("gui.neoecoae.smart_cooling.buffer_title", "Coolant");
        provider.add("gui.neoecoae.smart_cooling.buffer_amount", "%s mB");
        provider.add("gui.neoecoae.smart_cooling.buffer_target", "of %s mB");
        provider.add("gui.neoecoae.smart_cooling.buffer_hint", "Refills the marked coolant from ME every 10 seconds, up to %s mB");
        provider.add("gui.neoecoae.smart_cooling.marked_coolant", "Marked coolant");
        provider.add("gui.neoecoae.smart_cooling.unmarked", "Supply or mark coolant");
        provider.add("gui.neoecoae.smart_cooling.mark_hint", "Right-click with a fluid container, or drag coolant from JEI/EMI. Empty left-click clears the mark. No fluid is consumed. Old stock returns to ME before switching; overheat recovery requires marking cryotheum.");
        provider.add("gui.neoecoae.smart_cooling.energy", "Energy per tick");
        provider.add("gui.neoecoae.smart_cooling.energy_value", "%s AE/t");
        provider.add("gui.neoecoae.smart_cooling.coolant_use", "Coolant use");
        provider.add("gui.neoecoae.smart_cooling.coolant_value", "%s mB/t");
        provider.add("gui.neoecoae.smart_cooling.notes_desc", "Heats and cools to the target and holds it, even when idle. Higher heat load uses more coolant.");
        provider.add("gui.neoecoae.smart_cooling.notes_warning", "Mark coolant in the top-right slot. Keep power and output space available.");
        provider.add("gui.neoecoae.smart_cooling.help", "Heats and cools to target, including idle. Costs 100,000 AE/t and at least 300 mB/t coolant; heat raises fluid use. Needs power, coolant and output space.");
        provider.add("tooltip.neoecoae.bulk.deprecated", "Deprecated");
        provider.add("tooltip.neoecoae.bulk.moved", "Functionality moved to the Digital Singularity Item Storage Matrix");
        provider.add("tooltip.neoecoae.bulk.compression", "Compression: %s");
        provider.add("tooltip.neoecoae.bulk.compression_enabled", "Enabled");
        provider.add("tooltip.neoecoae.bulk.compression_requires_marker", "Mark resources to enable");
        provider.add("tooltip.neoecoae.bulk.used_types", "Resource types used: %s / %s");
        provider.add("tooltip.neoecoae.bulk.capacity", "Unlimited quantity; %s / %s marked resource types");
        provider.add("tooltip.neoecoae.bulk.configure", "25 resource types; an ECO Bulk Expansion Card expands this to 50");
        provider.add("tooltip.neoecoae.bulk.legacy_configure", "Legacy single-resource bulk matrix; all forms of one compression chain share its marker");
        provider.add("tooltip.neoecoae.bulk.crafting", "Built-in compression; an ECO Storage System provides virtual conversion patterns");
        provider.add("tooltip.neoecoae.bulk.pending", "Crafting outputs are preserved on this disk and waiting for network storage");
        provider.add("tooltip.neoecoae.bulk.recipe_changed", "%s historical entries can only be recovered as their original base items until their recipes are restored");
        provider.add("gui.neoecoae.big_order.reason.output_storage", "Waiting for output storage");
        provider.add("gui.neoecoae.big_order.reason.child_incomplete", "Incomplete segment; further planning stopped");
        provider.add("gui.neoecoae.big_order.planning", "Planning");
        provider.add("gui.neoecoae.big_order.running_child", "Running segment");
        provider.add("gui.neoecoae.big_order.waiting_materials", "Waiting for materials");
        provider.add("gui.neoecoae.big_order.waiting_capacity", "Waiting for capacity");
        provider.add("gui.neoecoae.big_order.completed", "Completed");
        provider.add("gui.neoecoae.big_order.cancelled", "Cancelled");
        provider.add("gui.neoecoae.big_order.failed", "Failed");
        provider.add("gui.neoecoae.big_order.reason.capacity", "CPU capacity unavailable");
        provider.add("gui.neoecoae.big_order.reason.materials", "Missing materials");
        provider.add("gui.neoecoae.big_order.reason.source_unavailable", "Waiting for network or requesting player");
        provider.add("gui.neoecoae.big_order.reason.planner_busy", "Planner busy");
        provider.add("gui.neoecoae.big_order.reason.planning_failed", "Planning failed");
        provider.add("gui.neoecoae.big_order.total", "Total %s");
        provider.add("gui.neoecoae.big_order.requested", "Requested: %s");
        provider.add("gui.neoecoae.big_order.done", "Completed %s");
        provider.add("gui.neoecoae.big_order.remaining", "Remaining %s");
        provider.add("gui.neoecoae.big_order.child", "Segment %s · remaining %s");
        provider.add("gui.neoecoae.big_order.requires_cpu", "BigInt orders require an ECO CPU");
        provider.add("gui.neoecoae.big_order.single_task", "ECO CPU: execute the complete order as one task");
        provider.add("gui.neoecoae.craft_error.force_order", "Force order");
        provider.add("gui.neoecoae.craft_error.supply_warning", "Materials unavailable. Forcing waits for supply.");
        provider.add("gui.neoecoae.craft_error.supply_hint", "The ECO CPU will collect materials as they arrive. Without supply, the order may wait indefinitely.");
        provider.add("gui.neoecoae.craft_error.supply_gap", "Current shortfall: %s");
        provider.add("gui.neoecoae.craft_error.shortfall", "Not extracted this attempt: %s");
        provider.add("gui.neoecoae.craft_error.meaning", "The actual extraction fell short. This is the unextracted remainder, not total network stock.");
        provider.add("gui.neoecoae.craft_error.unknown_cause", "AE2 did not report the underlying cause. Possible causes to check:");
        provider.add("gui.neoecoae.craft_error.stock_changed", "- Stock changed: another task, machine, or player took the material after planning.");
        provider.add("gui.neoecoae.craft_error.storage_offline", "- Storage became unavailable: disconnected device, missing channel, power loss, or removed cell.");
        provider.add("gui.neoecoae.craft_error.extraction_blocked", "- Extraction denied: permissions, output filters, locked storage, or a third-party storage rule.");
        provider.add("gui.neoecoae.craft_error.transfer_limit", "- Storage returned only part of the request: per-call transfer limits or large-amount compatibility issues.");
        provider.add("gui.neoecoae.craft_error.retry", "Retry: submit the same plan again after restoring material access.");
        provider.add("gui.neoecoae.craft_error.replan", "Back: recalculate using current stock. This page reports only the first failed material.");
        provider.add("gui.neoecoae.crafting_report.exact_incomplete", "Execution plan incomplete; see CPU details");
        provider.add("gui.neoecoae.crafting_report.supply_insufficient", "Available supply cannot cover this order");
        provider.add("gui.neoecoae.crafting_report.optimizing", "Background optimization");
        provider.add("gui.neoecoae.crafting_report.optimization_paused", "Current plan retained; further optimization is incomplete");
        provider.add("gui.neoecoae.crafting_report.optimization_finished", "Route optimization finished");
        provider.add("gui.neoecoae.storage_interface.ignore_creative.on", "Ignore creative cell input: On");
        provider.add("gui.neoecoae.storage_interface.ignore_creative.off", "Ignore creative cell input: Off");
        provider.add("gui.neoecoae.storage_interface.ignore_creative.description", "Input mode only: skip resources whose stored amount does not change after extraction");
        provider.add("tooltip.neoecoae.big_order.requires_cpu", "This order uses an extended quantity; an idle, online ECO crafting CPU is required");
        provider.add("gui.neoecoae.import_jei_bookmarks", "★");
        provider.add("gui.neoecoae.import_jei_bookmarks.tooltip", "Import all EMI/JEI bookmarks into the component configuration");
        provider.add("gui.neoecoae.storage_interface.exclude_storage_bus.on", "Exclude storage bus containers: On");
        provider.add("gui.neoecoae.storage_interface.exclude_storage_bus.off", "Exclude storage bus containers: Off");
        provider.add("gui.neoecoae.storage_interface.exclude_storage_bus.description", "Input and output modes: skip storage exposed through ME storage buses");
        GuiLangs.accept(provider);
        addOptionalStorageNames(provider);
        ConfigLangs.accept(provider);
        provider.add("gui.neoecoae.crafting.ui.batch_parallel", "Batch");
        provider.add("gui.neoecoae.crafting.smart_doubling", "ECO Smart Doubling");
        provider.add("gui.neoecoae.processing.scope", "Associated machine cycles; not whole-order progress. Machines may be shared.");
        provider.add("gui.neoecoae.processing.aggregate", "Bar: time-weighted progress of all associated machine cycles.");
        provider.add("gui.neoecoae.processing.progress_unavailable", "Machine cycle progress is not available yet; the progress track remains unfilled.");
        provider.add("gui.neoecoae.processing.awaiting_dispatch", "Waiting for this step to be dispatched; the progress track fills when its machine starts.");
        provider.add("gui.neoecoae.processing.page", "Details %s / %s · Shift + wheel to change page");
        provider.add("gui.neoecoae.processing.recipe", "Recipe: %s");
        provider.add("gui.neoecoae.processing.reason", "Reason: %s");
        provider.add("gui.neoecoae.processing.unloaded", "Chunk or dimension unloaded");
        provider.add("gui.neoecoae.processing.unformed", "Multiblock structure is not formed");
        provider.add("gui.neoecoae.processing.machine_open_unavailable", "Cannot open the machine UI. Check that the machine is loaded and in your dimension.");
        provider.add("gui.neoecoae.processing.action.stop", "Stop this processing step");
        provider.add("gui.neoecoae.processing.action.resume", "Resume this processing step");
        provider.add("gui.neoecoae.processing.stop_hint", "Stops future dispatch; accepted batches continue and dependent steps wait. Co-products of the same pattern stop together.");
        provider.add("gui.neoecoae.processing.step_stopped", "Further dispatch for this step is stopped (right-click to resume)");
        provider.add("gui.neoecoae.processing.no_permission", "You do not have permission to modify this pattern or crafting task.");
        provider.add("gui.neoecoae.processing.already_dispatched", "This step is fully dispatched; accepted machine batches continue.");
        provider.add("gui.neoecoae.crafting.mode_switch_blocked", "Cannot change overclocking or cooling while running");
        provider.add("gui.neoecoae.crafting.ui.recipe_slots", "Slots");
        provider.add("tooltip.neoecoae.infinite_component.unlock", "Install 64 components and 12 eligible empty L9 matrices to enable infinite storage");
        provider.add("gui.ae2.ConfirmCraftCpuStatus", "Storage: %s; Co-Processing Units: %s");
        provider.add("gui.ae2.ConfirmCraftNoCpu", "Storage: N/A; Co-Processing Units: N/A");
        provider.add("gui.neoecoae.crafting.cycle_planning.off", "Cycle Planning: Disabled");
        provider.add("gui.neoecoae.crafting.cycle_planning.on", "Cycle Planning: Enabled");
        provider.add("gui.neoecoae.force_start", "Force Start");
        provider.add("tooltip.neoecoae.storage.bulk_unresolved", "%s bulk entries are preserved but unavailable. Restore missing items or the original recipes before recovery.");
        provider.add("gui.neoecoae.storage.mega_filter.cutoff", "Compression display: %s");
        provider.add("gui.neoecoae.storage.mega_filter.cutoff_hint", "Shift + left-click raises, Shift + right-click lowers the compression display; the marker changes too");
        provider.add("gui.neoecoae.storage.mega_filter.duplicate_chain", "This compression chain is already configured in another marking slot of this storage host");
        provider.add("gui.neoecoae.storage.mega_filter.not_compressible", "This item cannot be used as a bulk storage marker");
        provider.add("gui.neoecoae.storage.bulk_marker.raise", "Raise one level");
        provider.add("gui.neoecoae.storage.bulk_marker.lower", "Lower one level");
        provider.add("gui.neoecoae.storage.bulk_marker.remove", "Remove marker");
        provider.add("gui.neoecoae.storage.bulk_marker.occupied", "Empty this resource's entire compression chain from the disk before removing its marker");
        provider.add("jade.neoecoae.overclock_status", "Theoretical / Effective Overclock: %d/%d");
        provider.add("tooltip.neoecoae.force_start", "Ignore missing materials and submit the crafting job");

        // jade
        provider.add("config.jade.plugin_neoecoae.eco_drive", "ECO Drive");
        provider.add("config.jade.plugin_neoecoae.eco_computation_drive", "ECO Computation Drive");
        provider.add("config.jade.plugin_neoecoae.eco_computation_system", "ECO Computation System");
        provider.add("config.jade.plugin_neoecoae.eco_crafting_worker", "ECO Crafting Worker");
        provider.add("config.jade.plugin_neoecoae.eco_crafting_system", "ECO Crafting System");
        provider.add("config.jade.plugin_neoecoae.eco_storage_interface", "ECO Storage Interface");
        provider.add("config.jade.plugin_neoecoae.eco_storage_system", "ECO Storage System");
        provider.add("config.jade.plugin_neoecoae.large_workstation_current_inputs", "Large Workstation Current Inputs");
        provider.add("jade.neoecoae.large_workstation.current_inputs", "Current inputs:");
        provider.add("jade.neoecoae.large_workstation.current_inputs.empty", "Current inputs: empty");
        provider.add("config.jade.plugin_neoecoae.large_workstation_core", "Large Workstation Core");
        provider.add("jade.neoecoae.large_workstation.temperature", "Temperature: %s");
        provider.add("jade.neoecoae.large_workstation.parallel", "Parallel: %s / %s");
        provider.add("jade.neoecoae.large_workstation.energy", "Power draw: %s");
        provider.add("jade.neoecoae.large_workstation.recipe", "Recipe: %s");
        provider.add("jade.neoecoae.large_workstation.recipe.none", "None");
        provider.add("config.jade.plugin_neoecoae.smart_cooling_module", "Smart Cooling Module");
        provider.add("jade.neoecoae.smart_cooling.target", "Target temperature: %s");

        provider.add("jade.neoecoae.drive_mounted", "ECO Drive Mounted");
        provider.add("jade.neoecoae.drive_status.conflicting_owner", "Storage matrix unavailable: Matrix ID is already in use");
        provider.add("jade.neoecoae.drive_status.empty", "Storage matrix: Empty");
        provider.add("jade.neoecoae.drive_status.full", "Storage matrix: Capacity full");
        provider.add("jade.neoecoae.drive_status.in_use", "Storage matrix: In use");
        provider.add("jade.neoecoae.drive_status.infinite", "Storage matrix: Used by infinite storage");
        provider.add("jade.neoecoae.drive_status.migration", "Storage matrix: Awaiting legacy storage reconciliation");
        provider.add("jade.neoecoae.drive_status.no_cell", "No storage matrix installed");
        provider.add("jade.neoecoae.drive_status.offline", "Storage matrix: Drive offline");
        provider.add("jade.neoecoae.drive_status.types_full", "Storage matrix: Type limit reached");
        provider.add("jade.neoecoae.drive_status.unavailable", "Storage matrix unavailable: Storage data is missing or not writable");
        provider.add("jade.neoecoae.drive_status.unmounted", "Storage matrix: Not mounted");
        provider.add("jade.neoecoae.drive_unmounted", "ECO Drive Unmounted");
        provider.add("jade.neoecoae.storage_matrix_tier_too_high", "Storage matrix tier exceeds host tier");
        provider.add("jade.neoecoae.computation_cell_tier_too_high", "Computation cell tier exceeds host tier");
        provider.add("jade.neoecoae.worker_threads", "Threads: %d/%d");
        provider.add("jade.neoecoae.worker_network_x2", "Connected to %d Network Exchange x2 host(s)");
        provider.add("jade.neoecoae.worker_network_x8", "Connected to %d Network Exchange x8 host(s)");
        provider.add("jade.neoecoae.worker_capacity_formula", "Capacity formula: %s");
        provider.add("jade.neoecoae.overclocked", "Overclock Enabled");
        provider.add("jade.neoecoae.overclock_disabled", "Overclock Disabled");
        provider.add("jade.neoecoae.activeCooling", "Active Cooling Enabled");
        provider.add("jade.neoecoae.active_cooling_disabled", "Active Cooling Disabled");
        provider.add("jade.neoecoae.coolant", "Coolant %s");
        provider.add("jade.neoecoae.coolant_max_overclock", "Coolant Max Overclock: %d");
        provider.add("jade.neoecoae.coolant_max_overclock.none", "Coolant Max Overclock: None");
        provider.add("jade.neoecoae.network_composition", "Network: %1$d %2$s+%3$d %4$s");
        provider.add("jade.neoecoae.normal_switch", "normal exchange(s)");
        provider.add("jade.neoecoae.high_energy_switch", "high-energy exchange(s)");
        provider.add("jade.neoecoae.total_crafting_capacity", "Total Crafting Capacity: %s");
        provider.add("jade.neoecoae.crafting_capacity", "Crafting Capacity: %s");
        provider.add("jade.neoecoae.fast_planner.enabled", "ECO Fast Planning Enabled");
        provider.add("jade.neoecoae.fast_planner.disabled", "ECO Fast Planning Disabled");
        provider.add("jade.neoecoae.cycle_planning.enabled", "ECO Cycle Planning Enabled");
        provider.add("jade.neoecoae.cycle_planning.disabled", "ECO Cycle Planning Disabled");

        provider.add("neoecoae.tooltip.upload_pattern", "Upload Pattern into available ECO Crafting System");

        provider.add("category.neoecoae.cooling", "Cooling");
        provider.add("category.neoecoae.cooling.coolant", "Coolant: %d");
        provider.add("category.neoecoae.cooling.max_overclock", "Max Overclock: %d");
        provider.add("category.neoecoae.multiblock", "ECO Multiblock Info");
        provider.add("category.neoecoae.integrated_working_station", "Integrated Working Station");

        provider.add("cell_type.neoecoae.matter", "Matter");
        provider.add("cell_type.neoecoae.mega_matter", "MEGA Matter");
        provider.add("cell_type.neoecoae.radioactive_chemical", "Radioactive Chemical");
        provider.add("item.neoecoae.eco_matter_cell_housing", "ECO Storage Matrix Housing (Matter)");
        provider.add("item.neoecoae.eco_matter_cell_16m", "ECO - LE4 Storage Matrix (Matter)");
        provider.add("item.neoecoae.eco_matter_cell_64m", "ECO - LE6 Storage Matrix (Matter)");
        provider.add("item.neoecoae.eco_matter_cell_256m", "ECO - LE9 Storage Matrix (Matter)");
        provider.add("item.neoecoae.eco_radioactive_chemical_cell_housing", "ECO Storage Matrix Housing (Radioactive Chemical)");
        provider.add("item.neoecoae.eco_radioactive_chemical_cell_16m", "ECO - LE4 Storage Matrix (Radioactive Chemical)");
        provider.add("item.neoecoae.eco_radioactive_chemical_cell_64m", "ECO - LE6 Storage Matrix (Radioactive Chemical)");
        provider.add("item.neoecoae.eco_radioactive_chemical_cell_256m", "ECO - LE9 Storage Matrix (Radioactive Chemical)");
        provider.add("item.neoecoae.mega_matter_cell_housing", "ECO MEGA Storage Matrix Housing (Matter)");
        provider.add("item.neoecoae.eco_mega_matter_cell_4g", "ECO - LE9 Storage Matrix (Mega Matter)");
        provider.add("cell_type.neoecoae.complex_omni", "Complex Omni");
        provider.add("cell_type.neoecoae.lightning", "Lightning");
        provider.add("cell_type.neoecoae.data", "Data");
        provider.add("cell_type.neoecoae.mega_chemical", "MEGA Chemical");
        provider.add("cell_type.neoecoae.mega_energy", "MEGA Energy");
        provider.add("cell_type.neoecoae.mega_fluid", "MEGA Fluid");
        provider.add("cell_type.neoecoae.mega_item", "MEGA Item");
        provider.add("cell_type.neoecoae.omni", "Omni");
        provider.add("cell_type.neoecoae.quantum_omni", "Quantum Omni");
        provider.add("cell_type.neoecoae.spent_nuclear_waste", "Spent Nuclear Waste");
        provider.add("block.neoecoae.large_integrated_working_station", "Large Integrated Working Station");
        provider.add("item.neoecoae.eco_mana_cell_housing", "ECO Mana Storage Matrix Housing");
        provider.add("item.neoecoae.eco_mana_storage_cell_16m", "ECO - LE4 Mana Storage Matrix");
        provider.add("item.neoecoae.eco_mana_storage_cell_64m", "ECO - LE6 Mana Storage Matrix");
        provider.add("item.neoecoae.eco_mana_storage_cell_256m", "ECO - LE9 Mana Storage Matrix");
        provider.add("item.neoecoae.eco_data_cell_housing", "ECO Storage Matrix Housing (Data)");
        provider.add("item.neoecoae.eco_data_storage_cell_16m", "ECO - LE4 Storage Matrix (Data)");
        provider.add("item.neoecoae.eco_data_storage_cell_64m", "ECO - LE6 Storage Matrix (Data)");
        provider.add("item.neoecoae.eco_data_storage_cell_256m", "ECO - LE9 Storage Matrix (Data)");
        provider.add("cell_type.neoecoae.mega_mana", "MEGA Mana");
        provider.add("item.neoecoae.mega_mana_cell_housing", "ECO MEGA Storage Matrix Housing (Mana)");
        provider.add("item.neoecoae.eco_mega_mana_cell_4g", "ECO - LE9 Storage Matrix (Mega Mana)");
        provider.add("item.neoecoae.eco_mega_item_cell_16m", "ECO - LE4 Storage Matrix (Mega Item)");
        provider.add("item.neoecoae.eco_mega_item_cell_64m", "ECO - LE6 Storage Matrix (Mega Item)");
        provider.add("item.neoecoae.eco_mega_fluid_cell_16m", "ECO - LE4 Storage Matrix (Mega Fluid)");
        provider.add("item.neoecoae.eco_mega_fluid_cell_64m", "ECO - LE6 Storage Matrix (Mega Fluid)");
        provider.add("item.neoecoae.eco_mega_energy_cell_16m", "ECO - LE4 Storage Matrix (Mega Energy)");
        provider.add("item.neoecoae.eco_mega_energy_cell_64m", "ECO - LE6 Storage Matrix (Mega Energy)");
        provider.add("item.neoecoae.eco_mega_chemical_cell_16m", "ECO - LE4 Storage Matrix (Mega Chemical)");
        provider.add("item.neoecoae.eco_mega_chemical_cell_64m", "ECO - LE6 Storage Matrix (Mega Chemical)");
        provider.add("item.neoecoae.eco_mega_air_cell_16m", "ECO - LE4 Storage Matrix (Mega Air)");
        provider.add("item.neoecoae.eco_mega_air_cell_64m", "ECO - LE6 Storage Matrix (Mega Air)");
        provider.add("item.neoecoae.eco_mega_experience_cell_16m", "ECO - LE4 Storage Matrix (Mega Experience)");
        provider.add("item.neoecoae.eco_mega_experience_cell_64m", "ECO - LE6 Storage Matrix (Mega Experience)");
        provider.add("item.neoecoae.eco_mega_soul_cell_16m", "ECO - LE4 Storage Matrix (Mega Soul)");
        provider.add("item.neoecoae.eco_mega_soul_cell_64m", "ECO - LE6 Storage Matrix (Mega Soul)");
        provider.add("item.neoecoae.eco_mega_mana_cell_16m", "ECO - LE4 Storage Matrix (Mega Mana)");
        provider.add("item.neoecoae.eco_mega_mana_cell_64m", "ECO - LE6 Storage Matrix (Mega Mana)");
        provider.add("item.neoecoae.eco_mega_source_cell_16m", "ECO - LE4 Storage Matrix (Mega Source)");
        provider.add("item.neoecoae.eco_mega_source_cell_64m", "ECO - LE6 Storage Matrix (Mega Source)");
        provider.add("tooltip.neoecoae.megacells.4g", "4 GiB storage capacity");
        provider.add("tooltip.neoecoae.megacells.empty_only", "Only an empty storage matrix can be disassembled");
        provider.add("tooltip.neoecoae.megacells.storage_type", "MEGA storage type: %s");

        provider.add("emi.category.neoecoae.multiblock", "ECO Multiblock Info");
        provider.add("emi.category.neoecoae.integrated_working_station", "Integrated Working Station");
        provider.add("emi.category.neoecoae.cooling", "Cooling");
        provider.add("tag.item.ae2.inscriber_presses", "Inscriber Presses");
        provider.add("tag.item.ae2.metal_ingots", "Metal Ingots");
        provider.add("tag.item.c.budding_blocks", "Budding Blocks");
        provider.add("tag.item.c.clusters", "Crystal Clusters");
        provider.add("tag.item.c.dusts.aluminum", "Aluminum Dusts");
        provider.add("tag.item.c.dusts.aluminum_alloy", "Aluminum Alloy Dusts");
        provider.add("tag.item.c.dusts.black_tungsten_alloy", "Black Tungsten Alloy Dusts");
        provider.add("tag.item.c.dusts.energized_crystal", "Energized Crystal Dusts");
        provider.add("tag.item.c.dusts.energized_fluix_crystal", "Energized Fluix Crystal Dusts");
        provider.add("tag.item.c.dusts.tungsten", "Tungsten Dusts");
        provider.add("tag.item.c.gems.energized_crystal", "Energized Crystals");
        provider.add("tag.item.c.gems.energized_fluix_crystal", "Energized Fluix Crystals");
        provider.add("tag.item.c.ingots.aluminum", "Aluminum Ingots");
        provider.add("tag.item.c.ingots.aluminum_alloy", "Aluminum Alloy Ingots");
        provider.add("tag.item.c.ingots.black_tungsten_alloy", "Black Tungsten Alloy Ingots");
        provider.add("tag.item.c.ingots.tungsten", "Tungsten Ingots");
        provider.add("tag.item.c.ores.aluminum", "Aluminum Ores");
        provider.add("tag.item.c.ores.tungsten", "Tungsten Ores");
        provider.add("tag.item.c.raw_materials.aluminum", "Raw Aluminum");
        provider.add("tag.item.c.raw_materials.tungsten", "Raw Tungsten");
        provider.add("tag.item.c.storage_blocks.aluminum", "Aluminum Storage Blocks");
        provider.add("tag.item.c.storage_blocks.aluminum_alloy", "Aluminum Alloy Storage Blocks");
        provider.add("tag.item.c.storage_blocks.black_tungsten_alloy", "Black Tungsten Alloy Storage Blocks");
        provider.add("tag.item.c.storage_blocks.energized_crystal", "Energized Crystal Storage Blocks");
        provider.add("tag.item.c.storage_blocks.energized_fluix_crystal", "Energized Fluix Crystal Storage Blocks");
        provider.add("tag.item.c.storage_blocks.raw_aluminum", "Raw Aluminum Storage Blocks");
        provider.add("tag.item.c.storage_blocks.raw_tungsten", "Raw Tungsten Storage Blocks");
        provider.add("tag.item.c.storage_blocks.tungsten", "Tungsten Storage Blocks");
        provider.add("tag.item.c.tools.mining_tool", "Mining Tools");
        provider.add("tag.item.neoecoae.crystal_ingot_base", "Crystal Ingot Base");
        provider.add("tag.item.neoecoae.superconductive_ingot_base", "Superconductive Ingot Base");

        provider.add("tooltip.neoecoae.holdshift", "Hold [Shift] to show more info");
        provider.add("tooltip.neoecoae.max_lenth", "Maximum length of structure: %d");
        provider.add("tooltip.neoecoae.pattern.verified_normal", "Verified: normal pattern");
        provider.add("tooltip.neoecoae.pattern.verified_smithing_stonecutting", "Verified: smithing/stonecutting recipe");
        provider.add("tooltip.neoecoae.pattern.verified_durability", "Verified: durability pattern");
        provider.add("tooltip.neoecoae.pattern.verified_self_growing", "Verified: self-growing pattern");
        provider.add("tooltip.neoecoae.pattern.verified_special_nbt", "Verified: special NBT pattern");

        provider.add("tooltip.neoecoae.storage_system", "The core of the storage subsystem");
        addLangs(provider, "tooltip.neoecoae.storage_dirve",
            "Can drive storage matrix",
            "The drivable storage matrix tier depends on the storage subsystem host controller"
        );
        provider.add("tooltip.neoecoae.storage.infinite_component_locked", "Unresolved legacy component data");
        provider.add("tooltip.neoecoae.storage.infinite_member_locked", "This matrix has unresolved legacy domain ownership evidence");
        provider.add("gui.neoecoae.storage.members_missing", "Need %s more qualified storage matrices");
        provider.add("gui.neoecoae.storage.members_return", "Please insert them again");
        provider.add("jade.neoecoae.storage.infinite_enabled", "Infinite storage enabled");
        provider.add("jade.neoecoae.drive_status.independent", "Independent storage; not included in infinite migration");
        provider.add("jade.neoecoae.drive_status.transferring", "Storage matrix: Waiting for or undergoing infinite migration");
        provider.add("jade.neoecoae.drive_status.transfer_blocked", "Storage matrix: Infinite migration blocked; inventory protected");
        provider.add("jade.neoecoae.infinite.requirements", "Qualified matrices: %s/%s · Infinite components: %s/%s");
        provider.add("jade.neoecoae.infinite.paused", "Infinite storage paused; domain retained");
        provider.add("tooltip.neoecoae.storage.infinite_required", "Matrix is needed for the infinite storage threshold or an active transfer.");
        provider.add("tooltip.neoecoae.storage.persistence_failed", "Storage data could not be saved; cell extraction is temporarily locked.");
        provider.add("tooltip.neoecoae.storage.missing_entries", "Retained resource entries with missing registrations: %s");
        provider.add("tooltip.neoecoae.storage.infinite_migration_locked", "This matrix has unresolved legacy transfer evidence");
        provider.add("tooltip.neoecoae.infinite_component.header", "Infinite Storage: Activation Requirements");
        provider.add("tooltip.neoecoae.infinite_component.components",
            "Component slots: 64 infinite storage components in the storage host");
        provider.add("tooltip.neoecoae.infinite_component.matrices",
            "Drives: 12 eligible empty L9 storage matrices in the same formed host");
        provider.add("tooltip.neoecoae.storage.infinite_member", "Slot occupied by the infinite domain");
        provider.add("tooltip.neoecoae.infinite_resource.contents", "Infinite supply: Water / Cobblestone / Lava");
        provider.add("tooltip.neoecoae.infinite_resource.unbounded", "Can be extracted directly by the ME network and never runs out");
        provider.add("tooltip.neoecoae.infinite_resource.sink", "Accepts only the three listed resources; inserted resources are destroyed");
        provider.add("tooltip.neoecoae.infinite_sand.contents", "Infinite supply: Sand");
        provider.add("tooltip.neoecoae.infinite_sand.sink", "Accepts only sand; inserted sand is destroyed");
        provider.add("infuse_type.neoecoae.milk", "Milk");
        provider.add("gui.neoecoae.storage.status.degraded", "Infinite storage data needs repair");
        provider.add("gui.neoecoae.storage.status.recovery", "Infinite storage is temporarily read-only");
        provider.add("gui.neoecoae.storage.status.unavailable", "Infinite storage is unavailable");

        provider.add("tooltip.neoecoae.crafting_system", "The core of the crafting subsystem");
        provider.add("tooltip.neoecoae.large_integrated_working_station",
            "256 base parallel, x1 recipe energy. Temperature mode can be disabled in server config");
        provider.add("tooltip.neoecoae.large_integrated_working_station.water", "Water: 16,384 parallel in coolant mode; temperature mode requires 20%");
        provider.add("tooltip.neoecoae.large_integrated_working_station.sodium", "Sodium: 65,536 parallel in coolant mode; temperature mode requires 50%");
        provider.add("tooltip.neoecoae.large_integrated_working_station.cryotheum", "Cryotheum: 262,144 parallel in coolant mode; temperature mode requires 80%");
        provider.add("tooltip.neoecoae.large_integrated_working_station.coolant_tick", "100 mB/t: temperature mode cools while paused; coolant mode consumes only for advancing overclocked work");
        provider.add("tooltip.neoecoae.crafting_parallels", "Parallel core provides parallel count to the crafting subsystem");
        provider.add("tooltip.neoecoae.max_parallel_count", "Max parallel count +%d");
        provider.add("tooltip.neoecoae.overclocked", "When enabling overclocking:");
        provider.add("tooltip.neoecoae.active_cooling", "When enabling active cooling:");
        provider.add("tooltip.neoecoae.clear_negative_effect", "Clear the negative effects of overclocking");

        addLangs(provider, "tooltip.neoecoae.crafting_worker",
            "ECO - FX Worker is the main part of the crafting subsystem",
            "ECO - FX Worker can store 32 crafting jobs, processing 1 crafting job per crafting"
        );
        addLangs(provider, "tooltip.neoecoae.fx_monitor_core",
            "ECO - FX Monitor Core includes a ME-style crafting monitor",
            "Displays the crafting jobs handled by the FX crafting subsystem"
        );
        provider.add("tooltip.neoecoae.crafting_jobs_l4", "Store Crafting Jobs: x%d [L4]");
        provider.add("tooltip.neoecoae.crafting_jobs_l6", "Store Crafting Jobs: x%d [L6]");
        provider.add("tooltip.neoecoae.crafting_jobs_l9", "Store Crafting Jobs: x%d [L9]");
        provider.add("tooltip.neoecoae.power_multiply_l4", "Power Multiply: x%d [L4]");
        provider.add("tooltip.neoecoae.power_multiply_l6", "Power Multiply: x%d [L6]");
        provider.add("tooltip.neoecoae.power_multiply_l9", "Power Multiply: x%d [L9]");

        addLangs(provider, "tooltip.neoecoae.crafting_pattern_bus",
            "ECO - FD Smart Pattern Bus is the main part of the crafting subsystem",
            "Each bus can store 63 patten",
            "When encoding patten on the ME Encoding Terminal, you can use the adjacent button to quickly upload them"
        );

        provider.add("tooltip.neoecoae.computation_system", "The core of the computation subsystem");
        addLangs(provider, "tooltip.neoecoae.computation_system_desc",
            "The computation subsystem introduces virtual Crafting Processors (vCPUs):",
            "The host provides only one vCPU to the ME network at a time, with capacity equal to all currently available bytes in the subsystem",
            "When a user assigns a crafting task to a vCPU, the host automatically adjusts the vCPU's byte allocation to the task's requirements before assigning it to a Threading Core",
            "New vCPUs can be allocated continuously until the total allocated vCPUs reach the max thread count",
            "vCPUs are immediately destroyed when the crafting task completes and all items are returned"
        );

        addLangs(provider, "tooltip.neoecoae.computation_drive",
            "Can drive flash crystal matrix",
                "The drivable flash crystal matrix tier depends on the computation subsystem host controller"
        );
        addLangs(provider, "tooltip.neoecoae.computation_threading_core",
            "Threading Core is the main part of the computation subsystem, providing thread count to the host controller",
            "Threads determine the maximum virtual CPUs for the computation subsystem",
            "When destroyed, compressed CPU data will be directly saved to the dropped item"
        );
        provider.add("tooltip.neoecoae.max_thread_count", "Max thread count +%d");
        addLangs(provider, "tooltip.neoecoae.computation_parallel_core",
            "Parallel Core provides parallel count to the computation subsystem",
            "Parallel count increases the processing numbers per crafting task for all threading cores"
        );
        provider.add("tooltip.neoecoae.computation_cell", "Provides %s bytes to the computation subsystem");
        provider.add("tooltip.neoecoae.computation_cell.install",
            "Right-click a computation subsystem host to install directly");

        provider.add("neoecoae.classic_pack", "Neo ECO AE Extension Classic Textures");
        provider.add("neoecoae.unknow_cell_type", "Unknown cell type");

        provider.add("tooltip.neoecoae.budding_energized_crystal_block", "Obtained by striking Budding Certus Quartz with lightning");
    }

    // Datagen normally runs without the optional storage mods. Keep their names in every language pack.
    private static void addOptionalStorageNames(RegistrateLangProvider provider) {
        provider.add("item.neoecoae.eco_lightning_cell_housing", "ECO Lightning Storage Matrix Housing");
        provider.add("item.neoecoae.eco_lightning_cell_16m", "ECO - LE4 Storage Matrix (Lightning)");
        provider.add("item.neoecoae.eco_lightning_cell_64m", "ECO - LE6 Storage Matrix (Lightning)");
        provider.add("item.neoecoae.eco_lightning_cell_256m", "ECO - LE9 Storage Matrix (Lightning)");
        provider.add("cell_type.neoecoae.air", "Air");
        provider.add("item.neoecoae.eco_air_cell_housing", "ECO Storage Matrix Housing (Air)");
        provider.add("item.neoecoae.eco_air_cell_16m", "ECO - LE1 Storage Matrix (Air)");
        provider.add("item.neoecoae.eco_air_cell_64m", "ECO - LE2 Storage Matrix (Air)");
        provider.add("item.neoecoae.eco_air_cell_256m", "ECO - LE3 Storage Matrix (Air)");
        provider.add("cell_type.neoecoae.experience", "Experience");
        provider.add("item.neoecoae.eco_experience_cell_housing", "ECO Storage Matrix Housing (Experience)");
        provider.add("item.neoecoae.eco_experience_cell_16m", "ECO - LE1 Storage Matrix (Experience)");
        provider.add("item.neoecoae.eco_experience_cell_64m", "ECO - LE2 Storage Matrix (Experience)");
        provider.add("item.neoecoae.eco_experience_cell_256m", "ECO - LE3 Storage Matrix (Experience)");
        provider.add("cell_type.neoecoae.soul", "Soul");
        provider.add("item.neoecoae.eco_soul_cell_housing", "ECO Storage Matrix Housing (Soul)");
        provider.add("item.neoecoae.eco_soul_cell_16m", "ECO - LE1 Storage Matrix (Soul)");
        provider.add("item.neoecoae.eco_soul_cell_64m", "ECO - LE2 Storage Matrix (Soul)");
        provider.add("item.neoecoae.eco_soul_cell_256m", "ECO - LE3 Storage Matrix (Soul)");
        provider.add("cell_type.neoecoae.stress", "Stress");
        provider.add("item.neoecoae.eco_stress_cell_housing", "ECO Storage Matrix Housing (Stress)");
        provider.add("item.neoecoae.eco_stress_cell_16m", "ECO - LE4 Storage Matrix (Stress)");
        provider.add("item.neoecoae.eco_stress_cell_64m", "ECO - LE6 Storage Matrix (Stress)");
        provider.add("item.neoecoae.eco_stress_cell_256m", "ECO - LE9 Storage Matrix (Stress)");
        provider.add("cell_type.neoecoae.bigger_ae2_item", "Bigger AE2 Item");
        provider.add("cell_type.neoecoae.bigger_ae2_fluid", "Bigger AE2 Fluid");
        provider.add("cell_type.neoecoae.bigger_ae2_chemical", "Bigger AE2 Chemical");
        provider.add("cell_type.neoecoae.bigger_ae2_fe", "Bigger AE2 FE");
        provider.add("cell_type.neoecoae.bigger_ae2_experience", "Bigger AE2 Experience");
        provider.add("cell_type.neoecoae.bigger_ae2_source", "Bigger AE2 Source");
        provider.add("item.neoecoae.eco_quantum_item_storage_cell", "ECO - L6 Quantum Storage Matrix (Item)");
        provider.add("item.neoecoae.eco_quantum_fluid_storage_cell", "ECO - L6 Quantum Storage Matrix (Fluid)");
        provider.add("item.neoecoae.eco_quantum_chemical_storage_cell", "ECO - L6 Quantum Storage Matrix (Chemical)");
        provider.add("item.neoecoae.eco_quantum_fe_storage_cell", "ECO - L6 Quantum Storage Matrix (FE)");
        provider.add("item.neoecoae.eco_quantum_experience_storage_cell", "ECO - L6 Quantum Storage Matrix (Experience)");
        provider.add("item.neoecoae.eco_quantum_source_storage_cell", "ECO - L6 Quantum Storage Matrix (Source)");
        provider.add("item.neoecoae.eco_digital_singularity_item_storage_cell", "ECO - L9 Digital Singularity Storage Matrix (Item)");
        provider.add("item.neoecoae.eco_digital_singularity_fluid_storage_cell", "ECO - L9 Digital Singularity Storage Matrix (Fluid)");
        provider.add("item.neoecoae.eco_digital_singularity_chemical_storage_cell", "ECO - L9 Digital Singularity Storage Matrix (Chemical)");
        provider.add("item.neoecoae.eco_digital_singularity_fe_storage_cell", "ECO - L9 Digital Singularity Storage Matrix (FE)");
        provider.add("item.neoecoae.eco_digital_singularity_experience_storage_cell", "ECO - L9 Digital Singularity Storage Matrix (Experience)");
        provider.add("item.neoecoae.eco_digital_singularity_source_storage_cell", "ECO - L9 Digital Singularity Storage Matrix (Source)");
        provider.add("cell_type.neoecoae.mega_air", "MEGA Air");
        provider.add("cell_type.neoecoae.mega_data", "MEGA Data");
        provider.add("cell_type.neoecoae.mega_experience", "MEGA Experience");
        provider.add("cell_type.neoecoae.mega_soul", "MEGA Soul");
        provider.add("cell_type.neoecoae.mega_stress", "MEGA Stress");
        provider.add("item.neoecoae.mega_air_cell_housing", "ECO MEGA Storage Matrix Housing (Air)");
        provider.add("item.neoecoae.mega_data_cell_housing", "ECO MEGA Storage Matrix Housing (Data)");
        provider.add("item.neoecoae.mega_experience_cell_housing", "ECO MEGA Storage Matrix Housing (Experience)");
        provider.add("item.neoecoae.mega_soul_cell_housing", "ECO MEGA Storage Matrix Housing (Soul)");
        provider.add("item.neoecoae.mega_stress_cell_housing", "ECO MEGA Storage Matrix Housing (Stress)");
        provider.add("item.neoecoae.eco_mega_air_cell_4g", "ECO - LE9 Storage Matrix (Mega Air)");
        provider.add("item.neoecoae.eco_mega_data_cell_4g", "ECO - LE9 Storage Matrix (Mega Data)");
        provider.add("item.neoecoae.eco_mega_experience_cell_4g", "ECO - LE9 Storage Matrix (Mega Experience)");
        provider.add("item.neoecoae.eco_mega_soul_cell_4g", "ECO - LE9 Storage Matrix (Mega Soul)");
        provider.add("item.neoecoae.eco_mega_stress_cell_4g", "ECO - LE9 Storage Matrix (Mega Stress)");
        provider.add("cell_type.neoecoae.mega_source", "MEGA Source");
    }

    private static void addLangs(RegistrateLangProvider provider, String key, String... langs) {
        for (int i = 0; i < langs.length; i++) {
            provider.add(key + "." + i, langs[i]);
        }
    }
}
