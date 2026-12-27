package cn.dancingsnow.neoecoae.gui.common;

import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Small 26.1 drawing shims. {@link GuiGraphicsExtractor#text} only accepts integer positions and
 * drops text whose color has no alpha; the 1.21.1 {@code drawString} accepted float positions.
 */
public final class GuiDraw {
    private GuiDraw() {
    }

    /** Use whole screen pixels per font pixel whenever the panel's 8-unit rows allow it. */
    public static float hostTextScale() {
        return hostTextScale(Minecraft.getInstance().getWindow().getGuiScale());
    }

    private static float hostTextScale(int guiScale) {
        return guiScale < 3 ? 0.75F : (int) (guiScale * 0.8F) / (float) guiScale;
    }

    public static String hostValue(Font font, float width, String... candidates) {
        float scale = hostTextScale();
        for (String candidate : candidates) {
            if (font.width(candidate) * scale <= width) {
                return candidate;
            }
        }
        return candidates[candidates.length - 1];
    }

    public static void hostText(
            GuiGraphicsExtractor graphics, Component text,
            float x, float y, float width, int color, Horizontal alignment
    ) {
        var client = Minecraft.getInstance();
        var font = client.font;
        int guiScale = client.getWindow().getGuiScale();
        float scale = hostTextScale(guiScale);
        int limit = (int) (width / scale);
        if (text == null || limit <= 0) {
            return;
        }

        var line = text.getVisualOrderText();
        int length = font.width(line);
        if (length > limit) {
            if (limit < font.width(CommonComponents.ELLIPSIS)) {
                return;
            }
            line = ComponentRenderUtils.clipText(text, font, limit);
            length = font.width(line);
        }
        float spare = width - length * scale;
        float offset = switch (alignment) {
            case CENTER -> spare / 2;
            case RIGHT -> spare;
            default -> 0;
        };

        float left = Math.round((x + offset) * guiScale) / (float) guiScale;
        float top = Math.round(y * guiScale) / (float) guiScale;
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(left, top);
            pose.scale(scale, scale);
            text(graphics, font, line, 0, 0, color, false);
        } finally {
            pose.popMatrix();
        }
    }

    public static void hostInfoRow(
            GuiGraphicsExtractor graphics, float x, float y,
            Component first, int firstColor, Component second, int secondColor
    ) {
        hostText(graphics, first, x, y + 4, HostText.INFO_WIDTH, firstColor, Horizontal.LEFT);
        hostText(graphics, second, x, y + 14, HostText.INFO_WIDTH, secondColor, Horizontal.LEFT);
    }

    public static int opaque(int color) {
        // Same rule as 1.21.1 Font#adjustColor: near-zero alpha meant "opaque".
        return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
    }

    public static void text(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, int color, boolean shadow) {
        if (x == (int) x && y == (int) y) {
            graphics.text(font, text, (int) x, (int) y, opaque(color), shadow);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.text(font, text, 0, 0, opaque(color), shadow);
        graphics.pose().popMatrix();
    }

    public static void text(GuiGraphicsExtractor graphics, Font font, Component text, float x, float y, int color, boolean shadow) {
        if (x == (int) x && y == (int) y) {
            graphics.text(font, text, (int) x, (int) y, opaque(color), shadow);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.text(font, text, 0, 0, opaque(color), shadow);
        graphics.pose().popMatrix();
    }

    public static void text(GuiGraphicsExtractor graphics, Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow) {
        if (x == (int) x && y == (int) y) {
            graphics.text(font, text, (int) x, (int) y, opaque(color), shadow);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.text(font, text, 0, 0, opaque(color), shadow);
        graphics.pose().popMatrix();
    }
}
