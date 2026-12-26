package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import java.util.List;

/**
 * Reusable framed container pairing a clipped {@code .eco-scroll-viewport} with an adjacent {@link EcoScrollBar}.
 * Styled exclusively via {@code eco.lss} and reusable across task queues, storage drive lists, pattern pages,
 * and crafting CPU views.
 */
public final class EcoScrollContainer {
    private static final int GAP = 1;

    private final UIElement root;
    private final UIElement viewport;
    private final EcoScrollBar scrollBar;

    private EcoScrollContainer(int viewportWidth, int height, EcoScrollBar scrollBar) {
        this.scrollBar = scrollBar;

        this.viewport = EcoLayout.column()
            .addClass("eco-scroll-viewport")
            .layout(l -> l.width(viewportWidth).height(height));
        this.viewport.setOverflowVisible(false);

        int outerWidth = viewportWidth + GAP + EcoScrollBar.DEFAULT_WIDTH + 2;
        int outerHeight = height + 2;
        this.root = EcoLayout.row(this.viewport, this.scrollBar.element())
            .addClass("eco-tank-frame")
            .layout(l -> l.width(outerWidth).height(outerHeight).gapColumn(GAP).alignItems(AlignItems.CENTER));

        this.scrollBar.bindWheelTarget(this.root);
    }

    /**
     * Creates a framed scrollable container for virtualized/windowed lists (callers populate {@link #viewport()}
     * and update {@link #scrollBar()}).
     */
    public static EcoScrollContainer framed(int viewportWidth, int height) {
        return new EcoScrollContainer(viewportWidth, height, EcoScrollBar.vertical(height));
    }

    /**
     * Creates a framed scrollable container that automatically manages visibility of a static list of rows.
     */
    public static EcoScrollContainer forRows(
        int viewportWidth,
        int height,
        int visibleRows,
        List<? extends UIElement> rows
    ) {
        EcoScrollContainer container = framed(viewportWidth, height);
        for (UIElement row : rows) {
            container.viewport.addChild(row);
        }
        Runnable applyWindow = () -> {
            int start = container.scrollBar.offset();
            int end = start + Math.max(1, visibleRows);
            for (int i = 0; i < rows.size(); i++) {
                boolean shown = i >= start && i < end;
                rows.get(i).layout(l -> l.display(shown ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            }
        };
        container.scrollBar.setRange(rows.size(), visibleRows);
        container.scrollBar.onScroll(ignored -> applyWindow.run());
        applyWindow.run();
        return container;
    }

    public UIElement root() {
        return root;
    }

    public UIElement viewport() {
        return viewport;
    }

    public EcoScrollBar scrollBar() {
        return scrollBar;
    }
}
