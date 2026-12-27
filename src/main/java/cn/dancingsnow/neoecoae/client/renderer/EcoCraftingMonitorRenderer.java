package cn.dancingsnow.neoecoae.client.renderer;

import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingWorkerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Lightweight {@link BlockEntityRenderer} for {@code FX_MONITOR_CORE} rendering the currently
 * executing crafting output item on the front display glass.
 */
public final class EcoCraftingMonitorRenderer
    implements BlockEntityRenderer<EcoCraftingWorkerBlockEntity, EcoCraftingMonitorRenderer.RenderState> {
    private final ItemModelResolver itemModelResolver;

    public EcoCraftingMonitorRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public RenderState createRenderState() {
        return new RenderState();
    }

    @Override
    public void extractRenderState(
        EcoCraftingWorkerBlockEntity blockEntity,
        RenderState state,
        float partialTicks,
        Vec3 cameraPosition,
        ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        state.item.clear();
        ItemStack display = blockEntity.monitorDisplayItem();
        if (display.isEmpty() || !blockEntity.isMonitor()) {
            return;
        }
        state.facing = blockEntity.getBlockState().getValue(EcoCraftingWorkerBlock.FACING);
        itemModelResolver.updateForTopItem(
            state.item,
            display,
            ItemDisplayContext.GUI,
            blockEntity.getLevel(),
            null,
            (int) blockEntity.getBlockPos().asLong()
        );
    }

    @Override
    public void submit(
        RenderState renderState,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        CameraRenderState cameraRenderState
    ) {
        if (renderState.item.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        float yRot = switch (renderState.facing) {
            case SOUTH -> 0.0F;
            case WEST -> 270.0F;
            case NORTH -> 180.0F;
            case EAST -> 90.0F;
            default -> 0.0F;
        };
        poseStack.rotate(Axis.YP.rotationDegrees(yRot));
        poseStack.translate(0.0D, 0.05D, 0.505D);
        poseStack.scale(0.45F, 0.45F, 0.01F);
        renderState.item.submit(
            poseStack,
            submitNodeCollector,
            LightCoordsUtil.FULL_BRIGHT,
            OverlayTexture.NO_OVERLAY,
            0
        );
        poseStack.popPose();
    }

    public static final class RenderState extends BlockEntityRenderState {
        final ItemStackRenderState item = new ItemStackRenderState();
        Direction facing = Direction.NORTH;
    }
}
