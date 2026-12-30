package cn.dancingsnow.neoecoae.ui.storage;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoScrollBar;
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
 * Scrollable read-only floating overview window listing either:
 * <ul>
 *   <li>Deduplicated infinite resources supplied by {@code EcoInfiniteKeyCellItem} matrices, or</li>
 *   <li>Stored items/fluids inside unbounded-capacity Singularity matrices, showing unit-formatted
 *       arbitrary-precision quantities on hover.</li>
 * </ul>
 */
public final class StorageInfiniteResourcesWindow {
    public static final int GRID_COLS = 9;
    public static final int GRID_ROWS = 4;
    public static final int SLOT_SIZE = 18;
    public static final int PAGE_SLOTS = GRID_COLS * GRID_ROWS;
    public static final int VIEWPORT_WIDTH = GRID_COLS * SLOT_SIZE; // 162, matches player inventory 9x18
    public static final int VIEWPORT_HEIGHT = GRID_ROWS * SLOT_SIZE; // 72, 4x18
    public static final int SCROLLBAR_GAP = 3;
    public static final int INNER_WIDTH = VIEWPORT_WIDTH + SCROLLBAR_GAP + EcoScrollBar.DEFAULT_WIDTH; // 173
    public static final int WIDTH = INNER_WIDTH + 16; // 189
    public static final int HEIGHT = 45 + VIEWPORT_HEIGHT; // 117

    public record ResourceEntry(AEKey key, @Nullable ExactAmount amount) {
    }

    private static final class OverviewSlot {
        final ItemSlot slot;
        @Nullable AEKey renderedKey;
        @Nullable ExactAmount amount;

        OverviewSlot() {
            this.slot = new ItemSlot(new LocalSlot());
            this.slot.layout(l -> l.width(SLOT_SIZE).height(SLOT_SIZE));
            this.slot.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                AEKey key = this.renderedKey;
                ExactAmount amt = this.amount;
                if (key != null && amt != null) {
                    e.hoverTooltips = StorageHostPanel.singularityEntryTooltip(key, amt);
                    e.stopImmediatePropagation();
                }
            });
        }

        void bind(@Nullable ResourceEntry entry) {
            AEKey key = entry == null ? null : entry.key();
            this.amount = entry == null ? null : entry.amount();
            if (Objects.equals(this.renderedKey, key)) {
                return;
            }
            this.renderedKey = key;
            this.slot.setItem(EcoFilterSlot.toDisplayStack(key), false);
        }
    }

    private final UIElement window;
    private final TextElement titleLabel;
    private final EcoScrollBar scrollBar;
    private final List<OverviewSlot> slots;
    private final TextElement footerLabel;
    private List<ResourceEntry> currentEntries = List.of();
    private boolean singularityMode = false;
    private boolean open = false;

    private StorageInfiniteResourcesWindow(
        UIElement window,
        TextElement titleLabel,
        EcoScrollBar scrollBar,
        List<OverviewSlot> slots,
        TextElement footerLabel
    ) {
        this.window = window;
        this.titleLabel = titleLabel;
        this.scrollBar = scrollBar;
        this.slots = slots;
        this.footerLabel = footerLabel;
    }

    public static StorageInfiniteResourcesWindow create() {
        UIElement window = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-infinite-window")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(32)
                .top(44)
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

        // Exact same slot grid construction as InventorySlots / __inventory_main__:
        // .panel_border (1px white INVENTORY_BORDER, zero padding, transparent interior) sits flush
        // inside the outer 1px transparent perimeter of the 18x18 slot.png tiles.
        UIElement slotGrid = EcoLayout.column()
            .addClass("panel_border")
            .layout(l -> l.width(VIEWPORT_WIDTH).height(VIEWPORT_HEIGHT));
        List<OverviewSlot> slots = new ArrayList<>(PAGE_SLOTS);
        for (int r = 0; r < GRID_ROWS; r++) {
            UIElement rowEl = EcoLayout.row().layout(l -> l.width(VIEWPORT_WIDTH).height(SLOT_SIZE));
            for (int c = 0; c < GRID_COLS; c++) {
                OverviewSlot cell = new OverviewSlot();
                slots.add(cell);
                rowEl.addChild(cell.slot);
            }
            slotGrid.addChild(rowEl);
        }

        EcoScrollBar scrollBar = EcoScrollBar.vertical(VIEWPORT_HEIGHT);
        UIElement bodyRow = EcoLayout.row(slotGrid, scrollBar.element())
            .layout(l -> l
                .width(INNER_WIDTH)
                .height(VIEWPORT_HEIGHT)
                .gapColumn(SCROLLBAR_GAP)
                .alignItems(AlignItems.CENTER)
                .marginTop(6));
        scrollBar.bindWheelTarget(bodyRow);
        window.addChild(bodyRow);

        TextElement footerLabel = new TextElement();
        footerLabel.addClass("eco-label-xxs-muted");
        footerLabel.layout(l -> l.width(INNER_WIDTH).height(9).marginTop(4));
        window.addChild(footerLabel);

        StorageInfiniteResourcesWindow handle = new StorageInfiniteResourcesWindow(
            window,
            titleLabel,
            scrollBar,
            slots,
            footerLabel
        );

        closeBtn.setOnClick(e -> {
            if (e.button == 0) {
                handle.close();
            }
        });
        scrollBar.onScroll(ignored -> handle.renderPage());

        // Block clicks from passing through the floating window to slots underneath.
        window.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            e.hasHandler = true;
            e.stopPropagation();
        });

        return handle;
    }

    public void updateKeys(List<AEKey> keys) {
        updateKeys(Component.translatable("gui.neoecoae.storage.host.infinite_window.title"), keys);
    }

    public void updateKeys(Component title, List<AEKey> keys) {
        this.titleLabel.setText(title);
        List<ResourceEntry> entries = new ArrayList<>(keys.size());
        for (AEKey key : keys) {
            entries.add(new ResourceEntry(key, null));
        }
        updateEntriesInternal(entries, false);
    }

    public void updateSingularityEntries(Component title, List<ResourceEntry> entries) {
        this.titleLabel.setText(title);
        updateEntriesInternal(entries, true);
    }

    private void updateEntriesInternal(List<ResourceEntry> entries, boolean nextSingularityMode) {
        if (this.singularityMode == nextSingularityMode && entries.equals(this.currentEntries)) {
            return;
        }
        this.singularityMode = nextSingularityMode;
        this.currentEntries = List.copyOf(entries);
        int totalRows = (this.currentEntries.size() + GRID_COLS - 1) / GRID_COLS;
        this.scrollBar.setRange(totalRows, GRID_ROWS);
        renderPage();
    }

    private void renderPage() {
        int startRow = scrollBar.offset();
        int startIdx = startRow * GRID_COLS;
        int total = currentEntries.size();
        for (int i = 0; i < PAGE_SLOTS; i++) {
            int idx = startIdx + i;
            slots.get(i).bind(idx < total ? currentEntries.get(idx) : null);
        }
        String footerKey = singularityMode
            ? "gui.neoecoae.storage.host.singularity_window.footer"
            : "gui.neoecoae.storage.host.infinite_window.footer";
        if (total == 0) {
            footerLabel.setText(Component.translatable(footerKey, 0));
        } else if (total <= PAGE_SLOTS) {
            footerLabel.setText(Component.translatable(footerKey, total));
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
