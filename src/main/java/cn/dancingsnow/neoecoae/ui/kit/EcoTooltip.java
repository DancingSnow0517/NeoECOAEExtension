package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jspecify.annotations.Nullable;

/**
 * Server-safe declarative rich tooltip layout model rendered by {@code ClientEcoTooltip} inside
 * ECO's rounded dark-tech tooltip frame.
 */
public record EcoTooltip(List<Section> sections, int minWidth) implements TooltipComponent {
    public static final int COLOR_TITLE = 0xFFF2F6FF;
    public static final int COLOR_LABEL = 0xFF9AA5BE;
    public static final int COLOR_VALUE = 0xFFE6ECFA;
    public static final int COLOR_MUTED = 0xFF7D88A3;
    public static final int COLOR_CYAN = 0xFF63C5FF;
    public static final int COLOR_BLUE = 0xFF5FA8FF;
    public static final int COLOR_PINK = 0xFFF279C7;
    public static final int COLOR_PURPLE = 0xFFC59CFF;
    public static final int COLOR_GREEN = 0xFF5EE39A;
    public static final int COLOR_AMBER = 0xFFFFB85C;
    public static final int COLOR_RED = 0xFFFF6B73;

    public static final int DEFAULT_BAR_MIN_WIDTH = 96;

    public EcoTooltip {
        sections = List.copyOf(sections);
        minWidth = Math.max(0, minWidth);
    }

    public static Builder builder() {
        return new Builder();
    }

    public HoverTooltips toHoverTooltips() {
        return HoverTooltips.create(this);
    }

    public record Badge(Component text, int bgColor, int borderColor, int textColor) {
        public static Badge ok(Component text) {
            return new Badge(text, 0xCC133528, 0xFF39B87A, 0xFF7FF2B6);
        }

        public static Badge info(Component text) {
            return new Badge(text, 0xCC162B47, 0xFF4F8CE0, 0xFF94C8FF);
        }

        public static Badge warn(Component text) {
            return new Badge(text, 0xCC3B2811, 0xFFD9923B, 0xFFFFCE7A);
        }

        public static Badge danger(Component text) {
            return new Badge(text, 0xCC3D161E, 0xFFD94A58, 0xFFFF8F99);
        }

        public static Badge purple(Component text) {
            return new Badge(text, 0xCC2C1A42, 0xFFA16AE8, 0xFFD7B5FF);
        }

        public static Badge muted(Component text) {
            return new Badge(text, 0xCC202636, 0xFF57637E, 0xFFB0BBD2);
        }
    }

    public record Segment(double share, int color) {
        public Segment {
            share = Double.isFinite(share) ? Math.max(0.0D, share) : 0.0D;
        }
    }

    public sealed interface Section permits
        Header,
        Divider,
        KeyValue,
        SwatchKeyValue,
        ProgressBar,
        SegmentedBar,
        LaneBar,
        TextLine,
        HintLine {
    }

    public record Header(Component title, @Nullable Badge badge) implements Section {
    }

    public record Divider() implements Section {
        public static final Divider INSTANCE = new Divider();
    }

    public record KeyValue(Component label, Component value, int valueColor) implements Section {
    }

    public record SwatchKeyValue(int swatchColor, Component label, Component value, int valueColor) implements Section {
    }

    public record ProgressBar(double ratio, int startColor, int endColor) implements Section {
        public ProgressBar {
            ratio = Double.isFinite(ratio) ? Math.clamp(ratio, 0.0D, 1.0D) : 0.0D;
        }
    }

    public record SegmentedBar(List<Segment> segments) implements Section {
        public SegmentedBar {
            segments = List.copyOf(segments);
        }
    }

    /**
     * Compact inline lane progress row: {@code [label] [mini bar] [rightText]}.
     * When {@code progress < 0}, the mini bar renders as a full-width indeterminate status fill.
     */
    public record LaneBar(
        Component label,
        float progress,
        int barStartColor,
        int barEndColor,
        Component rightText,
        int rightColor
    ) implements Section {
        public LaneBar {
            progress = Float.isFinite(progress) && progress >= 0.0F ? Math.clamp(progress, 0.0F, 1.0F) : -1.0F;
        }
    }

    public record TextLine(Component text, int color) implements Section {
    }

    public record HintLine(Component text) implements Section {
    }

    public static final class Builder {
        private final List<Section> sections = new ArrayList<>();
        private int minWidth = -1;

        private Builder() {
        }

        public Builder minWidth(int minWidth) {
            this.minWidth = Math.max(0, minWidth);
            return this;
        }

        public Builder header(Component title) {
            return header(title, null);
        }

        public Builder header(Component title, @Nullable Badge badge) {
            sections.add(new Header(title, badge));
            return this;
        }

        public Builder divider() {
            sections.add(Divider.INSTANCE);
            return this;
        }

        public Builder kv(Component label, Component value) {
            return kv(label, value, COLOR_VALUE);
        }

        public Builder kv(Component label, Component value, int valueColor) {
            sections.add(new KeyValue(label, value, valueColor));
            return this;
        }

        public Builder kv(Component label, String value, int valueColor) {
            return kv(label, Component.literal(value), valueColor);
        }

        public Builder swatchKv(int swatchColor, Component label, Component value, int valueColor) {
            sections.add(new SwatchKeyValue(swatchColor, label, value, valueColor));
            return this;
        }

        public Builder progressBar(double ratio, int startColor, int endColor) {
            sections.add(new ProgressBar(ratio, startColor, endColor));
            return this;
        }

        public Builder segmentedBar(List<Segment> segments) {
            sections.add(new SegmentedBar(segments));
            return this;
        }

        public Builder laneBar(
            Component label,
            float progress,
            int barStartColor,
            int barEndColor,
            Component rightText,
            int rightColor
        ) {
            sections.add(new LaneBar(label, progress, barStartColor, barEndColor, rightText, rightColor));
            return this;
        }

        public Builder text(Component text) {
            return text(text, COLOR_VALUE);
        }

        public Builder text(Component text, int color) {
            sections.add(new TextLine(text, color));
            return this;
        }

        public Builder hint(Component text) {
            sections.add(new HintLine(text));
            return this;
        }

        public EcoTooltip build() {
            int resolvedMinWidth = this.minWidth;
            if (resolvedMinWidth < 0) {
                boolean hasBar = false;
                for (Section section : sections) {
                    if (section instanceof ProgressBar || section instanceof SegmentedBar || section instanceof LaneBar) {
                        hasBar = true;
                        break;
                    }
                }
                resolvedMinWidth = hasBar ? DEFAULT_BAR_MIN_WIDTH : 0;
            }
            return new EcoTooltip(sections, resolvedMinWidth);
        }

        public HoverTooltips toHoverTooltips() {
            return build().toHoverTooltips();
        }
    }
}
