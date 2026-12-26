package cn.dancingsnow.neoecoae.client.multiblock;

import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.StructureSlot;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Pure client-side LDLib2 {@link Scene} factory and reactive attachment helper shared by
 * the in-world auto-builder panel and future JEI/EMI/GuideME multiblock previews.
 */
public final class ClientMultiblockScene {
    public record PreviewRequest(
        StructureSpec<BlockState> spec,
        StructureOrientation orientation,
        int repeats,
        int variantRevision
    ) {
        public static PreviewRequest of(StructureSpec<BlockState> spec, int repeats, boolean mirrored) {
            return new PreviewRequest(spec, StructureOrientation.of(Direction.NORTH, mirrored), repeats, 0);
        }
    }

    private ClientMultiblockScene() {
    }

    public static Scene createScene(ClientMultiblockPreviewWorld previewWorld, boolean allowXeiLookup) {
        Scene scene = new Scene()
            .createScene(previewWorld.world())
            .setDraggable(true)
            .setScalable(true)
            .setRenderSelect(true)
            .setRenderFacing(false)
            .setShowHoverBlockTips(true)
            .useCacheBuffer();
        if (allowXeiLookup) {
            scene.xeiLookup();
        }
        return scene;
    }

    public static Scene attach(
        UIElement container,
        Supplier<@Nullable PreviewRequest> requestSupplier
    ) {
        return attach(container, requestSupplier, (slot, state) -> state, false);
    }

    public static Scene attach(
        UIElement container,
        Supplier<@Nullable PreviewRequest> requestSupplier,
        BiFunction<StructureSlot<BlockState>, BlockState, BlockState> stateDecorator,
        boolean allowXeiLookup
    ) {
        ClientMultiblockPreviewWorld previewWorld = new ClientMultiblockPreviewWorld();
        Scene scene = createScene(previewWorld, allowXeiLookup);
        scene.layout(l -> l.widthPercent(100).heightPercent(100));
        container.addChild(scene);

        container.addEventListener(UIEvents.TICK, new UIEventListener() {
            private @Nullable PreviewRequest applied;

            @Override
            public void handleEvent(UIEvent event) {
                for (UIElement node = container; node != null; node = node.getParent()) {
                    if (!node.isDisplayed()) {
                        return;
                    }
                }
                PreviewRequest next = requestSupplier.get();
                if (next == null || Objects.equals(next, applied)) {
                    return;
                }
                applied = next;
                Set<BlockPos> rendered = previewWorld.populate(
                    next.spec(),
                    next.orientation(),
                    next.repeats(),
                    stateDecorator
                );
                scene.setRenderedCore(rendered);
            }
        });
        return scene;
    }
}
