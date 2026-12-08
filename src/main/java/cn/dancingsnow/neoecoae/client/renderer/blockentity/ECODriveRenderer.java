package cn.dancingsnow.neoecoae.client.renderer.blockentity;

import appeng.client.render.AERenderTypes;
import appeng.api.storage.cells.CellState;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECODriveBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class ECODriveRenderer implements BlockEntityRenderer<ECODriveBlockEntity, ECODriveRenderer.RenderState> {
    private static final int INFINITE_MEMBER_LED_COLOR = 0xCA6CFF;

    public ECODriveRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public RenderState createRenderState() {
        return new RenderState();
    }

    @Override
    public void extractRenderState(
        ECODriveBlockEntity blockEntity,
        RenderState state,
        float partialTicks,
        Vec3 cameraPosition,
        ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        state.color = 0;
        int color = 0;
        if (blockEntity.isInfiniteMember()) {
            color = ARGB.color(255, INFINITE_MEMBER_LED_COLOR);
        } else if (blockEntity.isMounted() && blockEntity.isOnline()) {
            CellState cellState = blockEntity.getCellState();
            if (cellState != CellState.ABSENT) {
                color = ARGB.color(255, cellState.getStateColor());
            }
        }
        if (color != 0) {
            state.color = color;
            BlockState blockState = blockEntity.getBlockState();
            state.face = blockState.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        }
    }

    @Override
    public void submit(
        RenderState renderState,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        CameraRenderState cameraRenderState
    ) {
        if (renderState.color == 0) return;
        poseStack.pushPose();

        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(renderState.face.getRotation());
        poseStack.translate(0, -0.501, 0);

        // ECO has a flat 1 x 2 pixel indicator rather than AE2's raised drive LED.
        float pixel = 1f / 16;
        int color = renderState.color;
        submitNodeCollector.order(1).submitCustomGeometry(poseStack, AERenderTypes.STORAGE_CELL_LEDS, (pose, consumer) -> {
            ledVertex(consumer, pose, -5 * pixel, -5 * pixel, color);
            ledVertex(consumer, pose, -4 * pixel, -5 * pixel, color);
            ledVertex(consumer, pose, -4 * pixel, -3 * pixel, color);
            ledVertex(consumer, pose, -5 * pixel, -3 * pixel, color);
        });

        poseStack.popPose();
    }

    private static void ledVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float z, int color) {
        consumer.addVertex(pose, x, 0, z).setColor(color).setUv(0, 0)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
    }

    public static class RenderState extends BlockEntityRenderState {
        int color;
        Direction face;
    }
}
