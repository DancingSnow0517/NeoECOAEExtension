package cn.dancingsnow.neoecoae.client.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class FixedBlockEntityRenderers {
    private static final Map<BlockEntityType<?>, IFixedBlockEntityRenderer<?>> renderers = new IdentityHashMap<>();
    private static final VertexConsumer DISCARD_QUADS = VertexMultiConsumer.create(new VertexConsumer[0]);

    public static void render(
        AddSectionGeometryEvent.SectionRenderingContext context,
        BlockPos sectionOrigin
    ) {
        BlockAndTintGetter region = context.getRegion();
        List<BlockEntity> blockEntities = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(sectionOrigin, sectionOrigin.offset(15, 15, 15))) {
            BlockEntity blockEntity = region.getBlockEntity(pos);
            if (blockEntity != null) {
                if (renderers.containsKey(blockEntity.getType())) {
                    blockEntities.add(blockEntity);
                }
            }
        }
        MultiBufferSource bufferSource = new DelegatedBufferSource(context);
        for (BlockEntity blockEntity : blockEntities) {
            render(
                region,
                blockEntity,
                Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(Minecraft.getInstance().isPaused()),
                context.getPoseStack(),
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
