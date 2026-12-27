package cn.dancingsnow.neoecoae.ui.storage;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import com.lowdragmc.lowdraglib2.gui.slot.LocalSlot;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Scrollable read-only floating overview window listing every deduplicated infinite resource supplied
 * by {@code EcoInfiniteKeyCellItem} matrices mounted in a Storage Subsystem Host.
 *
 * <p>Each cell is a real read-only LDLib2 {@link ItemSlot} ({@link LocalSlot}) populated via
 * {@link EcoFilterSlot#toDisplayStack(AEKey)} so hovering displays the resource's full native
 * Minecraft/AE2/Mod tooltip and supports JEI lookups without container interaction.
 */
public final class StorageInfiniteResourcesWindow {
    public static final int GRID_COLS = 9;
    public static final int GRID_ROWS = 4;
    public static final int PAGE_SLOTS = GRID_COLS * GRID_ROWS;
    public static final int VIEWPORT_WIDTH = GRID_COLS * 18 + 2; // 164
    public static final int VIEWPORT_HEIGHT = GRID_ROWS * 18 + 2; // 74
    public static final int INNER_WIDTH = VIEWPORT_WIDTH + 11; // 175
    public static final int WIDTH = INNER_WIDTH + 16; // 191
    public static final int HEIGHT = 121;

    private static final class OverviewSlot {
        final ItemSlot slot;
        @Nullable AEKey renderedKey;

        OverviewSlot() {
            this.slot = new ItemSlot(new LocalSlot());
            this.slot.addClass("eco-infinite-overview-slot");
            this.slot.layout(l -> l.width(18).height(18));
        }

        void bind(@Nullable AEKey key) {
            if (Objects.equals(this.renderedKey, key)) {
                return;
            }
            this.renderedKey = key;
            this.slot.setItem(EcoFilterSlot.toDisplayStack(key), false);
        }
    }

    private final UIElement window;
    private final EcoScrollContainer scrollContainer;
    private final List<OverviewSlot> slots;
    private final TextElement footerLabel;
    private List<AEKey> currentKeys = List.of();
    private boolean open = false;

    private StorageInfiniteResourcesWindow(
        UIElement window,
        EcoScrollContainer scrollContainer,
        List<OverviewSlot> slots,
        TextElement footerLabel
    ) {
        this.window = window;
        this.scrollContainer = scrollContainer;
        this.slots = slots;
        this.footerLabel = footerLabel;
    }

    public static StorageInfiniteResourcesWindow create() {
        UIElement window = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-infinite-window")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(31)
                .top(42)
                .width(WIDTH)
                .height(HEIGHT)
                .display(TaffyDisplay.NONE));
        window.setOverflowVisible(true);

        TextElement titleLabel = new TextElement();
        titleLabel.setText(Component.translatable("gui.neoecoae.storage.host.infinite_window.title"));
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.width(INNER_WIDTH - 24).height(10));

        UIElement headerBar = EcoLayout.row(titleLabel)
            .layout(l -> l.width(INNER_WIDTH - 24).height(10).alignItems(AlignItems.CENTER));
        window.addChild(headerBar);
        WindowDragHelper.setDragMove(headerBar, window, null, null);

        Button closeBtn = EcoSideBar.createIconButton("eco-icon-back");
        closeBtn.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .right(5)
            .top(-7)
            .width(18)
            .height(20)
            .paddingAll(0));
        closeBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.storage.host.infinite_window.close").withStyle(ChatFormatting.WHITE)
        ));
        window.addChild(closeBtn);

        EcoScrollContainer scrollContainer = EcoScrollContainer.framed(VIEWPORT_WIDTH, VIEWPORT_HEIGHT);
        scrollContainer.root().layout(l -> l.marginTop(6));
        List<OverviewSlot> slots = new ArrayList<>(PAGE_SLOTS);
        for (int r = 0; r < GRID_ROWS; r++) {
            UIElement rowEl = EcoLayout.row().layout(l -> l.width(GRID_COLS * 18).height(18));
            for (int c = 0; c < GRID_COLS; c++) {
                OverviewSlot cell = new OverviewSlot();
                slots.add(cell);
                rowEl.addChild(cell.slot);
            }
            scrollContainer.viewport().addChild(rowEl);
        }
        window.addChild(scrollContainer.root());

        TextElement footerLabel = new TextElement();
        footerLabel.addClass("eco-label-xxs-muted");
        footerLabel.layout(l -> l.width(INNER_WIDTH).height(9).marginTop(4));
        window.addChild(footerLabel);

        StorageInfiniteResourcesWindow handle = new StorageInfiniteResourcesWindow(
            window,
            scrollContainer,
            slots,
            footerLabel
        );

        closeBtn.setOnClick(e -> {
            if (e.button == 0) {
                handle.close();
            }
        });
        scrollContainer.scrollBar().onScroll(ignored -> handle.renderPage());

        // Block clicks from passing through the floating window to slots underneath.
        window.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            e.hasHandler = true;
            e.stopPropagation();
        });

        return handle;
    }

    public void updateKeys(List<AEKey> keys) {
        if (keys.equals(this.currentKeys)) {
            return;
        }
        this.currentKeys = List.copyOf(keys);
        int totalRows = (this.currentKeys.size() + GRID_COLS - 1) / GRID_COLS;
        this.scrollContainer.scrollBar().setRange(totalRows, GRID_ROWS);
        renderPage();
    }

    private void renderPage() {
        int startRow = scrollContainer.scrollBar().offset();
        int startIdx = startRow * GRID_COLS;
        int total = currentKeys.size();
        for (int i = 0; i < PAGE_SLOTS; i++) {
            int keyIdx = startIdx + i;
            slots.get(i).bind(keyIdx < total ? currentKeys.get(keyIdx) : null);
        }
        if (total == 0) {
            footerLabel.setText(Component.translatable("gui.neoecoae.storage.host.infinite_window.footer", 0));
        } else if (total <= PAGE_SLOTS) {
            footerLabel.setText(Component.translatable("gui.neoecoae.storage.host.infinite_window.footer", total));
        } else {
            int firstShown = Math.min(total, startIdx + 1);
            int lastShown = Math.min(total, startIdx + PAGE_SLOTS);
            footerLabel.setText(Component.translatable(
                "gui.neoecoae.storage.host.infinite_window.footer_range",
                firstShown,
                lastShown,
                total
            ));
        }
    }

    public UIElement element() {
        return window;
    }

    public void open() {
        open = true;
        renderPage();
        window.layout(l -> l.display(TaffyDisplay.FLEX));
    }

    public void close() {
        open = false;
        window.layout(l -> l.display(TaffyDisplay.NONE));
    }

    public boolean isOpen() {
        return open;
    }
}
