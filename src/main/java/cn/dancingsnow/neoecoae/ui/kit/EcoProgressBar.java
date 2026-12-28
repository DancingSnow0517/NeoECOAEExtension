package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.ScrollDataSource;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Reusable arbitrary-size tiled progress and energy bar component styled exclusively via {@code eco.lss}
 * using {@link com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture.WrapMode#REPEAT} (zero stretching, zero custom draw).
 */
public final class EcoProgressBar {
    private static final int DEFAULT_WIDTH = 18;
    private static final int DEFAULT_HEIGHT = 6;

    private EcoProgressBar() {
    }

    /**
     * Reusable client-driven horizontal storage progress bar (track + clipped full-width fill, zero extra
     * sync binding) so unstretched highlight strips (such as the 1px bright center line on channel bars)
     * remain crisp at every fill width.
     */
    public static final class StorageBar {
        private final UIElement track;
        private final UIElement clip;
        private final int maxFillWidth;

        private StorageBar(UIElement track, UIElement clip, int maxFillWidth) {
            this.track = track;
            this.clip = clip;
            this.maxFillWidth = maxFillWidth;
        }

        public UIElement element() {
            return track;
        }

        public void setRatio(float ratio, boolean nonEmpty) {
            int px = nonEmpty ? Math.max(2, Math.round(maxFillWidth * Math.clamp(ratio, 0.0F, 1.0F))) : 0;
            clip.layout(l -> l.width(px));
        }

        public void setVisible(boolean visible) {
            track.layout(l -> l.display(visible ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
        }
    }

    /**
     * Creates a client-driven horizontal storage progress bar with its own track background and clipped fill.
     */
    public static StorageBar storageBar(int width, int height, String trackClass, String fillClass) {
        UIElement fill = new UIElement()
            .addClass(fillClass)
            .layout(l -> l.width(width).height(height).flexShrink(0));
        fill.setAllowHitTest(false);

        UIElement clip = EcoLayout.row(fill)
            .layout(l -> l.width(0).height(height).justifyContent(AlignContent.FLEX_START));
        clip.setOverflowVisible(false);
        clip.setAllowHitTest(false);

        UIElement track = EcoLayout.row(clip)
            .addClass(trackClass)
            .layout(l -> l.width(width).height(height).justifyContent(AlignContent.FLEX_START));
        track.setOverflowVisible(false);
        track.setAllowHitTest(false);
        return new StorageBar(track, clip, width);
    }

    /**
     * Compact 18x6 looping crafting progress bar driven by LDLib2's {@link ScrollDataSource}
     * completing one exact cycle every {@code cycleTicks} client ticks (e.g. {@code 40} = 2.0 s).
     */
    public static UIElement looping(int cycleTicks) {
        int safeTicks = Math.max(2, cycleTicks);
        int innerW = DEFAULT_WIDTH - 2;
        int innerH = DEFAULT_HEIGHT - 2;

        UIElement fill = new UIElement()
            .addClass("eco-progress-fill")
            .layout(l -> l.width(innerW).height(innerH).flexShrink(0));
        fill.setAllowHitTest(false);

        UIElement clip = EcoLayout.row(fill)
            .layout(l -> l.width(0).height(innerH).justifyContent(AlignContent.FLEX_START));
        clip.setOverflowVisible(false);
        clip.setAllowHitTest(false);

        List<Integer> frames = IntStream.range(0, safeTicks)
            .map(t -> Math.round((float) innerW * t / (safeTicks - 1)))
            .boxed()
            .toList();
        BindableValue<Integer> track = new BindableValue<>(0);
        track.addClass("eco-progress-track");
        track.addChild(clip);
        track.layout(l -> l
            .flexDirection(FlexDirection.ROW)
            .width(DEFAULT_WIDTH)
            .height(DEFAULT_HEIGHT)
            .justifyContent(AlignContent.FLEX_START)
            .alignItems(AlignItems.CENTER));
        track.bindDataSource(ScrollDataSource.of(frames).frequency(1));
        track.registerValueListener(px -> clip.layout(l -> l.width(px == null ? 0 : Math.clamp(px, 0, innerW))));
        return track;
    }

    /**
     * Arbitrary-size top-to-bottom sprite progress bar driven by LDLib2's {@link ScrollDataSource}
     * (e.g. the 30x30 cooling snowflake indicator completing one cycle every {@code cycleTicks}).
     */
    public static UIElement loopingVerticalTopDown(
        int width,
        int height,
        String emptyClass,
        String fillClass,
        int cycleTicks
    ) {
        int safeTicks = Math.max(2, cycleTicks);

        UIElement fill = new UIElement()
            .addClass(fillClass)
            .layout(l -> l.width(width).height(height).flexShrink(0));
        fill.setAllowHitTest(false);

        UIElement clip = EcoLayout.column(fill)
            .layout(l -> l.width(width).height(0).justifyContent(AlignContent.FLEX_START));
        clip.setOverflowVisible(false);
        clip.setAllowHitTest(false);

        List<Integer> frames = IntStream.range(0, safeTicks)
            .map(t -> Math.round((float) height * t / (safeTicks - 1)))
            .boxed()
            .toList();
        BindableValue<Integer> track = new BindableValue<>(0);
        track.addClass(emptyClass);
        track.addChild(clip);
        track.layout(l -> l
            .flexDirection(FlexDirection.COLUMN)
            .width(width)
            .height(height)
            .justifyContent(AlignContent.FLEX_START)
            .alignItems(AlignItems.CENTER));
        track.bindDataSource(ScrollDataSource.of(frames).frequency(1));
        track.registerValueListener(px -> clip.layout(l -> l.height(px == null ? 0 : Math.clamp(px, 0, height))));
        return track;
    }

    /**
     * Compact 18x6 horizontal crafting progress bar (e.g. standalone Integrated Working Station).
     */
    public static UIElement create(IntSupplier currentSupplier, int maxSteps) {
        int safeMax = Math.max(1, maxSteps);
        double[] syncedRatio = {clampRatio(currentSupplier.getAsInt() / (double) safeMax)};
        return horizontal(
            DEFAULT_WIDTH,
            DEFAULT_HEIGHT,
            "eco-progress-track",
            "eco-progress-fill",
            () -> currentSupplier.getAsInt() / (double) safeMax,
            () -> List.of(Component.literal("%.0f%%".formatted(syncedRatio[0] * 100.0))),
            syncedRatio
        );
    }

    /**
     * Arbitrary-size left-to-right tiled bar with 1px bordered track and repeating fill texture.
     */
    public static UIElement horizontal(
        int outerWidth,
        int outerHeight,
        String trackClass,
        String fillClass,
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier
    ) {
        return horizontal(outerWidth, outerHeight, trackClass, fillClass, ratioSupplier, tooltipSupplier, null);
    }

    private static UIElement horizontal(
        int outerWidth,
        int outerHeight,
        String trackClass,
        String fillClass,
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier,
        double @Nullable [] ratioMirror
    ) {
        int innerW = Math.max(1, outerWidth - 2);
        int innerH = Math.max(1, outerHeight - 2);

        UIElement fill = new UIElement()
            .addClass(fillClass)
            .layout(l -> l.width(innerW).height(innerH).flexShrink(0));
        fill.setAllowHitTest(false);

        int initialW = Math.round(innerW * clampRatio(ratioSupplier.getAsDouble()));
        UIElement clip = EcoLayout.row(fill)
            .layout(l -> l.width(initialW).height(innerH).justifyContent(AlignContent.FLEX_START));
        clip.setOverflowVisible(false);
        clip.setAllowHitTest(false);

        UIElement track = EcoLayout.row(clip)
            .addClass(trackClass)
            .layout(l -> l
                .width(outerWidth)
                .height(outerHeight)
                .justifyContent(AlignContent.FLEX_START)
                .alignItems(AlignItems.CENTER));

        attachSyncedRatio(track, ratioSupplier, ratio -> {
            if (ratioMirror != null) {
                ratioMirror[0] = ratio;
            }
            clip.layout(l -> l.width(Math.round(innerW * ratio)));
        });
        attachTooltip(track, tooltipSupplier);
        return track;
    }

    /**
     * Arbitrary-size bottom-to-top tiled bar with 1px bordered track and repeating fill texture.
     */
    public static UIElement vertical(
        int outerWidth,
        int outerHeight,
        String trackClass,
        String fillClass,
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier
    ) {
        int innerW = Math.max(1, outerWidth - 2);
        int innerH = Math.max(1, outerHeight - 2);

        UIElement fill = new UIElement()
            .addClass(fillClass)
            .layout(l -> l.width(innerW).height(innerH).flexShrink(0));
        fill.setAllowHitTest(false);

        int initialH = Math.round(innerH * clampRatio(ratioSupplier.getAsDouble()));
        UIElement clip = EcoLayout.column(fill)
            .layout(l -> l
                .width(innerW)
                .height(initialH)
                .justifyContent(AlignContent.FLEX_END)
                .alignItems(AlignItems.CENTER));
        clip.setOverflowVisible(false);
        clip.setAllowHitTest(false);

        UIElement track = EcoLayout.column(clip)
            .addClass(trackClass)
            .layout(l -> l
                .width(outerWidth)
                .height(outerHeight)
                .justifyContent(AlignContent.FLEX_END)
                .alignItems(AlignItems.CENTER));

        attachSyncedRatio(track, ratioSupplier, ratio -> clip.layout(l -> l.height(Math.round(innerH * ratio))));
        attachTooltip(track, tooltipSupplier);
        return track;
    }

    static void attachSyncedRatio(
        UIElement parent,
        DoubleSupplier ratioSupplier,
        java.util.function.Consumer<Float> onRatio
    ) {
        BindableValue<Float> synced = new BindableValue<>(clampRatio(ratioSupplier.getAsDouble()));
        synced.bind(DataBindingBuilder.floatValS2C(() -> clampRatio(ratioSupplier.getAsDouble())).build());
        synced.registerValueListener(val -> onRatio.accept(val == null ? 0.0F : Math.clamp(val, 0.0F, 1.0F)));
        synced.setDisplay(false);
        parent.addChild(synced);
    }

    /**
     * Arbitrary-size left-to-right tiled bar with 1px bordered track and repeating fill texture,
     * supporting rich {@link HoverTooltips}.
     */
    public static UIElement horizontalRich(
        int outerWidth,
        int outerHeight,
        String trackClass,
        String fillClass,
        DoubleSupplier ratioSupplier,
        Supplier<HoverTooltips> tooltipSupplier
    ) {
        UIElement track = horizontal(outerWidth, outerHeight, trackClass, fillClass, ratioSupplier, List::of, null);
        attachRichTooltip(track, tooltipSupplier);
        return track;
    }

    /**
     * Arbitrary-size bottom-to-top tiled bar with 1px bordered track and repeating fill texture,
     * supporting rich {@link HoverTooltips}.
     */
    public static UIElement verticalRich(
        int outerWidth,
        int outerHeight,
        String trackClass,
        String fillClass,
        DoubleSupplier ratioSupplier,
        Supplier<HoverTooltips> tooltipSupplier
    ) {
        UIElement track = vertical(outerWidth, outerHeight, trackClass, fillClass, ratioSupplier, List::of);
        attachRichTooltip(track, tooltipSupplier);
        return track;
    }

    static void attachRichTooltip(UIElement element, Supplier<HoverTooltips> tooltipSupplier) {
        element.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HoverTooltips tip = tooltipSupplier.get();
            if (tip != null && !tip.tooltips().isEmpty()) {
                event.hoverTooltips = tip;
                event.stopImmediatePropagation();
            }
        });
    }

    static void attachTooltip(UIElement element, Supplier<List<Component>> tooltipSupplier) {
        element.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            List<Component> lines = tooltipSupplier.get();
            if (!lines.isEmpty()) {
                event.hoverTooltips = HoverTooltips.create(lines.toArray(Object[]::new));
            }
        });
    }

    static float clampRatio(double raw) {
        return Double.isFinite(raw) ? (float) Math.clamp(raw, 0.0, 1.0) : 0.0F;
    }
}
