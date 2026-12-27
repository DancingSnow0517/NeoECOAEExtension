package cn.dancingsnow.neoecoae.content.core;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.items.materials.MaterialItem;
import appeng.items.materials.UpgradeCardItem;
import cn.dancingsnow.neoecoae.content.NETags;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SmithingTemplateItem;
import net.neoforged.neoforge.common.Tags;

/**
 * Phase 1A base materials, crystal/processor chain, cooling media items, upgrade templates, and cards.
 */
public final class CoreItems {
    private static final List<Identifier> TOOL_BASE_SLOT_ICONS = List.of(
        Identifier.withDefaultNamespace("container/slot/sword"),
        Identifier.withDefaultNamespace("container/slot/pickaxe"),
        Identifier.withDefaultNamespace("container/slot/axe"),
        Identifier.withDefaultNamespace("container/slot/hoe"),
        Identifier.withDefaultNamespace("container/slot/shovel")
    );
    private static final List<Identifier> INGOT_ADDITION_ICONS = List.of(
        Identifier.withDefaultNamespace("container/slot/ingot")
    );

    // Raw ores, ingots, dusts
    public static final ItemEntry<MaterialItem> IRON_DUST = material("iron_dust", NETags.Items.IRON_DUST, Tags.Items.DUSTS);
    public static final ItemEntry<MaterialItem> RAW_ALUMINUM_ORE = material("raw_aluminum_ore", NETags.Items.ALUMINUM_RAW, Tags.Items.RAW_MATERIALS);
    public static final ItemEntry<MaterialItem> ALUMINUM_INGOT = material("aluminum_ingot", NETags.Items.ALUMINUM_INGOT, Tags.Items.INGOTS);
    public static final ItemEntry<MaterialItem> ALUMINUM_DUST = material("aluminum_dust", NETags.Items.ALUMINUM_DUST, Tags.Items.DUSTS);
    public static final ItemEntry<MaterialItem> RAW_TUNGSTEN_ORE = material("raw_tungsten_ore", NETags.Items.TUNGSTEN_RAW, Tags.Items.RAW_MATERIALS);
    public static final ItemEntry<MaterialItem> TUNGSTEN_INGOT = material("tungsten_ingot", NETags.Items.TUNGSTEN_INGOT, Tags.Items.INGOTS);
    public static final ItemEntry<MaterialItem> TUNGSTEN_DUST = material("tungsten_dust", NETags.Items.TUNGSTEN_DUST, Tags.Items.DUSTS);
    public static final ItemEntry<MaterialItem> ALUMINUM_ALLOY_INGOT = material("aluminum_alloy_ingot", NETags.Items.ALUMINUM_ALLOY_INGOT, Tags.Items.INGOTS);
    public static final ItemEntry<MaterialItem> ALUMINUM_ALLOY_DUST = material("aluminum_alloy_dust", NETags.Items.ALUMINUM_ALLOY_DUST, Tags.Items.DUSTS);
    public static final ItemEntry<MaterialItem> BLACK_TUNGSTEN_ALLOY_INGOT = material("black_tungsten_alloy_ingot", NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT, Tags.Items.INGOTS);
    public static final ItemEntry<MaterialItem> BLACK_TUNGSTEN_ALLOY_DUST = material("black_tungsten_alloy_dust", NETags.Items.BLACK_TUNGSTEN_ALLOY_DUST, Tags.Items.DUSTS);

    // Energized crystal, fluix & superconductive progression
    public static final ItemEntry<MaterialItem> ENERGIZED_CRYSTAL = material("energized_crystal", NETags.Items.ENERGIZED_CRYSTAL, Tags.Items.GEMS);
    public static final ItemEntry<MaterialItem> ENERGIZED_CRYSTAL_DUST = material("energized_crystal_dust", NETags.Items.ENERGIZED_CRYSTAL_DUST, Tags.Items.DUSTS);
    public static final ItemEntry<MaterialItem> ENERGIZED_FLUIX_CRYSTAL = material("energized_fluix_crystal", NETags.Items.ENERGIZED_FLUIX_CRYSTAL, Tags.Items.GEMS);
    public static final ItemEntry<MaterialItem> ENERGIZED_FLUIX_CRYSTAL_DUST = material("energized_fluix_crystal_dust", NETags.Items.ENERGIZED_FLUIX_CRYSTAL_DUST, Tags.Items.DUSTS);
    public static final ItemEntry<MaterialItem> CRYSTAL_INGOT = material("crystal_ingot", Tags.Items.INGOTS);
    public static final ItemEntry<MaterialItem> CRYSTAL_MATRIX = material("crystal_matrix");
    public static final ItemEntry<MaterialItem> ENERGIZED_SUPERCONDUCTIVE_INGOT = material("energized_superconductive_ingot", Tags.Items.INGOTS);
    public static final ItemEntry<MaterialItem> SUPERCONDUCTING_PROCESSOR_PRESS = material("superconducting_processor_press");
    public static final ItemEntry<MaterialItem> SUPERCONDUCTING_PROCESSOR_PRINT = material("superconducting_processor_print");
    public static final ItemEntry<MaterialItem> SUPERCONDUCTING_PROCESSOR = material("superconducting_processor");

    // Cooling media & functional utility items
    public static final ItemEntry<MaterialItem> CRYOTHEUM = material("cryotheum");
    public static final ItemEntry<MaterialItem> CRYOTHEUM_CRYSTAL = material("cryotheum_crystal");
    public static final ItemEntry<MaterialItem> PHASE_CHANGE_AIR_COOLER = material("phase_change_air_cooler");
    public static final ItemEntry<UpgradeCardItem> NETWORK_PULL_CARD = REGISTRUM
        .item("network_pull_card", UpgradeCardItem::new)
        .properties(p -> p.rarity(Rarity.UNCOMMON))
        .register();

    // Smithing upgrade templates
    public static final ItemEntry<SmithingTemplateItem> ALUMINUM_ALLOY_UPGRADE_SMITHING_TEMPLATE =
        smithingTemplate("aluminum_alloy_upgrade_smithing_template", "aluminum_alloy");
    public static final ItemEntry<SmithingTemplateItem> BLACK_TUNGSTEN_ALLOY_UPGRADE_SMITHING_TEMPLATE =
        smithingTemplate("black_tungsten_alloy_upgrade_smithing_template", "black_tungsten_alloy");

    private CoreItems() {
    }

    public static void init() {
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.aluminum_alloy.applies_to", "Aluminum Equipment");
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.aluminum_alloy.ingredients", "Aluminum Alloy Ingot");
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.aluminum_alloy.base_slot_description", "Add Aluminum weapon, or tool");
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.aluminum_alloy.additions_slot_description", "Add Aluminum Alloy Ingot");
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.black_tungsten_alloy.applies_to", "Tungsten Equipment");
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.black_tungsten_alloy.ingredients", "Black Tungsten Alloy Ingot");
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.black_tungsten_alloy.base_slot_description", "Add Tungsten weapon, or tool");
        REGISTRUM.addRawLang("item.neoecoae.smithing_template.black_tungsten_alloy.additions_slot_description", "Add Black Tungsten Alloy Ingot");
        REGISTRUM.addRawLang("category.neoecoae.integrated_working_station", "Integrated Working Station");
        REGISTRUM.addRawLang("category.neoecoae.large_integrated_working_station", "Large Integrated Working Station");
        REGISTRUM.addRawLang("category.neoecoae.cooling", "Cooling");
        REGISTRUM.addRawLang("category.neoecoae.cooling.coolant", "Coolant: %s");
        REGISTRUM.addRawLang("category.neoecoae.cooling.max_overclock", "Max Overclock: %s");
        REGISTRUM.addRawLang("category.neoecoae.multiblock", "ECO Multiblock Preview");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.length", "Length: %s blocks");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.length.tooltip", "Supported length: %s - %s blocks");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.layer.all", "Layer: All");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.layer", "Layer: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.layer.tooltip", "Slice the structure layer by layer");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.cycle_hint", "Left-click: Next | Right-click: Previous");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.formed.tooltip", "Toggle Formed Preview");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.smart_cooling.on", "Smart Cooling Controller: Included");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.smart_cooling.off", "Smart Cooling Controller: Standard Casing");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.smart_cooling.tooltip", "Click to toggle the optional Smart Cooling Controller");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.formed_on", "Showing formed multiblock visuals");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.formed_off", "Showing raw block placement");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.materials_scroll", "Scroll to view all required materials");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.scope", "Values reflect this preview's current length and tier");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.parallel", "Parallel");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.max_parallel", "Max Parallel");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.memory", "Memory");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.threads", "Threads");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.speed", "Speed");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.batch", "Batch");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.workers", "Workers");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.slots", "Drives");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.energy", "Energy");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.capacity", "Capacity");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.by_cells", "By Matrices");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.structure", "Size");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.blocks", "Blocks");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.materials", "Types");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.computation_help", "Total co-processors and CPU threads for this configuration");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.memory_help", "Max computation storage when filled with matching Flash Crystal Matrices");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.speed_help", "Estimated peak crafting throughput under active cooling and overclock");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.batch_help", "%s crafts per FX × %s FX workers");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.storage_help", "Install ECO Storage Matrices in drives to provide ME storage");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.energy_help", "Internal AE energy buffer provided by ECO Energy Cells");
        REGISTRUM.addRawLang("gui.neoecoae.multiblock.preview.info.workstation_help", "Parallel crafting capacity scales with coolant/heat tier up to 262,144");
        REGISTRUM.addRawLang("gui.neoecoae.guide.recipe_energy", "Energy: %s");
        REGISTRUM.addRawLang("gui.neoecoae.guide.recipe_time", "Time: %s ticks (%s s)");

        // Jade plugin toggles & HUD lines
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.eco_storage_system", "ECO Storage System");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.eco_drive", "ECO Storage Drive");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.eco_storage_interface", "ECO Storage Interface");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.eco_crafting_system", "ECO Crafting System");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.eco_crafting_worker", "ECO Crafting Worker");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.eco_computation_system", "ECO Computation System");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.eco_computation_drive", "ECO Computation Drive");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.large_workstation_core", "Large Workstation Core");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.large_workstation_active_tasks", "Large Workstation Tasks");
        REGISTRUM.addRawLang("config.jade.plugin_neoecoae.smart_cooling_module", "Smart Cooling Controller");

        REGISTRUM.addRawLang("jade.neoecoae.storage.infinite_enabled", "Infinite Storage Active");
        REGISTRUM.addRawLang("jade.neoecoae.storage_matrix_tier_too_high", "Storage Matrix tier exceeds host");
        REGISTRUM.addRawLang("jade.neoecoae.drive_mounted", "Drive Mounted");
        REGISTRUM.addRawLang("jade.neoecoae.drive_unmounted", "Drive Unmounted");
        REGISTRUM.addRawLang("jade.neoecoae.storage_interface.input", "Mode: Input");
        REGISTRUM.addRawLang("jade.neoecoae.storage_interface.output", "Mode: Output");
        REGISTRUM.addRawLang("jade.neoecoae.overclocked", "Overclock: Enabled");
        REGISTRUM.addRawLang("jade.neoecoae.overclock_disabled", "Overclock: Disabled");
        REGISTRUM.addRawLang("jade.neoecoae.active_cooling", "Active Cooling: Enabled");
        REGISTRUM.addRawLang("jade.neoecoae.active_cooling_disabled", "Active Cooling: Disabled");
        REGISTRUM.addRawLang("jade.neoecoae.coolant", "Coolant: %s");
        REGISTRUM.addRawLang("jade.neoecoae.coolant_max_overclock", "Coolant Max Overclock: %s");
        REGISTRUM.addRawLang("jade.neoecoae.coolant_max_overclock.none", "Coolant Max Overclock: None");
        REGISTRUM.addRawLang("jade.neoecoae.normal_switch", "Standard");
        REGISTRUM.addRawLang("jade.neoecoae.high_energy_switch", "High-Energy");
        REGISTRUM.addRawLang("jade.neoecoae.network_composition", "Switches: %s %s / %s %s");
        REGISTRUM.addRawLang("jade.neoecoae.total_crafting_capacity", "Total Batch Capacity: %s");
        REGISTRUM.addRawLang("jade.neoecoae.crafting_capacity", "Per-FX Batch Capacity: %s");
        REGISTRUM.addRawLang("jade.neoecoae.worker_capacity_formula", "Formula: %s");
        REGISTRUM.addRawLang("jade.neoecoae.fast_planner.enabled", "Fast Planner: Enabled");
        REGISTRUM.addRawLang("jade.neoecoae.fast_planner.disabled", "Fast Planner: Disabled");
        REGISTRUM.addRawLang("jade.neoecoae.cycle_planning.enabled", "Cycle Planning: Enabled");
        REGISTRUM.addRawLang("jade.neoecoae.cycle_planning.disabled", "Cycle Planning: Disabled");
        REGISTRUM.addRawLang("jade.neoecoae.computation_cell_tier_too_high", "Flash Crystal Matrix tier exceeds host");
        REGISTRUM.addRawLang("jade.neoecoae.computation_drive.bytes", "Computation Storage: %s");
        REGISTRUM.addRawLang("jade.neoecoae.large_workstation.temperature", "Temperature: %s");
        REGISTRUM.addRawLang("jade.neoecoae.large_workstation.recipe", "Current Output: %s");
        REGISTRUM.addRawLang("jade.neoecoae.large_workstation.recipe.none", "Idle");
        REGISTRUM.addRawLang("jade.neoecoae.large_workstation.parallel", "Parallelism: %s / %s");
        REGISTRUM.addRawLang("jade.neoecoae.large_workstation.active_tasks", "Active Tasks");
        REGISTRUM.addRawLang("jade.neoecoae.large_workstation.active_tasks.empty", "No active tasks");
        REGISTRUM.addRawLang("jade.neoecoae.smart_cooling.target", "Target Temperature: %s");
    }

    @SafeVarargs
    private static ItemEntry<MaterialItem> material(String name, TagKey<Item>... tags) {
        var builder = REGISTRUM.item(name, MaterialItem::new);
        if (tags.length > 0) {
            builder.tag(tags);
        }
        return builder.register();
    }

    private static ItemEntry<SmithingTemplateItem> smithingTemplate(String name, String keyPrefix) {
        return REGISTRUM.item(name, props -> new SmithingTemplateItem(
                Component.translatable("item.neoecoae.smithing_template." + keyPrefix + ".applies_to").withStyle(ChatFormatting.BLUE),
                Component.translatable("item.neoecoae.smithing_template." + keyPrefix + ".ingredients").withStyle(ChatFormatting.BLUE),
                Component.translatable("item.neoecoae.smithing_template." + keyPrefix + ".base_slot_description"),
                Component.translatable("item.neoecoae.smithing_template." + keyPrefix + ".additions_slot_description"),
                TOOL_BASE_SLOT_ICONS,
                INGOT_ADDITION_ICONS,
                props
            ))
            .register();
    }
}
