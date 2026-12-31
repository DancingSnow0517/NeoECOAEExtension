package cn.dancingsnow.neoecoae.ui.crafting;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPatternSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Pattern UI panels for {@link EcoCraftingPatternBusBlockEntity} (direct 9x7 = 63-slot view without
 * search chrome) and {@link EcoCraftingInterfaceBlockEntity} (searchable 9x6 scrollable manager
 * aggregating every pattern bus in the cluster/logical network).
 *
 * <p>Every cell uses {@link EcoPatternSlot} over a real {@link ItemResourceHandlerSlot} so encoded
 * patterns render as their primary output item while Shift-click, drag-drop, and AE2 pattern
 * validation work natively. On the client, paged views back each visible slot with a local buffer
 * so vanilla container slot synchronization never drops server-authoritative patterns.</p>
 */
public final class CraftingPatternManagerPanel {
    public static final int GRID_COLS = 9;
    public static final int GRID_ROWS = 6;
    public static final int BUS_GRID_ROWS = 7;
    public static final int VISIBLE_SLOTS = GRID_COLS * GRID_ROWS;
    public static final int GRID_WIDTH = GRID_COLS * 18; // 162
    public static final int SCROLL_CONTENT_WIDTH =
        GRID_WIDTH + EcoScrollContainer.AE2_GAP + EcoScrollContainer.AE2_SCROLLBAR_WIDTH; // 177
    public static final int PANEL_WIDTH = SCROLL_CONTENT_WIDTH + 16; // 193
    public static final int BUS_PANEL_WIDTH = GRID_WIDTH + 16; // 178

    private record SlotRef(EcoCraftingPatternBusBlockEntity bus, int localSlot) {
    }

    private CraftingPatternManagerPanel() {
    }

    public static ModularUI createForInterface(EcoCraftingInterfaceBlockEntity iface, Player player) {
        return EcoModularUI.create(
            buildManagerRoot(
                Component.translatable("gui.neoecoae.crafting.pattern_manager.title"),
                iface::patternBuses,
                player
            ),
            player
        );
    }

    public static ModularUI createForPatternBus(EcoCraftingPatternBusBlockEntity bus, Player player) {
        return EcoModularUI.create(buildPatternBusRoot(bus, player), player);
    }

    /**
     * Direct 9x7 (63-slot) Smart Pattern Bus panel without a search box. When server config expands
     * a bus beyond 63 slots, adds a vertical scrollbar cleanly while keeping 7 rows visible.
     */
    static UIElement buildPatternBusRoot(EcoCraftingPatternBusBlockEntity bus, Player player) {
        boolean clientSide = player.level().isClientSide();
        int initialTotal = bus.activeSlotCount();
        int visibleSlots = GRID_COLS * BUS_GRID_ROWS;
        boolean scrollable = initialTotal > visibleSlots;
        int panelWidth = scrollable ? PANEL_WIDTH : BUS_PANEL_WIDTH;
        int contentWidth = scrollable ? SCROLL_CONTENT_WIDTH : GRID_WIDTH;
        int gridHeight = BUS_GRID_ROWS * 18;

        AtomicInteger scrollRow = new AtomicInteger(0);
        AtomicInteger filledState = new AtomicInteger(0);
        AtomicInteger totalState = new AtomicInteger(initialTotal);

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.width(panelWidth));
        root.setOverflowVisible(true);

        TextElement title = new TextElement();
        title.setText("gui.neoecoae.crafting.pattern_bus.title", true);
        title.addClass("eco-title");
        title.layout(l -> l.width(contentWidth - 52).height(10));

        TextElement countLabel = new TextElement();
        countLabel.addClass("eco-label-xs-right");
        countLabel.layout(l -> l.width(50).height(10));

        UIElement headerRow = EcoLayout.row(title, countLabel)
            .layout(l -> l.width(contentWidth).height(10)
                .justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
        root.addChild(headerRow);

        RPCEmitter scrollRpc = scrollable
            ? root.addRPCEvent(RPCEventBuilder.simple(Integer.class, row -> {
                if (row != null) {
                    int maxScroll = Math.max(0, Math.ceilDiv(bus.activeSlotCount(), GRID_COLS) - BUS_GRID_ROWS);
                    scrollRow.set(Math.clamp(row, 0, maxScroll));
                }
            }))
            : null;

        int poolSlots = scrollable ? pooledSlotCount(BUS_GRID_ROWS) : visibleSlots;
        ItemStacksResourceHandler clientBuffer = scrollable && clientSide ? clientSlotBuffer(poolSlots) : null;
        ResourceHandler<ItemResource> slotHandler;
        if (scrollable) {
            slotHandler = clientSide
                ? clientBuffer
                : new ResourceHandler<>() {
                    private int resolve(int slotIndex) {
                        return resolveDataIndex(scrollRow.get(), slotIndex, BUS_GRID_ROWS);
                    }

                    @Override
                    public int size() {
                        return poolSlots;
                    }

                    @Override
                    public ItemResource getResource(int index) {
                        int idx = resolve(index);
                        return idx >= 0 && idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().getResource(idx)
                            : ItemResource.EMPTY;
                    }

                    @Override
                    public long getAmountAsLong(int index) {
                        int idx = resolve(index);
                        return idx >= 0 && idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().getAmountAsLong(idx)
                            : 0L;
                    }

                    @Override
                    public long getCapacityAsLong(int index, ItemResource resource) {
                        int idx = resolve(index);
                        return idx >= 0 && idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().getCapacityAsLong(idx, resource)
                            : 0L;
                    }

                    @Override
                    public boolean isValid(int index, ItemResource resource) {
                        int idx = resolve(index);
                        return idx >= 0 && idx < bus.activeSlotCount()
                            && bus.patternInventory().toResourceHandler().isValid(idx, resource);
                    }

                    @Override
                    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                        int idx = resolve(index);
                        return idx >= 0 && idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().insert(idx, resource, amount, transaction)
                            : 0;
                    }

                    @Override
                    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                        int idx = resolve(index);
                        return idx >= 0 && idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().extract(idx, resource, amount, transaction)
                            : 0;
                    }
                };
        } else {
            slotHandler = bus.patternInventory().toResourceHandler();
        }

        List<ItemSlot> patternSlots = new ArrayList<>(poolSlots);
        float[] subOffsetRef = new float[] { 0.0F };
        Runnable[] applyClientUiRef = new Runnable[1];
        UIElement grid;
        EcoScrollContainer.Smooth smoothScroll;

        if (scrollable) {
            grid = new UIElement().layout(l -> l.width(GRID_WIDTH).height((BUS_GRID_ROWS + 2) * 18));
            for (int slotIdx = 0; slotIdx < poolSlots; slotIdx++) {
                final int idx = slotIdx;
                int col = idx % GRID_COLS;
                int rowY = contentLayerRowY(idx, BUS_GRID_ROWS);
                BooleanSupplier activeCheck = () -> !clientSide
                    || isSlotWithinViewport(idx, BUS_GRID_ROWS, subOffsetRef[0]);
                ItemResourceHandlerSlot menuSlot = new ViewportClippedSlot(slotHandler, idx, activeCheck);
                if (clientSide) {
                    menuSlot.setCanPlace(stack -> {
                        int dataIdx = resolveDataIndex(scrollRow.get(), idx, BUS_GRID_ROWS);
                        return dataIdx >= 0 && dataIdx < totalState.get()
                            && PatternDetailsHelper.isEncodedPattern(stack);
                    });
                }
                ItemSlot slot = new EcoPatternSlot(menuSlot);
                slot.addClass("eco-pattern-slot");
                slot.layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(col * 18)
                    .top(rowY)
                    .width(18)
                    .height(18));
                patternSlots.add(slot);
                grid.addChild(slot);
            }
            smoothScroll = EcoScrollContainer.ae2SmoothSlots(grid, GRID_WIDTH, gridHeight, 18, 18)
                .onRowChanged((prevRow, nextRow) -> {
                    if (clientBuffer != null) {
                        shiftClientBuffer(clientBuffer, prevRow, nextRow, BUS_GRID_ROWS);
                    }
                    scrollRow.set(nextRow);
                    if (applyClientUiRef[0] != null) {
                        applyClientUiRef[0].run();
                    }
                    if (scrollRpc != null) {
                        scrollRpc.send(nextRow);
                    }
                })
                .onFrameOffset(subOffset -> {
                    subOffsetRef[0] = subOffset;
                    updateSlotHitTests(patternSlots, BUS_GRID_ROWS, subOffset);
                });
        } else {
            grid = EcoLayout.column()
                .addClass("panel_border")
                .layout(l -> l.width(GRID_WIDTH).height(gridHeight));
            for (int r = 0; r < BUS_GRID_ROWS; r++) {
                UIElement rowEl = EcoLayout.row().layout(l -> l.width(GRID_WIDTH).height(18));
                for (int c = 0; c < GRID_COLS; c++) {
                    int slotIdx = r * GRID_COLS + c;
                    ItemResourceHandlerSlot menuSlot = new ItemResourceHandlerSlot(slotHandler, slotIdx);
                    ItemSlot slot = new EcoPatternSlot(menuSlot);
                    slot.addClass("eco-pattern-slot");
                    slot.layout(l -> l.width(18).height(18));
                    patternSlots.add(slot);
                    rowEl.addChild(slot);
                }
                grid.addChild(rowEl);
            }
            smoothScroll = null;
        }

        applyClientUiRef[0] = () -> {
            int limit = totalState.get();
            countLabel.setText(Component.literal(filledState.get() + " / " + limit));
            if (smoothScroll != null) {
                int totalRows = Math.max(BUS_GRID_ROWS, Math.ceilDiv(limit, GRID_COLS));
                smoothScroll.setTotalRows(totalRows, BUS_GRID_ROWS);
                int row = smoothScroll.firstRow();
                scrollRow.set(row);
                for (int i = 0; i < poolSlots; i++) {
                    int dataIdx = resolveDataIndex(row, i, BUS_GRID_ROWS);
                    boolean active = dataIdx >= 0 && dataIdx < limit;
                    ItemSlot slot = patternSlots.get(i);
                    slot.removeClass(active ? "eco-pattern-slot-locked" : "eco-pattern-slot");
                    slot.addClass(active ? "eco-pattern-slot" : "eco-pattern-slot-locked");
                }
                updateSlotHitTests(patternSlots, BUS_GRID_ROWS, smoothScroll.subOffsetPx());
            }
        };

        Supplier<Integer> serverFilledSupplier = () -> {
            int limit = bus.activeSlotCount();
            InternalInventory inv = bus.patternInventory();
            int filled = 0;
            for (int i = 0; i < limit; i++) {
                if (!inv.getStackInSlot(i).isEmpty()) {
                    filled++;
                }
            }
            return filled;
        };

        BindableValue<Integer> filledBind = new BindableValue<>(clientSide ? 0 : serverFilledSupplier.get());
        filledBind.setDisplay(false);
        filledBind.bind(DataBindingBuilder.intValS2C(serverFilledSupplier).build());
        filledBind.registerValueListener(v -> {
            if (v != null) {
                filledState.set(v);
                applyClientUiRef[0].run();
            }
        });
        root.addChild(filledBind);

        BindableValue<Integer> totalBind = new BindableValue<>(initialTotal);
        totalBind.setDisplay(false);
        totalBind.bind(DataBindingBuilder.intValS2C(bus::activeSlotCount).build());
        totalBind.registerValueListener(v -> {
            if (v != null) {
                totalState.set(v);
                applyClientUiRef[0].run();
            }
        });
        root.addChild(totalBind);

        if (smoothScroll != null) {
            root.addChild(smoothScroll.root());
        } else {
            root.addChild(grid);
        }

        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        UIElement invRow = EcoLayout.row(playerInv)
            .layout(l -> l.width(contentWidth).height(76).marginTop(4));
        root.addChild(invRow);

        applyClientUiRef[0].run();
        return root;
    }

    static UIElement buildManagerRoot(
        Component titleText,
        Supplier<List<EcoCraftingPatternBusBlockEntity>> busesSupplier,
        Player player
    ) {
        boolean clientSide = player.level().isClientSide();
        AtomicReference<String> searchQuery = new AtomicReference<>("");
        AtomicInteger scrollRow = new AtomicInteger(0);
        AtomicReference<List<SlotRef>> resolvedSlots = new AtomicReference<>(List.of());
        AtomicInteger filledCount = new AtomicInteger(0);
        AtomicInteger totalSlotCount = new AtomicInteger(0);
        AtomicInteger filteredSlotCount = new AtomicInteger(0);

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.width(PANEL_WIDTH));
        root.setOverflowVisible(true);

        // Header row (177 x 10): title + pattern occupancy summary
        TextElement title = new TextElement();
        title.setText(titleText);
        title.addClass("eco-title");
        title.layout(l -> l.width(SCROLL_CONTENT_WIDTH - 62).height(10));

        TextElement countLabel = new TextElement();
        countLabel.addClass("eco-label-xs-right");
        countLabel.layout(l -> l.width(60).height(10));

        UIElement headerRow = EcoLayout.row(title, countLabel)
            .layout(l -> l.width(SCROLL_CONTENT_WIDTH).height(10).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
        root.addChild(headerRow);

        // Search row (177 x 16)
        TextField searchField = new TextField();
        searchField.addClass("eco-text-field");
        searchField.layout(l -> l.width(GRID_WIDTH).height(14));
        searchField.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.crafting.pattern_manager.search").withStyle(ChatFormatting.WHITE)
        ));
        searchField.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 1 && !searchField.getText().isEmpty()) {
                searchField.setText("", true);
                event.hasHandler = true;
                event.stopImmediatePropagation();
            }
        });
        UIElement searchRow = EcoLayout.row(searchField)
            .layout(l -> l.width(SCROLL_CONTENT_WIDTH).height(16).alignItems(AlignItems.CENTER));
        root.addChild(searchRow);

        // Server-side authoritative slot list rebuild (cluster / pooled logical network buses)
        Runnable rebuildServerSlots = () -> {
            if (clientSide) {
                return;
            }
            List<EcoCraftingPatternBusBlockEntity> buses = busesSupplier.get();
            String query = searchQuery.get().trim().toLowerCase(Locale.ROOT);
            List<SlotRef> next = new ArrayList<>();
            int filled = 0;
            int total = 0;
            Level level = player.level();
            for (EcoCraftingPatternBusBlockEntity bus : buses) {
                if (bus == null || bus.isRemoved()) {
                    continue;
                }
                int limit = bus.activeSlotCount();
                total += limit;
                InternalInventory inv = bus.patternInventory();
                for (int i = 0; i < limit; i++) {
                    ItemStack stack = inv.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        filled++;
                    }
                    if (query.isEmpty() || matchesQuery(stack, query, level)) {
                        next.add(new SlotRef(bus, i));
                    }
                }
            }
            resolvedSlots.set(next);
            filledCount.set(filled);
            totalSlotCount.set(total);
            filteredSlotCount.set(next.size());
            int totalRows = Math.max(GRID_ROWS, Math.ceilDiv(next.size(), GRID_COLS));
            int maxScroll = Math.max(0, totalRows - GRID_ROWS);
            scrollRow.set(Math.clamp(scrollRow.get(), 0, maxScroll));
        };

        Runnable[] applyClientUiRef = new Runnable[1];
        Runnable[] resetClientScrollRef = new Runnable[1];

        RPCEmitter filterRpc = root.addRPCEvent(RPCEventBuilder.simple(String.class, q -> {
            searchQuery.set(q == null ? "" : q);
            scrollRow.set(0);
            rebuildServerSlots.run();
        }));
        RPCEmitter scrollRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, row -> {
            if (row != null) {
                scrollRow.set(Math.max(0, row));
                rebuildServerSlots.run();
            }
        }));

        searchField.setTextResponder(text -> {
            String next = text == null ? "" : text;
            if (!next.equals(searchQuery.get())) {
                searchQuery.set(next);
                scrollRow.set(0);
                if (resetClientScrollRef[0] != null) {
                    resetClientScrollRef[0].run();
                }
                if (applyClientUiRef[0] != null) {
                    applyClientUiRef[0].run();
                }
                filterRpc.send(next);
            }
        });

        // Server delegates to live pooled bus slots (6 visible rows + bottom/top pre-synced buffer rows);
        // client uses a mutable buffer shifted immediately on row crossings so smooth scrolling never flickers.
        int poolSlots = pooledSlotCount(GRID_ROWS);
        ItemStacksResourceHandler clientBuffer = clientSide ? clientSlotBuffer(poolSlots) : null;
        ResourceHandler<ItemResource> pagedHandler = clientSide
            ? clientBuffer
            : new ResourceHandler<>() {
                private @Nullable SlotRef resolve(int slotIndex) {
                    List<SlotRef> list = resolvedSlots.get();
                    int idx = resolveDataIndex(scrollRow.get(), slotIndex, GRID_ROWS);
                    return idx >= 0 && idx < list.size() ? list.get(idx) : null;
                }

                @Override
                public int size() {
                    return poolSlots;
                }

                @Override
                public ItemResource getResource(int index) {
                    SlotRef ref = resolve(index);
                    if (ref == null) {
                        return ItemResource.EMPTY;
                    }
                    return ref.bus().patternInventory().toResourceHandler().getResource(ref.localSlot());
                }

                @Override
                public long getAmountAsLong(int index) {
                    SlotRef ref = resolve(index);
                    if (ref == null) {
                        return 0L;
                    }
                    return ref.bus().patternInventory().toResourceHandler().getAmountAsLong(ref.localSlot());
                }

                @Override
                public long getCapacityAsLong(int index, ItemResource resource) {
                    SlotRef ref = resolve(index);
                    if (ref == null) {
                        return 0L;
                    }
                    return ref.bus().patternInventory().toResourceHandler().getCapacityAsLong(ref.localSlot(), resource);
                }

                @Override
                public boolean isValid(int index, ItemResource resource) {
                    SlotRef ref = resolve(index);
                    if (ref == null) {
                        return false;
                    }
                    return ref.bus().patternInventory().toResourceHandler().isValid(ref.localSlot(), resource);
                }

                @Override
                public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    SlotRef ref = resolve(index);
                    if (ref == null) {
                        return 0;
                    }
                    return ref.bus().patternInventory().toResourceHandler().insert(ref.localSlot(), resource, amount, transaction);
                }

                @Override
                public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    SlotRef ref = resolve(index);
                    if (ref == null) {
                        return 0;
                    }
                    return ref.bus().patternInventory().toResourceHandler().extract(ref.localSlot(), resource, amount, transaction);
                }
            };

        // 9 x 6 visible pattern slot grid + 2 pre-synced buffer rows inside smooth scroll content layer
        List<ItemSlot> patternSlots = new ArrayList<>(poolSlots);
        float[] subOffsetRef = new float[] { 0.0F };
        UIElement contentLayer = new UIElement()
            .layout(l -> l.width(GRID_WIDTH).height((GRID_ROWS + 2) * 18));
        for (int slotIdx = 0; slotIdx < poolSlots; slotIdx++) {
            final int idx = slotIdx;
            int col = idx % GRID_COLS;
            int rowY = contentLayerRowY(idx, GRID_ROWS);
            BooleanSupplier activeCheck = () -> !clientSide
                || isSlotWithinViewport(idx, GRID_ROWS, subOffsetRef[0]);
            ItemResourceHandlerSlot menuSlot = new ViewportClippedSlot(pagedHandler, idx, activeCheck);
            if (clientSide) {
                menuSlot.setCanPlace(stack -> {
                    int dataIdx = resolveDataIndex(scrollRow.get(), idx, GRID_ROWS);
                    return dataIdx >= 0 && dataIdx < filteredSlotCount.get()
                        && PatternDetailsHelper.isEncodedPattern(stack);
                });
            }
            ItemSlot slot = new EcoPatternSlot(menuSlot);
            slot.addClass("eco-pattern-slot");
            slot.layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(col * 18)
                .top(rowY)
                .width(18)
                .height(18));
            patternSlots.add(slot);
            contentLayer.addChild(slot);
        }

        // Reusable pixel-smooth AE2 wide-scrollbar scroll container (162px frame + 3px gap + 12px wide scrollbar = 177 x 108)
        EcoScrollContainer.Smooth smoothScroll = EcoScrollContainer.ae2SmoothSlots(
            contentLayer,
            GRID_WIDTH,
            GRID_ROWS * 18,
            18,
            18
        ).onRowChanged((prevRow, nextRow) -> {
            if (clientBuffer != null) {
                shiftClientBuffer(clientBuffer, prevRow, nextRow, GRID_ROWS);
            }
            scrollRow.set(nextRow);
            if (applyClientUiRef[0] != null) {
                applyClientUiRef[0].run();
            }
            scrollRpc.send(nextRow);
        }).onFrameOffset(subOffset -> {
            subOffsetRef[0] = subOffset;
            updateSlotHitTests(patternSlots, GRID_ROWS, subOffset);
        });

        resetClientScrollRef[0] = () -> {
            if (clientBuffer != null) {
                for (int i = 0; i < poolSlots; i++) {
                    clientBuffer.set(i, ItemResource.EMPTY, 0);
                }
            }
            smoothScroll.resetScroll();
        };

        applyClientUiRef[0] = () -> {
            int filtered = filteredSlotCount.get();
            int totalRows = Math.max(GRID_ROWS, Math.ceilDiv(filtered, GRID_COLS));
            smoothScroll.setTotalRows(totalRows, GRID_ROWS);
            int row = smoothScroll.firstRow();
            scrollRow.set(row);
            countLabel.setText(Component.literal(filledCount.get() + " / " + totalSlotCount.get()));
            for (int i = 0; i < poolSlots; i++) {
                int dataIdx = resolveDataIndex(row, i, GRID_ROWS);
                boolean active = dataIdx >= 0 && dataIdx < filtered;
                ItemSlot slot = patternSlots.get(i);
                slot.removeClass(active ? "eco-pattern-slot-locked" : "eco-pattern-slot");
                slot.addClass(active ? "eco-pattern-slot" : "eco-pattern-slot-locked");
            }
            updateSlotHitTests(patternSlots, GRID_ROWS, smoothScroll.subOffsetPx());
        };

        // Initial server scan so opening bindings immediately carry live counts
        rebuildServerSlots.run();

        BindableValue<Integer> filledBind = new BindableValue<>(filledCount.get());
        filledBind.setDisplay(false);
        filledBind.bind(DataBindingBuilder.intValS2C(() -> {
            rebuildServerSlots.run();
            return filledCount.get();
        }).build());
        filledBind.registerValueListener(v -> {
            if (v != null) {
                filledCount.set(v);
                applyClientUiRef[0].run();
            }
        });
        root.addChild(filledBind);

        BindableValue<Integer> totalBind = new BindableValue<>(totalSlotCount.get());
        totalBind.setDisplay(false);
        totalBind.bind(DataBindingBuilder.intValS2C(totalSlotCount::get).build());
        totalBind.registerValueListener(v -> {
            if (v != null) {
                totalSlotCount.set(v);
                applyClientUiRef[0].run();
            }
        });
        root.addChild(totalBind);

        BindableValue<Integer> filteredBind = new BindableValue<>(filteredSlotCount.get());
        filteredBind.setDisplay(false);
        filteredBind.bind(DataBindingBuilder.intValS2C(filteredSlotCount::get).build());
        filteredBind.registerValueListener(v -> {
            if (v != null) {
                filteredSlotCount.set(v);
                applyClientUiRef[0].run();
            }
        });
        root.addChild(filteredBind);

        root.addChild(smoothScroll.root());

        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        UIElement invRow = EcoLayout.row(playerInv)
            .layout(l -> l.width(SCROLL_CONTENT_WIDTH).height(76).marginTop(4));
        root.addChild(invRow);

        applyClientUiRef[0].run();
        return root;
    }

    private static int pooledSlotCount(int visibleRows) {
        return (visibleRows + 2) * GRID_COLS;
    }

    /**
     * Maps container slot indices so visible rows occupy {@code 0..visibleRows*9-1} (ensuring
     * Shift-click from the player inventory always fills visible slots first), followed by the
     * bottom pre-fetch buffer row ({@code +visibleRows}) and the top pre-fetch buffer row ({@code -1}).
     */
    private static int dataRowOffset(int slotIdx, int visibleRows) {
        int r = slotIdx / GRID_COLS;
        if (r < visibleRows) {
            return r;
        }
        if (r == visibleRows) {
            return visibleRows;
        }
        return -1;
    }

    private static int contentLayerRowY(int slotIdx, int visibleRows) {
        return (dataRowOffset(slotIdx, visibleRows) + 1) * 18;
    }

    private static int resolveDataIndex(int firstRow, int slotIdx, int visibleRows) {
        int row = firstRow + dataRowOffset(slotIdx, visibleRows);
        if (row < 0) {
            return -1;
        }
        return row * GRID_COLS + (slotIdx % GRID_COLS);
    }

    private static boolean isSlotWithinViewport(int slotIdx, int visibleRows, float subOffsetPx) {
        float slotTop = dataRowOffset(slotIdx, visibleRows) * 18.0F - subOffsetPx;
        float slotBottom = slotTop + 18.0F;
        return slotTop >= -1.0F && slotBottom <= visibleRows * 18.0F + 1.0F;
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
            int col = i % GRID_COLS;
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
                int oldIdx = oldPoolRow * GRID_COLS + col;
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

    /**
     * Client-side mutable slot buffer backing {@link ItemResourceHandlerSlot} in paged views so
     * {@code Slot#set} from container sync packets always succeeds regardless of binding arrival
     * order, while {@code setCanPlace} enforces active slot bounds and encoded-pattern validation.
     */
    private static ItemStacksResourceHandler clientSlotBuffer(int size) {
        return new ItemStacksResourceHandler(size) {
            @Override
            protected int getCapacity(int index, ItemResource resource) {
                return 1;
            }
        };
    }

    static boolean matchesQuery(ItemStack stack, String lowerQuery, Level level) {
        if (lowerQuery.isEmpty()) {
            return true;
        }
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
            return true;
        }
        IPatternDetails details = PatternDetailsHelper.decodePattern(stack, level);
        if (details == null) {
            return false;
        }
        for (GenericStack out : details.getOutputs()) {
            if (out != null && out.what().getDisplayName().getString().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                return true;
            }
        }
        for (IPatternDetails.IInput in : details.getInputs()) {
            for (GenericStack possible : in.getPossibleInputs()) {
                if (possible != null
                    && possible.what().getDisplayName().getString().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                    return true;
                }
            }
        }
        return false;
    }
}
