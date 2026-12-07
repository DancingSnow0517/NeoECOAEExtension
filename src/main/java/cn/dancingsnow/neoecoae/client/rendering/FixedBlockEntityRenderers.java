package cn.dancingsnow.neoecoae.client.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;


import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class FixedBlockEntityRenderers {
    private static final Map<BlockEntityType<?>, IFixedBlockEntityRenderer<?>> renderers = new IdentityHashMap<>();
    private static final VertexConsumer DISCARD_QUADS = VertexMultiConsumer.create(new VertexConsumer[0]);

    public static void render(
        NESectionGeometry.SectionRenderingContext context,
        BlockPos sectionOrigin
    ) {
        BlockAndTintGetter region = context.getRegion();
        List<BlockEntity> blockEntities = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(sectionOrigin, sectionOrigin.offset(15, 15, 15))) {
            BlockEntity blockEntity = region.getBlockEntity(pos);
            if (hasRenderer(blockEntity)) blockEntities.add(blockEntity);
        }
        renderSection(region, sectionOrigin, context.getPoseStack(), new DelegatedBufferSource(context), blockEntities);
    }

    public static boolean hasRenderer(BlockEntity blockEntity) {
        return blockEntity != null && renderers.containsKey(blockEntity.getType());
    }

    /** Shares transforms and world lighting between the native and replacement chunk compilers. */
    public static void renderSection(BlockAndTintGetter region, BlockPos sectionOrigin, PoseStack poseStack,
                                     MultiBufferSource bufferSource, Iterable<BlockEntity> blockEntities) {
        for (BlockEntity blockEntity : blockEntities) {
            if (!hasRenderer(blockEntity)) continue;
            render(
                region,
                blockEntity,
                0,
                poseStack,
                bufferSource,
                LevelRenderer.getLightColor(region, blockEntity.getBlockPos()),
                OverlayTexture.NO_OVERLAY,
                sectionOrigin
            );
        }
    }

    public static void render(
        BlockAndTintGetter level,
        BlockEntity blockEntity,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay,
        BlockPos origin
    ) {
        var renderer = getRenderer(blockEntity);
        if (renderer != null) {
            poseStack.pushPose();
            BlockPos pos = blockEntity.getBlockPos();
            poseStack.translate(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
            try (var lighting = new FixedModelLighting(level, pos, blockEntity.getBlockState(), poseStack.last(), bufferSource)) {
                renderer.renderFixed(
                    blockEntity,
                    partialTick,
                    poseStack,
                    lighting,
                    packedLight,
                    packedOverlay
                );
            } finally {
                poseStack.popPose();
            }
        }
    }

    public static void renderPreviewLayer(BlockEntity blockEntity, RenderType layer, VertexConsumer vertices, float partialTick) {
        var renderer = getRenderer(blockEntity);
        if (renderer == null) return;

        BlockPos pos = blockEntity.getBlockPos();
        PoseStack pose = new PoseStack();
        pose.translate(pos.getX(), pos.getY(), pos.getZ());
        renderer.renderFixed(blockEntity, partialTick, pose, type -> type == layer ? vertices : DISCARD_QUADS,
            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> IFixedBlockEntityRenderer<T> getRenderer(T blockEntity) {
        return (IFixedBlockEntityRenderer<T>) renderers.get(blockEntity.getType());
    }

    public static <T extends BlockEntity> void register(
        BlockEntityType<T> type,
        IFixedBlockEntityRenderer<T> renderer
    ) {
        renderers.put(
            type,
            renderer
        );
    }
}
