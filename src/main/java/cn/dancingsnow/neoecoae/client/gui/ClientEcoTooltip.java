package cn.dancingsnow.neoecoae.client.gui;

import cn.dancingsnow.neoecoae.client.font.EcoTooltipFont;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Divider;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Header;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.HintLine;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.KeyValue;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.LaneBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.ProgressBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Section;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Segment;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.SegmentedBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.SwatchKeyValue;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.TextLine;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/**
 * Client renderer for {@link EcoTooltip}, drawing headers with rounded pill badges, 1px tech
 * dividers, 2-column key-value rows, swatch rows, progress/segmented bars, and compact footer hints
 * using AnvilLib SDF typography.
 */
public final class ClientEcoTooltip implements ClientTooltipComponent {
    private static final int HEADER_HEIGHT = 10;
    private static final int DIVIDER_HEIGHT = 5;
    private static final int KV_HEIGHT = 9;
    private static final int BAR_HEIGHT = 7;
    private static final int LANE_BAR_HEIGHT = 9;
    private static final int TEXT_HEIGHT = 9;
    private static final int HINT_HEIGHT = 8;

    private static final int HEADER_BADGE_GAP = 8;
    private static final int BADGE_PAD_X = 3;
    private static final int BADGE_HEIGHT = 10;
    private static final int KV_GAP = 12;
    private static final int LANE_BAR_GAP = 5;
    private static final int LANE_BAR_MIN_WIDTH = 34;
    private static final int SWATCH_SIZE = 5;
    private static final int SWATCH_GAP = 4;

    private static final int COLOR_DIVIDER_BASE = 0xFF3E2E5C;
    private static final int COLOR_BAR_BORDER = 0xFF4C396E;
    private static final int COLOR_BAR_TRACK = 0xFF160E24;
    private static final int COLOR_SWATCH_RIM = 0xFF0A0612;

    private final EcoTooltip tooltip;

    public ClientEcoTooltip(EcoTooltip tooltip) {
        this.tooltip = tooltip;
    }

    @Override
    public int getWidth(Font ignored) {
        Font headerFont = EcoTooltipFont.header();
        Font bodyFont = EcoTooltipFont.body();
        Font smallFont = EcoTooltipFont.small();
        int width = tooltip.minWidth();
        int maxLaneLabelW = 0;
        int maxLaneRightW = 0;
        boolean hasLaneBar = false;
        for (Section section : tooltip.sections()) {
            if (section instanceof LaneBar(var label, var ignoredProg, var ignoredS, var ignoredE, var rightText, var ignoredC)) {
                hasLaneBar = true;
                maxLaneLabelW = Math.max(maxLaneLabelW, smallFont.width(label));
                maxLaneRightW = Math.max(maxLaneRightW, smallFont.width(rightText));
                continue;
            }
            int w = switch (section) {
                case Header(var title, var badge) -> {
                    int tw = headerFont.width(title);
                    if (badge != null) {
                        tw += HEADER_BADGE_GAP + smallFont.width(badge.text()) + BADGE_PAD_X * 2;
                    }
                    yield tw;
                }
                case Divider() -> 0;
                case KeyValue(var label, var value, var ignoredColor) ->
                    bodyFont.width(label) + KV_GAP + bodyFont.width(value);
                case SwatchKeyValue(var ignoredSwatch, var label, var value, var ignoredColor) ->
                    SWATCH_SIZE + SWATCH_GAP + bodyFont.width(label) + KV_GAP + bodyFont.width(value);
                case ProgressBar ignoredBar -> 0;
                case SegmentedBar ignoredBar -> 0;
                case LaneBar ignoredLane -> 0;
                case TextLine(var text, var ignoredColor) -> bodyFont.width(text);
                case HintLine(var text) -> smallFont.width(text);
            };
            if (w > width) {
                width = w;
            }
        }
        if (hasLaneBar) {
            int laneWidth = maxLaneLabelW + LANE_BAR_GAP + LANE_BAR_MIN_WIDTH + LANE_BAR_GAP + maxLaneRightW;
            if (laneWidth > width) {
                width = laneWidth;
            }
        }
        return width;
    }

    @Override
    public int getHeight(Font ignored) {
        int height = 0;
        for (Section section : tooltip.sections()) {
            height += sectionHeight(section);
        }
        // GuiGraphicsExtractor.tooltip subtracts 2px trailing gap when there is no extra-space split;
        // returning contentHeight + 2 keeps top and bottom padding strictly symmetric inside the frame.
        return height > 0 ? height + 2 : 0;
    }

    @Override
    public void extractImage(Font ignored, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
        Font headerFont = EcoTooltipFont.header();
        Font bodyFont = EcoTooltipFont.body();
        Font smallFont = EcoTooltipFont.small();
        int maxLaneLabelW = 0;
        int maxLaneRightW = 0;
        for (Section section : tooltip.sections()) {
            if (section instanceof LaneBar(var label, var ignoredProg, var ignoredS, var ignoredE, var rightText, var ignoredC)) {
                maxLaneLabelW = Math.max(maxLaneLabelW, smallFont.width(label));
                maxLaneRightW = Math.max(maxLaneRightW, smallFont.width(rightText));
            }
        }
        int cursorY = y;

        for (Section section : tooltip.sections()) {
            switch (section) {
                case Header(var title, var badge) -> {
                    graphics.text(headerFont, title, x, cursorY + 1, EcoTooltip.COLOR_TITLE, false);
                    if (badge != null) {
                        drawBadge(graphics, smallFont, badge, x + width, cursorY);
                    }
                }
                case Divider() -> {
                    int lineY = cursorY + 2;
                    graphics.fill(x, lineY, x + width, lineY + 1, COLOR_DIVIDER_BASE);
                }
                case KeyValue(var label, var value, var valueColor) -> {
                    int textY = cursorY + 1;
                    graphics.text(bodyFont, label, x, textY, EcoTooltip.COLOR_LABEL, false);
                    int vw = bodyFont.width(value);
                    graphics.text(bodyFont, value, x + width - vw, textY, valueColor, false);
                }
                case SwatchKeyValue(var swatchColor, var label, var value, var valueColor) -> {
                    int swatchY = cursorY + 2;
                    int opaqueSwatch = swatchColor | 0xFF000000;
                    graphics.fill(x, swatchY, x + SWATCH_SIZE, swatchY + SWATCH_SIZE, COLOR_SWATCH_RIM);
                    graphics.fill(x + 1, swatchY + 1, x + SWATCH_SIZE - 1, swatchY + SWATCH_SIZE - 1, opaqueSwatch);
                    int textY = cursorY + 1;
                    graphics.text(bodyFont, label, x + SWATCH_SIZE + SWATCH_GAP, textY, EcoTooltip.COLOR_LABEL, false);
                    int vw = bodyFont.width(value);
                    graphics.text(bodyFont, value, x + width - vw, textY, valueColor, false);
                }
                case ProgressBar(var ratio, var startColor, var endColor) ->
                    drawProgressBar(graphics, x, cursorY + 1, width, ratio, startColor, endColor);
                case SegmentedBar(var segments) ->
                    drawSegmentedBar(graphics, x, cursorY + 1, width, segments);
                case LaneBar(var label, var progress, var startColor, var endColor, var rightText, var rightColor) ->
                    drawLaneBar(
                        graphics,
                        smallFont,
                        x,
                        cursorY,
                        width,
                        maxLaneLabelW,
                        maxLaneRightW,
                        label,
                        progress,
                        startColor,
                        endColor,
                        rightText,
                        rightColor
                    );
                case TextLine(var text, var color) ->
                    graphics.text(bodyFont, text, x, cursorY + 1, color, false);
                case HintLine(var text) ->
                    graphics.text(smallFont, text, x, cursorY + 1, EcoTooltip.COLOR_MUTED, false);
            }
            cursorY += sectionHeight(section);
        }
    }

    private static int sectionHeight(Section section) {
        return switch (section) {
            case Header ignored -> HEADER_HEIGHT;
            case Divider ignored -> DIVIDER_HEIGHT;
            case KeyValue ignored -> KV_HEIGHT;
            case SwatchKeyValue ignored -> KV_HEIGHT;
            case ProgressBar ignored -> BAR_HEIGHT;
            case SegmentedBar ignored -> BAR_HEIGHT;
            case LaneBar ignored -> LANE_BAR_HEIGHT;
            case TextLine ignored -> TEXT_HEIGHT;
            case HintLine ignored -> HINT_HEIGHT;
        };
    }

    private static void drawBadge(GuiGraphicsExtractor graphics, Font smallFont, Badge badge, int rightX, int topY) {
        int textW = smallFont.width(badge.text());
        int badgeW = textW + BADGE_PAD_X * 2;
        int leftX = rightX - badgeW;
        // 1px chamfered-corner tech pill: border silhouette + inner translucent fill
        graphics.fill(leftX + 1, topY, rightX - 1, topY + BADGE_HEIGHT, badge.borderColor());
        graphics.fill(leftX, topY + 1, rightX, topY + BADGE_HEIGHT - 1, badge.borderColor());
        graphics.fill(leftX + 1, topY + 1, rightX - 1, topY + BADGE_HEIGHT - 1, badge.bgColor());
        graphics.text(smallFont, badge.text(), leftX + BADGE_PAD_X, topY + 2, badge.textColor(), false);
    }

    private static void drawProgressBar(
        GuiGraphicsExtractor graphics,
        int x,
        int y,
        int width,
        double ratio,
        int startColor,
        int endColor
    ) {
        int barH = 5;
        graphics.fill(x, y, x + width, y + barH, COLOR_BAR_BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + barH - 1, COLOR_BAR_TRACK);
        int innerW = Math.max(0, width - 2);
        int fillW = ratio > 0.0D ? Math.max(2, (int) Math.round(innerW * Math.clamp(ratio, 0.0D, 1.0D))) : 0;
        fillW = Math.min(innerW, fillW);
        if (fillW > 0) {
            graphics.fillGradient(x + 1, y + 1, x + 1 + fillW, y + barH - 1, startColor, endColor);
        }
    }

    private static void drawLaneBar(
        GuiGraphicsExtractor graphics,
        Font smallFont,
        int x,
        int y,
        int width,
        int maxLabelW,
        int maxRightW,
        net.minecraft.network.chat.Component label,
        float progress,
        int startColor,
        int endColor,
        net.minecraft.network.chat.Component rightText,
        int rightColor
    ) {
        int textY = y + 1;
        int rightW = smallFont.width(rightText);
        graphics.text(smallFont, label, x, textY, EcoTooltip.COLOR_LABEL, false);
        graphics.text(smallFont, rightText, x + width - rightW, textY, rightColor, false);

        int barX = x + maxLabelW + LANE_BAR_GAP;
        int barW = Math.max(8, width - maxLabelW - maxRightW - LANE_BAR_GAP * 2);
        int barY = y + 2;
        int barH = 5;
        graphics.fill(barX, barY, barX + barW, barY + barH, COLOR_BAR_BORDER);
        graphics.fill(barX + 1, barY + 1, barX + barW - 1, barY + barH - 1, COLOR_BAR_TRACK);
        int innerW = Math.max(0, barW - 2);
        if (innerW <= 0) {
            return;
        }
        int fillW = progress < 0.0F
            ? innerW
            : (progress > 0.0F ? Math.max(2, Math.round(innerW * Math.clamp(progress, 0.0F, 1.0F))) : 0);
        fillW = Math.min(innerW, fillW);
        if (fillW > 0) {
            graphics.fillGradient(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, startColor, endColor);
        }
    }

    private static void drawSegmentedBar(
        GuiGraphicsExtractor graphics,
        int x,
        int y,
        int width,
        List<Segment> segments
    ) {
        int barH = 5;
        graphics.fill(x, y, x + width, y + barH, COLOR_BAR_BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + barH - 1, COLOR_BAR_TRACK);
        int innerW = Math.max(0, width - 2);
        if (innerW <= 0 || segments.isEmpty()) {
            return;
        }
        double total = 0.0D;
        for (Segment seg : segments) {
            total += seg.share();
        }
        if (total <= 0.0D) {
            return;
        }
        int count = segments.size();
        int[] widths = new int[count];
        int allocated = 0;
        for (int i = 0; i < count; i++) {
            double share = segments.get(i).share();
            if (share > 0.0D) {
                widths[i] = Math.max(2, (int) Math.round(innerW * (share / total)));
                allocated += widths[i];
            }
        }
        while (allocated > innerW) {
            int maxIdx = -1;
            int maxW = 0;
            for (int i = 0; i < count; i++) {
                if (widths[i] > maxW) {
                    maxW = widths[i];
                    maxIdx = i;
                }
            }
            if (maxIdx < 0 || widths[maxIdx] <= 1) {
                break;
            }
            widths[maxIdx]--;
            allocated--;
        }
        if (allocated < innerW) {
            for (int i = count - 1; i >= 0; i--) {
                if (widths[i] > 0) {
                    widths[i] += (innerW - allocated);
                    break;
                }
            }
        }
        int cursorX = x + 1;
        for (int i = 0; i < count; i++) {
            int segW = widths[i];
            if (segW <= 0) {
                continue;
            }
            int baseColor = segments.get(i).color() | 0xFF000000;
            int topColor = brighten(baseColor, 0.22F);
            int botColor = darken(baseColor, 0.18F);
            graphics.fillGradient(cursorX, y + 1, cursorX + segW, y + barH - 1, topColor, botColor);
            cursorX += segW;
        }
    }

    private static int brighten(int argb, float amount) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, Math.round(((argb >>> 16) & 0xFF) + (255 - ((argb >>> 16) & 0xFF)) * amount));
        int g = Math.min(255, Math.round(((argb >>> 8) & 0xFF) + (255 - ((argb >>> 8) & 0xFF)) * amount));
        int b = Math.min(255, Math.round((argb & 0xFF) + (255 - (argb & 0xFF)) * amount));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int darken(int argb, float amount) {
        int a = (argb >>> 24) & 0xFF;
        float factor = 1.0F - amount;
        int r = Math.max(0, Math.round(((argb >>> 16) & 0xFF) * factor));
        int g = Math.max(0, Math.round(((argb >>> 8) & 0xFF) * factor));
        int b = Math.max(0, Math.round((argb & 0xFF) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
