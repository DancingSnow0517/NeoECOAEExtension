package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Reusable scroll containers styled exclusively via {@code eco.lss}:
 * <ul>
 *   <li>{@link #framed(int, int)} / {@link #forRows(int, int, int, List)} — compact discrete
 *       scroll well paired with an {@link EcoScrollBar}.</li>
 *   <li>{@link #smooth(UIElement, int, int, int, int, ScrollStyle)} /
 *       {@link #ae2SmoothSlots(UIElement, int, int, int, int)} — frame-rate-independent
 *       pixel-smooth scrolling viewport and scrollbar shared by both {@link EcoCardGrid} and
 *       virtualized slot grids such as the Smart Pattern Manager.</li>
 * </ul>
 */
public final class EcoScrollContainer {
    private static final int GAP = 1;

    public static final int AE2_SCROLLBAR_WIDTH = 12;
    public static final int AE2_TRACK_WIDTH = 6;
    public static final int AE2_THUMB_WIDTH = 12;
    public static final int AE2_THUMB_HEIGHT = 15;
    public static final int AE2_GAP = 3;

    /**
     * Visual and clipping configuration for {@link Smooth}.
     *
     * <p>When {@code insetClip} is {@code false} ({@link #AE2_CARD}), {@code width x height} is
     * the inner viewport size and the outer {@code frame} expands by {@code +2px} using
     * {@code frameClass} (whose LSS rule provides {@code padding-all: 1}). When {@code insetClip}
     * is {@code true} ({@link #AE2_SLOTS}), {@code width x height} is the outer {@code frame} size
     * (e.g. a {@code panel_border} slot frame) and the inner viewport clips 1px inside its border
     * while offsetting {@code contentLayer} by {@code (-1, -1)} so 18x18 slots align cleanly.</p>
     */
    public record ScrollStyle(
        int scrollbarWidth,
        int trackWidth,
        int thumbWidth,
        int thumbHeight,
        int scrollbarGap,
        String frameClass,
        String viewportClass,
        String railClass,
        String thumbActiveClass,
        String thumbIdleClass,
        boolean insetClip
    ) {
        public static final ScrollStyle AE2_CARD = new ScrollStyle(
            AE2_SCROLLBAR_WIDTH,
            AE2_TRACK_WIDTH,
            AE2_THUMB_WIDTH,
            AE2_THUMB_HEIGHT,
            AE2_GAP,
            "eco-card-grid-frame",
            "eco-card-grid-viewport",
            "eco-ae2-scrollbar-track",
            "eco-ae2-scroll-thumb-active",
            "eco-ae2-scroll-thumb-idle",
            false
        );

        public static final ScrollStyle AE2_SLOTS = new ScrollStyle(
            AE2_SCROLLBAR_WIDTH,
            AE2_TRACK_WIDTH,
            AE2_THUMB_WIDTH,
            AE2_THUMB_HEIGHT,
            AE2_GAP,
            "panel_border",
            "",
            "eco-ae2-scrollbar-track",
            "eco-ae2-scroll-thumb-active",
            "eco-ae2-scroll-thumb-idle",
            true
        );
    }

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
     * Creates a frame-rate-independent pixel-smooth scroll container with the given {@link ScrollStyle}.
     */
    public static Smooth smooth(
        UIElement contentLayer,
        int width,
        int height,
        int rowStepPx,
        int topBufferPx,
        ScrollStyle style
    ) {
        return new Smooth(contentLayer, width, height, rowStepPx, topBufferPx, style);
    }

    /**
     * Creates a frame-rate-independent pixel-smooth scroll container using the wide AE2
     * {@code 12px}-thumb scrollbar and a {@code panel_border} frame that clips sliding slots
     * cleanly inside its 1px white border.
     */
    public static Smooth ae2SmoothSlots(
        UIElement contentLayer,
        int frameWidth,
        int frameHeight,
        int rowStepPx,
        int topBufferPx
    ) {
        return new Smooth(contentLayer, frameWidth, frameHeight, rowStepPx, topBufferPx, ScrollStyle.AE2_SLOTS);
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

    /**
     * Frame-rate-independent pixel-smooth scroll container with configurable frame clipping and
     * scrollbar chrome, shared by {@link EcoCardGrid} and virtualized slot views.
     */
    public static final class Smooth {
        private static final float SMOOTH_SPEED = 18.0F;
        private static final float SNAP_EPSILON = 0.2F;

        private final ScrollStyle style;
        private final int rowStepPx;
        private final float contentBaseTop;
        private final int viewportWidth;
        private final int viewportHeight;
        private final int frameWidth;
        private final int frameHeight;
        private final int totalWidth;
        private final int scrollTrackInnerHeight;

        private final UIElement root;
        private final UIElement frame;
        private final UIElement viewport;
        private final UIElement contentLayer;
        private final UIElement scrollTrack;
        private final UIElement scrollThumb;

        private float maxScrollPx;
        private float targetScrollY;
        private float currentScrollY;
        private int currentFirstRow;
        private float currentSubOffset;
        private long lastFrameNanos;
        private float grabOffset;

        private @Nullable BiConsumer<Integer, Integer> rowChangedListener;
        private @Nullable Consumer<Float> frameOffsetListener;

        private Smooth(
            UIElement contentLayer,
            int width,
            int height,
            int rowStepPx,
            int topBufferPx,
            ScrollStyle style
        ) {
            this.style = style;
            this.rowStepPx = Math.max(1, rowStepPx);
            int clampedTopBuffer = Math.max(0, topBufferPx);
            this.contentLayer = contentLayer;

            if (style.insetClip()) {
                this.frameWidth = width;
                this.frameHeight = height;
                this.viewportWidth = Math.max(1, width - 2);
                this.viewportHeight = Math.max(1, height - 2);
                this.contentBaseTop = -1.0F - clampedTopBuffer;

                this.contentLayer.layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(-1)
                    .top(this.contentBaseTop));

                this.viewport = new UIElement()
                    .layout(l -> l
                        .positionType(TaffyPosition.ABSOLUTE)
                        .left(1)
                        .top(1)
                        .width(this.viewportWidth)
                        .height(this.viewportHeight))
                    .addChild(this.contentLayer);
                if (!style.viewportClass().isEmpty()) {
                    this.viewport.addClass(style.viewportClass());
                }
                this.viewport.setOverflowVisible(false);

                this.frame = new UIElement()
                    .layout(l -> l.width(this.frameWidth).height(this.frameHeight))
                    .addChild(this.viewport);
                if (!style.frameClass().isEmpty()) {
                    this.frame.addClass(style.frameClass());
                }
            } else {
                this.viewportWidth = width;
                this.viewportHeight = height;
                this.frameWidth = width + 2;
                this.frameHeight = height + 2;
                this.contentBaseTop = -clampedTopBuffer;

                this.contentLayer.layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(0)
                    .top(this.contentBaseTop));

                this.viewport = new UIElement()
                    .layout(l -> l.width(this.viewportWidth).height(this.viewportHeight))
                    .addChild(this.contentLayer);
                if (!style.viewportClass().isEmpty()) {
                    this.viewport.addClass(style.viewportClass());
                }
                this.viewport.setOverflowVisible(false);

                this.frame = EcoLayout.row(this.viewport)
                    .layout(l -> l.width(this.frameWidth).height(this.frameHeight));
                if (!style.frameClass().isEmpty()) {
                    this.frame.addClass(style.frameClass());
                }
            }

            this.totalWidth = this.frameWidth + style.scrollbarGap() + style.scrollbarWidth();
            this.scrollTrackInnerHeight = Math.max(style.thumbHeight(), this.frameHeight - 2);

            UIElement rail = new UIElement()
                .addClass(style.railClass())
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left((style.scrollbarWidth() - style.trackWidth()) / 2)
                    .top(0)
                    .width(style.trackWidth())
                    .height(this.frameHeight));
            rail.setAllowHitTest(false);

            this.scrollThumb = new UIElement()
                .addClass(style.thumbIdleClass())
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left((style.scrollbarWidth() - style.thumbWidth()) / 2)
                    .top(1)
                    .width(style.thumbWidth())
                    .height(style.thumbHeight()));
            this.scrollThumb.setAllowHitTest(false);

            this.scrollTrack = new UIElement()
                .layout(l -> l.width(style.scrollbarWidth()).height(this.frameHeight))
                .addChildren(rail, this.scrollThumb);

            // Stepper appended LAST in draw order (after frame and scrollbar finish rendering for
            // the current frame). Advancing smooth scroll here guarantees row callbacks and
            // contentLayer.top(...) are resolved together by ModularUI's calculateStyleAndLayout()
            // at the start of the next frame, eliminating 1-frame flicker.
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
            refreshScrollbarVisuals();
        }

        public UIElement root() {
            return root;
        }

        public UIElement frame() {
            return frame;
        }

        public UIElement viewport() {
            return viewport;
        }

        public UIElement scrollTrack() {
            return scrollTrack;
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

        public int firstRow() {
            return currentFirstRow;
        }

        public float subOffsetPx() {
            return currentSubOffset;
        }

        public Smooth onRowChanged(BiConsumer<Integer, Integer> listener) {
            this.rowChangedListener = listener;
            return this;
        }

        public Smooth onFrameOffset(Consumer<Float> listener) {
            this.frameOffsetListener = listener;
            return this;
        }

        public void setTotalRows(int totalRows, int visibleRows) {
            this.maxScrollPx = Math.max(0.0F, (totalRows - Math.max(1, visibleRows)) * (float) rowStepPx);
            this.targetScrollY = Math.clamp(this.targetScrollY, 0.0F, this.maxScrollPx);
            this.currentScrollY = Math.clamp(this.currentScrollY, 0.0F, this.maxScrollPx);
            applyScrollPosition();
        }

        public void resetScroll() {
            this.targetScrollY = 0.0F;
            this.currentScrollY = 0.0F;
            this.lastFrameNanos = 0L;
            applyScrollPosition();
        }

        public void scrollByRowsSmooth(float deltaRows) {
            if (maxScrollPx <= 0.0F || deltaRows == 0.0F) {
                return;
            }
            this.targetScrollY = Math.clamp(this.targetScrollY + deltaRows * rowStepPx, 0.0F, maxScrollPx);
            this.lastFrameNanos = System.nanoTime();
        }

        public void setScrollImmediate(float scrollPx) {
            float clamped = Math.clamp(scrollPx, 0.0F, maxScrollPx);
            this.targetScrollY = clamped;
            this.currentScrollY = clamped;
            this.lastFrameNanos = 0L;
            applyScrollPosition();
        }

        private void stepSmoothScroll() {
            float diff = targetScrollY - currentScrollY;
            if (Math.abs(diff) <= SNAP_EPSILON) {
                if (currentScrollY != targetScrollY) {
                    currentScrollY = targetScrollY;
                    applyScrollPosition();
                }
                lastFrameNanos = 0L;
                return;
            }
            long now = System.nanoTime();
            float dt = lastFrameNanos == 0L
                ? (1.0F / 60.0F)
                : Math.clamp((now - lastFrameNanos) / 1_000_000_000.0F, 0.001F, 0.05F);
            lastFrameNanos = now;
            float alpha = (float) (1.0D - Math.exp(-SMOOTH_SPEED * dt));
            currentScrollY = Math.clamp(currentScrollY + diff * alpha, 0.0F, maxScrollPx);
            applyScrollPosition();
        }

        private void applyScrollPosition() {
            int nextRow = Math.max(0, (int) Math.floor(currentScrollY / rowStepPx));
            float subOffset = currentScrollY - nextRow * (float) rowStepPx;
            int prevRow = this.currentFirstRow;
            this.currentFirstRow = nextRow;
            this.currentSubOffset = subOffset;
            contentLayer.layout(l -> l.top(contentBaseTop - subOffset));
            if (nextRow != prevRow && rowChangedListener != null) {
                rowChangedListener.accept(prevRow, nextRow);
            }
            if (frameOffsetListener != null) {
                frameOffsetListener.accept(subOffset);
            }
            refreshScrollbarVisuals();
        }

        private int thumbTopPixels() {
            int travel = Math.max(0, scrollTrackInnerHeight - style.thumbHeight());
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
                if (localY >= currentThumbTop && localY < currentThumbTop + style.thumbHeight()) {
                    grabOffset = localY - currentThumbTop;
                } else {
                    grabOffset = style.thumbHeight() * 0.5F;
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
            int travel = Math.max(1, scrollTrackInnerHeight - style.thumbHeight());
            float fraction = Math.clamp(targetTop / travel, 0.0F, 1.0F);
            setScrollImmediate(fraction * maxScrollPx);
        }
    }
}
