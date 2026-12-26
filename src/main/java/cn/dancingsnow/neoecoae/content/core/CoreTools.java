package cn.dancingsnow.neoecoae.content.core;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import java.util.List;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;

/**
 * Four complete tool sets (Aluminum, Aluminum Alloy, Tungsten, Black Tungsten Alloy),
 * registered concisely with Minecraft 26.4 data-driven {@link Item.Properties} tool builders.
 */
public final class CoreTools {
    public record ToolSet(
        ItemEntry<Item> sword,
        ItemEntry<Item> pickaxe,
        ItemEntry<Item> axe,
        ItemEntry<Item> shovel,
        ItemEntry<Item> hoe
    ) {
        public List<ItemEntry<Item>> all() {
            return List.of(sword, pickaxe, axe, shovel, hoe);
        }
    }

    public static final ToolSet ALUMINUM = registerSet("aluminum", NEToolMaterials.ALUMINUM, 6.0F, -3.1F, -2.0F, -1.0F);
    public static final ToolSet ALUMINUM_ALLOY = registerSet("aluminum_alloy", NEToolMaterials.ALUMINUM_ALLOY, 6.0F, -3.1F, -2.0F, -1.0F);
    public static final ToolSet TUNGSTEN = registerSet("tungsten", NEToolMaterials.TUNGSTEN, 5.0F, -3.0F, -3.0F, 0.0F);
    public static final ToolSet BLACK_TUNGSTEN_ALLOY = registerSet("black_tungsten_alloy", NEToolMaterials.BLACK_TUNGSTEN_ALLOY, 5.0F, -3.0F, -4.0F, 0.0F);

    private CoreTools() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    private static ToolSet registerSet(
        String prefix,
        ToolMaterial material,
        float axeDamage,
        float axeSpeed,
        float hoeDamage,
        float hoeSpeed
    ) {
        ItemEntry<Item> sword = tool(prefix + "_sword", ItemTags.SWORDS, p -> p.sword(material, 3.0F, -2.4F));
        ItemEntry<Item> pickaxe = tool(prefix + "_pickaxe", ItemTags.PICKAXES, p -> p.pickaxe(material, 1.0F, -2.8F));
        ItemEntry<Item> axe = tool(prefix + "_axe", ItemTags.AXES, p -> p.axe(material, axeDamage, axeSpeed));
        ItemEntry<Item> shovel = tool(prefix + "_shovel", ItemTags.SHOVELS, p -> p.shovel(material, 1.5F, -3.0F));
        ItemEntry<Item> hoe = tool(prefix + "_hoe", ItemTags.HOES, p -> p.hoe(material, hoeDamage, hoeSpeed));
        return new ToolSet(sword, pickaxe, axe, shovel, hoe);
    }

    private static ItemEntry<Item> tool(
        String name,
        TagKey<Item> tag,
        dev.anvilcraft.lib.v2.util.nullness.NonNullUnaryOperator<Item.Properties> configurer
    ) {
        return REGISTRUM.item(name, Item::new)
            .properties(configurer)
            .tag(tag)
            .model(() -> (ctx, prov) -> prov.generateFlatItem(ctx.get(), ModelTemplates.FLAT_HANDHELD_ITEM))
            .register();
    }
}
