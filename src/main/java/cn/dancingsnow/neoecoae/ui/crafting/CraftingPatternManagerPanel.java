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
import cn.dancingsnow.neoecoae.ui.kit.EcoScrollBar;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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
    public static final int PANEL_WIDTH = 186;
    public static final int BUS_PANEL_WIDTH = 178;
    public static final int GRID_COLS = 9;
    public static final int GRID_ROWS = 6;
    public static final int BUS_GRID_ROWS = 7;
    public static final int VISIBLE_SLOTS = GRID_COLS * GRID_ROWS;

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
        int contentWidth = scrollable ? 170 : 162;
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

        ResourceHandler<ItemResource> slotHandler;
        if (scrollable) {
            slotHandler = clientSide
                ? clientSlotBuffer(visibleSlots)
                : new ResourceHandler<>() {
                    private int resolve(int visibleIndex) {
                        return scrollRow.get() * GRID_COLS + visibleIndex;
                    }

                    @Override
                    public int size() {
                        return visibleSlots;
                    }

                    @Override
                    public ItemResource getResource(int index) {
                        int idx = resolve(index);
                        return idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().getResource(idx)
                            : ItemResource.EMPTY;
                    }

                    @Override
                    public long getAmountAsLong(int index) {
                        int idx = resolve(index);
                        return idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().getAmountAsLong(idx)
                            : 0L;
                    }

                    @Override
                    public long getCapacityAsLong(int index, ItemResource resource) {
                        int idx = resolve(index);
                        return idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().getCapacityAsLong(idx, resource)
                            : 0L;
                    }

                    @Override
                    public boolean isValid(int index, ItemResource resource) {
                        int idx = resolve(index);
                        return idx < bus.activeSlotCount()
                            && bus.patternInventory().toResourceHandler().isValid(idx, resource);
                    }

                    @Override
                    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                        int idx = resolve(index);
                        return idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().insert(idx, resource, amount, transaction)
                            : 0;
                    }

                    @Override
                    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                        int idx = resolve(index);
                        return idx < bus.activeSlotCount()
                            ? bus.patternInventory().toResourceHandler().extract(idx, resource, amount, transaction)
                            : 0;
                    }
                };
        } else {
            slotHandler = bus.patternInventory().toResourceHandler();
        }

        List<ItemSlot> patternSlots = new ArrayList<>(visibleSlots);
        UIElement grid = EcoLayout.column()
            .addClass("panel_border")
            .layout(l -> l.width(GRID_COLS * 18).height(gridHeight));
        for (int r = 0; r < BUS_GRID_ROWS; r++) {
            UIElement rowEl = EcoLayout.row().layout(l -> l.width(GRID_COLS * 18).height(18));
            for (int c = 0; c < GRID_COLS; c++) {
                int slotIdx = r * GRID_COLS + c;
                ItemResourceHandlerSlot menuSlot = new ItemResourceHandlerSlot(slotHandler, slotIdx);
                if (scrollable && clientSide) {
                    menuSlot.setCanPlace(stack -> (scrollRow.get() * GRID_COLS + slotIdx) < totalState.get()
                        && PatternDetailsHelper.isEncodedPattern(stack));
                }
                ItemSlot slot = new EcoPatternSlot(menuSlot);
                slot.addClass("eco-pattern-slot");
                slot.layout(l -> l.width(18).height(18));
                patternSlots.add(slot);
                rowEl.addChild(slot);
            }
            grid.addChild(rowEl);
        }

        Runnable[] applyClientUiRef = new Runnable[1];
        EcoScrollBar scrollBar = scrollable
            ? EcoScrollBar.vertical(6, gridHeight, 15)
                .onScroll(nextRow -> {
                    if (nextRow != scrollRow.get()) {
                        scrollRow.set(nextRow);
                        if (applyClientUiRef[0] != null) {
                            applyClientUiRef[0].run();
                        }
                        if (scrollRpc != null) {
                            scrollRpc.send(nextRow);
                        }
                    }
                })
                .bindWheelTarget(grid)
            : null;
        if (scrollBar != null) {
            scrollBar.element().layout(l -> l.marginLeft(2));
        }

        applyClientUiRef[0] = () -> {
            int limit = totalState.get();
            countLabel.setText(Component.literal(filledState.get() + " / " + limit));
            if (scrollBar != null) {
                int totalRows = Math.max(BUS_GRID_ROWS, Math.ceilDiv(limit, GRID_COLS));
                int maxScroll = Math.max(0, totalRows - BUS_GRID_ROWS);
                scrollRow.set(Math.clamp(scrollRow.get(), 0, maxScroll));
                scrollBar.setRange(totalRows, BUS_GRID_ROWS);
                scrollBar.setOffset(scrollRow.get());
                int base = scrollRow.get() * GRID_COLS;
                for (int i = 0; i < visibleSlots; i++) {
                    boolean active = (base + i) < limit;
                    ItemSlot slot = patternSlots.get(i);
                    slot.removeClass(active ? "eco-pattern-slot-locked" : "eco-pattern-slot");
                    slot.addClass(active ? "eco-pattern-slot" : "eco-pattern-slot-locked");
                }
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

        if (scrollBar != null) {
            UIElement gridRow = EcoLayout.row(grid, scrollBar.element())
                .layout(l -> l.width(contentWidth).height(gridHeight).alignItems(AlignItems.CENTER));
            root.addChild(gridRow);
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

        // Header row (170 x 10): title + pattern occupancy summary
        TextElement title = new TextElement();
        title.setText(titleText);
        title.addClass("eco-title");
        title.layout(l -> l.width(108).height(10));

        TextElement countLabel = new TextElement();
        countLabel.addClass("eco-label-xs-right");
        countLabel.layout(l -> l.width(60).height(10));

        UIElement headerRow = EcoLayout.row(title, countLabel)
            .layout(l -> l.width(170).height(10).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
        root.addChild(headerRow);

        // Search row (170 x 16)
        TextField searchField = new TextField();
        searchField.addClass("eco-text-field");
        searchField.layout(l -> l.width(162).height(14));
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
            .layout(l -> l.width(170).height(16).alignItems(AlignItems.CENTER));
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
                if (applyClientUiRef[0] != null) {
                    applyClientUiRef[0].run();
                }
                filterRpc.send(next);
            }
        });

        // Server delegates to live pooled bus slots; client uses a mutable buffer for container sync
        ResourceHandler<ItemResource> pagedHandler = clientSide
            ? clientSlotBuffer(VISIBLE_SLOTS)
            : new ResourceHandler<>() {
                private @Nullable SlotRef resolve(int visibleIndex) {
                    List<SlotRef> list = resolvedSlots.get();
                    int idx = scrollRow.get() * GRID_COLS + visibleIndex;
                    return idx >= 0 && idx < list.size() ? list.get(idx) : null;
                }

                @Override
                public int size() {
                    return VISIBLE_SLOTS;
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

        // 9 x 6 Pattern Slot Grid (162 x 108)
        List<ItemSlot> patternSlots = new ArrayList<>(VISIBLE_SLOTS);
        UIElement grid = EcoLayout.column()
            .addClass("panel_border")
            .layout(l -> l.width(GRID_COLS * 18).height(GRID_ROWS * 18));
        for (int r = 0; r < GRID_ROWS; r++) {
            UIElement rowEl = EcoLayout.row().layout(l -> l.width(GRID_COLS * 18).height(18));
            for (int c = 0; c < GRID_COLS; c++) {
                int slotIdx = r * GRID_COLS + c;
                ItemResourceHandlerSlot menuSlot = new ItemResourceHandlerSlot(pagedHandler, slotIdx);
                if (clientSide) {
                    menuSlot.setCanPlace(stack -> (scrollRow.get() * GRID_COLS + slotIdx) < filteredSlotCount.get()
                        && PatternDetailsHelper.isEncodedPattern(stack));
                }
                ItemSlot slot = new EcoPatternSlot(menuSlot);
                slot.addClass("eco-pattern-slot");
                slot.layout(l -> l.width(18).height(18));
                patternSlots.add(slot);
                rowEl.addChild(slot);
            }
            grid.addChild(rowEl);
        }

        // Right-hand scrollbar (6 x 108)
        EcoScrollBar scrollBar = EcoScrollBar.vertical(6, 108, 15)
            .onScroll(nextRow -> {
                if (nextRow != scrollRow.get()) {
                    scrollRow.set(nextRow);
                    if (applyClientUiRef[0] != null) {
                        applyClientUiRef[0].run();
                    }
                    scrollRpc.send(nextRow);
                }
            })
            .bindWheelTarget(grid);
        scrollBar.element().layout(l -> l.marginLeft(2));

        applyClientUiRef[0] = () -> {
            int filtered = filteredSlotCount.get();
            int totalRows = Math.max(GRID_ROWS, Math.ceilDiv(filtered, GRID_COLS));
            int maxScroll = Math.max(0, totalRows - GRID_ROWS);
            scrollRow.set(Math.clamp(scrollRow.get(), 0, maxScroll));
            scrollBar.setRange(totalRows, GRID_ROWS);
            scrollBar.setOffset(scrollRow.get());
            countLabel.setText(Component.literal(filledCount.get() + " / " + totalSlotCount.get()));
            int base = scrollRow.get() * GRID_COLS;
            for (int i = 0; i < VISIBLE_SLOTS; i++) {
                boolean active = (base + i) < filtered;
                ItemSlot slot = patternSlots.get(i);
                slot.removeClass(active ? "eco-pattern-slot-locked" : "eco-pattern-slot");
                slot.addClass(active ? "eco-pattern-slot" : "eco-pattern-slot-locked");
            }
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

        UIElement gridRow = EcoLayout.row(grid, scrollBar.element())
            .layout(l -> l.width(170).height(108).alignItems(AlignItems.CENTER));
        root.addChild(gridRow);

        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        UIElement invRow = EcoLayout.row(playerInv)
            .layout(l -> l.width(170).height(76).marginTop(4));
        root.addChild(invRow);

        applyClientUiRef[0].run();
        return root;
    }

    /**
     * Client-side mutable slot buffer backing {@link ItemResourceHandlerSlot} in paged views so
     * {@code Slot#set} from container sync packets always succeeds regardless of binding arrival
     * order, while {@code setCanPlace} enforces active slot bounds and encoded-pattern validation.
     */
    private static ResourceHandler<ItemResource> clientSlotBuffer(int size) {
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
