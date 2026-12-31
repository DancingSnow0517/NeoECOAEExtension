package cn.dancingsnow.neoecoae.ui.storage;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoFloatingWindow;
import cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer;
import com.lowdragmc.lowdraglib2.gui.slot.LocalSlot;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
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
    public static final int SCROLLBAR_GAP = EcoScrollContainer.AE2_GAP; // 3
    public static final int INNER_WIDTH =
        VIEWPORT_WIDTH + SCROLLBAR_GAP + EcoScrollContainer.AE2_SCROLLBAR_WIDTH; // 177
    public static final int WIDTH = INNER_WIDTH + 16; // 193
    public static final int HEIGHT = 45 + VIEWPORT_HEIGHT; // 117

    private static final int POOL_ROWS = GRID_ROWS + 2; // top buffer (-1) + 4 visible + bottom buffer (+4)

    public record ResourceEntry(AEKey key, @Nullable ExactAmount amount) {
    }

    private static final class OverviewSlot {
        final ItemSlot slot;
        final int dataRowOffset;
        @Nullable AEKey renderedKey;
        @Nullable ExactAmount amount;

        OverviewSlot(int col, int poolRow) {
            this.dataRowOffset = poolRow - 1; // poolRow 0 -> -1 (top buffer), 1..4 -> 0..3, 5 -> +4 (bottom buffer)
            this.slot = new ItemSlot(new LocalSlot());
            this.slot.layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(col * SLOT_SIZE)
                .top(poolRow * SLOT_SIZE)
                .width(SLOT_SIZE)
                .height(SLOT_SIZE));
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

    private final EcoFloatingWindow window;
    private final EcoScrollContainer.Smooth smoothScroll;
    private final List<OverviewSlot> slots;
    private final TextElement footerLabel;
    private List<ResourceEntry> currentEntries = List.of();
    private boolean singularityMode = false;

    private StorageInfiniteResourcesWindow(
        EcoFloatingWindow window,
        EcoScrollContainer.Smooth smoothScroll,
        List<OverviewSlot> slots,
        TextElement footerLabel
    ) {
        this.window = window;
        this.smoothScroll = smoothScroll;
        this.slots = slots;
        this.footerLabel = footerLabel;
    }

    public static StorageInfiniteResourcesWindow create() {
        EcoFloatingWindow window = EcoFloatingWindow.builder(
            Component.translatable("gui.neoecoae.storage.host.infinite_window.title")
        )
            .windowClass("eco-infinite-window")
            .position(30, 44)
            .size(WIDTH, HEIGHT)
            .titleLayout(INNER_WIDTH - 24, 0)
            .headerSize(INNER_WIDTH - 24, 10)
            .closeTooltip(Component.translatable("gui.neoecoae.storage.host.infinite_window.close")
                .withStyle(ChatFormatting.WHITE))
            .build();

        UIElement contentLayer = new UIElement()
            .layout(l -> l.width(VIEWPORT_WIDTH).height(POOL_ROWS * SLOT_SIZE));
        List<OverviewSlot> slots = new ArrayList<>(POOL_ROWS * GRID_COLS);
        for (int r = 0; r < POOL_ROWS; r++) {
            for (int c = 0; c < GRID_COLS; c++) {
                OverviewSlot cell = new OverviewSlot(c, r);
                slots.add(cell);
                contentLayer.addChild(cell.slot);
            }
        }

        StorageInfiniteResourcesWindow[] handleRef = new StorageInfiniteResourcesWindow[1];
        EcoScrollContainer.Smooth smoothScroll = EcoScrollContainer.ae2SmoothSlots(
            contentLayer,
            VIEWPORT_WIDTH,
            VIEWPORT_HEIGHT,
            SLOT_SIZE,
            SLOT_SIZE
        ).onRowChanged((prevRow, nextRow) -> {
            if (handleRef[0] != null) {
                handleRef[0].bindPool(nextRow);
            }
        }).onFrameOffset(subOffset -> {
            if (handleRef[0] != null) {
                handleRef[0].updateHitTests(subOffset);
            }
        });
        smoothScroll.root().layout(l -> l.marginTop(6));
        window.addChild(smoothScroll.root());

        TextElement footerLabel = new TextElement();
        footerLabel.addClass("eco-label-xxs-muted");
        footerLabel.layout(l -> l.width(INNER_WIDTH).height(9).marginTop(4));
        window.addChild(footerLabel);

        StorageInfiniteResourcesWindow handle = new StorageInfiniteResourcesWindow(
            window,
            smoothScroll,
            slots,
            footerLabel
        );
        handleRef[0] = handle;
        window.onOpen(() -> handle.bindPool(smoothScroll.firstRow()));

        return handle;
    }

    public void updateKeys(List<AEKey> keys) {
        updateKeys(Component.translatable("gui.neoecoae.storage.host.infinite_window.title"), keys);
    }

    public void updateKeys(Component title, List<AEKey> keys) {
        window.setTitle(title);
        List<ResourceEntry> entries = new ArrayList<>(keys.size());
        for (AEKey key : keys) {
            entries.add(new ResourceEntry(key, null));
        }
        updateEntriesInternal(entries, false);
    }

    public void updateSingularityEntries(Component title, List<ResourceEntry> entries) {
        window.setTitle(title);
        updateEntriesInternal(entries, true);
    }

    private void updateEntriesInternal(List<ResourceEntry> entries, boolean nextSingularityMode) {
        if (this.singularityMode == nextSingularityMode && entries.equals(this.currentEntries)) {
            return;
        }
        this.singularityMode = nextSingularityMode;
        this.currentEntries = List.copyOf(entries);
        int totalRows = Math.max(GRID_ROWS, Math.ceilDiv(this.currentEntries.size(), GRID_COLS));
        this.smoothScroll.setTotalRows(totalRows, GRID_ROWS);
        bindPool(this.smoothScroll.firstRow());
    }

    private void bindPool(int firstRow) {
        int total = currentEntries.size();
        for (int i = 0; i < slots.size(); i++) {
            OverviewSlot cell = slots.get(i);
            int dataRow = firstRow + cell.dataRowOffset;
            int idx = dataRow < 0 ? -1 : dataRow * GRID_COLS + (i % GRID_COLS);
            cell.bind(idx >= 0 && idx < total ? currentEntries.get(idx) : null);
        }
        updateHitTests(smoothScroll.subOffsetPx());

        String footerKey = singularityMode
            ? "gui.neoecoae.storage.host.singularity_window.footer"
            : "gui.neoecoae.storage.host.infinite_window.footer";
        if (total == 0) {
            footerLabel.setText(Component.translatable(footerKey, 0));
        } else if (total <= PAGE_SLOTS) {
            footerLabel.setText(Component.translatable(footerKey, total));
        } else {
            int startIdx = firstRow * GRID_COLS;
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

    private void updateHitTests(float subOffsetPx) {
        for (OverviewSlot cell : slots) {
            float top = cell.dataRowOffset * (float) SLOT_SIZE - subOffsetPx;
            float bottom = top + SLOT_SIZE;
            cell.slot.setAllowHitTest(top >= -1.0F && bottom <= VIEWPORT_HEIGHT + 1.0F);
        }
    }

    public EcoFloatingWindow window() {
        return window;
    }

    public UIElement element() {
        return window.element();
    }

    public void open() {
        window.open();
    }

    public void close() {
        window.close();
    }

    public boolean isOpen() {
        return window.isOpen();
    }
}
