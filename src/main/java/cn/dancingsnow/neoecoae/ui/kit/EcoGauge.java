package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * Reusable telemetry gauges styled exclusively via {@code eco.lss} classes.
 * Tiled segmented energy and chevron bars delegate directly to {@link EcoProgressBar} so they scale to any size
 * without stretching.
 */
public final class EcoGauge {
    private static final int THERMOMETER_BULB_MIN = 7;
    private static final int THERMOMETER_SPAN = 39;
    private static final int THERMOMETER_INNER_H = 46;

    private EcoGauge() {
    }

    /**
     * Bulb-shaped 12x48 thermometer with rainbow fill rising from the bottom bulb (7..46px).
     */
    public static UIElement thermometer(
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier
    ) {
        UIElement fill = new UIElement()
            .addClass("eco-thermometer-fill")
            .layout(l -> l.width(10).height(THERMOMETER_INNER_H).flexShrink(0));
        fill.setAllowHitTest(false);

        int initialH = thermometerHeight(EcoProgressBar.clampRatio(ratioSupplier.getAsDouble()));
        UIElement clip = EcoLayout.column(fill)
            .layout(l -> l
                .width(10)
                .height(initialH)
                .justifyContent(AlignContent.FLEX_END)
                .alignItems(AlignItems.CENTER));
        clip.setOverflowVisible(false);
        clip.setAllowHitTest(false);

        UIElement track = EcoLayout.column(clip)
            .addClass("eco-thermometer-track")
            .layout(l -> l
                .width(12)
                .height(48)
                .justifyContent(AlignContent.FLEX_END)
                .alignItems(AlignItems.CENTER));

        EcoProgressBar.attachSyncedRatio(track, ratioSupplier, ratio ->
            clip.layout(l -> l.height(thermometerHeight(ratio))));
        EcoProgressBar.attachTooltip(track, tooltipSupplier);
        return track;
    }

    /**
     * Segmented 10x48 vertical battery energy bar tiled without stretching.
     */
    public static UIElement energyBar(
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier
    ) {
        return energyBar(10, 48, ratioSupplier, tooltipSupplier);
    }

    /**
     * Arbitrary-size segmented vertical battery energy bar tiled without stretching.
     */
    public static UIElement energyBar(
        int width,
        int height,
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier
    ) {
        return EcoProgressBar.vertical(
            width,
            height,
            "eco-energy-track",
            "eco-energy-fill",
            ratioSupplier,
            tooltipSupplier
        );
    }

    /**
     * Horizontal 59x9 chevron parallel bar tiled without stretching.
     */
    public static UIElement parallelBar(
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier
    ) {
        return parallelBar(59, 9, ratioSupplier, tooltipSupplier);
    }

    /**
     * Arbitrary-size horizontal chevron bar tiled without stretching.
     */
    public static UIElement parallelBar(
        int width,
        int height,
        DoubleSupplier ratioSupplier,
        Supplier<List<Component>> tooltipSupplier
    ) {
        return EcoProgressBar.horizontal(
            width,
            height,
            "eco-parallel-track",
            "eco-parallel-fill",
            ratioSupplier,
            tooltipSupplier
        );
    }

    /**
     * Bulb-shaped 12x48 thermometer with rich {@link HoverTooltips}.
     */
    public static UIElement thermometerRich(
        DoubleSupplier ratioSupplier,
        Supplier<HoverTooltips> tooltipSupplier
    ) {
        UIElement track = thermometer(ratioSupplier, List::of);
        EcoProgressBar.attachRichTooltip(track, tooltipSupplier);
        return track;
    }

    /**
     * Segmented 10x48 vertical battery energy bar with rich {@link HoverTooltips}.
     */
    public static UIElement energyBarRich(
        DoubleSupplier ratioSupplier,
        Supplier<HoverTooltips> tooltipSupplier
    ) {
        return EcoProgressBar.verticalRich(
            10,
            48,
            "eco-energy-track",
            "eco-energy-fill",
            ratioSupplier,
            tooltipSupplier
        );
    }

    /**
     * Horizontal 59x9 chevron parallel bar with rich {@link HoverTooltips}.
     */
    public static UIElement parallelBarRich(
        DoubleSupplier ratioSupplier,
        Supplier<HoverTooltips> tooltipSupplier
    ) {
        return EcoProgressBar.horizontalRich(
            59,
            9,
            "eco-parallel-track",
            "eco-parallel-fill",
            ratioSupplier,
            tooltipSupplier
        );
    }

    private static int thermometerHeight(float ratio) {
        return THERMOMETER_BULB_MIN + Math.round(THERMOMETER_SPAN * ratio);
    }
}
