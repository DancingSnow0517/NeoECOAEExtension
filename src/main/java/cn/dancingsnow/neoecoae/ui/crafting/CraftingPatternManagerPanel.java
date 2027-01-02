package cn.dancingsnow.neoecoae.ui.crafting;

import appeng.api.config.YesNo;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import appeng.api.stacks.GenericStack;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPatternGrid;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoPriorityWindow;
import cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Pattern UI panels for {@link EcoCraftingPatternBusBlockEntity} (direct 9x7 = 63-slot view without
 * search chrome) and {@link EcoCraftingInterfaceBlockEntity} (searchable 9x6 scrollable manager
 * aggregating every pattern bus in the cluster/logical network).
 *
 * <p>Both panels delegate pattern slot pooling, smooth AE2 scrolling, client buffer shifting, and
 * viewport-clipped slot hit-testing to {@link EcoPatternGrid}.</p>
 */
public final class CraftingPatternManagerPanel {
    public static final int GRID_COLS = EcoPatternGrid.COLS;
    public static final int GRID_ROWS = 6;
    public static final int BUS_GRID_ROWS = 7;
    public static final int VISIBLE_SLOTS = GRID_COLS * GRID_ROWS;
    public static final int GRID_WIDTH = EcoPatternGrid.GRID_WIDTH; // 162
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
     * a bus beyond 63 slots, switches automatically to {@link EcoPatternGrid#smoothGrid}.
     */
    static UIElement buildPatternBusRoot(EcoCraftingPatternBusBlockEntity bus, Player player) {
        boolean clientSide = player.level().isClientSide();
        int initialTotal = bus.activeSlotCount();
        int visibleSlots = GRID_COLS * BUS_GRID_ROWS;
        boolean scrollable = initialTotal > visibleSlots;
        int panelWidth = scrollable ? PANEL_WIDTH : BUS_PANEL_WIDTH;
        int contentWidth = scrollable ? SCROLL_CONTENT_WIDTH : GRID_WIDTH;

        AtomicInteger scrollRow = new AtomicInteger(0);
        AtomicInteger totalState = new AtomicInteger(initialTotal);
        AtomicInteger priorityState = new AtomicInteger(bus.getPriority());
        AtomicBoolean showInTerminalState = new AtomicBoolean(bus.getShowInAccessTerminal() == YesNo.YES);

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.width(panelWidth));
        root.setOverflowVisible(true);

        TextElement title = new TextElement();
        title.setText("gui.neoecoae.crafting.pattern_bus.title", true);
        title.addClass("eco-title");
        title.layout(l -> l.width(contentWidth - 20).height(10));
        root.addChild(title);

        RPCEmitter scrollRpc = scrollable
            ? root.addRPCEvent(RPCEventBuilder.simple(Integer.class, row -> {
                if (row != null) {
                    int maxScroll = Math.max(0, Math.ceilDiv(bus.activeSlotCount(), GRID_COLS) - BUS_GRID_ROWS);
                    scrollRow.set(Math.clamp(row, 0, maxScroll));
                }
            }))
            : null;

        Runnable[] applyClientUiRef = new Runnable[1];
        EcoPatternGrid.SmoothGrid smoothGrid;
        UIElement gridElement;
        if (scrollable) {
            smoothGrid = EcoPatternGrid.smoothGrid(
                clientSide,
                BUS_GRID_ROWS,
                scrollRow,
                dataIdx -> dataIdx < bus.activeSlotCount()
                    ? new EcoPatternGrid.SlotTarget(bus.patternInventory().toResourceHandler(), dataIdx)
                    : null,
                totalState::get,
                nextRow -> {
                    if (applyClientUiRef[0] != null) {
                        applyClientUiRef[0].run();
                    }
                    if (scrollRpc != null) {
                        scrollRpc.send(nextRow);
                    }
                }
            );
            gridElement = smoothGrid.root();
        } else {
            smoothGrid = null;
            gridElement = EcoPatternGrid.staticGrid(
                bus.patternInventory().toResourceHandler(),
                BUS_GRID_ROWS,
                null
            ).root();
        }

        applyClientUiRef[0] = () -> {
            if (smoothGrid != null) {
                smoothGrid.updateRangeAndLocks(totalState.get());
            }
        };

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
        root.addChild(gridElement);

        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        UIElement invRow = EcoLayout.row(playerInv)
            .layout(l -> l.width(contentWidth).height(76).marginTop(4));
        root.addChild(invRow);

        // Floating priority editor centered over the pattern bus panel + top-right docked priority button
        EcoPriorityWindow priorityWindow = EcoPriorityWindow.create(
            Component.translatable("gui.ae2.Priority"),
            (panelWidth - EcoPriorityWindow.WIDTH) / 2,
            36,
            bus::getPriority,
            bus::setPriority,
            bus::changePriority
        );
        Button priorityBtn = EcoSideBar.createTopRightPriorityButton(
            priorityState::get,
            () -> {
                if (priorityWindow.isOpen()) {
                    priorityWindow.close();
                } else {
                    priorityWindow.open();
                }
            }
        );
        root.addChild(priorityBtn);

        BindableValue<Integer> priorityBind = new BindableValue<>(bus.getPriority());
        priorityBind.setDisplay(false);
        priorityBind.bind(DataBindingBuilder.intValS2C(bus::getPriority).build());
        priorityBind.registerValueListener(v -> {
            if (v != null) {
                priorityState.set(v);
            }
        });
        root.addChild(priorityBind);

        // Left AE2 Pattern Provider-style toolbar: Open Guide (?) + Show in Pattern Access Terminal
        Button guideBtn = EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/crafting_system.md");
        Button terminalBtn = EcoSideBar.createIconButton(
            showInTerminalState.get() ? "eco-icon-pattern-access-show" : "eco-icon-pattern-access-hide"
        );
        RPCEmitter toggleTerminalRpc = root.addRPCEvent(RPCEventBuilder.simple(bus::togglePatternAccessTerminal));
        terminalBtn.setOnClick(e -> {
            if (e.button == 0) {
                toggleTerminalRpc.send();
            }
        });
        terminalBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            GuiText.PatternAccessTerminal.text().withStyle(ChatFormatting.WHITE),
            GuiText.PatternAccessTerminalHint.text().withStyle(ChatFormatting.GRAY)
        ));
        root.addChild(EcoSideBar.leftButtons(List.of(guideBtn, terminalBtn)));

        BindableValue<Boolean> terminalBind = new BindableValue<>(showInTerminalState.get());
        terminalBind.setDisplay(false);
        terminalBind.bind(DataBindingBuilder.boolS2C(() -> bus.getShowInAccessTerminal() == YesNo.YES).build());
        terminalBind.registerValueListener(v -> {
            if (v != null) {
                showInTerminalState.set(v);
                EcoLayout.toggleClass(
                    EcoSideBar.iconChild(terminalBtn),
                    v,
                    "eco-icon-pattern-access-show",
                    "eco-icon-pattern-access-hide"
                );
            }
        });
        root.addChild(terminalBind);

        root.addChild(priorityWindow.element());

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
            .layout(l -> l.width(SCROLL_CONTENT_WIDTH).height(10)
                .justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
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

        EcoPatternGrid.SmoothGrid smoothGrid = EcoPatternGrid.smoothGrid(
            clientSide,
            GRID_ROWS,
            scrollRow,
            dataIdx -> {
                List<SlotRef> list = resolvedSlots.get();
                if (dataIdx >= list.size()) {
                    return null;
                }
                SlotRef ref = list.get(dataIdx);
                return new EcoPatternGrid.SlotTarget(
                    ref.bus().patternInventory().toResourceHandler(),
                    ref.localSlot()
                );
            },
            filteredSlotCount::get,
            nextRow -> {
                if (applyClientUiRef[0] != null) {
                    applyClientUiRef[0].run();
                }
                scrollRpc.send(nextRow);
            }
        );

        resetClientScrollRef[0] = smoothGrid::resetScroll;
        applyClientUiRef[0] = () -> {
            countLabel.setText(Component.literal(filledCount.get() + " / " + totalSlotCount.get()));
            smoothGrid.updateRangeAndLocks(filteredSlotCount.get());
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

        root.addChild(smoothGrid.root());

        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        UIElement invRow = EcoLayout.row(playerInv)
            .layout(l -> l.width(SCROLL_CONTENT_WIDTH).height(76).marginTop(4));
        root.addChild(invRow);

        applyClientUiRef[0].run();
        return root;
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
