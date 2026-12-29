package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Reusable AE2-style virtualized card grid with overlapping 1px borders, an outer white frame,
 * frame-rate-independent pixel-smooth scrolling, and an authentic AE2 scrollbar.
 *
 * <p>Cards have size {@code cardWidth x cardHeight} (including their 1px border) and are placed on
 * stride {@code (cardWidth - 1) x (cardHeight - 1)} so adjacent card borders overlap cleanly into
 * uniform 1px grid lines with zero double-thick seams. Designed for reuse across the crafting
 * confirmation screen, future custom crafting status screen, and CPU/item tables.</p>
 */
public final class EcoCardGrid<T, C> {
    public static final int AE2_SCROLLBAR_WIDTH = 12;
    public static final int AE2_TRACK_WIDTH = 6;
    public static final int AE2_THUMB_WIDTH = 12;
    public static final int AE2_THUMB_HEIGHT = 15;
    public static final int SCROLLBAR_GAP = 3;

    private static final float SMOOTH_SPEED = 18.0F;
    private static final float SNAP_EPSILON = 0.2F;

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
    }

    private final StyleConfig style;
    private final int columns;
    private final int visibleRows;
    private final int poolRows;
    private final int cardWidth;
    private final int cardHeight;
    private final int stepX;
    private final int stepY;
    private final int viewportWidth;
    private final int viewportHeight;
    private final int frameWidth;
    private final int frameHeight;
    private final int totalWidth;
    private final int scrollTrackInnerHeight;

    private final BiConsumer<C, @Nullable T> binder;
    private final List<C> cardPool;
    private final UIElement root;
    private final UIElement frame;
    private final UIElement viewport;
    private final UIElement contentLayer;
    private final UIElement scrollTrack;
    private final UIElement scrollThumb;

    private List<T> items = List.of();
    private float maxScrollPx;
    private float targetScrollY;
    private float currentScrollY;
    private int boundFirstRow = Integer.MIN_VALUE;
    private long lastFrameNanos;
    private float grabOffset;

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
        this.style = style;
        this.columns = Math.max(1, columns);
        this.visibleRows = Math.max(1, visibleRows);
        this.poolRows = this.visibleRows + 2;
        this.cardWidth = Math.max(4, cardWidth);
        this.cardHeight = Math.max(4, cardHeight);
        this.stepX = Math.max(1, this.cardWidth - style.overlapX());
        this.stepY = Math.max(1, this.cardHeight - style.overlapY());
        this.viewportWidth = this.columns * this.stepX + style.overlapX();
        this.viewportHeight = this.visibleRows * this.stepY + style.overlapY();
        this.frameWidth = this.viewportWidth + 2;
        this.frameHeight = this.viewportHeight + 2;
        this.totalWidth = this.frameWidth + style.scrollbarGap() + style.scrollbarWidth();
        this.scrollTrackInnerHeight = Math.max(AE2_THUMB_HEIGHT, this.frameHeight - 2);
        this.binder = binder;

        this.contentLayer = new UIElement()
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(0)
                .width(this.viewportWidth)
                .height(this.poolRows * this.stepY + style.overlapY()));

        this.cardPool = new ArrayList<>(this.poolRows * this.columns);
        for (int r = 0; r < this.poolRows; r++) {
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
                this.contentLayer.addChild(el);
            }
        }

        this.viewport = new UIElement()
            .addClass(style.viewportClass())
            .layout(l -> l.width(this.viewportWidth).height(this.viewportHeight))
            .addChild(this.contentLayer);
        this.viewport.setOverflowVisible(false);

        this.frame = EcoLayout.row(this.viewport)
            .addClass(style.frameClass())
            .layout(l -> l.width(this.frameWidth).height(this.frameHeight));

        UIElement scrollRail = new UIElement()
            .addClass(style.railClass())
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left((style.scrollbarWidth() - style.trackWidth()) / 2)
                .top(0)
                .width(style.trackWidth())
                .height(this.frameHeight));
        scrollRail.setAllowHitTest(false);

        this.scrollThumb = new UIElement()
            .addClass(style.thumbIdleClass())
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left((style.scrollbarWidth() - style.thumbWidth()) / 2)
                .top(1)
                .width(style.thumbWidth())
                .height(AE2_THUMB_HEIGHT));
        this.scrollThumb.setAllowHitTest(false);

        this.scrollTrack = new UIElement()
            .layout(l -> l.width(style.scrollbarWidth()).height(this.frameHeight))
            .addChildren(scrollRail, this.scrollThumb);

        // Stepper appended LAST in draw order (after frame/cards and scrollbar have finished
        // rendering for the current frame). Advancing smooth scroll here guarantees both
        // rebindPool() and contentLayer.top(...) are resolved together by ModularUI's
        // calculateStyleAndLayout() at the start of the next frame, eliminating 1-frame flicker.
        UIElement postRenderStepper = new UIElement() {
            @Override
            protected void drawBackgroundAdditional(IGUIContext guiContext) {
                stepSmoothScroll();
            }
        };
        postRenderStepper.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(0).height(0));
        postRenderStepper.setAllowHitTest(false);

        this.root = EcoLayout.row(this.frame, this.scrollTrack, postRenderStepper)
            .layout(l -> l.width(this.totalWidth).height(this.frameHeight).gapColumn(style.scrollbarGap()));

        wireInteractions();
        rebindPool(0, true);
        refreshScrollbarVisuals();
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
        return root;
    }

    public UIElement frame() {
        return frame;
    }

    public int viewportWidth() {
        return viewportWidth;
    }

    public int viewportHeight() {
        return viewportHeight;
    }

    public int frameWidth() {
        return frameWidth;
    }

    public int frameHeight() {
        return frameHeight;
    }

    public int totalWidth() {
        return totalWidth;
    }

    public float currentScrollPx() {
        return currentScrollY;
    }

    public float targetScrollPx() {
        return targetScrollY;
    }

    public float maxScrollPx() {
        return maxScrollPx;
    }

    public void setItems(List<T> nextItems) {
        this.items = nextItems == null ? List.of() : nextItems;
        int totalRows = Math.max(visibleRows, Math.ceilDiv(this.items.size(), columns));
        this.maxScrollPx = Math.max(0.0F, (totalRows - visibleRows) * (float) stepY);
        this.targetScrollY = Math.clamp(this.targetScrollY, 0.0F, this.maxScrollPx);
        this.currentScrollY = Math.clamp(this.currentScrollY, 0.0F, this.maxScrollPx);
        applyScrollPosition(true);
    }

    public void resetScroll() {
        this.targetScrollY = 0.0F;
        this.currentScrollY = 0.0F;
        applyScrollPosition(true);
    }

    public void scrollByRowsSmooth(float deltaRows) {
        if (maxScrollPx <= 0.0F || deltaRows == 0.0F) {
            return;
        }
        this.targetScrollY = Math.clamp(this.targetScrollY + deltaRows * stepY, 0.0F, maxScrollPx);
        this.lastFrameNanos = System.nanoTime();
    }

    public void setScrollImmediate(float scrollPx) {
        float clamped = Math.clamp(scrollPx, 0.0F, maxScrollPx);
        this.targetScrollY = clamped;
        this.currentScrollY = clamped;
        this.lastFrameNanos = 0L;
        applyScrollPosition(false);
    }

    /**
     * Advances smooth-scroll interpolation using wall-clock frame delta so scrolling runs smoothly
     * at the display's native refresh rate.
     */
    private void stepSmoothScroll() {
        float diff = targetScrollY - currentScrollY;
        if (Math.abs(diff) <= SNAP_EPSILON) {
            if (currentScrollY != targetScrollY) {
                currentScrollY = targetScrollY;
                applyScrollPosition(false);
            }
            lastFrameNanos = 0L;
            return;
        }
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? (1.0F / 60.0F) : Math.clamp((now - lastFrameNanos) / 1_000_000_000.0F, 0.001F, 0.05F);
        lastFrameNanos = now;
        float alpha = (float) (1.0D - Math.exp(-SMOOTH_SPEED * dt));
        currentScrollY = Math.clamp(currentScrollY + diff * alpha, 0.0F, maxScrollPx);
        applyScrollPosition(false);
    }

    private void applyScrollPosition(boolean forceRebind) {
        int firstRow = stepY > 0 ? Math.max(0, (int) Math.floor(currentScrollY / stepY)) : 0;
        float subOffset = currentScrollY - firstRow * (float) stepY;
        contentLayer.layout(l -> l.top(-subOffset));
        if (forceRebind || firstRow != boundFirstRow) {
            rebindPool(firstRow, forceRebind);
        }
        refreshScrollbarVisuals();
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

    private int thumbTopPixels() {
        int travel = Math.max(0, scrollTrackInnerHeight - AE2_THUMB_HEIGHT);
        if (maxScrollPx <= 0.0F || travel <= 0) {
            return 0;
        }
        return Math.round(travel * (currentScrollY / maxScrollPx));
    }

    private void refreshScrollbarVisuals() {
        boolean scrollable = maxScrollPx > 0.0F;
        scrollThumb.removeClass(scrollable ? style.thumbIdleClass() : style.thumbActiveClass());
        scrollThumb.addClass(scrollable ? style.thumbActiveClass() : style.thumbIdleClass());
        int top = 1 + thumbTopPixels();
        scrollThumb.layout(l -> l.top(top));
    }

    private void wireInteractions() {
        root.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            if (event.deltaY != 0 && maxScrollPx > 0.0F) {
                scrollByRowsSmooth(event.deltaY < 0 ? 1.0F : -1.0F);
                event.stopImmediatePropagation();
            }
        });

        scrollTrack.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button != 0 || maxScrollPx <= 0.0F) {
                return;
            }
            float localY = event.y - (scrollTrack.getPositionY() + 1.0F);
            float currentThumbTop = thumbTopPixels();
            if (localY >= currentThumbTop && localY < currentThumbTop + AE2_THUMB_HEIGHT) {
                grabOffset = localY - currentThumbTop;
            } else {
                grabOffset = AE2_THUMB_HEIGHT * 0.5F;
                jumpToLocalY(localY - grabOffset);
            }
            if (scrollTrack.getModularUI() != null) {
                scrollTrack.getModularUI().getDragHandler().startDrag(this, null, scrollTrack);
            }
            event.hasHandler = true;
            event.stopImmediatePropagation();
        });

        scrollTrack.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, event -> {
            if (maxScrollPx <= 0.0F) {
                return;
            }
            float localY = event.y - (scrollTrack.getPositionY() + 1.0F);
            jumpToLocalY(localY - grabOffset);
            event.stopImmediatePropagation();
        });
    }

    private void jumpToLocalY(float targetTop) {
        int travel = Math.max(1, scrollTrackInnerHeight - AE2_THUMB_HEIGHT);
        float fraction = Math.clamp(targetTop / travel, 0.0F, 1.0F);
        setScrollImmediate(fraction * maxScrollPx);
    }
}
