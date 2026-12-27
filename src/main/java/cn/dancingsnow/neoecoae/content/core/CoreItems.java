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
        REGISTRUM.addRawLang("gui.neoecoae.guide.recipe_energy", "Energy: %s");
        REGISTRUM.addRawLang("gui.neoecoae.guide.recipe_time", "Time: %s ticks (%s s)");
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
