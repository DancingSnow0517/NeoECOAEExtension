package cn.dancingsnow.neoecoae.content;

import cn.dancingsnow.neoecoae.NeoECOAE;
import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

/**
 * Common ({@code c:*}) and mod ({@code neoecoae:*}) tag keys.
 */
public final class NETags {
    private NETags() {
    }

    public static void init() {
        NeoECOAE.REGISTRUM.addDataGenerator(ProviderType.ITEM_TAGS, prov -> {
            prov.tag(Items.CRYSTAL_INGOT_BASE).add(
                net.minecraft.world.item.Items.DIAMOND,
                net.minecraft.world.item.Items.EMERALD
            );
            prov.tag(Items.SUPERCONDUCTIVE_INGOT_BASE).add(
                net.minecraft.world.item.Items.DIAMOND,
                net.minecraft.world.item.Items.EMERALD
            );
        });
    }

    public static final class Items {
        public static final TagKey<Item> ORES = common("ores");
        public static final TagKey<Item> STORAGE_BLOCKS = common("storage_blocks");
        public static final TagKey<Item> BUDDING_BLOCKS = common("budding_blocks");
        public static final TagKey<Item> CLUSTERS = common("clusters");

        public static final TagKey<Item> IRON_DUST = common("dusts/iron");
        public static final TagKey<Item> IRON_STORAGE_BLOCK = common("storage_blocks/iron");
        public static final TagKey<Item> CERTUS_QUARTZ_DUST = common("dusts/certus_quartz");
        public static final TagKey<Item> FLUIX_DUST = common("dusts/fluix");
        public static final TagKey<Item> SKY_STONE_DUST = common("dusts/sky_stone");
        public static final TagKey<Item> FLUIX_CRYSTAL = common("gems/fluix");
        public static final TagKey<Item> SILICON = common("silicon");
        public static final TagKey<Item> AE2_SMART_DENSE_CABLE = ItemTags.create(Identifier.fromNamespaceAndPath("ae2", "smart_dense_cable"));
        public static final TagKey<Item> AE2_COVERED_DENSE_CABLE = ItemTags.create(Identifier.fromNamespaceAndPath("ae2", "covered_dense_cable"));

        public static final TagKey<Item> ALUMINUM_ORE = common("ores/aluminum");
        public static final TagKey<Item> RAW_ALUMINUM_STORAGE_BLOCK = common("storage_blocks/raw_aluminum");
        public static final TagKey<Item> ALUMINUM_STORAGE_BLOCK = common("storage_blocks/aluminum");
        public static final TagKey<Item> ALUMINUM_RAW = common("raw_materials/aluminum");
        public static final TagKey<Item> ALUMINUM_INGOT = common("ingots/aluminum");
        public static final TagKey<Item> ALUMINUM_DUST = common("dusts/aluminum");

        public static final TagKey<Item> TUNGSTEN_ORE = common("ores/tungsten");
        public static final TagKey<Item> RAW_TUNGSTEN_STORAGE_BLOCK = common("storage_blocks/raw_tungsten");
        public static final TagKey<Item> TUNGSTEN_STORAGE_BLOCK = common("storage_blocks/tungsten");
        public static final TagKey<Item> TUNGSTEN_RAW = common("raw_materials/tungsten");
        public static final TagKey<Item> TUNGSTEN_INGOT = common("ingots/tungsten");
        public static final TagKey<Item> TUNGSTEN_DUST = common("dusts/tungsten");

        public static final TagKey<Item> ALUMINUM_ALLOY_STORAGE_BLOCK = common("storage_blocks/aluminum_alloy");
        public static final TagKey<Item> ALUMINUM_ALLOY_INGOT = common("ingots/aluminum_alloy");
        public static final TagKey<Item> ALUMINUM_ALLOY_DUST = common("dusts/aluminum_alloy");

        public static final TagKey<Item> BLACK_TUNGSTEN_ALLOY_STORAGE_BLOCK = common("storage_blocks/black_tungsten_alloy");
        public static final TagKey<Item> BLACK_TUNGSTEN_ALLOY_INGOT = common("ingots/black_tungsten_alloy");
        public static final TagKey<Item> BLACK_TUNGSTEN_ALLOY_DUST = common("dusts/black_tungsten_alloy");

        public static final TagKey<Item> ENERGIZED_CRYSTAL = common("gems/energized_crystal");
        public static final TagKey<Item> ENERGIZED_CRYSTAL_DUST = common("dusts/energized_crystal");
        public static final TagKey<Item> ENERGIZED_CRYSTAL_BLOCK = common("storage_blocks/energized_crystal");

        public static final TagKey<Item> ENERGIZED_FLUIX_CRYSTAL = common("gems/energized_fluix_crystal");
        public static final TagKey<Item> ENERGIZED_FLUIX_CRYSTAL_DUST = common("dusts/energized_fluix_crystal");
        public static final TagKey<Item> ENERGIZED_FLUIX_CRYSTAL_BLOCK = common("storage_blocks/energized_fluix_crystal");

        public static final TagKey<Item> CRYSTAL_INGOT_BASE = mod("crystal_ingot_base");
        public static final TagKey<Item> SUPERCONDUCTIVE_INGOT_BASE = mod("superconductive_ingot_base");
        public static final TagKey<Item> INFINITE_CELL_COMPONENTS = mod("infinite_cell_components");

        private Items() {
        }

        private static TagKey<Item> mod(String path) {
            return ItemTags.create(NeoECOAE.id(path));
        }

        private static TagKey<Item> common(String path) {
            return ItemTags.create(Identifier.fromNamespaceAndPath("c", path));
        }
    }

    public static final class Blocks {
        public static final TagKey<Block> ORES = common("ores");
        public static final TagKey<Block> STORAGE_BLOCKS = common("storage_blocks");
        public static final TagKey<Block> BUDDING_BLOCKS = common("budding_blocks");
        public static final TagKey<Block> CLUSTERS = common("clusters");

        public static final TagKey<Block> ALUMINUM_ORE = common("ores/aluminum");
        public static final TagKey<Block> RAW_ALUMINUM_STORAGE_BLOCK = common("storage_blocks/raw_aluminum");
        public static final TagKey<Block> ALUMINUM_STORAGE_BLOCK = common("storage_blocks/aluminum");

        public static final TagKey<Block> TUNGSTEN_ORE = common("ores/tungsten");
        public static final TagKey<Block> RAW_TUNGSTEN_STORAGE_BLOCK = common("storage_blocks/raw_tungsten");
        public static final TagKey<Block> TUNGSTEN_STORAGE_BLOCK = common("storage_blocks/tungsten");

        public static final TagKey<Block> ALUMINUM_ALLOY_STORAGE_BLOCK = common("storage_blocks/aluminum_alloy");
        public static final TagKey<Block> BLACK_TUNGSTEN_ALLOY_STORAGE_BLOCK = common("storage_blocks/black_tungsten_alloy");

        public static final TagKey<Block> ENERGIZED_CRYSTAL_STORAGE_BLOCK = common("storage_blocks/energized_crystal");
        public static final TagKey<Block> ENERGIZED_FLUIX_CRYSTAL_BLOCK = common("storage_blocks/energized_fluix_crystal");

        private Blocks() {
        }

        private static TagKey<Block> common(String path) {
            return BlockTags.create(Identifier.fromNamespaceAndPath("c", path));
        }
    }

    public static final class Fluids {
        public static final TagKey<Fluid> CRYOTHEUM_SOLUTION = common("cryotheum_solution");
        public static final TagKey<Fluid> STEAM = common("steam");

        private Fluids() {
        }

        private static TagKey<Fluid> common(String path) {
            return FluidTags.create(Identifier.fromNamespaceAndPath("c", path));
        }
    }
}
