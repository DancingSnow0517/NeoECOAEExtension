package cn.dancingsnow.neoecoae.client.model;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.client.EcoCellModels;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import com.mojang.serialization.MapCodec;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;

/**
 * Pure NeoForge {@link DynamicBlockStateModel} for {@code eco_drive} that chunk-batches both the
 * drive casing and the installed 3D storage matrix model with zero BER overhead.
 */
public final class EcoDriveModel implements DynamicBlockStateModel {
    private final BlockStateModelPart baseModel;
    private final Map<Item, BlockStateModelPart> cellModels;
    private final BlockStateModelPart defaultCellModel;

    public EcoDriveModel(
        BlockStateModelPart baseModel,
        Map<Item, BlockStateModelPart> cellModels,
        BlockStateModelPart defaultCellModel
    ) {
        this.baseModel = baseModel;
        this.cellModels = cellModels;
        this.defaultCellModel = defaultCellModel;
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
        level.getBlockEntity(pos, StorageContent.ECO_DRIVE_BE.get()).ifPresent(be -> {
            ItemStack cell = be.cellStack();
            if (!cell.isEmpty()) {
                parts.add(cellModels.getOrDefault(cell.getItem(), defaultCellModel));
            }
        });
    }

    public record Unbaked(Variant variant) implements CustomUnbakedBlockStateModel {
        public static final Identifier ID = NeoECOAE.id("eco_drive");
        public static final MapCodec<Unbaked> MAP_CODEC = Variant.MAP_CODEC.xmap(Unbaked::new, Unbaked::variant);

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return MAP_CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker modelBakery) {
            Map<Item, BlockStateModelPart> bakedCells = new IdentityHashMap<>();
            ModelState modelState = variant.modelState().asModelState();

            BlockStateModelPart base = SimpleModelWrapper.bake(modelBakery, variant.modelLocation(), modelState);
            for (Map.Entry<Item, Identifier> entry : EcoCellModels.getRegistry().entrySet()) {
                bakedCells.put(entry.getKey(), SimpleModelWrapper.bake(modelBakery, entry.getValue(), modelState));
            }
            BlockStateModelPart fallback = SimpleModelWrapper.bake(modelBakery, EcoCellModels.DEFAULT_MODEL, modelState);
            return new EcoDriveModel(base, bakedCells, fallback);
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            resolver.markDependency(variant.modelLocation());
            resolver.markDependency(EcoCellModels.DEFAULT_MODEL);
            EcoCellModels.getRegistry().values().forEach(resolver::markDependency);
        }
    }
}
