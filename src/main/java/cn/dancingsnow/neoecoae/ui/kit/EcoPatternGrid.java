package cn.dancingsnow.neoecoae.ui.kit;

import appeng.api.crafting.PatternDetailsHelper;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Reusable 9-column encoded-pattern grids built from {@link EcoPatternSlot}:
 * <ul>
 *   <li>{@link #staticGrid(ResourceHandler, int, BiPredicate)} — fixed {@code 9 x rows}
 *       {@code panel_border} grid with optional per-slot lock styling ({@code eco-pattern-slot} /
 *       {@code eco-pattern-slot-locked}).</li>
 *   <li>{@link #smoothGrid(boolean, int, AtomicInteger, IntFunction, IntSupplier, IntConsumer)} —
 *       pixel-smooth virtualized {@code 9 x visibleRows} grid over
 *       {@link EcoScrollContainer#ae2SmoothSlots(UIElement, int, int, int, int)} with 2 pre-synced
 *       buffer rows, flicker-free client buffer shifting, and viewport-clipped slot hit-testing.</li>
 * </ul>
 */
public final class EcoPatternGrid {
    public static final int COLS = 9;
    public static final int SLOT_SIZE = 18;
    public static final int GRID_WIDTH = COLS * SLOT_SIZE; // 162

    private EcoPatternGrid() {
    }

    /**
     * Resolves a virtual data index to a concrete server-side {@link ResourceHandler} + slot index.
     */
    public record SlotTarget(ResourceHandler<ItemResource> handler, int index) {
    }

    /**
     * Fixed non-scrollable {@code 9 x rows} pattern grid wrapped in {@code .panel_border}.
     */
    public static final class StaticGrid {
        private final UIElement root;
        private final List<ItemSlot> slots;

        private StaticGrid(UIElement root, List<ItemSlot> slots) {
            this.root = root;
            this.slots = slots;
        }

        public UIElement root() {
            return root;
        }

        public List<ItemSlot> slots() {
            return slots;
        }

        public void updateLocked(IntPredicate isActive) {
            for (int i = 0; i < slots.size(); i++) {
                applyLockClass(slots.get(i), isActive.test(i));
            }
        }
    }

    /**
     * Smooth-scrolling virtualized {@code 9 x visibleRows} pattern grid backed by
     * {@link EcoScrollContainer.Smooth}.
     */
    public static final class SmoothGrid {
        private final int visibleRows;
        private final AtomicInteger scrollRow;
        private final @Nullable ItemStacksResourceHandler clientBuffer;
        private final List<ItemSlot> slots;
        private final EcoScrollContainer.Smooth scroll;

        private SmoothGrid(
            int visibleRows,
            AtomicInteger scrollRow,
            @Nullable ItemStacksResourceHandler clientBuffer,
            List<ItemSlot> slots,
            EcoScrollContainer.Smooth scroll
        ) {
            this.visibleRows = visibleRows;
            this.scrollRow = scrollRow;
            this.clientBuffer = clientBuffer;
            this.slots = slots;
            this.scroll = scroll;
        }

        public UIElement root() {
            return scroll.root();
        }

        public EcoScrollContainer.Smooth scroll() {
            return scroll;
        }

        public int firstRow() {
            return scroll.firstRow();
        }

        public void resetScroll() {
            if (clientBuffer != null) {
                for (int i = 0; i < clientBuffer.size(); i++) {
                    clientBuffer.set(i, ItemResource.EMPTY, 0);
                }
            }
            scroll.resetScroll();
        }

        public void updateRangeAndLocks(int activeSlotCount) {
            int totalRows = Math.max(visibleRows, Math.ceilDiv(activeSlotCount, COLS));
            scroll.setTotalRows(totalRows, visibleRows);
            int row = scroll.firstRow();
            scrollRow.set(row);
            for (int i = 0; i < slots.size(); i++) {
                int dataIdx = resolveDataIndex(row, i, visibleRows);
                applyLockClass(slots.get(i), dataIdx >= 0 && dataIdx < activeSlotCount);
            }
            updateSlotHitTests(slots, visibleRows, scroll.subOffsetPx());
        }
    }

    public static StaticGrid staticGrid(
        ResourceHandler<ItemResource> handler,
        int rows,
        @Nullable BiPredicate<Integer, ItemStack> canPlace
    ) {
        int clampedRows = Math.max(1, rows);
        int height = clampedRows * SLOT_SIZE;
        List<ItemSlot> slots = new ArrayList<>(clampedRows * COLS);
        UIElement grid = EcoLayout.column()
            .addClass("panel_border")
            .layout(l -> l.width(GRID_WIDTH).height(height));
        for (int r = 0; r < clampedRows; r++) {
            UIElement rowEl = EcoLayout.row().layout(l -> l.width(GRID_WIDTH).height(SLOT_SIZE));
            for (int c = 0; c < COLS; c++) {
                final int slotIdx = r * COLS + c;
                ItemResourceHandlerSlot menuSlot = new ItemResourceHandlerSlot(handler, slotIdx);
                if (canPlace != null) {
                    menuSlot.setCanPlace(stack -> canPlace.test(slotIdx, stack));
                }
                ItemSlot slot = new EcoPatternSlot(menuSlot);
                slot.addClass("eco-pattern-slot");
                slot.layout(l -> l.width(SLOT_SIZE).height(SLOT_SIZE));
                slots.add(slot);
                rowEl.addChild(slot);
            }
            grid.addChild(rowEl);
        }
        return new StaticGrid(grid, slots);
    }

    public static SmoothGrid smoothGrid(
        boolean clientSide,
        int visibleRows,
        AtomicInteger scrollRow,
        IntFunction<@Nullable SlotTarget> serverSlotResolver,
        IntSupplier clientActiveLimit,
        IntConsumer onRowChanged
    ) {
        int clampedRows = Math.max(1, visibleRows);
        int poolSlots = pooledSlotCount(clampedRows);
        ItemStacksResourceHandler clientBuffer = clientSide ? clientSlotBuffer(poolSlots) : null;
        ResourceHandler<ItemResource> pagedHandler = clientSide
            ? clientBuffer
            : new ResourceHandler<>() {
                private @Nullable SlotTarget resolve(int slotIndex) {
                    int dataIdx = resolveDataIndex(scrollRow.get(), slotIndex, clampedRows);
                    return dataIdx >= 0 ? serverSlotResolver.apply(dataIdx) : null;
                }

                @Override
                public int size() {
                    return poolSlots;
                }

                @Override
                public ItemResource getResource(int index) {
                    SlotTarget target = resolve(index);
                    return target != null ? target.handler().getResource(target.index()) : ItemResource.EMPTY;
                }

                @Override
                public long getAmountAsLong(int index) {
                    SlotTarget target = resolve(index);
                    return target != null ? target.handler().getAmountAsLong(target.index()) : 0L;
                }

                @Override
                public long getCapacityAsLong(int index, ItemResource resource) {
                    SlotTarget target = resolve(index);
                    return target != null ? target.handler().getCapacityAsLong(target.index(), resource) : 0L;
                }

                @Override
                public boolean isValid(int index, ItemResource resource) {
                    SlotTarget target = resolve(index);
                    return target != null && target.handler().isValid(target.index(), resource);
                }

                @Override
                public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    SlotTarget target = resolve(index);
                    return target != null
                        ? target.handler().insert(target.index(), resource, amount, transaction)
                        : 0;
                }

                @Override
                public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    SlotTarget target = resolve(index);
                    return target != null
                        ? target.handler().extract(target.index(), resource, amount, transaction)
                        : 0;
                }
            };

        List<ItemSlot> patternSlots = new ArrayList<>(poolSlots);
        float[] subOffsetRef = new float[] { 0.0F };
        UIElement contentLayer = new UIElement()
            .layout(l -> l.width(GRID_WIDTH).height((clampedRows + 2) * SLOT_SIZE));

        for (int slotIdx = 0; slotIdx < poolSlots; slotIdx++) {
            final int idx = slotIdx;
            int col = idx % COLS;
            int rowY = contentLayerRowY(idx, clampedRows);
            BooleanSupplier activeCheck = () -> !clientSide
                || isSlotWithinViewport(idx, clampedRows, subOffsetRef[0]);
            ItemResourceHandlerSlot menuSlot = new ViewportClippedSlot(pagedHandler, idx, activeCheck);
            if (clientSide) {
                menuSlot.setCanPlace(stack -> {
                    int dataIdx = resolveDataIndex(scrollRow.get(), idx, clampedRows);
                    return dataIdx >= 0 && dataIdx < clientActiveLimit.getAsInt()
                        && PatternDetailsHelper.isEncodedPattern(stack);
                });
            }
            ItemSlot slot = new EcoPatternSlot(menuSlot);
            slot.addClass("eco-pattern-slot");
            slot.layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(col * SLOT_SIZE)
                .top(rowY)
                .width(SLOT_SIZE)
                .height(SLOT_SIZE));
            patternSlots.add(slot);
            contentLayer.addChild(slot);
        }

        EcoScrollContainer.Smooth smoothScroll = EcoScrollContainer.ae2SmoothSlots(
            contentLayer,
            GRID_WIDTH,
            clampedRows * SLOT_SIZE,
            SLOT_SIZE,
            SLOT_SIZE
        ).onRowChanged((prevRow, nextRow) -> {
            if (clientBuffer != null) {
                shiftClientBuffer(clientBuffer, prevRow, nextRow, clampedRows);
            }
            scrollRow.set(nextRow);
            onRowChanged.accept(nextRow);
        }).onFrameOffset(subOffset -> {
            subOffsetRef[0] = subOffset;
            updateSlotHitTests(patternSlots, clampedRows, subOffset);
        });

        return new SmoothGrid(clampedRows, scrollRow, clientBuffer, patternSlots, smoothScroll);
    }

    private static void applyLockClass(ItemSlot slot, boolean active) {
        slot.removeClass(active ? "eco-pattern-slot-locked" : "eco-pattern-slot");
        slot.addClass(active ? "eco-pattern-slot" : "eco-pattern-slot-locked");
    }

    private static int pooledSlotCount(int visibleRows) {
        return (visibleRows + 2) * COLS;
    }

    /**
     * Maps container slot indices so visible rows occupy {@code 0..visibleRows*9-1} (ensuring
     * Shift-click from the player inventory always fills visible slots first), followed by the
     * bottom pre-fetch buffer row ({@code +visibleRows}) and the top pre-fetch buffer row ({@code -1}).
     */
    private static int dataRowOffset(int slotIdx, int visibleRows) {
        int r = slotIdx / COLS;
        if (r < visibleRows) {
            return r;
        }
        if (r == visibleRows) {
            return visibleRows;
        }
        return -1;
    }

    private static int contentLayerRowY(int slotIdx, int visibleRows) {
        return (dataRowOffset(slotIdx, visibleRows) + 1) * SLOT_SIZE;
    }

    private static int resolveDataIndex(int firstRow, int slotIdx, int visibleRows) {
        int row = firstRow + dataRowOffset(slotIdx, visibleRows);
        if (row < 0) {
            return -1;
        }
        return row * COLS + (slotIdx % COLS);
    }

    private static boolean isSlotWithinViewport(int slotIdx, int visibleRows, float subOffsetPx) {
        float slotTop = dataRowOffset(slotIdx, visibleRows) * (float) SLOT_SIZE - subOffsetPx;
        float slotBottom = slotTop + SLOT_SIZE;
        return slotTop >= -1.0F && slotBottom <= visibleRows * (float) SLOT_SIZE + 1.0F;
    }

    private static void updateSlotHitTests(List<ItemSlot> slots, int visibleRows, float subOffsetPx) {
        for (int i = 0; i < slots.size(); i++) {
            slots.get(i).setAllowHitTest(isSlotWithinViewport(i, visibleRows, subOffsetPx));
        }
    }

    private static void shiftClientBuffer(
        ItemStacksResourceHandler buffer,
        int prevRow,
        int nextRow,
        int visibleRows
    ) {
        int count = buffer.size();
        ItemResource[] oldRes = new ItemResource[count];
        int[] oldAmt = new int[count];
        for (int i = 0; i < count; i++) {
            oldRes[i] = buffer.getResource(i);
            oldAmt[i] = (int) Math.min(Integer.MAX_VALUE, buffer.getAmountAsLong(i));
        }
        for (int i = 0; i < count; i++) {
            int col = i % COLS;
            int targetDataRow = nextRow + dataRowOffset(i, visibleRows);
            int oldRowOffset = targetDataRow - prevRow;
            int oldPoolRow;
            if (oldRowOffset >= 0 && oldRowOffset < visibleRows) {
                oldPoolRow = oldRowOffset;
            } else if (oldRowOffset == visibleRows) {
                oldPoolRow = visibleRows;
            } else if (oldRowOffset == -1) {
                oldPoolRow = visibleRows + 1;
            } else {
                oldPoolRow = -1;
            }
            if (oldPoolRow >= 0) {
                int oldIdx = oldPoolRow * COLS + col;
                buffer.set(i, oldRes[oldIdx], oldAmt[oldIdx]);
            } else {
                buffer.set(i, ItemResource.EMPTY, 0);
            }
        }
    }

    private static final class ViewportClippedSlot extends ItemResourceHandlerSlot {
        private final BooleanSupplier activeCheck;

        private ViewportClippedSlot(
            ResourceHandler<ItemResource> handler,
            int index,
            BooleanSupplier activeCheck
        ) {
            super(handler, index);
            this.activeCheck = activeCheck;
        }

        @Override
        public boolean isActive() {
            return activeCheck.getAsBoolean() && super.isActive();
        }
    }

    private static ItemStacksResourceHandler clientSlotBuffer(int size) {
        return new ItemStacksResourceHandler(size) {
            @Override
            protected int getCapacity(int index, ItemResource resource) {
                return 1;
            }
        };
    }
}
