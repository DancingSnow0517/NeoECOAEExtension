package cn.dancingsnow.neoecoae.client.model;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.computation.IEcoComputationCellItem;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationDriveBlockEntity;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import com.mojang.math.Transformation;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.neoforged.neoforge.client.model.ComposedModelState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import net.neoforged.neoforge.client.model.generators.blockstate.CustomBlockStateModelBuilder;
import net.neoforged.neoforge.client.model.generators.blockstate.UnbakedMutator;
import org.joml.Matrix4f;

/**
 * Pure zero-BER NeoForge {@link DynamicBlockStateModel} for {@code computation_drive} matching
 * the 26.1/26.4 block-space model convention: cell and upper-cable models bake directly against the
 * variant {@link ModelState}, and lower-cable models apply a 180-degree Z rotation via
 * {@link ComposedModelState}.
 */
public final class EcoComputationDriveModel implements DynamicBlockStateModel {
    private static final Identifier[] CELL_NORMAL = {
        NeoECOAE.id("block/compute/cell_l4"),
        NeoECOAE.id("block/compute/cell_l6"),
        NeoECOAE.id("block/compute/cell_l9")
    };
    private static final Identifier[] CELL_FORMED = {
        NeoECOAE.id("block/compute/cell_l4_formed"),
        NeoECOAE.id("block/compute/cell_l6_formed"),
        NeoECOAE.id("block/compute/cell_l9_formed")
    };
    private static final Identifier[] CABLE_CONNECTED = {
        NeoECOAE.id("block/compute/cable_l4"),
        NeoECOAE.id("block/compute/cable_l6"),
        NeoECOAE.id("block/compute/cable_l9")
    };
    private static final Identifier[] CABLE_DISCONNECTED = {
        NeoECOAE.id("block/compute/cable_l4_dis"),
        NeoECOAE.id("block/compute/cable_l6_dis"),
        NeoECOAE.id("block/compute/cable_l9_dis")
    };

    private final BlockStateModelPart baseModel;
    private final BlockStateModelPart[] cellNormal;
    private final BlockStateModelPart[] cellFormed;
    private final BlockStateModelPart[] cableUpperConn;
    private final BlockStateModelPart[] cableLowerConn;
    private final BlockStateModelPart[] cableUpperDis;
    private final BlockStateModelPart[] cableLowerDis;

    private EcoComputationDriveModel(
        BlockStateModelPart baseModel,
        BlockStateModelPart[] cellNormal,
        BlockStateModelPart[] cellFormed,
        BlockStateModelPart[] cableUpperConn,
        BlockStateModelPart[] cableLowerConn,
        BlockStateModelPart[] cableUpperDis,
        BlockStateModelPart[] cableLowerDis
    ) {
        this.baseModel = baseModel;
        this.cellNormal = cellNormal;
        this.cellFormed = cellFormed;
        this.cableUpperConn = cableUpperConn;
        this.cableLowerConn = cableLowerConn;
        this.cableUpperDis = cableUpperDis;
        this.cableLowerDis = cableLowerDis;
    }

    public static MultiVariant variant(Identifier baseModelId) {
        return MultiVariant.of(new CustomBlockStateModelBuilder.Simple(new Unbaked(new Variant(baseModelId))));
    }

    public static PropertyDispatch<UnbakedMutator> horizontalFacingDispatch(EnumProperty<Direction> facingProperty) {
        return PropertyDispatch.modifyUnbaked(facingProperty)
            .generate(facing -> {
                VariantMutator mutator = switch (facing) {
                    case EAST -> BlockModelGenerators.Y_ROT_90;
                    case SOUTH -> BlockModelGenerators.Y_ROT_180;
                    case WEST -> BlockModelGenerators.Y_ROT_270;
                    default -> BlockModelGenerators.NOP;
                };
                return UnbakedMutator.builder()
                    .add(Unbaked.class, u -> new Unbaked(u.variant().with(mutator)))
                    .build();
            });
    }

    @Override
    public Material.Baked particleMaterial() {
        return baseModel.particleMaterial();
    }

    @Override
    public @BakedQuad.MaterialFlags int materialFlags() {
        return baseModel.materialFlags();
    }

    @Override
    public void collectParts(
        BlockAndTintGetter level,
        BlockPos pos,
        BlockState state,
        RandomSource random,
        List<BlockStateModelPart> parts
    ) {
        parts.add(baseModel);
        level.getBlockEntity(pos, ComputationContent.COMPUTATION_DRIVE_BE.get()).ifPresent(be -> {
            appendDriveParts(be, parts);
        });
    }

    private void appendDriveParts(EcoComputationDriveBlockEntity be, List<BlockStateModelPart> parts) {
        boolean formed = be.isFormedMounted();
        int hostTier = be.hostTierLevel();
        boolean lower = be.isLowerDrive();

        ItemStack stack = be.cellStack();
        IEcoComputationCellItem cellItem = IEcoComputationCellItem.of(stack);
        boolean cellWorks = false;
        int cableTierIdx = Math.clamp(hostTier - 1, 0, 2);

        if (cellItem != null) {
            int cellTierLevel = cellItem.tier().level();
            int cellIdx = Math.clamp(cellTierLevel - 1, 0, 2);
            cellWorks = formed && hostTier > 0 && cellTierLevel <= hostTier;
            parts.add(cellWorks ? cellFormed[cellIdx] : cellNormal[cellIdx]);
            if (cellWorks) {
                cableTierIdx = cellIdx;
            }
        }

        if (formed && hostTier > 0) {
            BlockStateModelPart[] table = cellWorks
                ? (lower ? cableLowerConn : cableUpperConn)
                : (lower ? cableLowerDis : cableUpperDis);
            parts.add(table[cableTierIdx]);
        }
    }

    public record Unbaked(Variant variant) implements CustomUnbakedBlockStateModel {
        public static final Identifier ID = NeoECOAE.id("computation_drive");
        public static final MapCodec<Unbaked> MAP_CODEC = Variant.MAP_CODEC.xmap(Unbaked::new, Unbaked::variant);

        private static final Transformation UPSIDE_DOWN =
            new Transformation(new Matrix4f().rotateZ((float) Math.PI));

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return MAP_CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            ModelState modelState = variant.modelState().asModelState();
            ModelState lowerCableState = new ComposedModelState(modelState, UPSIDE_DOWN);

            BlockStateModelPart base = SimpleModelWrapper.bake(baker, variant.modelLocation(), modelState);
            BlockStateModelPart[] cNormal = new BlockStateModelPart[3];
            BlockStateModelPart[] cFormed = new BlockStateModelPart[3];
            BlockStateModelPart[] upConn = new BlockStateModelPart[3];
            BlockStateModelPart[] dnConn = new BlockStateModelPart[3];
            BlockStateModelPart[] upDis = new BlockStateModelPart[3];
            BlockStateModelPart[] dnDis = new BlockStateModelPart[3];

            for (int i = 0; i < 3; i++) {
                cNormal[i] = SimpleModelWrapper.bake(baker, CELL_NORMAL[i], modelState);
                cFormed[i] = SimpleModelWrapper.bake(baker, CELL_FORMED[i], modelState);
                upConn[i] = SimpleModelWrapper.bake(baker, CABLE_CONNECTED[i], modelState);
                dnConn[i] = SimpleModelWrapper.bake(baker, CABLE_CONNECTED[i], lowerCableState);
                upDis[i] = SimpleModelWrapper.bake(baker, CABLE_DISCONNECTED[i], modelState);
                dnDis[i] = SimpleModelWrapper.bake(baker, CABLE_DISCONNECTED[i], lowerCableState);
            }

            return new EcoComputationDriveModel(base, cNormal, cFormed, upConn, dnConn, upDis, dnDis);
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            resolver.markDependency(variant.modelLocation());
            for (int i = 0; i < 3; i++) {
                resolver.markDependency(CELL_NORMAL[i]);
                resolver.markDependency(CELL_FORMED[i]);
                resolver.markDependency(CABLE_CONNECTED[i]);
                resolver.markDependency(CABLE_DISCONNECTED[i]);
            }
        }
    }
}
