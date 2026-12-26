package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.IBindable;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.IDataSource;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import java.util.function.IntSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * Reusable compact crafting progress bar styled via {@code .eco-progress-track} in {@code eco.lss}.
 */
public final class EcoProgressBar {
    private static final int BAR_WIDTH = 16;
    private static final int BAR_HEIGHT = 4;

    private EcoProgressBar() {
    }

    public static UIElement create(IntSupplier currentSupplier, int maxSteps) {
        int safeMax = Math.max(1, maxSteps);
        UIElement track = new UIElement()
            .addClass("eco-progress-track")
            .layout(l -> l.width(BAR_WIDTH + 2).height(BAR_HEIGHT + 2));

        FillBar fill = new FillBar(safeMax);
        fill.layout(l -> l.width(BAR_WIDTH).height(BAR_HEIGHT));
        fill.bind(DataBindingBuilder.floatValS2C(() -> (float) currentSupplier.getAsInt()).build());
        track.addChild(fill);

        track.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            float pct = fill.getValue() / safeMax * 100.0F;
            event.hoverTooltips = HoverTooltips.empty().append(Component.literal("%.0f%%".formatted(pct)));
        });
        return track;
    }

    private static final class FillBar extends UIElement implements IBindable<Float> {
        private final int maxSteps;
        private float value;

        private FillBar(int maxSteps) {
            this.maxSteps = maxSteps;
        }

        @Override
        public IDataSource<Float> setValue(@Nullable Float next) {
            this.value = next == null ? 0.0F : Math.clamp(next.floatValue(), 0.0F, (float) maxSteps);
            return this;
        }

        @Override
        public Float getValue() {
            return value;
        }

        @Override
        protected void drawBackgroundAdditional(IGUIContext guiContext) {
            int filled = Mth.floor(BAR_WIDTH * value / maxSteps);
            if (filled > 0) {
                guiContext.drawTexture(
                    EcoTextures.workstationWidget(1, 1, filled, BAR_HEIGHT),
                    getPositionX(), getPositionY(), filled, BAR_HEIGHT
                );
            }
        }
    }
}
