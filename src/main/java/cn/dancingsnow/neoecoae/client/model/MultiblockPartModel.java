package cn.dancingsnow.neoecoae.client.model;

import cn.dancingsnow.neoecoae.NeoECOAE;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import net.neoforged.neoforge.client.model.generators.blockstate.CustomBlockStateModelBuilder;
import net.neoforged.neoforge.client.model.generators.blockstate.UnbakedMutator;
import org.jspecify.annotations.Nullable;

/**
 * Pure NeoForge {@link DynamicBlockStateModel} for formed multiblock controllers and hidden structural
 * parts: during normal chunk meshing it renders {@code formed} (or nothing when omitted for hidden
 * casings/hatches/interfaces covered by the controller's unified model), and during
 * {@link BlockBreakingRenderState} it always renders the single-block {@code breaking} model so mining
 * cracks appear cleanly on the exact block being mined.
 */
public final class MultiblockPartModel implements DynamicBlockStateModel {
    private final @Nullable BlockStateModelPart formedPart;
    private final BlockStateModelPart breakingPart;

    public MultiblockPartModel(@Nullable BlockStateModelPart formedPart, BlockStateModelPart breakingPart) {
        this.formedPart = formedPart;
        this.breakingPart = breakingPart;
    }

    @Override
    public Material.Baked particleMaterial() {
        return formedPart != null ? formedPart.particleMaterial() : breakingPart.particleMaterial();
    }

    @Override
    public @BakedQuad.MaterialFlags int materialFlags() {
        return formedPart != null ? formedPart.materialFlags() : 0;
    }

    @Override
    public void collectParts(
        BlockAndTintGetter level,
        BlockPos pos,
        BlockState state,
        RandomSource random,
        List<BlockStateModelPart> parts
    ) {
        if (level instanceof BlockBreakingRenderState) {
            parts.add(breakingPart);
        } else if (formedPart != null) {
            parts.add(formedPart);
        }
    }

    public static MultiVariant formedVariant(Identifier formedModel, Identifier breakingModel) {
        return MultiVariant.of(
            new CustomBlockStateModelBuilder.Simple(
                new Unbaked(Optional.of(new Variant(formedModel)), new Variant(breakingModel))
            )
        );
    }

    public static MultiVariant hiddenVariant(Identifier breakingModel) {
        return MultiVariant.of(
            new CustomBlockStateModelBuilder.Simple(
                new Unbaked(Optional.empty(), new Variant(breakingModel))
            )
        );
    }

    public static PropertyDispatch<UnbakedMutator> horizontalFacingDispatch(EnumProperty<Direction> facingProp) {
        return PropertyDispatch.modifyUnbaked(facingProp).generate(facing -> {
            VariantMutator mutator = switch (facing) {
                case EAST -> BlockModelGenerators.Y_ROT_90;
                case SOUTH -> BlockModelGenerators.Y_ROT_180;
                case WEST -> BlockModelGenerators.Y_ROT_270;
                default -> BlockModelGenerators.NOP;
            };
            return UnbakedMutator.builder()
                .add(
                    Unbaked.class,
                    u -> new Unbaked(u.formed().map(v -> v.with(mutator)), u.breaking().with(mutator))
                )
                .add(
                    SingleVariant.Unbaked.class,
                    u -> new SingleVariant.Unbaked(u.variant().with(mutator))
                )
                .build();
        });
    }

    public record Unbaked(Optional<Variant> formed, Variant breaking) implements CustomUnbakedBlockStateModel {
        public static final Identifier ID = NeoECOAE.id("multiblock_part");
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Variant.CODEC.optionalFieldOf("formed").forGetter(Unbaked::formed),
            Variant.CODEC.fieldOf("breaking").forGetter(Unbaked::breaking)
        ).apply(instance, Unbaked::new));

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return MAP_CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker modelBakery) {
            BlockStateModelPart bakedFormed = formed
                .map(v -> SimpleModelWrapper.bake(modelBakery, v.modelLocation(), v.modelState().asModelState()))
                .map(NoAoModelPart::new)
                .orElse(null);
            BlockStateModelPart bakedBreaking = SimpleModelWrapper.bake(
                modelBakery,
                breaking.modelLocation(),
                breaking.modelState().asModelState()
            );
            return new MultiblockPartModel(bakedFormed, bakedBreaking);
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            formed.ifPresent(v -> resolver.markDependency(v.modelLocation()));
            resolver.markDependency(breaking.modelLocation());
        }
    }

    /**
     * Disables vanilla single-block neighbor AO on oversized formed multiblock controller models so
     * faces extending past {@code [0, 1]} (e.g. top face at {@code y = +2}) do not inherit dark AO
     * shadows from solid adjacent drives/cores at {@code y = +1}.
     */
    private record NoAoModelPart(BlockStateModelPart delegate) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return delegate.getQuads(direction);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public TriState ambientOcclusion() {
            return TriState.FALSE;
        }

        @Override
        public Material.Baked particleMaterial() {
            return delegate.particleMaterial();
        }

        @Override
        public @BakedQuad.MaterialFlags int materialFlags() {
            return delegate.materialFlags();
        }
    }
}
