package cn.dancingsnow.neoecoae.client.renderer.blockentity;

import cn.dancingsnow.neoecoae.client.rendering.IFixedBlockEntityRenderer;
import cn.dancingsnow.neoecoae.client.model.CoolingControllerBakedModel;
import cn.dancingsnow.neoecoae.blocks.NEBlock;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationCoolingControllerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class ECOComputationCoolingControllerRenderer implements IFixedBlockEntityRenderer<ECOComputationCoolingControllerBlockEntity> {
    @Override
    public void renderFixed(
        ECOComputationCoolingControllerBlockEntity blockEntity,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        BlockState state = blockEntity.getBlockState();
        var controller = getFormedModel(state);
        if (controller != null) {
            controller.renderFixed(state, poseStack, bufferSource, packedLight, packedOverlay);
        }
    }

    @Override
    public void renderSection(BlockAndTintGetter level, ECOComputationCoolingControllerBlockEntity blockEntity,
                              float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight,
                              int packedOverlay) {
        BlockState state = blockEntity.getBlockState();
        var controller = getFormedModel(state);
        if (controller != null) {
            controller.renderSection(level, blockEntity.getBlockPos(), state, pose, buffers, packedOverlay);
        }
    }

    private static @Nullable CoolingControllerBakedModel getFormedModel(BlockState state) {
        if (!state.getValue(NEBlock.FORMED)) return null;
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        return model instanceof CoolingControllerBakedModel controller ? controller : null;
    }
}
