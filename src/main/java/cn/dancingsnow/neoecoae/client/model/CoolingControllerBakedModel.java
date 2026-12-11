package cn.dancingsnow.neoecoae.client.model;

import cn.dancingsnow.neoecoae.client.rendering.BlockGridQuads;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.integration.modernfix.ModernFixDynamicResources;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Keeps the resource-pack model, but emits formed cooling geometry through the section lighting path. */
@EventBusSubscriber(modid = NeoECOAE.MOD_ID, value = Dist.CLIENT)
public final class CoolingControllerBakedModel extends BakedModelWrapper<BakedModel> {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final float[] UNSHADED = {1, 1, 1, 1};
    private static final Set<String> CONTROLLERS = Set.of(
        "computation_cooling_controller_l4", "computation_cooling_controller_l6", "computation_cooling_controller_l9");
    private static final List<ResourceLocation> CONTROLLER_IDS = CONTROLLERS.stream()
        .map(path -> ResourceLocation.fromNamespaceAndPath(NeoECOAE.MOD_ID, path)).toList();
    private static final ResourceLocation GUIDEBOOK_LEVEL = ResourceLocation.fromNamespaceAndPath("guideme", "guidebook");
    private static final ModelProperty<Boolean> GUIDEBOOK_PREVIEW = new ModelProperty<>();

    public CoolingControllerBakedModel(BakedModel originalModel) {
        super(originalModel);
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        if (ModernFixDynamicResources.isEnabled()) {
            TargetedModelWrapping.wrap(event, CONTROLLER_IDS, CoolingControllerBakedModel::isFormedController,
                CoolingControllerBakedModel.class, CoolingControllerBakedModel::new);
            return;
        }
        event.getModels().replaceAll((location, model) -> isFormedController(location)
            && !(model instanceof CoolingControllerBakedModel) ? new CoolingControllerBakedModel(model) : model);
    }

    static boolean isFormedController(ModelResourceLocation location) {
        return location.id().getNamespace().equals(NeoECOAE.MOD_ID)
            && CONTROLLERS.contains(location.id().getPath())
            && List.of(location.variant().split(",")).contains("formed=true");
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return originalModel.getQuads(state, side, random);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var original = originalModel.getModelData(level, pos, state, data);
        if (level instanceof Level scene && GUIDEBOOK_LEVEL.equals(scene.dimension().location())) {
            return original.derive().with(GUIDEBOOK_PREVIEW, true).build();
        }
        return original;
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        return data.has(GUIDEBOOK_PREVIEW) ? TriState.FALSE : super.useAmbientOcclusion(state, data, renderType);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType renderType) {
        return renderType == null || data.has(GUIDEBOOK_PREVIEW)
            ? originalModel.getQuads(state, side, random, data, renderType) : List.of();
    }

    public void renderFixed(BlockState state, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        RandomSource random = RandomSource.create(42);
        for (RenderType layer : originalModel.getRenderTypes(state, random, ModelData.EMPTY)) {
            var buffer = buffers.getBuffer(layer);
            for (BakedQuad quad : layerQuads(state, layer, random)) {
                buffer.putBulkData(pose.last(), quad, 1, 1, 1, 1, light, overlay);
            }
        }
    }

    public void renderSection(BlockAndTintGetter level, BlockPos pos, BlockState state, PoseStack pose,
                              MultiBufferSource buffers, int overlay) {
        var renderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        RandomSource random = RandomSource.create(42);
        for (RenderType layer : originalModel.getRenderTypes(state, random, ModelData.EMPTY)) {
            Map<BlockPos, List<BakedQuad>> cells = new LinkedHashMap<>();
            for (BakedQuad quad : layerQuads(state, layer, random)) {
                for (var part : BlockGridQuads.split(quad, UNSHADED)) {
                    cells.computeIfAbsent(part.origin(), offset -> new ArrayList<>()).add(part.localQuad());
                }
            }
            var buffer = buffers.getBuffer(layer);
            var ao = originalModel.useAmbientOcclusion(state, ModelData.EMPTY, layer);
            for (var cell : cells.entrySet()) {
                BlockPos offset = cell.getKey();
                BlockPos samplePos = pos.offset(offset);
                var sampleState = level.getBlockState(samplePos);
                var cellModel = new BakedModelWrapper<>(originalModel) {
                    @Override
                    public TriState useAmbientOcclusion(BlockState ignored, ModelData data, RenderType type) {
                        return ao;
                    }

                    @Override
                    public List<BakedQuad> getQuads(@Nullable BlockState ignored, @Nullable Direction side,
                                                    RandomSource source, ModelData data, @Nullable RenderType type) {
                        return side == null ? cell.getValue() : List.of();
                    }
                };
                pose.pushPose();
                try {
                    pose.translate(offset.getX(), offset.getY(), offset.getZ());
                    renderer.tesselateBlock(level, cellModel, sampleState, samplePos, pose, buffer, false, random,
                        42, overlay, ModelData.EMPTY, layer);
                } finally {
                    pose.popPose();
                }
            }
        }
    }

    private List<BakedQuad> layerQuads(BlockState state, RenderType layer, RandomSource random) {
        List<BakedQuad> quads = new ArrayList<>();
        for (Direction direction : DIRECTIONS) {
            random.setSeed(42);
            quads.addAll(originalModel.getQuads(state, direction, random, ModelData.EMPTY, layer));
        }
        random.setSeed(42);
        quads.addAll(originalModel.getQuads(state, null, random, ModelData.EMPTY, layer));
        return quads;
    }
}
