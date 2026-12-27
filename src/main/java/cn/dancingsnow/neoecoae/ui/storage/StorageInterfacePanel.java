package cn.dancingsnow.neoecoae.ui.storage;

import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.util.StorageFilterSlots;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/**
 * Component-composed LDLib2 panel for the ECO Storage Subsystem I/O Port ({@link EcoStorageInterfaceBlockEntity}).
 *
 * <p>Reads low-frequency {@code @DescSynced} configuration directly from the BE and binds high-frequency
 * {@code transferredLastTick} telemetry exclusively while the screen is open. Zero inline visual styling.
 */
public final class StorageInterfacePanel {
    private static final int CONTENT_WIDTH = 162;
    private static final int MODE_CARD_WIDTH = 64;
    private static final int MODE_INNER_WIDTH = 58;
    private static final int STATUS_CARD_WIDTH = 94;
    private static final int STATUS_INNER_WIDTH = 86;
    private static final int TOP_CARD_HEIGHT = 34;

    private final EcoStorageInterfaceBlockEntity host;
    private long syncedTransferred;

    private StorageInterfacePanel(EcoStorageInterfaceBlockEntity host) {
        this.host = host;
        this.syncedTransferred = host.transferredLastTick();
    }

    public static ModularUI create(EcoStorageInterfaceBlockEntity host, Player player) {
        return EcoModularUI.create(new StorageInterfacePanel(host).buildRoot(player), player);
    }

    private UIElement buildRoot(Player player) {
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.gapAll(3));
        root.setOverflowVisible(true);

        // RPCs for low-frequency user mutations (server validates reach & ownership)
        RPCEmitter setModeRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, ordinal -> {
            if (ordinal != null && canEdit(player) && ordinal >= 0 && ordinal < EcoStorageMode.values().length) {
                host.setStorageMode(EcoStorageMode.values()[ordinal]);
            }
        }));
        RPCEmitter toggleIgnoreCreativeRpc = root.addRPCEvent(RPCEventBuilder.simple(() -> {
            if (canEdit(player)) {
                host.toggleIgnoreCreativeInput();
            }
        }));
        RPCEmitter toggleExcludeBusRpc = root.addRPCEvent(RPCEventBuilder.simple(() -> {
            if (canEdit(player)) {
                host.toggleExcludeStorageBuses();
            }
        }));

        // 1. Title (162x9)
        TextElement title = new TextElement();
        title.setText("gui.neoecoae.storage_interface.title", true);
        title.addClass("eco-title");
        title.layout(l -> l.width(CONTENT_WIDTH).height(9));
        root.addChild(title);

        // 2. Top row: Mode Card (64x34) + Status Card (94x34), gap 4 -> 162px exact
        TextElement modeCaption = new TextElement();
        modeCaption.addClass("eco-label-sm");
        modeCaption.layout(l -> l.width(MODE_INNER_WIDTH).height(9));

        Map<EcoStorageMode, Button> modeButtons = new EnumMap<>(EcoStorageMode.class);
        UIElement modeButtonRow = EcoLayout.row().layout(l -> l.width(MODE_INNER_WIDTH).height(18).gapColumn(5));
        for (EcoStorageMode mode : EcoStorageMode.values()) {
            Button btn = new Button().noText();
            btn.addClass(modeClass(mode, host.storageMode() == mode));
            btn.layout(l -> l.width(16).height(18).paddingAll(0));
            btn.setOnClick(e -> {
                if (e.button == 0) {
                    setModeRpc.send(mode.ordinal());
                }
            });
            btn.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = HoverTooltips.create(
                Component.translatable(modeLangKey(mode)).withStyle(ChatFormatting.WHITE)
            ));
            modeButtons.put(mode, btn);
            modeButtonRow.addChild(btn);
        }

        UIElement modeCard = EcoLayout.column(modeCaption, modeButtonRow)
            .addClass("eco-storage-mode-card")
            .layout(l -> l.width(MODE_CARD_WIDTH).height(TOP_CARD_HEIGHT).gapAll(2));

        TextElement structureStatus = new TextElement();
        structureStatus.addClass("eco-label-xxs");
        structureStatus.layout(l -> l.width(STATUS_INNER_WIDTH).height(7));
        structureStatus.setOverflowVisible(false);

        TextElement networkStatus = new TextElement();
        networkStatus.addClass("eco-label-xxs");
        networkStatus.layout(l -> l.width(STATUS_INNER_WIDTH).height(7));
        networkStatus.setOverflowVisible(false);

        TextElement transferStatus = new TextElement();
        transferStatus.addClass("eco-label-xxs");
        transferStatus.layout(l -> l.width(STATUS_INNER_WIDTH).height(7));
        transferStatus.setOverflowVisible(false);
        transferStatus.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = HoverTooltips.create(
            Component.translatable(
                "gui.neoecoae.storage_interface.transfer",
                formatExpanded(syncedTransferred)
            ).withStyle(ChatFormatting.WHITE)
        ));

        UIElement statusCard = EcoLayout.column(structureStatus, networkStatus, transferStatus)
            .addClass("eco-storage-status-box")
            .layout(l -> l.width(STATUS_CARD_WIDTH).height(TOP_CARD_HEIGHT).gapAll(1));

        UIElement topRow = EcoLayout.row(modeCard, statusCard)
            .layout(l -> l.width(CONTENT_WIDTH).height(TOP_CARD_HEIGHT).gapColumn(4));
        root.addChild(topRow);

        // 3. Resource Filters (caption + 9x3 reusable EcoFilterSlot grid)
        TextElement filterCaption = new TextElement();
        filterCaption.setText("gui.neoecoae.storage_interface.filter.title", true);
        filterCaption.addClass("eco-label-sm");
        filterCaption.layout(l -> l.width(CONTENT_WIDTH).height(9));

        List<EcoFilterSlot> filterSlots = new ArrayList<>(StorageFilterSlots.SLOTS);
        UIElement filterGrid = EcoLayout.column()
            .addClass("panel_border")
            .layout(l -> l.width(CONTENT_WIDTH).height(54));
        for (int row = 0; row < 3; row++) {
            UIElement rowEl = EcoLayout.row().layout(l -> l.width(CONTENT_WIDTH).height(18));
            for (int col = 0; col < 9; col++) {
                int index = row * 9 + col;
                EcoFilterSlot slot = EcoFilterSlot.anyKey(
                    player,
                    () -> host.filters().get(index),
                    key -> host.setFilterSlot(index, key),
                    () -> canEdit(player)
                );
                filterSlots.add(slot);
                rowEl.addChild(slot.element());
            }
            filterGrid.addChild(rowEl);
        }

        UIElement filterSection = EcoLayout.column(filterCaption, filterGrid)
            .layout(l -> l.width(CONTENT_WIDTH).gapAll(1));
        root.addChild(filterSection);

        // 4. Player Inventory with standard container.inventory header (162px)
        UIElement invTitle = new TextElement()
            .setText("container.inventory", true)
            .addClass("eco-title")
            .layout(l -> l.marginLeft(1).height(10));
        var playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        root.addChild(EcoLayout.column(invTitle, playerInv).layout(l -> l.gapAll(2)));

        // 5. Left AE2 Toolbar (Open Guide + Ignore Creative Input + Exclude Storage Buses)
        Button ignoreCreativeBtn = EcoSideBar.createIconButton(
            host.isIgnoringCreativeInput() ? "eco-icon-ignore-creative-on" : "eco-icon-ignore-creative-off"
        );
        ignoreCreativeBtn.setOnClick(e -> {
            if (e.button == 0) {
                toggleIgnoreCreativeRpc.send();
            }
        });
        ignoreCreativeBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
            boolean on = host.isIgnoringCreativeInput();
            e.hoverTooltips = HoverTooltips.create(
                Component.translatable(on
                    ? "gui.neoecoae.storage_interface.ignore_creative.on"
                    : "gui.neoecoae.storage_interface.ignore_creative.off").withStyle(ChatFormatting.WHITE),
                Component.translatable("gui.neoecoae.storage_interface.ignore_creative.description")
                    .withStyle(ChatFormatting.GRAY)
            );
        });

        Button excludeBusBtn = EcoSideBar.createIconButton(
            host.isExcludingStorageBuses() ? "eco-icon-exclude-bus-on" : "eco-icon-exclude-bus-off"
        );
        excludeBusBtn.setOnClick(e -> {
            if (e.button == 0) {
                toggleExcludeBusRpc.send();
            }
        });
        excludeBusBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
            boolean on = host.isExcludingStorageBuses();
            e.hoverTooltips = HoverTooltips.create(
                Component.translatable(on
                    ? "gui.neoecoae.storage_interface.exclude_storage_bus.on"
                    : "gui.neoecoae.storage_interface.exclude_storage_bus.off").withStyle(ChatFormatting.WHITE),
                Component.translatable("gui.neoecoae.storage_interface.exclude_storage_bus.description")
                    .withStyle(ChatFormatting.GRAY)
            );
        });

        root.addChild(EcoSideBar.leftButtons(List.of(
            EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/storage_system.md"),
            ignoreCreativeBtn,
            excludeBusBtn
        )));

        // Refresh UI visuals from low-frequency @DescSynced BE state + open-UI transfer telemetry
        Runnable refresh = () -> {
            EcoStorageMode activeMode = host.storageMode();
            modeCaption.setText(Component.translatable(modeLangKey(activeMode)));
            for (Map.Entry<EcoStorageMode, Button> entry : modeButtons.entrySet()) {
                EcoStorageMode m = entry.getKey();
                Button b = entry.getValue();
                boolean selected = m == activeMode;
                b.removeClass(modeClass(m, !selected));
                b.addClass(modeClass(m, selected));
            }

            boolean infiniteReady = host.isInfiniteTransferAvailable();
            structureStatus.setText(
                Component.translatable("gui.neoecoae.storage_interface.structure")
                    .append(": ")
                    .append(Component.translatable(infiniteReady
                        ? "gui.neoecoae.storage_interface.infinite_ready"
                        : "gui.neoecoae.storage_interface.infinite_unavailable"))
            );

            boolean online = host.isTargetOnline();
            networkStatus.setText(
                Component.translatable("gui.neoecoae.storage_interface.network")
                    .append(": ")
                    .append(Component.translatable(online
                        ? "gui.neoecoae.storage_interface.connected"
                        : "gui.neoecoae.storage_interface.disconnected")
                        .withStyle(online ? ChatFormatting.DARK_GREEN : ChatFormatting.DARK_RED))
            );

            transferStatus.setText(Component.translatable(
                "gui.neoecoae.storage_interface.transfer",
                formatCompact(syncedTransferred)
            ));

            UIElement creativeIcon = EcoSideBar.iconChild(ignoreCreativeBtn);
            boolean ignoreCreative = host.isIgnoringCreativeInput();
            creativeIcon.removeClass(ignoreCreative ? "eco-icon-ignore-creative-off" : "eco-icon-ignore-creative-on");
            creativeIcon.addClass(ignoreCreative ? "eco-icon-ignore-creative-on" : "eco-icon-ignore-creative-off");

            UIElement busIcon = EcoSideBar.iconChild(excludeBusBtn);
            boolean excludeBus = host.isExcludingStorageBuses();
            busIcon.removeClass(excludeBus ? "eco-icon-exclude-bus-off" : "eco-icon-exclude-bus-on");
            busIcon.addClass(excludeBus ? "eco-icon-exclude-bus-on" : "eco-icon-exclude-bus-off");

            for (EcoFilterSlot slot : filterSlots) {
                slot.refresh();
            }
        };
        refresh.run();

        // Sync high-frequency transfer rate ONLY while this UI is open
        BindableValue<Long> transferSync = new BindableValue<>(syncedTransferred);
        transferSync.bind(DataBindingBuilder.longValS2C(host::transferredLastTick).build());
        transferSync.registerValueListener(v -> {
            if (v != null) {
                syncedTransferred = v;
                refresh.run();
            }
        });
        transferSync.setDisplay(false);
        root.addChild(transferSync);

        if (player.level().isClientSide()) {
            root.addEventListener(UIEvents.TICK, e -> refresh.run());
        }

        return root;
    }

    private boolean canEdit(Player player) {
        return !host.isRemoved()
            && host.getLevel() != null
            && !host.getLevel().isClientSide()
            && player.level() == host.getLevel()
            && player.blockPosition().distSqr(host.getBlockPos()) <= 64.0D;
    }

    private static String modeLangKey(EcoStorageMode mode) {
        return "gui.neoecoae.storage_interface.mode." + mode.getSerializedName();
    }

    private static String modeClass(EcoStorageMode mode, boolean selected) {
        return "eco-mode-" + mode.getSerializedName() + (selected ? "-selected" : "-idle");
    }

    private static String formatCompact(long amount) {
        if (amount < 1_000L) {
            return Long.toString(amount);
        }
        if (amount < 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fK", amount / 1_000.0D);
        }
        if (amount < 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", amount / 1_000_000.0D);
        }
        return String.format(Locale.ROOT, "%.1fG", amount / 1_000_000_000.0D);
    }

    private static String formatExpanded(long amount) {
        return NumberFormat.getIntegerInstance(Locale.ROOT).format(amount);
    }
}
