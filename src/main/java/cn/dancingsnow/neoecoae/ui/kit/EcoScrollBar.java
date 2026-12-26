package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * Reusable vertical ECO scrollbar styled exclusively via {@code eco.lss}
 * ({@code .eco-scrollbar-track}, {@code .eco-scroll-thumb-active}, {@code .eco-scroll-thumb-idle}).
 * Supports mouse-wheel scrolling, click-to-jump, and smooth thumb dragging.
 */
public final class EcoScrollBar {
    public static final int DEFAULT_WIDTH = 8;
    public static final int DEFAULT_THUMB_HEIGHT = 15;

    private final UIElement track;
    private final UIElement thumb;
    private final int innerHeight;
    private final int thumbHeight;
    private final List<IntConsumer> listeners = new ArrayList<>();

    private int maxOffset;
    private int offset;
    private float grabOffset;

    private EcoScrollBar(int width, int height, int thumbHeight) {
        this.innerHeight = Math.max(thumbHeight, height - 2);
        this.thumbHeight = Math.min(thumbHeight, this.innerHeight);

        this.thumb = new UIElement()
            .addClass("eco-scroll-thumb-idle")
            .layout(l -> l.width(Math.max(2, width - 2)).height(this.thumbHeight).marginTop(0));
        this.thumb.setAllowHitTest(false);

        this.track = EcoLayout.column(this.thumb)
            .addClass("eco-scrollbar-track")
            .layout(l -> l.width(width).height(height).alignItems(AlignItems.CENTER));

        wireInteractions();
    }

    public static EcoScrollBar vertical(int height) {
        return new EcoScrollBar(DEFAULT_WIDTH, height, DEFAULT_THUMB_HEIGHT);
    }

    public static EcoScrollBar vertical(int width, int height, int thumbHeight) {
        return new EcoScrollBar(width, height, thumbHeight);
    }

    public UIElement element() {
        return track;
    }

    public int offset() {
        return offset;
    }

    public int maxOffset() {
        return maxOffset;
    }

    public boolean isScrollable() {
        return maxOffset > 0;
    }

    public EcoScrollBar setRange(int totalItems, int visibleItems) {
        return setRange(Math.max(0, totalItems - Math.max(1, visibleItems)));
    }

    public EcoScrollBar setRange(int maxOffset) {
        int clampedMax = Math.max(0, maxOffset);
        int clampedOffset = Math.clamp(this.offset, 0, clampedMax);
        boolean changed = clampedOffset != this.offset;
        this.maxOffset = clampedMax;
        this.offset = clampedOffset;
        refreshVisuals();
        if (changed) {
            notifyListeners();
        }
        return this;
    }

    public EcoScrollBar setOffset(int nextOffset) {
        int clamped = Math.clamp(nextOffset, 0, maxOffset);
        if (clamped != this.offset) {
            this.offset = clamped;
            refreshVisuals();
            notifyListeners();
        }
        return this;
    }

    public EcoScrollBar scrollBy(int delta) {
        if (delta != 0 && maxOffset > 0) {
            setOffset(offset + delta);
        }
        return this;
    }

    public EcoScrollBar onScroll(IntConsumer listener) {
        listeners.add(listener);
        return this;
    }

    public EcoScrollBar bindWheelTarget(UIElement target) {
        target.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            if (event.deltaY != 0 && maxOffset > 0) {
                scrollBy(event.deltaY < 0 ? 1 : -1);
                event.stopImmediatePropagation();
            }
        });
        return this;
    }

    public EcoScrollBar setTooltip(Supplier<List<Component>> tooltipSupplier) {
        track.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            List<Component> lines = tooltipSupplier.get();
            if (!lines.isEmpty()) {
                event.hoverTooltips = HoverTooltips.create(lines.toArray(Object[]::new));
            }
        });
        return this;
    }

    int thumbTopPixels() {
        int travel = Math.max(0, innerHeight - thumbHeight);
        return maxOffset <= 0 ? 0 : Math.round((float) travel * offset / maxOffset);
    }

    private void wireInteractions() {
        bindWheelTarget(track);

        track.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button != 0 || maxOffset <= 0) {
                return;
            }
            float localY = event.y - (track.getPositionY() + 1.0F);
            float currentThumbTop = thumbTopPixels();
            if (localY >= currentThumbTop && localY < currentThumbTop + thumbHeight) {
                grabOffset = localY - currentThumbTop;
            } else {
                grabOffset = thumbHeight * 0.5F;
                jumpToLocalY(localY - grabOffset);
            }
            if (track.getModularUI() != null) {
                track.getModularUI().getDragHandler().startDrag(this, null, track);
            }
            event.hasHandler = true;
            event.stopImmediatePropagation();
        });

        track.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, event -> {
            if (maxOffset <= 0) {
                return;
            }
            float localY = event.y - (track.getPositionY() + 1.0F);
            jumpToLocalY(localY - grabOffset);
            event.stopImmediatePropagation();
        });
    }

    private void jumpToLocalY(float targetTop) {
        int travel = Math.max(1, innerHeight - thumbHeight);
        float fraction = Math.clamp(targetTop / travel, 0.0F, 1.0F);
        setOffset(Math.round(fraction * maxOffset));
    }

    private void refreshVisuals() {
        boolean active = maxOffset > 0;
        thumb.removeClass(active ? "eco-scroll-thumb-idle" : "eco-scroll-thumb-active");
        thumb.addClass(active ? "eco-scroll-thumb-active" : "eco-scroll-thumb-idle");
        int top = thumbTopPixels();
        thumb.layout(l -> l.marginTop(top));
    }

    private void notifyListeners() {
        for (IntConsumer listener : listeners) {
            listener.accept(offset);
        }
    }
}
