package cn.dancingsnow.neoecoae.data.worldgen;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.data.worldgen.placement.PlacementUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * End-stone Aluminum and Tungsten ore generation registered through Registrum's datapack provider.
 */
public final class NEWorldgen {
    public static final ResourceKey<Feature> ORE_ALUMINUM = featureKey("ore_aluminum");
    public static final ResourceKey<Feature> ORE_ALUMINUM_SMALL = featureKey("ore_aluminum_small");
    public static final ResourceKey<Feature> ORE_TUNGSTEN = featureKey("ore_tungsten");
    public static final ResourceKey<Feature> ORE_TUNGSTEN_SMALL = featureKey("ore_tungsten_small");

    public static final ResourceKey<PlacedFeature> PLACED_ORE_ALUMINUM = placedKey("ore_aluminum");
    public static final ResourceKey<PlacedFeature> PLACED_ORE_ALUMINUM_SMALL = placedKey("ore_aluminum_small");
    public static final ResourceKey<PlacedFeature> PLACED_ORE_TUNGSTEN = placedKey("ore_tungsten");
    public static final ResourceKey<PlacedFeature> PLACED_ORE_TUNGSTEN_SMALL = placedKey("ore_tungsten_small");

    public static final ResourceKey<BiomeModifier> ORE_END =
        ResourceKey.create(NeoForgeRegistries.Keys.BIOME_MODIFIERS, NeoECOAE.id("ore_end"));

    private NEWorldgen() {
    }

    public static void init() {
        var initializer = NeoECOAE.REGISTRUM.getDataGenInitializer();
        initializer.add(Registries.FEATURE, NEWorldgen::bootstrapFeatures);
        initializer.add(Registries.PLACED_FEATURE, NEWorldgen::bootstrapPlacedFeatures);
        initializer.add(NeoForgeRegistries.Keys.BIOME_MODIFIERS, NEWorldgen::bootstrapBiomeModifiers);
    }

    public static void bootstrapFeatures(BootstrapContext<Feature> context) {
        BlockMatchTest endStone = new BlockMatchTest(Blocks.END_STONE);
        context.register(ORE_ALUMINUM, new OreFeature(endStone, CoreBlocks.ALUMINUM_ORE.getDefaultState(), 9));
        context.register(ORE_ALUMINUM_SMALL, new OreFeature(endStone, CoreBlocks.ALUMINUM_ORE.getDefaultState(), 4));
        context.register(ORE_TUNGSTEN, new OreFeature(endStone, CoreBlocks.TUNGSTEN_ORE.getDefaultState(), 9));
        context.register(ORE_TUNGSTEN_SMALL, new OreFeature(endStone, CoreBlocks.TUNGSTEN_ORE.getDefaultState(), 4));
    }

    public static void bootstrapPlacedFeatures(BootstrapContext<PlacedFeature> context) {
        HolderGetter<Feature> lookup = context.lookup(Registries.FEATURE);
        PlacementUtils.register(context, PLACED_ORE_ALUMINUM, lookup.getOrThrow(ORE_ALUMINUM),
            orePlacement(60, 60, 256));
        PlacementUtils.register(context, PLACED_ORE_ALUMINUM_SMALL, lookup.getOrThrow(ORE_ALUMINUM_SMALL),
            orePlacement(10, 10, 70));
        PlacementUtils.register(context, PLACED_ORE_TUNGSTEN, lookup.getOrThrow(ORE_TUNGSTEN),
            orePlacement(60, 60, 256));
        PlacementUtils.register(context, PLACED_ORE_TUNGSTEN_SMALL, lookup.getOrThrow(ORE_TUNGSTEN_SMALL),
            orePlacement(10, 10, 70));
    }

    public static void bootstrapBiomeModifiers(BootstrapContext<BiomeModifier> context) {
        HolderGetter<Biome> biomes = context.lookup(Registries.BIOME);
        HolderGetter<PlacedFeature> placed = context.lookup(Registries.PLACED_FEATURE);
        context.register(ORE_END, new BiomeModifiers.AddFeaturesBiomeModifier(
            HolderSet.direct(
                biomes.getOrThrow(Biomes.THE_END),
                biomes.getOrThrow(Biomes.END_HIGHLANDS),
                biomes.getOrThrow(Biomes.END_MIDLANDS),
                biomes.getOrThrow(Biomes.SMALL_END_ISLANDS),
                biomes.getOrThrow(Biomes.END_BARRENS)
            ),
            HolderSet.direct(
                placed.getOrThrow(PLACED_ORE_ALUMINUM),
                placed.getOrThrow(PLACED_ORE_ALUMINUM_SMALL),
                placed.getOrThrow(PLACED_ORE_TUNGSTEN),
                placed.getOrThrow(PLACED_ORE_TUNGSTEN_SMALL)
            ),
            GenerationStep.Decoration.UNDERGROUND_ORES
        ));
    }

    private static List<PlacementModifier> orePlacement(int count, int minY, int maxY) {
        return List.of(
            CountPlacement.of(count),
            InSquarePlacement.spread(),
            HeightRangePlacement.triangle(VerticalAnchor.absolute(minY), VerticalAnchor.absolute(maxY)),
            BiomeFilter.biome()
        );
    }

    private static ResourceKey<Feature> featureKey(String id) {
        return ResourceKey.create(Registries.FEATURE, NeoECOAE.id(id));
    }

    private static ResourceKey<PlacedFeature> placedKey(String id) {
        return ResourceKey.create(Registries.PLACED_FEATURE, NeoECOAE.id(id));
    }
}
