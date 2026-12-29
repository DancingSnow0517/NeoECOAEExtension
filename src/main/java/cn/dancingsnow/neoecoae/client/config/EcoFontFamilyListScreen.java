package cn.dancingsnow.neoecoae.client.config;

import cn.dancingsnow.neoecoae.client.font.EcoFontResolver;
import cn.dancingsnow.neoecoae.client.font.EcoTooltipFont;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Interactive editor for {@code uiFontFamilies}:
 * <ul>
 *   <li>Top-left panel: ordered priority list (Move Up / Move Down / Remove) with each font rendered in its own typeface</li>
 *   <li>Bottom-left panel: custom text test box (pre-filled with default sample) + live 11pt / 8pt / 6pt SDF preview</li>
 *   <li>Right panel (full height): real-time searchable system-font dropdown with each font rendered in its own typeface</li>
 * </ul>
 */
public final class EcoFontFamilyListScreen extends Screen {
    private static final int ROW_HEIGHT = 20;
    private static final int SCROLLBAR_WIDTH = 5;
    private static final int BORDER_COLOR = 0xFF5A6078;
    private static final int PANEL_BG = 0xCC14161F;
    private static final int ROW_BG = 0xCC1D202D;
    private static final int ROW_HOVER_BG = 0xCC2E344B;
    private static final int ROW_SELECTED_BG = 0xCC233245;
    private static final int PLACEHOLDER_COLOR = 0xFF7A8199;

    private final Screen parent;
    private final Consumer<List<String>> onCommit;
    private final List<String> draftFamilies;
    private final List<String> allSystemFamilies;
    private final Font previewLargeFont;
    private final Font previewMediumFont;
    private final Font previewSmallFont;
    private final Map<String, Font> perFamilyRowFonts = new HashMap<>();

    private List<String> filteredSystemFamilies;
    private String searchQuery = "";
    private String testText;
    private @Nullable EditBox searchBox;
    private @Nullable EditBox testInputBox;
    private @Nullable ConfiguredListWidget configuredListWidget;
    private @Nullable SystemPickerWidget systemPickerWidget;

    private int contentLeft;
    private int contentWidth;
    private int leftWidth;
    private int rightLeft;
    private int rightWidth;
    private int bodyTop;
    private int bodyHeight;
    private int priorityListHeight;
    private int testSectionTop;
    private int previewBoxTop;
    private int previewBoxBottom;

    public EcoFontFamilyListScreen(
        Screen parent,
        Component title,
        List<String> initialFamilies,
        Consumer<List<String>> onCommit
    ) {
        super(title);
        this.parent = parent;
        this.onCommit = onCommit;
        this.draftFamilies = new ArrayList<>(initialFamilies);
        this.allSystemFamilies = EcoFontResolver.availableSystemFontFamilies();
        this.filteredSystemFamilies = this.allSystemFamilies;
        this.testText = Component.translatable("gui.neoecoae.config.font.preview_sample").getString();
        Supplier<List<String>> draftSupplier = () -> List.copyOf(this.draftFamilies);
        this.previewLargeFont = EcoTooltipFont.createPreviewFont(11, draftSupplier);
        this.previewMediumFont = EcoTooltipFont.createPreviewFont(8, draftSupplier);
        this.previewSmallFont = EcoTooltipFont.createPreviewFont(6, draftSupplier);
    }

    @Override
    protected void init() {
        int margin = Math.max(12, Math.min(24, this.width / 24));
        this.contentWidth = Math.max(280, this.width - margin * 2);
        this.contentLeft = (this.width - this.contentWidth) / 2;

        int gap = 10;
        this.leftWidth = (this.contentWidth - gap) / 2;
        this.rightWidth = this.contentWidth - gap - this.leftWidth;
        this.rightLeft = this.contentLeft + this.leftWidth + gap;

        this.bodyTop = 44;
        int footerHeight = 32;
        this.bodyHeight = Math.max(120, this.height - this.bodyTop - footerHeight - 4);
        this.priorityListHeight = Math.max(46, (this.bodyHeight - 18) / 2);
        this.testSectionTop = this.bodyTop + this.priorityListHeight + 17;

        // Top-left: configured priority list
        this.configuredListWidget = new ConfiguredListWidget(
            this.contentLeft,
            this.bodyTop,
            this.leftWidth,
            this.priorityListHeight
        );
        this.addRenderableWidget(this.configuredListWidget);

        // Bottom-left: custom test text input + reset sample button + multi-size preview box
        int inputHeight = 18;
        int resetBtnWidth = 20;
        this.testInputBox = new EditBox(
            this.font,
            this.contentLeft,
            this.testSectionTop,
            Math.max(40, this.leftWidth - resetBtnWidth - 3),
            inputHeight,
            Component.translatable("gui.neoecoae.config.font.test_placeholder")
        );
        this.testInputBox.setMaxLength(160);
        this.testInputBox.setValue(this.testText);
        this.testInputBox.setResponder(text -> this.testText = text);
        this.addRenderableWidget(this.testInputBox);

        this.addRenderableWidget(Button.builder(
            Component.literal("↺"),
            btn -> {
                String def = Component.translatable("gui.neoecoae.config.font.preview_sample").getString();
                this.testText = def;
                if (this.testInputBox != null) {
                    this.testInputBox.setValue(def);
                }
            }
        )
            .bounds(this.contentLeft + this.leftWidth - resetBtnWidth, this.testSectionTop, resetBtnWidth, inputHeight)
            .tooltip(Tooltip.create(Component.translatable("gui.neoecoae.config.font.test_reset_tooltip")))
            .build());

        this.previewBoxTop = this.testSectionTop + inputHeight + 3;
        this.previewBoxBottom = this.bodyTop + this.bodyHeight;

        // Right column (full height): searchable system font dropdown
        int searchHeight = 20;
        this.searchBox = new EditBox(
            this.font,
            this.rightLeft,
            this.bodyTop,
            this.rightWidth,
            searchHeight,
            Component.translatable("gui.neoecoae.config.font.search_placeholder")
        );
        this.searchBox.setMaxLength(128);
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(this::onSearchChanged);
        this.addRenderableWidget(this.searchBox);

        int pickerTop = this.bodyTop + searchHeight + 3;
        int pickerHeight = Math.max(54, this.bodyHeight - searchHeight - 3);
        this.systemPickerWidget = new SystemPickerWidget(
            this.rightLeft,
            pickerTop,
            this.rightWidth,
            pickerHeight
        );
        this.addRenderableWidget(this.systemPickerWidget);

        // Footer buttons
        int buttonY = this.height - 26;
        int buttonWidth = Math.min(110, (this.contentWidth - 16) / 3);
        int totalFooterWidth = buttonWidth * 3 + 16;
        int footerLeft = (this.width - totalFooterWidth) / 2;

        this.addRenderableWidget(Button.builder(
            Component.translatable("gui.neoecoae.config.font.reset"),
            btn -> {
                this.draftFamilies.clear();
                if (this.configuredListWidget != null) {
                    this.configuredListWidget.clampScroll();
                }
            }
        ).bounds(footerLeft, buttonY, buttonWidth, 20).build());

        this.addRenderableWidget(Button.builder(
            CommonComponents.GUI_CANCEL,
            btn -> this.minecraft.gui.setScreen(this.parent)
        ).bounds(footerLeft + buttonWidth + 8, buttonY, buttonWidth, 20).build());

        this.addRenderableWidget(Button.builder(
            CommonComponents.GUI_DONE,
            btn -> {
                this.onCommit.accept(List.copyOf(this.draftFamilies));
                this.minecraft.gui.setScreen(this.parent);
            }
        ).bounds(footerLeft + (buttonWidth + 8) * 2, buttonY, buttonWidth, 20).build());

        this.setInitialFocus(this.searchBox);
    }

    private void onSearchChanged(String query) {
        this.searchQuery = query;
        this.filteredSystemFamilies = EcoFontResolver.filterFontFamilies(this.allSystemFamilies, query);
        if (this.systemPickerWidget != null) {
            this.systemPickerWidget.resetScroll();
        }
    }

    private void toggleFamily(String family) {
        String trimmed = family.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        int existingIndex = indexOfIgnoreCase(trimmed);
        if (existingIndex >= 0) {
            this.draftFamilies.remove(existingIndex);
        } else {
            this.draftFamilies.add(trimmed);
        }
        if (this.configuredListWidget != null) {
            this.configuredListWidget.clampScroll();
        }
    }

    private void addCustomFamily(String family) {
        String trimmed = family.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        if (indexOfIgnoreCase(trimmed) < 0) {
            this.draftFamilies.add(trimmed);
        }
        if (this.searchBox != null) {
            this.searchBox.setValue("");
        }
        if (this.configuredListWidget != null) {
            this.configuredListWidget.clampScroll();
        }
    }

    private int indexOfIgnoreCase(String family) {
        for (int i = 0; i < this.draftFamilies.size(); i++) {
            if (this.draftFamilies.get(i).equalsIgnoreCase(family)) {
                return i;
            }
        }
        return -1;
    }

    private boolean hasExactSystemMatch(String trimmedQuery) {
        for (String family : this.allSystemFamilies) {
            if (family.equalsIgnoreCase(trimmedQuery)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resolves a per-family SDF {@link Font} for rendering a visible row label in its own typeface,
     * falling back to the standard UI font while the background SDF atlas warms up.
     */
    private Font resolveRowFont(String familyName, String renderedLabel) {
        if (!EcoFontResolver.warmAndCheckLabelReady(familyName, renderedLabel)) {
            return this.font;
        }
        return this.perFamilyRowFonts.computeIfAbsent(
            familyName,
            name -> EcoTooltipFont.createPreviewFont(9, () -> List.of(name))
        );
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics) {
        super.extractRenderState(guiGraphics);

        // Title & active fallback chain subtitle
        guiGraphics.centeredText(this.font, this.title, this.width / 2, 8, 0xFFFFFFFF);
        String chainText = this.draftFamilies.isEmpty()
            ? Component.translatable("gui.neoecoae.config.font.active_default").getString()
            : Component.translatable("gui.neoecoae.config.font.active_chain", String.join(" -> ", this.draftFamilies)).getString();
        guiGraphics.centeredText(
            this.font,
            Component.literal(truncate(this.font, chainText, this.contentWidth)),
            this.width / 2,
            20,
            0xFF9AA3C2
        );

        // Column & section headers
        int topHeaderY = this.bodyTop - 11;
        guiGraphics.text(
            this.font,
            Component.translatable("gui.neoecoae.config.font.selected_header", this.draftFamilies.size()),
            this.contentLeft,
            topHeaderY,
            0xFFD8DCEF
        );
        guiGraphics.text(
            this.font,
            Component.translatable(
                "gui.neoecoae.config.font.system_header",
                this.filteredSystemFamilies.size(),
                this.allSystemFamilies.size()
            ),
            this.rightLeft,
            topHeaderY,
            0xFFD8DCEF
        );
        guiGraphics.text(
            this.font,
            Component.translatable("gui.neoecoae.config.font.test_header"),
            this.contentLeft,
            this.testSectionTop - 11,
            0xFFD8DCEF
        );

        // Visible placeholder overlay for empty search / test EditBoxes (even while focused)
        if (this.searchBox != null && this.searchBox.getValue().isEmpty()) {
            String hint = truncate(
                this.font,
                Component.translatable("gui.neoecoae.config.font.search_placeholder").getString(),
                this.searchBox.getWidth() - 12
            );
            guiGraphics.text(
                this.font,
                Component.literal(hint),
                this.searchBox.getX() + 5,
                this.searchBox.getY() + (this.searchBox.getHeight() - this.font.lineHeight) / 2,
                PLACEHOLDER_COLOR
            );
        }
        if (this.testInputBox != null && this.testInputBox.getValue().isEmpty()) {
            String hint = truncate(
                this.font,
                Component.translatable("gui.neoecoae.config.font.test_placeholder").getString(),
                this.testInputBox.getWidth() - 12
            );
            guiGraphics.text(
                this.font,
                Component.literal(hint),
                this.testInputBox.getX() + 5,
                this.testInputBox.getY() + (this.testInputBox.getHeight() - this.font.lineHeight) / 2,
                PLACEHOLDER_COLOR
            );
        }

        // Bottom-left multi-size live SDF preview area
        renderPreviewBox(guiGraphics);
    }

    private void renderPreviewBox(GuiGraphicsExtractor gui) {
        int x1 = this.contentLeft;
        int y1 = this.previewBoxTop;
        int x2 = x1 + this.leftWidth;
        int y2 = this.previewBoxBottom;
        if (y2 - y1 < 18) {
            return;
        }
        gui.fill(x1, y1, x2, y2, BORDER_COLOR);
        gui.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, PANEL_BG);

        String sample = this.testText.isEmpty()
            ? Component.translatable("gui.neoecoae.config.font.preview_sample").getString()
            : this.testText;
        Component sampleComp = Component.literal(sample);
        int textColor = this.testText.isEmpty() ? 0xFF7D85A0 : 0xFFF2F4FF;

        int innerHeight = y2 - y1 - 4;
        int tagColWidth = 22;
        int textX = x1 + 5 + tagColWidth;

        gui.enableScissor(x1 + 2, y1 + 2, x2 - 2, y2 - 2);
        if (innerHeight >= 46) {
            int rowSpan = innerHeight / 3;
            drawPreviewLine(gui, x1 + 5, textX, y1 + 2, rowSpan, "11", this.previewLargeFont, 11, sampleComp, textColor);
            drawPreviewLine(gui, x1 + 5, textX, y1 + 2 + rowSpan, rowSpan, "8", this.previewMediumFont, 8, sampleComp, textColor);
            drawPreviewLine(gui, x1 + 5, textX, y1 + 2 + rowSpan * 2, innerHeight - rowSpan * 2, "6", this.previewSmallFont, 6, sampleComp, textColor);
        } else if (innerHeight >= 30) {
            int rowSpan = innerHeight / 2;
            drawPreviewLine(gui, x1 + 5, textX, y1 + 2, rowSpan, "11", this.previewLargeFont, 11, sampleComp, textColor);
            drawPreviewLine(gui, x1 + 5, textX, y1 + 2 + rowSpan, innerHeight - rowSpan, "8", this.previewMediumFont, 8, sampleComp, textColor);
        } else {
            drawPreviewLine(gui, x1 + 5, textX, y1 + 2, innerHeight, "8", this.previewMediumFont, 8, sampleComp, textColor);
        }
        gui.disableScissor();
    }

    private void drawPreviewLine(
        GuiGraphicsExtractor gui,
        int tagX,
        int textX,
        int rowTop,
        int rowHeight,
        String sizeTag,
        Font sdfFont,
        int sdfHeight,
        Component sample,
        int color
    ) {
        int tagY = rowTop + Math.max(0, (rowHeight - this.font.lineHeight) / 2);
        int sampleY = rowTop + Math.max(0, (rowHeight - sdfHeight) / 2);
        gui.text(this.font, Component.literal(sizeTag + "pt"), tagX, tagY, 0xFF7B83A0);
        gui.text(sdfFont, sample, textX, sampleY, color);
    }

    private static String truncate(Font targetFont, String text, int maxWidth) {
        if (maxWidth <= 8) {
            return "";
        }
        if (targetFont.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int ellipsisWidth = targetFont.width(ellipsis);
        return targetFont.plainSubstrByWidth(text, Math.max(0, maxWidth - ellipsisWidth)) + ellipsis;
    }

    private final class ConfiguredListWidget extends AbstractWidget {
        private static final int ACTION_BTN_WIDTH = 16;
        private static final int ACTION_BTN_GAP = 2;

        private int scrollOffset = 0;
        private boolean draggingScrollbar = false;

        ConfiguredListWidget(int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("gui.neoecoae.config.font.selected_header", 0));
        }

        private int visibleRows() {
            return Math.max(1, (this.getHeight() - 2) / ROW_HEIGHT);
        }

        private int maxScroll() {
            return Math.max(0, draftFamilies.size() - visibleRows());
        }

        void clampScroll() {
            this.scrollOffset = Math.clamp(this.scrollOffset, 0, maxScroll());
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
            int x1 = this.getX();
            int y1 = this.getY();
            int x2 = x1 + this.getWidth();
            int y2 = y1 + this.getHeight();
            gui.fill(x1, y1, x2, y2, BORDER_COLOR);
            gui.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, PANEL_BG);

            if (draftFamilies.isEmpty()) {
                gui.centeredText(
                    font,
                    Component.translatable("gui.neoecoae.config.font.empty_hint"),
                    x1 + this.getWidth() / 2,
                    y1 + (this.getHeight() - font.lineHeight) / 2,
                    0xFF8C93AD
                );
                return;
            }

            boolean hasScroll = maxScroll() > 0;
            int contentRight = x2 - 1 - (hasScroll ? SCROLLBAR_WIDTH + 1 : 0);
            int innerTop = y1 + 1;
            int innerBottom = y2 - 1;
            int mouseX = gui.mouseX();
            int mouseY = gui.mouseY();

            gui.enableScissor(x1 + 1, innerTop, contentRight, innerBottom);
            for (int i = 0; i < draftFamilies.size(); i++) {
                int rowTop = innerTop + (i - this.scrollOffset) * ROW_HEIGHT;
                int rowBottom = rowTop + ROW_HEIGHT;
                if (rowBottom <= innerTop || rowTop >= innerBottom) {
                    continue;
                }

                boolean rowHovered = mouseX >= x1 + 1 && mouseX < contentRight
                    && mouseY >= Math.max(rowTop, innerTop) && mouseY < Math.min(rowBottom, innerBottom);
                gui.fill(x1 + 1, rowTop, contentRight, rowBottom - 1, rowHovered ? ROW_HOVER_BG : ROW_BG);

                int removeX = contentRight - ACTION_BTN_WIDTH - 2;
                int downX = removeX - ACTION_BTN_WIDTH - ACTION_BTN_GAP;
                int upX = downX - ACTION_BTN_WIDTH - ACTION_BTN_GAP;
                int btnTop = rowTop + 2;
                int btnBottom = rowBottom - 3;

                drawMiniButton(gui, upX, btnTop, ACTION_BTN_WIDTH, btnBottom - btnTop, "▲", i > 0, mouseX, mouseY, 0xFF3E4764);
                drawMiniButton(gui, downX, btnTop, ACTION_BTN_WIDTH, btnBottom - btnTop, "▼", i < draftFamilies.size() - 1, mouseX, mouseY, 0xFF3E4764);
                drawMiniButton(gui, removeX, btnTop, ACTION_BTN_WIDTH, btnBottom - btnTop, "×", true, mouseX, mouseY, 0xFF7B333D);

                String family = draftFamilies.get(i);
                boolean installed = EcoFontResolver.isFontFamilyInstalled(family);
                String prefix = "#" + (i + 1) + " ";
                int prefixX = x1 + 5;
                int textY = rowTop + (ROW_HEIGHT - font.lineHeight) / 2;
                gui.text(font, Component.literal(prefix), prefixX, textY, 0xFF8C96B8);

                int nameX = prefixX + font.width(prefix);
                String rawName = installed ? family : family + " (!)";
                Font rowFont = installed ? resolveRowFont(family, family) : font;
                int maxLabelWidth = Math.max(16, upX - nameX - 4);
                String label = truncate(rowFont, rawName, maxLabelWidth);
                gui.text(
                    rowFont,
                    Component.literal(label),
                    nameX,
                    textY,
                    installed ? 0xFFF0F2FA : 0xFFE8B45A
                );
            }
            gui.disableScissor();

            if (hasScroll) {
                drawScrollbar(gui, x2 - SCROLLBAR_WIDTH - 1, innerTop, SCROLLBAR_WIDTH, innerBottom - innerTop,
                    this.scrollOffset, maxScroll(), visibleRows(), draftFamilies.size());
            }
        }

        private void drawMiniButton(
            GuiGraphicsExtractor gui,
            int bx,
            int by,
            int bw,
            int bh,
            String symbol,
            boolean enabled,
            int mouseX,
            int mouseY,
            int hoverColor
        ) {
            boolean hovered = enabled && mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
            int bg = !enabled ? 0x80181A24 : (hovered ? hoverColor : 0xCC2A2F42);
            gui.fill(bx, by, bx + bw, by + bh, bg);
            gui.centeredText(
                font,
                Component.literal(symbol),
                bx + bw / 2,
                by + (bh - font.lineHeight) / 2,
                enabled ? 0xFFFFFFFF : 0xFF565C72
            );
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            if (scrollY == 0 || !this.isMouseOver(mouseX, mouseY) || maxScroll() == 0) {
                return false;
            }
            this.scrollOffset = Math.clamp(this.scrollOffset - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
            if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !this.isMouseOver(event.x(), event.y())) {
                return false;
            }
            int x2 = this.getX() + this.getWidth();
            boolean hasScroll = maxScroll() > 0;
            if (hasScroll && event.x() >= x2 - SCROLLBAR_WIDTH - 2) {
                this.draggingScrollbar = true;
                scrollToMouse(event.y());
                return true;
            }
            int innerTop = this.getY() + 1;
            int index = this.scrollOffset + (int) ((event.y() - innerTop) / ROW_HEIGHT);
            if (index < 0 || index >= draftFamilies.size()) {
                return false;
            }
            int contentRight = x2 - 1 - (hasScroll ? SCROLLBAR_WIDTH + 1 : 0);
            int removeX = contentRight - ACTION_BTN_WIDTH - 2;
            int downX = removeX - ACTION_BTN_WIDTH - ACTION_BTN_GAP;
            int upX = downX - ACTION_BTN_WIDTH - ACTION_BTN_GAP;

            if (event.x() >= removeX && event.x() < removeX + ACTION_BTN_WIDTH) {
                draftFamilies.remove(index);
                clampScroll();
                return true;
            }
            if (event.x() >= downX && event.x() < downX + ACTION_BTN_WIDTH && index < draftFamilies.size() - 1) {
                Collections.swap(draftFamilies, index, index + 1);
                return true;
            }
            if (event.x() >= upX && event.x() < upX + ACTION_BTN_WIDTH && index > 0) {
                Collections.swap(draftFamilies, index, index - 1);
                return true;
            }
            return false;
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
            if (this.draggingScrollbar) {
                scrollToMouse(event.y());
                return true;
            }
            return false;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent event) {
            this.draggingScrollbar = false;
            return false;
        }

        private void scrollToMouse(double mouseY) {
            int max = maxScroll();
            if (max <= 0) {
                this.scrollOffset = 0;
                return;
            }
            double ratio = Math.clamp((mouseY - (this.getY() + 1)) / Math.max(1.0, this.getHeight() - 2.0), 0.0, 1.0);
            this.scrollOffset = Math.clamp((int) Math.round(ratio * max), 0, max);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, this.getMessage());
        }
    }

    private final class SystemPickerWidget extends AbstractWidget {
        private int scrollOffset = 0;
        private boolean draggingScrollbar = false;

        SystemPickerWidget(int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("gui.neoecoae.config.font.system_header", 0, 0));
        }

        private boolean showCustomRow() {
            String trimmed = searchQuery.trim();
            return !trimmed.isEmpty() && !hasExactSystemMatch(trimmed);
        }

        private int totalRows() {
            return filteredSystemFamilies.size() + (showCustomRow() ? 1 : 0);
        }

        private int visibleRows() {
            return Math.max(1, (this.getHeight() - 2) / ROW_HEIGHT);
        }

        private int maxScroll() {
            return Math.max(0, totalRows() - visibleRows());
        }

        void resetScroll() {
            this.scrollOffset = 0;
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
            int x1 = this.getX();
            int y1 = this.getY();
            int x2 = x1 + this.getWidth();
            int y2 = y1 + this.getHeight();
            gui.fill(x1, y1, x2, y2, BORDER_COLOR);
            gui.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, PANEL_BG);

            int total = totalRows();
            if (total == 0) {
                gui.centeredText(
                    font,
                    Component.translatable("gui.neoecoae.config.font.no_matches"),
                    x1 + this.getWidth() / 2,
                    y1 + (this.getHeight() - font.lineHeight) / 2,
                    0xFF8C93AD
                );
                return;
            }

            Set<String> selectedLower = new HashSet<>();
            for (String f : draftFamilies) {
                selectedLower.add(f.toLowerCase(Locale.ROOT));
            }

            boolean custom = showCustomRow();
            boolean hasScroll = maxScroll() > 0;
            int contentRight = x2 - 1 - (hasScroll ? SCROLLBAR_WIDTH + 1 : 0);
            int innerTop = y1 + 1;
            int innerBottom = y2 - 1;
            int mouseX = gui.mouseX();
            int mouseY = gui.mouseY();

            gui.enableScissor(x1 + 1, innerTop, contentRight, innerBottom);
            for (int row = 0; row < total; row++) {
                int rowTop = innerTop + (row - this.scrollOffset) * ROW_HEIGHT;
                int rowBottom = rowTop + ROW_HEIGHT;
                if (rowBottom <= innerTop || rowTop >= innerBottom) {
                    continue;
                }
                boolean hovered = mouseX >= x1 + 1 && mouseX < contentRight
                    && mouseY >= Math.max(rowTop, innerTop) && mouseY < Math.min(rowBottom, innerBottom);

                if (custom && row == 0) {
                    gui.fill(x1 + 1, rowTop, contentRight, rowBottom - 1, hovered ? 0xCC334A3C : 0xCC1E2C25);
                    String label = truncate(
                        font,
                        Component.translatable("gui.neoecoae.config.font.add_custom", searchQuery.trim()).getString(),
                        Math.max(16, contentRight - x1 - 10)
                    );
                    gui.text(
                        font,
                        Component.literal(label),
                        x1 + 5,
                        rowTop + (ROW_HEIGHT - font.lineHeight) / 2,
                        0xFF9BE6B0
                    );
                    continue;
                }

                int familyIndex = custom ? row - 1 : row;
                String family = filteredSystemFamilies.get(familyIndex);
                boolean selected = selectedLower.contains(family.toLowerCase(Locale.ROOT));
                int bg = hovered ? ROW_HOVER_BG : (selected ? ROW_SELECTED_BG : ROW_BG);
                gui.fill(x1 + 1, rowTop, contentRight, rowBottom - 1, bg);

                String badge = selected ? "✓" : (hovered ? "+" : "");
                int badgeWidth = badge.isEmpty() ? 0 : font.width(badge) + 6;
                Font rowFont = resolveRowFont(family, family);
                String label = truncate(rowFont, family, Math.max(16, contentRight - x1 - 10 - badgeWidth));
                gui.text(
                    rowFont,
                    Component.literal(label),
                    x1 + 5,
                    rowTop + (ROW_HEIGHT - font.lineHeight) / 2,
                    selected ? 0xFFAEE2FF : 0xFFE6E9F4
                );
                if (!badge.isEmpty()) {
                    gui.text(
                        font,
                        Component.literal(badge),
                        contentRight - badgeWidth + 2,
                        rowTop + (ROW_HEIGHT - font.lineHeight) / 2,
                        selected ? 0xFF7BE89A : 0xFFC8D0EA
                    );
                }
            }
            gui.disableScissor();

            if (hasScroll) {
                drawScrollbar(gui, x2 - SCROLLBAR_WIDTH - 1, innerTop, SCROLLBAR_WIDTH, innerBottom - innerTop,
                    this.scrollOffset, maxScroll(), visibleRows(), total);
            }
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            if (scrollY == 0 || !this.isMouseOver(mouseX, mouseY) || maxScroll() == 0) {
                return false;
            }
            this.scrollOffset = Math.clamp(this.scrollOffset - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
            if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !this.isMouseOver(event.x(), event.y())) {
                return false;
            }
            int x2 = this.getX() + this.getWidth();
            if (maxScroll() > 0 && event.x() >= x2 - SCROLLBAR_WIDTH - 2) {
                this.draggingScrollbar = true;
                scrollToMouse(event.y());
                return true;
            }
            int innerTop = this.getY() + 1;
            int row = this.scrollOffset + (int) ((event.y() - innerTop) / ROW_HEIGHT);
            int total = totalRows();
            if (row < 0 || row >= total) {
                return false;
            }
            boolean custom = showCustomRow();
            if (custom && row == 0) {
                addCustomFamily(searchQuery);
                return true;
            }
            int familyIndex = custom ? row - 1 : row;
            toggleFamily(filteredSystemFamilies.get(familyIndex));
            return true;
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
            if (this.draggingScrollbar) {
                scrollToMouse(event.y());
                return true;
            }
            return false;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent event) {
            this.draggingScrollbar = false;
            return false;
        }

        private void scrollToMouse(double mouseY) {
            int max = maxScroll();
            if (max <= 0) {
                this.scrollOffset = 0;
                return;
            }
            double ratio = Math.clamp((mouseY - (this.getY() + 1)) / Math.max(1.0, this.getHeight() - 2.0), 0.0, 1.0);
            this.scrollOffset = Math.clamp((int) Math.round(ratio * max), 0, max);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, this.getMessage());
        }
    }

    private static void drawScrollbar(
        GuiGraphicsExtractor gui,
        int x,
        int y,
        int width,
        int height,
        int scrollOffset,
        int maxScroll,
        int visibleRows,
        int totalRows
    ) {
        gui.fill(x, y, x + width, y + height, 0xFF222533);
        int thumbHeight = Math.max(12, height * visibleRows / Math.max(1, totalRows));
        int thumbTop = maxScroll == 0 ? 0 : (height - thumbHeight) * scrollOffset / maxScroll;
        gui.fill(x + 1, y + thumbTop, x + width - 1, y + thumbTop + thumbHeight, 0xFF8C94B4);
    }
}
