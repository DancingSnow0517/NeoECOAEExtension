package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Reusable AE2-style virtualized card grid built directly on top of
 * {@link EcoScrollContainer.Smooth}.
 *
 * <p>Cards have size {@code cardWidth x cardHeight} (including their 1px border) and are placed on
 * stride {@code (cardWidth - overlapX) x (cardHeight - overlapY)} so adjacent card borders overlap
 * cleanly into uniform 1px grid lines with zero double-thick seams. All smooth-scroll physics,
 * frame clipping, scrollbar rendering, and wheel/drag interactions are delegated to
 * {@link EcoScrollContainer.Smooth}.</p>
 */
public final class EcoCardGrid<T, C> {
    public static final int AE2_SCROLLBAR_WIDTH = EcoScrollContainer.AE2_SCROLLBAR_WIDTH;
    public static final int AE2_TRACK_WIDTH = EcoScrollContainer.AE2_TRACK_WIDTH;
    public static final int AE2_THUMB_WIDTH = EcoScrollContainer.AE2_THUMB_WIDTH;
    public static final int AE2_THUMB_HEIGHT = EcoScrollContainer.AE2_THUMB_HEIGHT;
    public static final int SCROLLBAR_GAP = EcoScrollContainer.AE2_GAP;

    /**
     * Visual and spacing configuration for {@link EcoCardGrid}. {@link #DEFAULT} renders overlapping
     * 1px-bordered cards with a 12px-thumb / 6px-rail AE2 scrollbar separated by a 3px gap.
     */
    public record StyleConfig(
        int overlapX,
        int overlapY,
        int scrollbarWidth,
        int trackWidth,
        int thumbWidth,
        int scrollbarGap,
        String frameClass,
        String viewportClass,
        String railClass,
        String thumbActiveClass,
        String thumbIdleClass
    ) {
        public static final StyleConfig DEFAULT = new StyleConfig(
            1,
            1,
            AE2_SCROLLBAR_WIDTH,
            AE2_TRACK_WIDTH,
            AE2_THUMB_WIDTH,
            SCROLLBAR_GAP,
            "eco-card-grid-frame",
            "eco-card-grid-viewport",
            "eco-ae2-scrollbar-track",
            "eco-ae2-scroll-thumb-active",
            "eco-ae2-scroll-thumb-idle"
        );

        EcoScrollContainer.ScrollStyle toScrollStyle() {
            return new EcoScrollContainer.ScrollStyle(
                scrollbarWidth,
                trackWidth,
                thumbWidth,
                AE2_THUMB_HEIGHT,
                scrollbarGap,
                frameClass,
                viewportClass,
                railClass,
                thumbActiveClass,
                thumbIdleClass,
                false
            );
        }
    }

    private final int columns;
    private final int visibleRows;
    private final int cardWidth;
    private final int cardHeight;
    private final int stepX;
    private final int stepY;

    private final BiConsumer<C, @Nullable T> binder;
    private final List<C> cardPool;
    private final EcoScrollContainer.Smooth scroll;

    private List<T> items = List.of();
    private int boundFirstRow = Integer.MIN_VALUE;

    private EcoCardGrid(
        int columns,
        int visibleRows,
        int cardWidth,
        int cardHeight,
        Supplier<C> cardFactory,
        Function<C, UIElement> elementExtractor,
        BiConsumer<C, @Nullable T> binder,
        StyleConfig style
    ) {
        this.columns = Math.max(1, columns);
        this.visibleRows = Math.max(1, visibleRows);
        int poolRows = this.visibleRows + 2;
        this.cardWidth = Math.max(4, cardWidth);
        this.cardHeight = Math.max(4, cardHeight);
        this.stepX = Math.max(1, this.cardWidth - style.overlapX());
        this.stepY = Math.max(1, this.cardHeight - style.overlapY());
        int viewportWidth = this.columns * this.stepX + style.overlapX();
        int viewportHeight = this.visibleRows * this.stepY + style.overlapY();
        this.binder = binder;

        UIElement contentLayer = new UIElement()
            .layout(l -> l
                .width(viewportWidth)
                .height(poolRows * this.stepY + style.overlapY()));

        this.cardPool = new ArrayList<>(poolRows * this.columns);
        for (int r = 0; r < poolRows; r++) {
            final int row = r;
            for (int c = 0; c < this.columns; c++) {
                final int col = c;
                C card = cardFactory.get();
                UIElement el = elementExtractor.apply(card);
                el.layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(col * this.stepX)
                    .top(row * this.stepY)
                    .width(this.cardWidth)
                    .height(this.cardHeight));
                this.cardPool.add(card);
                contentLayer.addChild(el);
            }
        }

        this.scroll = EcoScrollContainer.smooth(
            contentLayer,
            viewportWidth,
            viewportHeight,
            this.stepY,
            0,
            style.toScrollStyle()
        ).onRowChanged((prevRow, nextRow) -> rebindPool(nextRow, false));

        rebindPool(0, true);
    }

    public static <T, C> EcoCardGrid<T, C> create(
        int columns,
        int visibleRows,
        int cardWidth,
        int cardHeight,
        Supplier<C> cardFactory,
        Function<C, UIElement> elementExtractor,
        BiConsumer<C, @Nullable T> binder
    ) {
        return create(columns, visibleRows, cardWidth, cardHeight, cardFactory, elementExtractor, binder, StyleConfig.DEFAULT);
    }

    public static <T, C> EcoCardGrid<T, C> create(
        int columns,
        int visibleRows,
        int cardWidth,
        int cardHeight,
        Supplier<C> cardFactory,
        Function<C, UIElement> elementExtractor,
        BiConsumer<C, @Nullable T> binder,
        StyleConfig style
    ) {
        return new EcoCardGrid<>(columns, visibleRows, cardWidth, cardHeight, cardFactory, elementExtractor, binder, style);
    }

    public UIElement root() {
        return scroll.root();
    }

    public UIElement frame() {
        return scroll.frame();
    }

    public int viewportWidth() {
        return scroll.viewportWidth();
    }

    public int viewportHeight() {
        return scroll.viewportHeight();
    }

    public int frameWidth() {
        return scroll.frameWidth();
    }

    public int frameHeight() {
        return scroll.frameHeight();
    }

    public int totalWidth() {
        return scroll.totalWidth();
    }

    public float currentScrollPx() {
        return scroll.currentScrollPx();
    }

    public float targetScrollPx() {
        return scroll.targetScrollPx();
    }

    public float maxScrollPx() {
        return scroll.maxScrollPx();
    }

    public void setItems(List<T> nextItems) {
        this.items = nextItems == null ? List.of() : nextItems;
        int totalRows = Math.max(visibleRows, Math.ceilDiv(this.items.size(), columns));
        this.boundFirstRow = Integer.MIN_VALUE;
        this.scroll.setTotalRows(totalRows, visibleRows);
        rebindPool(this.scroll.firstRow(), false);
    }

    public void resetScroll() {
        this.boundFirstRow = Integer.MIN_VALUE;
        this.scroll.resetScroll();
        rebindPool(this.scroll.firstRow(), false);
    }

    public void scrollByRowsSmooth(float deltaRows) {
        this.scroll.scrollByRowsSmooth(deltaRows);
    }

    public void setScrollImmediate(float scrollPx) {
        this.scroll.setScrollImmediate(scrollPx);
    }

    private void rebindPool(int firstRow, boolean force) {
        if (!force && firstRow == boundFirstRow) {
            return;
        }
        boundFirstRow = firstRow;
        int totalSlots = cardPool.size();
        for (int i = 0; i < totalSlots; i++) {
            int dataIdx = firstRow * columns + i;
            T item = (dataIdx >= 0 && dataIdx < items.size()) ? items.get(dataIdx) : null;
            binder.accept(cardPool.get(i), item);
        }
    }
}
