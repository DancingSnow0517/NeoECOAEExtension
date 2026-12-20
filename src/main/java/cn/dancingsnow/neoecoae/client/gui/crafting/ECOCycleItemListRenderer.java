package cn.dancingsnow.neoecoae.client.gui.crafting;

import appeng.client.api.AEKeyRendering;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.StackWithBounds;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.PaletteColor;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCycleItemList;
import java.math.BigInteger;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** Renders cycle members in the narrow list beside the crafting report. */
final class ECOCycleItemListRenderer {
    private static final int VISIBLE_ROWS = 7;
    private static final int ROW_HEIGHT = 23;
    private static final int CELL_WIDTH = 67;

    private final AEBaseScreen<?> screen;
    private final Blitter itemBackground;
    private final Blitter hoveredItemBackground;
    private final int x;
    private final int y;
    private final Predicate<AEKey> cycleSeed;
    private final Predicate<AEKey> missingStartupSeed;
    private StackWithBounds hoveredStack;

    ECOCycleItemListRenderer(AEBaseScreen<?> screen, int x, int y, Predicate<AEKey> cycleSeed,
            Predicate<AEKey> missingStartupSeed) {
        this.screen = screen;
        this.itemBackground = screen.getStyle().getImage("cycleItem");
        this.hoveredItemBackground = screen.getStyle().getImage("cycleItemHovered");
        this.x = x;
        this.y = y;
        this.cycleSeed = cycleSeed;
        this.missingStartupSeed = missingStartupSeed;
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, List<ECOCycleItemList.Entry> items,
            int scrollOffset) {
        render(graphics, mouseX, mouseY, items, scrollOffset, null);
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, List<ECOCycleItemList.Entry> items,
            int scrollOffset, @Nullable Integer selectedComponentId) {
        int localMouseX = mouseX - screen.getGuiLeft();
        int localMouseY = mouseY - screen.getGuiTop();
        hoveredStack = null;

        int end = Math.min(items.size(), scrollOffset + VISIBLE_ROWS);
        for (int index = scrollOffset; index < end; index++) {
            ECOCycleItemList.Entry entry = items.get(index);
            AEKey item = entry.what();
            int cellY = y + (index - scrollOffset) * ROW_HEIGHT;
            boolean hovered = localMouseX >= x && localMouseX < x + CELL_WIDTH
                && localMouseY >= cellY && localMouseY < cellY + ROW_HEIGHT - 1;
            boolean selected = selectedComponentId != null && selectedComponentId == entry.componentId();
            (hovered || selected ? hoveredItemBackground : itemBackground).dest(x, cellY).blit(graphics);
            boolean borrowedSeed = entry.exactMissing().signum() == 0 && cycleSeed.test(item);
            if (borrowedSeed) {
                graphics.fill(x, cellY, x + CELL_WIDTH, cellY + ROW_HEIGHT - 1,
                    ECOExactMaterialTableRenderer.CYCLE_SEED_OVERLAY);
            }
            int itemX = x + CELL_WIDTH - 19;
            int itemY = cellY + 3;
            List<Component> lines = new java.util.ArrayList<>();
            lines.add(totalLine(entry, AmountFormat.SLOT));
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.scale(0.5f, 0.5f);
            int textColor = screen.getStyle().getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB();
            var font = Minecraft.getInstance().font;
            float textY = Math.round(cellY + 9.0f);
            for (var line : lines) {
                int lineWidth = font.width(line);
                graphics.text(font, line,
                    (int) ((itemX - 2 - lineWidth * 0.5f) * 2), (int) (textY * 2), textColor, false);
                textY += font.lineHeight * 0.5f + 1;
            }
            pose.popMatrix();
            AEKeyRendering.drawInGui(Minecraft.getInstance(), graphics, itemX, itemY, item);

            if (hovered) {
                hoveredStack = new StackWithBounds(new GenericStack(item, 0),
                    new Rect2i(screen.getGuiLeft() + x, screen.getGuiTop() + cellY,
                        CELL_WIDTH, ROW_HEIGHT - 1));
                ((ECOCraftConfirmScreen) screen).queueMaterialTooltip(tooltip(entry, borrowedSeed));
            }
        }
    }

    private ECOCraftReportTooltips.CycleMember tooltip(ECOCycleItemList.Entry entry, boolean borrowedSeed) {
        ECOCraftReportTooltips.CycleAmount kind;
        BigInteger amount;
        if (entry.exactMissing().signum() > 0) {
            kind = entry.seedShortfallIsEstimate()
                ? ECOCraftReportTooltips.CycleAmount.ESTIMATED_SHORTFALL
                : ECOCraftReportTooltips.CycleAmount.MISSING;
            amount = entry.exactMissing();
        } else if (!entry.totalNetOutputKnown() && entry.displayedTotal().signum() == 0) {
            kind = ECOCraftReportTooltips.CycleAmount.UNKNOWN;
            amount = BigInteger.ZERO;
        } else {
            kind = entry.isCycleProduct()
                ? ECOCraftReportTooltips.CycleAmount.PRODUCED
                : ECOCraftReportTooltips.CycleAmount.CONSUMED;
            amount = entry.displayedTotal().abs();
        }
        boolean startupSeedMissing = !entry.seedShortfallIsEstimate() && missingStartupSeed.test(entry.what());
        return new ECOCraftReportTooltips.CycleMember(entry.what(), entry.componentId(), kind, amount,
            borrowedSeed, entry.seedParallelism(), startupSeedMissing);
    }

    private static Component totalLine(ECOCycleItemList.Entry entry, AmountFormat format) {
        if (entry.exactMissing().signum() > 0) {
            return Component.translatable(entry.seedShortfallIsEstimate()
                    ? "gui.neoecoae.crafting_report.seed_shortfall_estimate"
                    : "gui.neoecoae.crafting_graph.details.missing",
                ECOExactMaterialTableRenderer.formatAmount(entry.what(), entry.exactMissing(), format));
        }
        if (!entry.totalNetOutputKnown() && entry.displayedTotal().signum() == 0) {
            return Component.translatable("gui.neoecoae.crafting_report.quantity_unknown");
        }
        String translationKey = entry.isCycleProduct()
            ? "gui.neoecoae.crafting_report.total_produced"
            : "gui.neoecoae.crafting_report.total_consumed";
        return Component.translatable(translationKey,
            ECOExactMaterialTableRenderer.formatAmount(entry.what(), entry.displayedTotal(), format));
    }

    int getScrollableRows(int size) {
        return Math.max(0, size - VISIBLE_ROWS);
    }

    @Nullable ECOCycleItemList.Entry entryAt(double mouseX, double mouseY,
            List<ECOCycleItemList.Entry> items, int scrollOffset) {
        int localMouseX = (int) mouseX - screen.getGuiLeft();
        int localMouseY = (int) mouseY - screen.getGuiTop();
        if (localMouseX < x || localMouseX >= x + CELL_WIDTH) return null;
        if (localMouseY < y) return null;
        int row = (localMouseY - y) / ROW_HEIGHT;
        if (row < 0 || row >= VISIBLE_ROWS) return null;
        int index = scrollOffset + row;
        if (index < 0 || index >= items.size()) return null;
        int cellY = y + row * ROW_HEIGHT;
        return localMouseY < cellY + ROW_HEIGHT - 1 ? items.get(index) : null;
    }

    @Nullable StackWithBounds getHoveredStack() {
        return hoveredStack;
    }
}
