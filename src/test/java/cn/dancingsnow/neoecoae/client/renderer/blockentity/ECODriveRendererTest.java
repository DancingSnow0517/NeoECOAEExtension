package cn.dancingsnow.neoecoae.client.renderer.blockentity;

import appeng.client.render.AERenderTypes;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ECODriveRendererTest {
    @Test void litDriveEmitsACompleteQuadForAe2sLedPipeline() {
        var renderer = new ECODriveRenderer(null);
        var state = renderer.createRenderState();
        state.face = Direction.NORTH;
        state.color = 0xFFCA6CFF;
        var nodes = mock(SubmitNodeCollector.class);
        var afterModels = mock(OrderedSubmitNodeCollector.class);
        when(nodes.order(1)).thenReturn(afterModels);
        var pose = new PoseStack();
        renderer.submit(state, pose, nodes, null);
        var geometry = ArgumentCaptor.forClass(SubmitNodeCollector.CustomGeometryRenderer.class);
        var type = AERenderTypes.STORAGE_CELL_LEDS;
        verify(afterModels).submitCustomGeometry(eq(pose), same(type), geometry.capture());
        try (var bytes = new ByteBufferBuilder(4 * type.format().getVertexSize())) {
            var buffer = new BufferBuilder(bytes, type.mode(), type.format());
            geometry.getValue().render(pose.last(), buffer);
            // BufferBuilder rejects vertices missing attributes required by the installed AE2 pipeline.
            try (var mesh = buffer.buildOrThrow()) {
                assertEquals(4, mesh.drawState().vertexCount());
            }
        }
    }
}
