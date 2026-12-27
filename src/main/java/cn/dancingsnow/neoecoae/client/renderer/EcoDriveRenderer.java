package cn.dancingsnow.neoecoae.client.renderer;

import appeng.api.storage.cells.CellState;
import appeng.client.render.AERenderTypes;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Lightweight LED-only {@link BlockEntityRenderer} for {@link EcoDriveBlockEntity}.
 * The 3D drive casing and storage matrix mesh are chunk-batched via {@code EcoDriveModel}.
 */
public final class EcoDriveRenderer
    implements BlockEntityRenderer<EcoDriveBlockEntity, EcoDriveRenderer.RenderState> {
    private static final int INFINITE_MEMBER_LED_COLOR = 0xCA6CFF;

    public EcoDriveRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public RenderState createRenderState() {
        return new RenderState();
    }

    @Override
    public void extractRenderState(
        EcoDriveBlockEntity blockEntity,
        RenderState state,
        float partialTicks,
        Vec3 cameraPosition,
        ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        state.color = 0;
        if (!blockEntity.isMounted() || !blockEntity.syncedOnline()) {
            return;
        }
        if (blockEntity.isInfiniteMember()) {
            state.color = INFINITE_MEMBER_LED_COLOR;
            state.face = blockEntity.getBlockState().getValue(EcoDriveBlock.FACING).getOpposite();
            return;
        }
        CellState cellState = blockEntity.syncedCellState();
        if (cellState != CellState.ABSENT) {
            state.color = cellState.getStateColor();
            state.face = blockEntity.getBlockState().getValue(EcoDriveBlock.FACING).getOpposite();
        }
    }

    @Override
    public void submit(
        RenderState renderState,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        CameraRenderState cameraRenderState
    ) {
        if (renderState.color == 0) {
            return;
        }
        float r = ((renderState.color >> 16) & 0xFF) / 255.0F;
        float g = ((renderState.color >> 8) & 0xFF) / 255.0F;
        float b = (renderState.color & 0xFF) / 255.0F;

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        poseStack.rotate(renderState.face.getRotation());
        poseStack.translate(0.0D, -0.501D, 0.0D);

        float pixel = 1.0F / 16.0F;
        float xStart = -5.0F * pixel;
        float zStart = -5.0F * pixel;
        float xEnd = xStart + pixel;
        float zEnd = zStart + 2.0F * pixel;

        submitNodeCollector.order(1).submitCustomGeometry(
            poseStack,
            AERenderTypes.STORAGE_CELL_LEDS,
            (pose, consumer) -> {
                emitLedVertex(consumer, pose, xStart, zStart, r, g, b);
                emitLedVertex(consumer, pose, xEnd, zStart, r, g, b);
                emitLedVertex(consumer, pose, xEnd, zEnd, r, g, b);
                emitLedVertex(consumer, pose, xStart, zEnd, r, g, b);
            }
        );

        poseStack.popPose();
    }

    private static void emitLedVertex(
        com.mojang.blaze3d.vertex.VertexConsumer consumer,
        PoseStack.Pose pose,
        float x,
        float z,
        float r,
        float g,
        float b
    ) {
        consumer.addVertex(pose, x, 0.0F, z)
            .setColor(r, g, b, 1.0F)
            .setUv(0.0F, 0.0F)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightCoordsUtil.FULL_BRIGHT)
            .setNormal(pose, 0.0F, -1.0F, 0.0F);
    }

    public static final class RenderState extends BlockEntityRenderState {
        int color = 0;
        Direction face = Direction.NORTH;
    }
}
