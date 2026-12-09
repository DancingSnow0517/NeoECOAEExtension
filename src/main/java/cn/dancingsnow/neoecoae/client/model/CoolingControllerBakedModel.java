package cn.dancingsnow.neoecoae.client.model;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.blocks.NEBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Keeps the resource-pack model, but emits formed cooling geometry through the section lighting path. */
@EventBusSubscriber(modid = NeoECOAE.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CoolingControllerBakedModel extends BakedModelWrapper<BakedModel> {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final ModelProperty<Boolean> FIXED_GEOMETRY = new ModelProperty<>();
    private static final ModelData FIXED_MODEL_DATA = ModelData.builder().with(FIXED_GEOMETRY, true).build();

    public CoolingControllerBakedModel(BakedModel originalModel) {
        super(originalModel);
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        TargetedModelWrapping.wrapFormed(event, NEBlock.FORMED, CoolingControllerBakedModel.class,
            CoolingControllerBakedModel::new, NEBlocks.COMPUTATION_COOLING_CONTROLLER_L4.get(),
            NEBlocks.COMPUTATION_COOLING_CONTROLLER_L6.get(), NEBlocks.COMPUTATION_COOLING_CONTROLLER_L9.get());
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return originalModel.getQuads(state, side, random);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType renderType) {
        // Breaking overlays and model previews query without a chunk render layer.
        return renderType == null || Boolean.TRUE.equals(data.get(FIXED_GEOMETRY))
            ? originalModel.getQuads(state, side, random, data, renderType) : List.of();
    }

    public void renderFixed(BlockState state, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        renderFixed(this, state, pose, buffers, light, overlay);
    }

    /** Query the outermost model so renderer addons retain their sprite and material transformations. */
    public static void renderFixed(BakedModel model, BlockState state, PoseStack pose, MultiBufferSource buffers,
                                   int light, int overlay) {
        RandomSource random = RandomSource.create(42);
        for (RenderType layer : model.getRenderTypes(state, random, FIXED_MODEL_DATA)) {
            var buffer = buffers.getBuffer(layer);
            boolean ao = model.useAmbientOcclusion(state, layer);
            for (int side = 0; side <= DIRECTIONS.length; side++) {
                random.setSeed(42);
                Direction direction = side == DIRECTIONS.length ? null : DIRECTIONS[side];
                for (BakedQuad quad : model.getQuads(state, direction, random, FIXED_MODEL_DATA, layer)) {
                    BakedQuad rendered = ao ? quad : new BakedQuad(quad.getVertices(), quad.getTintIndex(),
                        quad.getDirection(), quad.getSprite(), quad.isShade(), false);
                    buffer.putBulkData(pose.last(), rendered, 1, 1, 1, 1, light, overlay, true);
                }
            }
        }
    }
}
