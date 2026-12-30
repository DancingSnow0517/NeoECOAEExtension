package cn.dancingsnow.neoecoae.content.core;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.decorative.solid.CertusQuartzClusterBlock;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.BuddingEnergizedCrystalBlock;
import cn.dancingsnow.neoecoae.content.NETags;
import dev.anvilcraft.lib.v2.registrum.providers.loot.RegistrumBlockLootTables;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import dev.anvilcraft.lib.v2.util.nullness.NonNullSupplier;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.model.ModelTemplate;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import net.minecraft.world.level.storage.loot.functions.ApplyExplosionDecay;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue;
import org.jspecify.annotations.Nullable;

/**
 * Phase 1A base blocks: ores, metal/alloy storage blocks, machine casings, and energized crystal blocks.
 */
public final class CoreBlocks {
    private static final TextureSlot CASING_BASE_SLOT = TextureSlot.create("base");
    private static final ModelTemplate CASING_TEMPLATE = new ModelTemplate(
        Optional.of(NeoECOAE.id("block/casing_base")),
        Optional.empty(),
        CASING_BASE_SLOT,
        TextureSlot.PARTICLE
    );

    // Ores & metal/alloy storage blocks
    public static final BlockEntry<Block> ALUMINUM_ORE = ore(
        "aluminum_ore", BlockTags.NEEDS_IRON_TOOL, NETags.Blocks.ALUMINUM_ORE, NETags.Items.ALUMINUM_ORE,
        () -> CoreItems.RAW_ALUMINUM_ORE.get()
    );
    public static final BlockEntry<Block> RAW_ALUMINUM_BLOCK = storageBlock(
        "raw_aluminum_block", () -> Blocks.RAW_IRON_BLOCK, BlockTags.NEEDS_IRON_TOOL,
        NETags.Blocks.RAW_ALUMINUM_STORAGE_BLOCK, NETags.Items.RAW_ALUMINUM_STORAGE_BLOCK
    );
    public static final BlockEntry<Block> ALUMINUM_BLOCK = storageBlock(
        "aluminum_block", () -> Blocks.IRON_BLOCK, BlockTags.NEEDS_IRON_TOOL,
        NETags.Blocks.ALUMINUM_STORAGE_BLOCK, NETags.Items.ALUMINUM_STORAGE_BLOCK
    );

    public static final BlockEntry<Block> TUNGSTEN_ORE = ore(
        "tungsten_ore", BlockTags.NEEDS_DIAMOND_TOOL, NETags.Blocks.TUNGSTEN_ORE, NETags.Items.TUNGSTEN_ORE,
        () -> CoreItems.RAW_TUNGSTEN_ORE.get()
    );
    public static final BlockEntry<Block> RAW_TUNGSTEN_BLOCK = storageBlock(
        "raw_tungsten_block", () -> Blocks.RAW_IRON_BLOCK, BlockTags.NEEDS_DIAMOND_TOOL,
        NETags.Blocks.RAW_TUNGSTEN_STORAGE_BLOCK, NETags.Items.RAW_TUNGSTEN_STORAGE_BLOCK
    );
    public static final BlockEntry<Block> TUNGSTEN_BLOCK = storageBlock(
        "tungsten_block", () -> Blocks.IRON_BLOCK, BlockTags.NEEDS_IRON_TOOL,
        NETags.Blocks.TUNGSTEN_STORAGE_BLOCK, NETags.Items.TUNGSTEN_STORAGE_BLOCK
    );

    public static final BlockEntry<Block> ALUMINUM_ALLOY_BLOCK = storageBlock(
        "aluminum_alloy_block", () -> Blocks.IRON_BLOCK, BlockTags.NEEDS_IRON_TOOL,
        NETags.Blocks.ALUMINUM_ALLOY_STORAGE_BLOCK, NETags.Items.ALUMINUM_ALLOY_STORAGE_BLOCK
    );
    public static final BlockEntry<Block> BLACK_TUNGSTEN_ALLOY_BLOCK = storageBlock(
        "black_tungsten_alloy_block", () -> Blocks.IRON_BLOCK, BlockTags.NEEDS_IRON_TOOL,
        NETags.Blocks.BLACK_TUNGSTEN_ALLOY_STORAGE_BLOCK, NETags.Items.BLACK_TUNGSTEN_ALLOY_STORAGE_BLOCK
    );

    // Decorative/structural machine casings
    public static final BlockEntry<Block> ALUMINUM_ALLOY_CASING = casing("aluminum_alloy_casing", null);
    public static final BlockEntry<Block> CRYOGENIC_ALUMINUM_ALLOY_CASING =
        casing("cryogenic_aluminum_alloy_casing", "Cryogenic Aluminum Alloy Machine Casing");
    public static final BlockEntry<Block> BLACK_TUNGSTEN_ALLOY_CASING = casing("black_tungsten_alloy_casing", null);

    // Energized crystal & superconductive blocks
    public static final BlockEntry<Block> ENERGIZED_CRYSTAL_BLOCK = storageBlock(
        "energized_crystal_block", () -> Blocks.QUARTZ_BLOCK, BlockTags.NEEDS_STONE_TOOL,
        NETags.Blocks.ENERGIZED_CRYSTAL_STORAGE_BLOCK, NETags.Items.ENERGIZED_CRYSTAL_BLOCK
    );
    public static final BlockEntry<Block> ENERGIZED_FLUIX_CRYSTAL_BLOCK = storageBlock(
        "energized_fluix_crystal_block", () -> Blocks.QUARTZ_BLOCK, BlockTags.NEEDS_STONE_TOOL,
        NETags.Blocks.ENERGIZED_FLUIX_CRYSTAL_BLOCK, NETags.Items.ENERGIZED_FLUIX_CRYSTAL_BLOCK
    );
    public static final BlockEntry<Block> ENERGIZED_SUPERCONDUCTIVE_BLOCK = REGISTRUM
        .block("energized_superconductive_block", Block::new)
        .initialProperties(() -> Blocks.QUARTZ_BLOCK)
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL, NETags.Blocks.STORAGE_BLOCKS)
        .item()
        .tag(NETags.Items.STORAGE_BLOCKS)
        .build()
        .register();

    // Budding energized crystal blocks (declared from lowest to highest so degradation targets resolve cleanly)
    public static final BlockEntry<BuddingEnergizedCrystalBlock> DAMAGED_BUDDING_ENERGIZED_CRYSTAL =
        buddingBlock("damaged_budding_energized_crystal", ENERGIZED_CRYSTAL_BLOCK::get, true);
    public static final BlockEntry<BuddingEnergizedCrystalBlock> CHIPPED_BUDDING_ENERGIZED_CRYSTAL =
        buddingBlock("chipped_budding_energized_crystal", DAMAGED_BUDDING_ENERGIZED_CRYSTAL::get, true);
    public static final BlockEntry<BuddingEnergizedCrystalBlock> FLAWED_BUDDING_ENERGIZED_CRYSTAL =
        buddingBlock("flawed_budding_energized_crystal", CHIPPED_BUDDING_ENERGIZED_CRYSTAL::get, true);
    public static final BlockEntry<BuddingEnergizedCrystalBlock> FLAWLESS_BUDDING_ENERGIZED_CRYSTAL =
        buddingBlock("flawless_budding_energized_crystal", null, false);

    // Energized crystal buds & full cluster
    public static final BlockEntry<CertusQuartzClusterBlock> SMALL_ENERGIZED_CRYSTAL_BUD =
        crystalCluster("small_energized_crystal_bud", 3, 4, BlockSoundSets.SMALL_AMETHYST_BUD, 1, false);
    public static final BlockEntry<CertusQuartzClusterBlock> MEDIUM_ENERGIZED_CRYSTAL_BUD =
        crystalCluster("medium_energized_crystal_bud", 4, 3, BlockSoundSets.MEDIUM_AMETHYST_BUD, 2, false);
    public static final BlockEntry<CertusQuartzClusterBlock> LARGE_ENERGIZED_CRYSTAL_BUD =
        crystalCluster("large_energized_crystal_bud", 5, 3, BlockSoundSets.LARGE_AMETHYST_BUD, 3, false);
    public static final BlockEntry<CertusQuartzClusterBlock> ENERGIZED_CRYSTAL_CLUSTER =
        crystalCluster("energized_crystal_cluster", 7, 3, BlockSoundSets.AMETHYST_CLUSTER, 4, true);

    private CoreBlocks() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    private static BlockEntry<Block> ore(
        String name,
        TagKey<Block> miningTier,
        TagKey<Block> blockTag,
        TagKey<Item> itemTag,
        Supplier<Item> rawDrop
    ) {
        return REGISTRUM.block(name, Block::new)
            .initialProperties(() -> Blocks.IRON_ORE)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, miningTier, blockTag, NETags.Blocks.ORES)
            .loot((prov, block) -> prov.add(block, prov.createOreDrop(block, rawDrop.get())))
            .item()
            .tag(itemTag, NETags.Items.ORES)
            .build()
            .register();
    }

    private static BlockEntry<Block> storageBlock(
        String name,
        NonNullSupplier<? extends Block> baseProps,
        TagKey<Block> miningTier,
        TagKey<Block> blockTag,
        TagKey<Item> itemTag
    ) {
        return REGISTRUM.block(name, Block::new)
            .initialProperties(baseProps)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, miningTier, blockTag, NETags.Blocks.STORAGE_BLOCKS)
            .item()
            .tag(itemTag, NETags.Items.STORAGE_BLOCKS)
            .build()
            .register();
    }

    private static BlockEntry<Block> casing(String name, @Nullable String customLang) {
        var builder = REGISTRUM.block(name, Block::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.noOcclusion().requiresCorrectToolForDrops())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .blockstate(() -> (ctx, prov) -> {
                Material material = new Material(prov.modLoc("block/" + ctx.getName()));
                TextureMapping mapping = new TextureMapping()
                    .put(CASING_BASE_SLOT, material)
                    .put(TextureSlot.PARTICLE, material);
                Identifier modelId = CASING_TEMPLATE.create(ctx.get(), mapping, prov.modelOutput);
                prov.blockStateOutput.accept(
                    BlockModelGenerators.createSimpleBlock(ctx.get(), BlockModelGenerators.plainVariant(modelId))
                );
            });
        if (customLang != null) {
            builder.lang(customLang);
        }
        return builder.simpleItem().register();
    }

    private static BlockEntry<BuddingEnergizedCrystalBlock> buddingBlock(
        String name,
        @Nullable Supplier<? extends Block> degradedTarget,
        boolean silkTouchPreservesSelf
    ) {
        return REGISTRUM.block(name, p -> new BuddingEnergizedCrystalBlock(p, degradedTarget))
            .initialProperties(() -> Blocks.QUARTZ_BLOCK)
            .properties(p -> p.randomTicks().mapColor(MapColor.COLOR_CYAN))
            .loot((prov, block) -> {
                if (silkTouchPreservesSelf && degradedTarget != null) {
                    prov.add(block, prov.createSingleItemTableWithSilkTouch(block, degradedTarget.get()));
                } else {
                    // Flawless budding energized crystal intentionally degrades to flawed even with silk touch.
                    prov.add(block, prov.createSingleItemTable(FLAWED_BUDDING_ENERGIZED_CRYSTAL.get()));
                }
            })
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL, NETags.Blocks.BUDDING_BLOCKS)
            .item()
            .tag(NETags.Items.BUDDING_BLOCKS)
            .build()
            .register();
    }

    private static BlockEntry<CertusQuartzClusterBlock> crystalCluster(
        String name,
        int height,
        int aabbOffset,
        ResourceKey<BlockSoundSet> sound,
        int lightLevel,
        boolean fullCluster
    ) {
        return REGISTRUM.block(name, p -> new CertusQuartzClusterBlock(height, aabbOffset, p))
            .initialProperties(() -> Blocks.AMETHYST_CLUSTER)
            .properties(p -> p.sound(sound).lightLevel(state -> lightLevel))
            .blockstate(() -> (ctx, prov) -> {
                prov.createCrystalCluster(ctx.get());
                prov.registerSimpleFlatItemModel(ctx.get());
            })
            .loot((prov, block) -> {
                if (fullCluster) {
                    addClusterLoot(prov, block);
                } else {
                    prov.add(block, prov.createSingleItemTableWithSilkTouch(block, CoreItems.ENERGIZED_CRYSTAL_DUST.get()));
                }
            })
            .tag(NETags.Blocks.CLUSTERS, BlockTags.MINEABLE_WITH_PICKAXE)
            .item()
            .tag(NETags.Items.CLUSTERS)
            .model(() -> NonNullBiConsumer.noop())
            .build()
            .register();
    }

    private static void addClusterLoot(RegistrumBlockLootTables prov, Block block) {
        var fortune = prov.getRegistries().lookup(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE);
        prov.add(
            block,
            prov.createSilkTouchDispatchTable(
                block,
                LootItem.lootTableItem(CoreItems.ENERGIZED_CRYSTAL.get())
                    .apply(SetItemCountFunction.setCount(Holder.direct(new ConstantValue(4))))
                    .apply(ApplyBonusCount.addUniformBonusCount(fortune))
                    .apply(ApplyExplosionDecay.explosionDecay())
            )
        );
    }
}
