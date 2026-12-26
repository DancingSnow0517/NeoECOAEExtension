package cn.dancingsnow.neoecoae.ui.storage;

import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity.EnergySnapshot;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.content.storage.StorageStructures;
import cn.dancingsnow.neoecoae.ui.kit.EcoBuildPanel;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoPriorityWindow;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.SyncStrategy;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * 1:1 component-composed 253x231 Storage Controller dashboard styled exclusively via {@code eco.lss}.
 *
 * <p>Drive bays use standard LDLib2 {@link ItemResourceHandlerSlot}s backed by a paged {@link ResourceHandler}
 * over {@code host.mountedDrives()}; middle-clicking any installed matrix opens its per-cell priority window.
 * Byte/type/channel statistics are computed locally on the client, syncing only the 24-byte {@link EnergySnapshot}.
 */
public final class StorageHostPanel {
    public static final int PANEL_WIDTH = 253;
    public static final int PANEL_HEIGHT = 231;
    public static final int INNER_WIDTH = 242;
    public static final int DRIVE_COLS = 11;
    public static final int DRIVE_ROWS = 3;
    public static final int PAGE_SIZE = DRIVE_COLS * DRIVE_ROWS;
    public static final int BAR_INNER_WIDTH = 160;
    public static final int ENERGY_INNER_WIDTH = 74;
    public static final int VISIBLE_TYPE_CARDS = 3;

    private static final int COLOR_BODY_TEXT = 0xFF3F3D52;
    private static final int COLOR_TOTAL_PURPLE = 0xFF32204F;
    private static final int COLOR_USED_GREEN = 0xFF00AA00;
    private static final int COLOR_USED_YELLOW = 0xFFB8860B;
    private static final int COLOR_USED_ORANGE = 0xFFD96B00;
    private static final int COLOR_USED_RED = 0xFFCC2222;

    private record ChannelStats(
        Identifier channelId,
        long usedTypes,
        long totalTypes,
        long usedBytes,
        long totalBytes,
        boolean unbounded
    ) {
    }

    private record LocalStats(
        long totalUsedBytes,
        long totalMaxBytes,
        boolean unbounded,
        List<ChannelStats> channels
    ) {
        static final LocalStats EMPTY = new LocalStats(0L, 0L, false, List.of());
    }

    private StorageHostPanel() {
    }

    public static ModularUI create(EcoStorageSystemBlockEntity host, Player player) {
        return EcoModularUI.create(buildRoot(host, player), player);
    }

    static UIElement buildRoot(EcoStorageSystemBlockEntity host, Player player) {
        AtomicReference<EnergySnapshot> energyRef = new AtomicReference<>(host.snapshotEnergy());
        AtomicReference<LocalStats> statsRef = new AtomicReference<>(computeLocalStats(host));
        AtomicInteger drivePageOffset = new AtomicInteger(0);
        AtomicInteger typeScrollOffset = new AtomicInteger(0);
        AtomicReference<@Nullable BlockPos> selectedPriorityDrive = new AtomicReference<>(null);

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-storage-host-root")
            .layout(l -> l.width(PANEL_WIDTH).height(PANEL_HEIGHT));
        root.setOverflowVisible(true);

        RPCEmitter drivePageRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, next -> {
            if (next != null) {
                drivePageOffset.set(Math.max(0, next));
            }
        }));
        RPCEmitter selectCellPrioDriveRpc = root.addRPCEvent(RPCEventBuilder.simple(BlockPos.class, pos -> {
            if (pos == null || pos.equals(BlockPos.ZERO)) {
                selectedPriorityDrive.set(null);
            } else {
                selectedPriorityDrive.set(pos.immutable());
            }
        }));

        int tierLevel = host.tier().level();
        String tierDigitClass = tierLevel >= 9 ? "eco-host-tier-9" : (tierLevel >= 6 ? "eco-host-tier-6" : "eco-host-tier-4");
        String markerTopClass = tierLevel >= 9 ? "eco-host-marker-l9-top"
            : (tierLevel >= 6 ? "eco-host-marker-l6-top" : "eco-host-marker-l4-top");
        String markerBotClass = tierLevel >= 9 ? "eco-host-marker-l9-bot"
            : (tierLevel >= 6 ? "eco-host-marker-l6-bot" : "eco-host-marker-l4-bot");

        // ---------------------------------------------------------------------
        // 1. Header Row (y=5..22, 242 x 18): L4/L6/L9 + Storage Controller + angled tech divider
        // ---------------------------------------------------------------------
        UIElement tierL = new UIElement().addClass("eco-host-tier-l").layout(l -> l.width(13).height(18));
        UIElement tierDigit = new UIElement().addClass(tierDigitClass).layout(l -> l.width(13).height(18));
        UIElement tierBadge = EcoLayout.row(tierL, tierDigit)
            .layout(l -> l.width(28).height(18).marginLeft(2).gapColumn(2));

        TextElement titleLabel = new TextElement();
        titleLabel.setText(Component.translatable("gui.neoecoae.storage.host.title"));
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(4).width(140).height(10));
        titleLabel.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = domainTooltip(host, statsRef.get()));

        UIElement headerDivider = new UIElement()
            .addClass("eco-host-header-divider")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(8).width(204).height(10));
        headerDivider.setAllowHitTest(false);

        UIElement headerRight = new UIElement()
            .layout(l -> l.width(204).height(18).marginLeft(6))
            .addChildren(titleLabel, headerDivider);

        UIElement headerRow = EcoLayout.row(tierBadge, headerRight)
            .layout(l -> l.width(INNER_WIDTH).height(18));
        root.addChild(headerRow);

        // ---------------------------------------------------------------------
        // 2. Matrix Bay Row (y=28..85, 242 x 58): Host icon + 5 conduits (40x58) + framed 11x3 rack (202x58)
        // ---------------------------------------------------------------------
        UIElement markerTop = new UIElement()
            .addClass(markerTopClass)
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(13).height(8));
        markerTop.setAllowHitTest(false);

        UIElement markerBot = new UIElement()
            .addClass(markerBotClass)
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).bottom(1).width(13).height(8));
        markerBot.setAllowHitTest(false);

        ItemStack hostBlockStack = new ItemStack(host.getBlockState().getBlock());
        UIElement hostIconGlyph = new UIElement()
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(9).width(16).height(16));
        hostIconGlyph.getStyle().backgroundTexture(new ItemStackTexture(hostBlockStack));
        hostIconGlyph.setAllowHitTest(false);

        UIElement hostIconFrame = new UIElement()
            .addClass("eco-host-icon-bg")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(12).width(16).height(34))
            .addChildren(markerTop, markerBot, hostIconGlyph);
        hostIconFrame.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = HoverTooltips.create(
            hostBlockStack.getHoverName().copy().withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.storage.host.priority_line", host.getPriority())
                .withStyle(ChatFormatting.GRAY)
        ));

        UIElement hostConduitBox = new UIElement()
            .addClass("eco-host-conduits")
            .layout(l -> l.width(40).height(58))
            .addChild(hostIconFrame);

        // Floating priority windows (host + per-cell via middle-click)
        EcoPriorityWindow hostPriorityWindow = EcoPriorityWindow.create(
            Component.translatable("gui.ae2.Priority"),
            host::getPriority,
            host::setPriority,
            host::changePriority
        );

        EcoPriorityWindow cellPriorityWindow = EcoPriorityWindow.create(
            Component.translatable("gui.neoecoae.storage.cell.priority.title"),
            () -> {
                BlockPos target = selectedPriorityDrive.get();
                return target == null ? 0 : host.getCellPriorityOffset(target);
            },
            value -> {
                BlockPos target = selectedPriorityDrive.get();
                if (target != null) {
                    host.setCellPriorityOffset(target, value);
                }
            },
            delta -> {
                BlockPos target = selectedPriorityDrive.get();
                if (target != null) {
                    host.changeCellPriorityOffset(target, delta);
                }
            }
        );

        // 11x3 seamless vertical drive rack columns (column-major: top-to-bottom per column, left-to-right across
        // columns, matching the physical 3-high drive slices and mountedDrives() order as well as Shift-click fill)
        ResourceHandler<ItemResource> pagedDrives = new PagedDriveResourceHandler(host, drivePageOffset);
        UIElement driveWell = EcoLayout.row()
            .addClass("eco-host-drive-well")
            .layout(l -> l.width(198).height(54).gapColumn(2));

        List<UIElement> bayBackings = new ArrayList<>(PAGE_SIZE);
        List<ItemSlot> baySlots = new ArrayList<>(PAGE_SIZE);

        for (int col = 0; col < DRIVE_COLS; col++) {
            UIElement colEl = EcoLayout.column().layout(l -> l.width(16).height(52));
            for (int row = 0; row < DRIVE_ROWS; row++) {
                final int visibleIdx = col * DRIVE_ROWS + row;
                final int topMargin = row == 0 ? 0 : 2;
                UIElement bayBox = new UIElement()
                    .addClass("eco-host-drive-absent")
                    .layout(l -> l.width(16).height(16).marginTop(topMargin));

                ItemSlot slotWidget = new ItemSlot(new ItemResourceHandlerSlot(pagedDrives, visibleIdx));
                slotWidget.addClass("eco-host-drive-slot");
                slotWidget.layout(l -> l.width(16).height(16));

                // Intercept middle-click in bayBox's capture phase so UIEventDispatcher stops BEFORE
                // slotWidget's ItemSlot.onMouseDown bubble listener resets event.hasHandler = false;
                // this cleanly prevents vanilla AbstractContainerScreen from executing creative CLONE.
                bayBox.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                    if (e.isMiddleButton()) {
                        EcoDriveBlockEntity drive = driveAt(host, drivePageOffset.get(), visibleIdx);
                        if (drive != null && !drive.cellStack().isEmpty()
                            && drive.cellStack().getItem() instanceof IEcoStorageCellItem) {
                            BlockPos target = drive.getBlockPos().immutable();
                            selectedPriorityDrive.set(target);
                            selectCellPrioDriveRpc.send(target);
                            hostPriorityWindow.close();
                            cellPriorityWindow.open();
                            e.hasHandler = true;
                            e.stopImmediatePropagation();
                            return;
                        }
                    }
                    if (e.target == bayBox) {
                        e.hasHandler = false;
                    }
                }, true);

                // Bubble listener is prepended via LDLib2's addFirst() so it runs BEFORE ItemSlot.onHoverTooltips.
                // Stopping immediate propagation here prevents ItemSlot from overwriting our enhanced tooltip
                // while still reusing slotWidget.getFullTooltipTexts() for AE2's native colored bytes/types lines.
                slotWidget.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                    EcoDriveBlockEntity drive = driveAt(host, drivePageOffset.get(), visibleIdx);
                    if (drive == null) {
                        return;
                    }
                    ItemStack stack = slotWidget.getValue();
                    if (stack.isEmpty()) {
                        stack = drive.cellStack();
                    }
                    if (stack.isEmpty()) {
                        e.hoverTooltips = HoverTooltips.create(
                            Component.translatable("gui.neoecoae.storage.host.drive_empty").withStyle(ChatFormatting.WHITE),
                            Component.translatable("gui.neoecoae.storage.host.drive_empty_hint").withStyle(ChatFormatting.GRAY)
                        );
                        e.stopImmediatePropagation();
                        return;
                    }
                    int offset = drive.cellPriorityOffset();
                    int effPrio = EcoStorageSystemBlockEntity.effectiveMountPriority(host.getPriority(), offset);
                    List<Object> lines = new ArrayList<>();
                    for (Component line : slotWidget.getFullTooltipTexts()) {
                        if (line.getContents() instanceof TranslatableContents tc
                            && "tooltip.neoecoae.cell.priority".equals(tc.getKey())) {
                            continue;
                        }
                        lines.add(line);
                    }
                    lines.add(Component.translatable(
                        "gui.neoecoae.storage.host.cell_priority_tooltip",
                        EcoHostFormat.signedOffset(offset),
                        effPrio
                    ).withStyle(ChatFormatting.GRAY));
                    lines.add(Component.translatable("gui.neoecoae.storage.host.cell_middle_click_hint")
                        .withStyle(ChatFormatting.DARK_GRAY));
                    e.hoverTooltips = HoverTooltips.create(lines.toArray())
                        .append(stack.getTooltipImage().orElse(null))
                        .stack(stack);
                    e.stopImmediatePropagation();
                });

                bayBox.addChild(slotWidget);
                bayBackings.add(bayBox);
                baySlots.add(slotWidget);
                colEl.addChild(bayBox);
            }
            driveWell.addChild(colEl);
        }

        UIElement driveOuterFrame = EcoLayout.column(driveWell)
            .addClass("eco-input-group-frame")
            .layout(l -> l.width(202).height(58));

        UIElement matrixBayRow = EcoLayout.row(hostConduitBox, driveOuterFrame)
            .layout(l -> l.width(INNER_WIDTH).height(58).marginTop(5));
        root.addChild(matrixBayRow);

        // ---------------------------------------------------------------------
        // 3. Lower Two-Column Body (y=91..221, 242 x 131): 162 left + 3 gap + 76 right
        // ---------------------------------------------------------------------
        // ---- 3A. Left Column (x=7..168, 162 x 131) ----
        TextElement energyStoredLabel = new TextElement();
        energyStoredLabel.addClass("eco-label-xxs-adaptive");
        energyStoredLabel.layout(l -> l.height(9));

        TextElement energyDrainLabel = new TextElement();
        energyDrainLabel.addClass("eco-label-xxs-adaptive");
        energyDrainLabel.layout(l -> l.height(9));

        UIElement energyCaptionRow = EcoLayout.row(energyStoredLabel, energyDrainLabel)
            .layout(l -> l
                .width(162)
                .height(9)
                .alignItems(AlignItems.CENTER)
                .justifyContent(AlignContent.SPACE_BETWEEN));
        energyCaptionRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = energyTooltip(energyRef.get()));

        TextElement capacityBytesLabel = new TextElement();
        capacityBytesLabel.addClass("eco-label-sm-adaptive");
        capacityBytesLabel.layout(l -> l.height(9));

        TextElement capacityPctLabel = new TextElement();
        capacityPctLabel.addClass("eco-label-sm-adaptive");
        capacityPctLabel.layout(l -> l.height(9));

        UIElement capacityCaptionRow = EcoLayout.row(capacityBytesLabel, capacityPctLabel)
            .layout(l -> l
                .width(162)
                .height(9)
                .marginTop(2)
                .alignItems(AlignItems.CENTER)
                .justifyContent(AlignContent.SPACE_BETWEEN));
        capacityCaptionRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = capacityTooltip(statsRef.get()));

        UIElement capSegItem = new UIElement().addClass("eco-host-swatch-item").layout(l -> l.width(0).height(8));
        UIElement capSegFluid = new UIElement().addClass("eco-host-swatch-fluid").layout(l -> l.width(0).height(8));
        UIElement capSegOther = new UIElement().addClass("eco-host-swatch-fallback").layout(l -> l.width(0).height(8));
        UIElement capacityBar = EcoLayout.row(capSegItem, capSegFluid, capSegOther)
            .addClass("eco-host-bar-track")
            .layout(l -> l.width(162).height(10).marginTop(1));
        capacityBar.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = capacityTooltip(statsRef.get()));

        TextElement resourceCaption = new TextElement();
        resourceCaption.setText(Component.translatable("gui.neoecoae.storage.host.resource_distribution"));
        resourceCaption.addClass("eco-label-sm");
        resourceCaption.layout(l -> l.width(162).height(9).marginTop(2));
        resourceCaption.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = resourceTooltip(statsRef.get()));

        UIElement resSegItem = new UIElement().addClass("eco-host-swatch-item").layout(l -> l.width(0).height(8));
        UIElement resSegFluid = new UIElement().addClass("eco-host-swatch-fluid").layout(l -> l.width(0).height(8));
        UIElement resSegOther = new UIElement().addClass("eco-host-swatch-fallback").layout(l -> l.width(0).height(8));
        UIElement resourceBar = EcoLayout.row(resSegItem, resSegFluid, resSegOther)
            .addClass("eco-host-bar-track")
            .layout(l -> l.width(162).height(10).marginTop(1));
        resourceBar.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = resourceTooltip(statsRef.get()));

        UIElement playerInventory = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInventory.layout(l -> l.marginTop(2));

        UIElement leftCol = EcoLayout.column(
            energyCaptionRow,
            capacityCaptionRow,
            capacityBar,
            resourceCaption,
            resourceBar,
            playerInventory
        ).layout(l -> l.width(162).height(131).marginLeft(1));

        // ---- 3B. Right Column (x=172..247, 76 x 131) ----
        UIElement energyFill = new UIElement()
            .addClass("eco-host-energy-fill")
            .layout(l -> l.width(0).height(7));
        UIElement energyBar = EcoLayout.row(energyFill)
            .addClass("eco-host-energy-track")
            .layout(l -> l.width(76).height(9));
        energyBar.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = energyTooltip(energyRef.get()));

        // 3-slot channel well (70x89) + scrollbar track (6x89) with always-visible 6x15 slider thumb
        UIElement typeWell = EcoLayout.column()
            .addClass("eco-host-type-well")
            .layout(l -> l.width(70).height(89));
        List<TypeCardWidgets> typeCards = new ArrayList<>(VISIBLE_TYPE_CARDS);
        for (int i = 0; i < VISIBLE_TYPE_CARDS; i++) {
            final int cardIdx = i;
            TypeCardWidgets card = createTypeCard();
            card.root.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                List<ChannelStats> chs = statsRef.get().channels();
                int idx = typeScrollOffset.get() + cardIdx;
                if (idx >= 0 && idx < chs.size()) {
                    e.hoverTooltips = channelCardTooltip(chs.get(idx));
                }
            });
            typeCards.add(card);
            typeWell.addChild(card.root);
        }

        UIElement typeScrollThumb = new UIElement()
            .addClass("eco-scroll-thumb-idle")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(6).height(15));
        typeScrollThumb.setAllowHitTest(false);

        UIElement typeScrollTrack = new UIElement()
            .addClass("eco-host-type-scrollbar")
            .layout(l -> l.width(6).height(89))
            .addChild(typeScrollThumb);

        UIElement typePanelRow = EcoLayout.row(typeWell, typeScrollTrack)
            .layout(l -> l.width(76).height(89).marginTop(3));

        // Vertical conduits dropping from type well into infinite well & component slot (76x7)
        UIElement infiniteConduits = new UIElement()
            .addClass("eco-host-infinite-conduits")
            .layout(l -> l.width(76).height(7));
        infiniteConduits.setAllowHitTest(false);

        // Bottom-right Infinite Well (50x23) + 2px gap + Infinite Component Slot Frame (24x23) = 76x23
        UIElement infActiveBadge = new UIElement()
            .addClass("eco-host-infinity-active")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(22).top(6).width(24).height(10).display(TaffyDisplay.NONE));
        infActiveBadge.setAllowHitTest(false);

        UIElement infStatusWell = new UIElement()
            .addClass("eco-host-infinite-well")
            .layout(l -> l.width(50).height(23))
            .addChild(infActiveBadge);
        infStatusWell.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = domainTooltip(host, statsRef.get()));

        ItemSlot infiniteCompSlot = new ItemSlot(new ItemResourceHandlerSlot(host.infiniteComponentSlot(), 0));
        infiniteCompSlot.addClass("eco-host-infinite-slot");
        infiniteCompSlot.layout(l -> l.width(18).height(18));
        infiniteCompSlot.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
            if (infiniteCompSlot.getValue().isEmpty()) {
                e.hoverTooltips = HoverTooltips.create(
                    Component.translatable("gui.neoecoae.storage.host.infinite_slot_title").withStyle(ChatFormatting.WHITE),
                    Component.translatable("tooltip.neoecoae.infinite_component.components").withStyle(ChatFormatting.GRAY),
                    Component.translatable("tooltip.neoecoae.infinite_component.matrices").withStyle(ChatFormatting.GRAY)
                );
            }
        });

        UIElement infSlotFrame = EcoLayout.column(infiniteCompSlot)
            .addClass("eco-host-infinite-slot-frame")
            .layout(l -> l.width(24).height(23));

        UIElement infiniteRow = EcoLayout.row(infStatusWell, infSlotFrame)
            .layout(l -> l.width(76).height(23).gapColumn(2));

        UIElement rightCol = EcoLayout.column(energyBar, typePanelRow, infiniteConduits, infiniteRow)
            .layout(l -> l.width(76).height(131));

        UIElement lowerBody = EcoLayout.row(leftCol, rightCol)
            .layout(l -> l.width(INNER_WIDTH).height(131).marginTop(5).gapColumn(3).alignItems(AlignItems.FLEX_START));
        root.addChild(lowerBody);

        // ---------------------------------------------------------------------
        // 4. Floating Builder Window, Sidebars & Info Tab
        // ---------------------------------------------------------------------
        UIElement builderWindow = EcoBuildPanel.createFloatingWindow(
            Component.translatable("gui.neoecoae.builder.title"),
            player,
            host.getBlockPos(),
            host::frontFacing,
            List.of(new EcoBuildPanel.VariantOption(
                hostBlockStack.getHoverName(),
                () -> hostBlockStack.copy(),
                () -> StorageStructures.storageSystem(host.tier())
            )),
            () -> {
                if (host.getLevel() instanceof ServerLevel serverLevel) {
                    host.recheckStructure(serverLevel);
                }
            }
        );
        if (!host.isMultiblockFormed()) {
            builderWindow.layout(l -> l.display(TaffyDisplay.FLEX));
        }

        Button builderBtn = EcoSideBar.createIconButton("eco-icon-builder");
        builderBtn.setOnClick(e -> {
            hostPriorityWindow.close();
            cellPriorityWindow.close();
            builderWindow.layout(l -> l.display(TaffyDisplay.FLEX));
        });
        builderBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.builder.title").withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.storage.host.builder_hint").withStyle(ChatFormatting.GRAY)
        ));

        Button hostPriorityBtn = EcoSideBar.createIconButton("eco-icon-priority");
        hostPriorityBtn.setOnClick(e -> {
            builderWindow.layout(l -> l.display(TaffyDisplay.NONE));
            cellPriorityWindow.close();
            hostPriorityWindow.open();
        });
        hostPriorityBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.ae2.Priority").withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.storage.host.priority_line", host.getPriority())
                .withStyle(ChatFormatting.GRAY)
        ));

        root.addChild(EcoSideBar.leftButtons(List.of(
            EcoSideBar.createGuideButton(),
            builderBtn,
            hostPriorityBtn
        )));
        root.addChild(EcoSideBar.rightInfoTab(() -> domainTooltipLines(host, statsRef.get())));
        root.addChild(builderWindow);
        root.addChild(hostPriorityWindow.element());
        root.addChild(cellPriorityWindow.element());

        // ---------------------------------------------------------------------
        // 5. Client-Side Refresh + Minimal 24-byte Open-UI Energy Sync
        // ---------------------------------------------------------------------
        Runnable refreshTypeCards = () -> {
            List<ChannelStats> chs = statsRef.get().channels();
            int maxScroll = Math.max(0, chs.size() - VISIBLE_TYPE_CARDS);
            int start = Math.clamp(typeScrollOffset.get(), 0, maxScroll);
            typeScrollOffset.set(start);
            int thumbTop = maxScroll > 0 ? Math.round((89.0F - 15.0F) * start / maxScroll) : 0;
            typeScrollThumb.removeClass(maxScroll > 0 ? "eco-scroll-thumb-idle" : "eco-scroll-thumb-active");
            typeScrollThumb.addClass(maxScroll > 0 ? "eco-scroll-thumb-active" : "eco-scroll-thumb-idle");
            typeScrollThumb.layout(l -> l.top(thumbTop));
            for (int i = 0; i < VISIBLE_TYPE_CARDS; i++) {
                TypeCardWidgets card = typeCards.get(i);
                int idx = start + i;
                if (idx < chs.size()) {
                    applyTypeCard(card, chs.get(idx));
                } else {
                    card.root.layout(l -> l.display(TaffyDisplay.NONE));
                }
            }
        };

        typeWell.addEventListener(UIEvents.MOUSE_WHEEL, e -> {
            int maxScroll = Math.max(0, statsRef.get().channels().size() - VISIBLE_TYPE_CARDS);
            if (e.deltaY == 0 || maxScroll <= 0) {
                return;
            }
            int next = Math.clamp(typeScrollOffset.get() + (e.deltaY < 0 ? 1 : -1), 0, maxScroll);
            if (next != typeScrollOffset.get()) {
                typeScrollOffset.set(next);
                refreshTypeCards.run();
            }
            e.stopImmediatePropagation();
        });

        typeScrollTrack.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            int maxScroll = Math.max(0, statsRef.get().channels().size() - VISIBLE_TYPE_CARDS);
            if (e.button != 0 || maxScroll <= 0) {
                return;
            }
            double ratio = Math.clamp((e.y - typeScrollTrack.getPositionY()) / 89.0D, 0.0D, 1.0D);
            typeScrollOffset.set((int) Math.round(ratio * maxScroll));
            refreshTypeCards.run();
            e.stopImmediatePropagation();
        });

        Runnable refreshDashboard = () -> {
            boolean formed = host.isMultiblockFormed();
            List<EcoDriveBlockEntity> drives = host.mountedDrives();
            LocalStats stats = computeLocalStats(host, drives);
            statsRef.set(stats);
            EnergySnapshot energy = energyRef.get();

            int driveCount = drives.size();
            int totalPages = Math.max(1, (driveCount + PAGE_SIZE - 1) / PAGE_SIZE);
            int maxOffset = Math.max(0, (totalPages - 1) * PAGE_SIZE);
            int currentOffset = Math.clamp(drivePageOffset.get(), 0, maxOffset);
            if (currentOffset != drivePageOffset.get()) {
                drivePageOffset.set(currentOffset);
            }

            markerTop.layout(l -> l.display(formed ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            markerBot.layout(l -> l.display(formed ? TaffyDisplay.FLEX : TaffyDisplay.NONE));

            for (int i = 0; i < PAGE_SIZE; i++) {
                int driveIdx = currentOffset + i;
                boolean exists = formed && driveIdx < driveCount;
                UIElement backing = bayBackings.get(i);
                backing.removeClass(exists ? "eco-host-drive-absent" : "eco-host-drive-active");
                backing.addClass(exists ? "eco-host-drive-active" : "eco-host-drive-absent");
                baySlots.get(i).layout(l -> l.display(exists ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            }

            // Subsystem energy captions + ribbed energy scale
            long storedAe = Math.round(energy.storedEnergy());
            long maxAe = Math.round(energy.maxEnergy());
            long drainAe = Math.round(energy.idleDrain());
            energyStoredLabel.setText(Component.translatable(
                "gui.neoecoae.storage.host.energy_short",
                EcoHostFormat.compactAmount(storedAe),
                EcoHostFormat.compactAmount(maxAe)
            ));
            energyDrainLabel.setText(Component.translatable(
                "gui.neoecoae.storage.host.drain_short",
                EcoHostFormat.compactAmount(drainAe)
            ));
            int energyPx = maxAe > 0L
                ? Math.round(ENERGY_INNER_WIDTH * EcoHostFormat.usageRatio(storedAe, maxAe))
                : 0;
            energyFill.layout(l -> l.width(energyPx));

            // Capacity captions with green used / deep-purple total colors
            double usage = stats.unbounded()
                ? 1.0D
                : EcoHostFormat.usageRatio(stats.totalUsedBytes(), stats.totalMaxBytes());
            Component usedComp = Component.literal(EcoHostFormat.compactAmount(stats.totalUsedBytes()))
                .withColor(stats.unbounded() ? COLOR_TOTAL_PURPLE : gaugeColor((float) usage));
            Component totalComp = Component.literal(stats.unbounded() ? "∞" : EcoHostFormat.compactAmount(stats.totalMaxBytes()))
                .withColor(COLOR_TOTAL_PURPLE);
            capacityBytesLabel.setText(Component.translatable(
                "gui.neoecoae.storage.host.bytes_short",
                usedComp,
                totalComp
            ));
            capacityPctLabel.setText(Component.literal(stats.unbounded() ? "∞" : EcoHostFormat.percent(usage)));

            long itemBytes = 0L;
            long fluidBytes = 0L;
            long otherBytes = 0L;
            for (ChannelStats ch : stats.channels()) {
                if (StorageContent.CELL_TYPE_ITEM.getId().equals(ch.channelId())) {
                    itemBytes += ch.usedBytes();
                } else if (StorageContent.CELL_TYPE_FLUID.getId().equals(ch.channelId())) {
                    fluidBytes += ch.usedBytes();
                } else {
                    otherBytes += ch.usedBytes();
                }
            }
            int capWidth = Math.round(BAR_INNER_WIDTH * (float) usage);
            applyStackedSegments(capWidth, itemBytes, fluidBytes, otherBytes, capSegItem, capSegFluid, capSegOther);
            applyStackedSegments(BAR_INNER_WIDTH, itemBytes, fluidBytes, otherBytes, resSegItem, resSegFluid, resSegOther);

            infActiveBadge.layout(l -> l.display(stats.unbounded() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            refreshTypeCards.run();
        };

        driveWell.addEventListener(UIEvents.MOUSE_WHEEL, e -> {
            if (e.deltaY == 0) {
                return;
            }
            int driveCount = host.mountedDrives().size();
            int totalPages = Math.max(1, (driveCount + PAGE_SIZE - 1) / PAGE_SIZE);
            int maxOffset = Math.max(0, (totalPages - 1) * PAGE_SIZE);
            if (maxOffset <= 0) {
                return;
            }
            int step = e.deltaY < 0 ? PAGE_SIZE : -PAGE_SIZE;
            int next = Math.clamp(drivePageOffset.get() + step, 0, maxOffset);
            if (next != drivePageOffset.get()) {
                drivePageOffset.set(next);
                drivePageRpc.send(next);
                refreshDashboard.run();
            }
            e.stopImmediatePropagation();
        });

        BindableValue<EnergySnapshot> energySync = new BindableValue<>(energyRef.get());
        energySync.bind(DataBindingBuilder.create(host::snapshotEnergy, v -> {})
            .syncType(EnergySnapshot.class)
            .c2sStrategy(SyncStrategy.NONE)
            .build());
        energySync.registerValueListener(synced -> {
            if (synced != null) {
                energyRef.set(synced);
                refreshDashboard.run();
            }
        });
        energySync.setDisplay(false);
        root.addChild(energySync);

        if (player.level().isClientSide()) {
            root.addEventListener(UIEvents.TICK, e -> refreshDashboard.run());
        }

        refreshDashboard.run();
        return root;
    }

    private static LocalStats computeLocalStats(EcoStorageSystemBlockEntity host) {
        return computeLocalStats(host, host.mountedDrives());
    }

    private static LocalStats computeLocalStats(
        EcoStorageSystemBlockEntity host,
        List<EcoDriveBlockEntity> drives
    ) {
        if (!host.isMultiblockFormed() || drives.isEmpty()) {
            return LocalStats.EMPTY;
        }
        Map<Identifier, long[]> channelAcc = new LinkedHashMap<>();
        Map<Identifier, Boolean> channelInf = new LinkedHashMap<>();
        for (EcoCellType registered : NERegistries.ECO_CELL_TYPE) {
            Identifier id = NERegistries.ECO_CELL_TYPE.getKey(registered);
            if (id != null) {
                channelAcc.put(id, new long[4]);
                channelInf.put(id, false);
            }
        }

        long totalUsedBytes = 0L;
        long totalMaxBytes = 0L;
        boolean anyUnbounded = false;

        for (EcoDriveBlockEntity drive : drives) {
            EcoStorageCell cell = drive.mountedCell(host);
            if (cell == null) {
                continue;
            }
            long ub = Math.max(0L, cell.usedBytes());
            long tb = cell.isInfinite() ? Long.MAX_VALUE : Math.max(0L, cell.totalBytes());
            long ut = Math.max(0L, cell.usedTypes());
            long tt = cell.isInfinite() ? -1L : Math.max(0L, cell.totalTypes());

            totalUsedBytes = saturatingAdd(totalUsedBytes, ub);
            if (cell.isInfinite()) {
                anyUnbounded = true;
            } else {
                totalMaxBytes = saturatingAdd(totalMaxBytes, tb);
            }

            Identifier channelId = NERegistries.ECO_CELL_TYPE.getKey(cell.cellType());
            if (channelId != null) {
                long[] acc = channelAcc.computeIfAbsent(channelId, k -> new long[4]);
                acc[0] = saturatingAdd(acc[0], ut);
                if (tt >= 0L) {
                    acc[1] = saturatingAdd(acc[1], tt);
                }
                acc[2] = saturatingAdd(acc[2], ub);
                if (!cell.isInfinite()) {
                    acc[3] = saturatingAdd(acc[3], tb);
                } else {
                    channelInf.put(channelId, true);
                }
            }
        }

        List<ChannelStats> channels = new ArrayList<>(channelAcc.size());
        for (var entry : channelAcc.entrySet()) {
            long[] acc = entry.getValue();
            boolean inf = Boolean.TRUE.equals(channelInf.get(entry.getKey()));
            if (acc[0] > 0L || acc[1] > 0L || acc[2] > 0L || acc[3] > 0L || inf) {
                channels.add(new ChannelStats(entry.getKey(), acc[0], acc[1], acc[2], acc[3], inf));
            }
        }
        return new LocalStats(totalUsedBytes, totalMaxBytes, anyUnbounded, channels);
    }

    private static long saturatingAdd(long a, long b) {
        long r = a + b;
        return r < 0L ? Long.MAX_VALUE : r;
    }

    private static @Nullable EcoDriveBlockEntity driveAt(
        EcoStorageSystemBlockEntity host,
        int pageOffset,
        int visibleIndex
    ) {
        List<EcoDriveBlockEntity> drives = host.mountedDrives();
        int idx = pageOffset + visibleIndex;
        return idx >= 0 && idx < drives.size() ? drives.get(idx) : null;
    }

    private static int gaugeColor(float ratio) {
        if (ratio >= 0.9F) {
            return COLOR_USED_RED;
        }
        if (ratio >= 0.75F) {
            return COLOR_USED_ORANGE;
        }
        if (ratio >= 0.5F) {
            return COLOR_USED_YELLOW;
        }
        return COLOR_USED_GREEN;
    }

    private static MutableComponent coloredRatio(long used, long total, boolean unbounded) {
        float ratio = unbounded ? 0.0F : EcoHostFormat.usageRatio(used, total);
        MutableComponent out = Component.literal(EcoHostFormat.compactAmount(used))
            .withColor(unbounded ? COLOR_TOTAL_PURPLE : gaugeColor(ratio));
        out.append(Component.literal("/").withColor(COLOR_BODY_TEXT));
        out.append(Component.literal(unbounded ? "∞" : EcoHostFormat.compactAmount(total))
            .withColor(COLOR_TOTAL_PURPLE));
        return out;
    }

    private static void applyStackedSegments(
        int totalPixels,
        long itemBytes,
        long fluidBytes,
        long otherBytes,
        UIElement segItem,
        UIElement segFluid,
        UIElement segOther
    ) {
        long sum = itemBytes + fluidBytes + otherBytes;
        if (totalPixels <= 0 || sum <= 0L) {
            segItem.layout(l -> l.width(0));
            segFluid.layout(l -> l.width(0));
            segOther.layout(l -> l.width(0));
            return;
        }
        int itemPx = (int) Math.round((double) totalPixels * itemBytes / sum);
        int fluidPx = (int) Math.round((double) totalPixels * fluidBytes / sum);
        int otherPx = Math.max(0, totalPixels - itemPx - fluidPx);
        if (itemPx + fluidPx > totalPixels) {
            fluidPx = Math.max(0, totalPixels - itemPx);
            otherPx = 0;
        }
        int finalItem = itemPx;
        int finalFluid = fluidPx;
        int finalOther = otherPx;
        segItem.layout(l -> l.width(finalItem));
        segFluid.layout(l -> l.width(finalFluid));
        segOther.layout(l -> l.width(finalOther));
    }

    private record TypeCardWidgets(
        UIElement root,
        UIElement icon,
        TextElement name,
        TextElement typesText,
        TextElement bytesText,
        UIElement blueBar,
        UIElement pinkBar
    ) {
    }

    private static TypeCardWidgets createTypeCard() {
        UIElement icon = new UIElement()
            .addClass("eco-host-icon-item")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(2).width(6).height(6));
        icon.setAllowHitTest(false);

        TextElement name = new TextElement();
        name.addClass("eco-label-item-channel");
        name.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(10).top(2).width(44).height(7));

        TextElement typesText = new TextElement();
        typesText.addClass("eco-label-xxs");
        typesText.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(13).width(30).height(7));

        TextElement bytesText = new TextElement();
        bytesText.addClass("eco-label-xxs");
        bytesText.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(35).top(13).width(31).height(7));

        UIElement blueBar = new UIElement()
            .addClass("eco-host-type-bar-blue")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(21).width(0).height(4));
        blueBar.setAllowHitTest(false);

        UIElement pinkBar = new UIElement()
            .addClass("eco-host-type-bar-pink")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(36).top(21).width(0).height(4));
        pinkBar.setAllowHitTest(false);

        UIElement card = new UIElement()
            .addClass("eco-host-type-card")
            .layout(l -> l.width(68).height(29).display(TaffyDisplay.NONE))
            .addChildren(icon, name, typesText, bytesText, blueBar, pinkBar);
        return new TypeCardWidgets(card, icon, name, typesText, bytesText, blueBar, pinkBar);
    }

    private static void applyTypeCard(TypeCardWidgets card, ChannelStats ch) {
        card.root.layout(l -> l.display(TaffyDisplay.FLEX));
        boolean isFluid = StorageContent.CELL_TYPE_FLUID.getId().equals(ch.channelId());
        card.icon.removeClass(isFluid ? "eco-host-icon-item" : "eco-host-icon-fluid");
        card.icon.addClass(isFluid ? "eco-host-icon-fluid" : "eco-host-icon-item");
        card.name.removeClass(isFluid ? "eco-label-item-channel" : "eco-label-fluid-channel");
        card.name.addClass(isFluid ? "eco-label-fluid-channel" : "eco-label-item-channel");
        card.name.setText(channelDisplayName(ch.channelId()));

        card.typesText.setText(coloredRatio(ch.usedTypes(), ch.totalTypes(), ch.unbounded()));
        card.bytesText.setText(coloredRatio(ch.usedBytes(), ch.totalBytes(), ch.unbounded()));

        int bluePx = ch.unbounded() ? 29 : Math.round(29 * EcoHostFormat.usageRatio(ch.usedTypes(), ch.totalTypes()));
        int pinkPx = ch.unbounded() ? 29 : Math.round(29 * EcoHostFormat.usageRatio(ch.usedBytes(), ch.totalBytes()));
        card.blueBar.layout(l -> l.width(bluePx));
        card.pinkBar.layout(l -> l.width(pinkPx));
    }

    private static Component channelDisplayName(Identifier id) {
        EcoCellType type = NERegistries.ECO_CELL_TYPE.getValue(id);
        return type != null ? type.displayName() : Component.literal(id.getPath());
    }

    private static HoverTooltips energyTooltip(EnergySnapshot e) {
        return HoverTooltips.create(
            Component.translatable(
                "gui.neoecoae.storage.host.energy_tooltip",
                EcoHostFormat.fullNumber(Math.round(e.storedEnergy())),
                EcoHostFormat.fullNumber(Math.round(e.maxEnergy()))
            ).withStyle(ChatFormatting.WHITE),
            Component.translatable(
                "gui.neoecoae.storage.host.drain_tooltip",
                EcoHostFormat.fullNumber(Math.round(e.idleDrain()))
            ).withStyle(ChatFormatting.GRAY)
        );
    }

    private static HoverTooltips capacityTooltip(LocalStats s) {
        double ratio = s.unbounded() ? 1.0D : EcoHostFormat.usageRatio(s.totalUsedBytes(), s.totalMaxBytes());
        return HoverTooltips.create(
            Component.translatable(
                "gui.neoecoae.storage.host.bytes_tooltip",
                EcoHostFormat.fullNumber(s.totalUsedBytes()),
                s.unbounded() ? "∞" : EcoHostFormat.fullNumber(s.totalMaxBytes())
            ).withStyle(ChatFormatting.WHITE),
            Component.translatable(
                "gui.neoecoae.storage.host.usage_tooltip",
                s.unbounded() ? "∞" : EcoHostFormat.percent(ratio)
            ).withStyle(ChatFormatting.GRAY)
        );
    }

    private static HoverTooltips resourceTooltip(LocalStats s) {
        List<Object> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.neoecoae.storage.host.resource_distribution").withStyle(ChatFormatting.WHITE));
        long total = 0L;
        for (ChannelStats ch : s.channels()) {
            total += ch.usedBytes();
        }
        if (total > 0L) {
            for (ChannelStats ch : s.channels()) {
                if (ch.usedBytes() > 0L) {
                    double share = (double) ch.usedBytes() / (double) total;
                    lines.add(Component.translatable(
                        "gui.neoecoae.storage.host.resource_share",
                        channelDisplayName(ch.channelId()),
                        EcoHostFormat.fullNumber(ch.usedBytes()),
                        EcoHostFormat.percent(share)
                    ).withStyle(ChatFormatting.GRAY));
                }
            }
        }
        return HoverTooltips.create(lines.toArray());
    }

    private static HoverTooltips channelCardTooltip(ChannelStats ch) {
        return HoverTooltips.create(
            channelDisplayName(ch.channelId()).copy().withStyle(ChatFormatting.WHITE),
            Component.translatable(
                "gui.neoecoae.storage.host.cell_types",
                EcoHostFormat.compactAmount(ch.usedTypes()),
                ch.unbounded() ? "∞" : EcoHostFormat.compactAmount(ch.totalTypes())
            ).withStyle(ChatFormatting.GRAY),
            Component.translatable(
                "gui.neoecoae.storage.host.cell_bytes",
                EcoHostFormat.fullNumber(ch.usedBytes()),
                ch.unbounded() ? "∞" : EcoHostFormat.fullNumber(ch.totalBytes())
            ).withStyle(ChatFormatting.GRAY)
        );
    }

    private static HoverTooltips domainTooltip(EcoStorageSystemBlockEntity host, LocalStats s) {
        return HoverTooltips.create(domainTooltipLines(host, s).toArray());
    }

    private static List<Component> domainTooltipLines(EcoStorageSystemBlockEntity host, LocalStats s) {
        boolean formed = host.isMultiblockFormed();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(
            s.unbounded()
                ? "gui.neoecoae.storage.host.domain_infinite"
                : (formed ? "gui.neoecoae.storage.host.domain_normal" : "gui.neoecoae.storage.status_unformed")
        ).withStyle(ChatFormatting.WHITE));
        if (formed) {
            lines.add(Component.translatable(
                "gui.neoecoae.storage.status_formed",
                host.driveCount(),
                host.energyCellCount()
            ).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(
                "gui.neoecoae.storage.host.priority_line",
                host.getPriority()
            ).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(
                "gui.neoecoae.storage.host.mode_line",
                Component.translatable("gui.neoecoae.storage_interface.mode." + host.activeStorageMode().getSerializedName())
            ).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    /**
     * Paged 33-slot {@link ResourceHandler} exposing {@code host.mountedDrives()} directly to LDLib2's
     * standard {@link ItemResourceHandlerSlot}.
     */
    private static final class PagedDriveResourceHandler implements ResourceHandler<ItemResource> {
        private final EcoStorageSystemBlockEntity host;
        private final AtomicInteger pageOffset;

        private PagedDriveResourceHandler(EcoStorageSystemBlockEntity host, AtomicInteger pageOffset) {
            this.host = host;
            this.pageOffset = pageOffset;
        }

        private @Nullable EcoDriveBlockEntity drive(int index) {
            return driveAt(host, pageOffset.get(), index);
        }

        @Override
        public int size() {
            return PAGE_SIZE;
        }

        @Override
        public ItemResource getResource(int index) {
            EcoDriveBlockEntity d = drive(index);
            return d == null ? ItemResource.EMPTY : d.cellHandler().getResource(0);
        }

        @Override
        public long getAmountAsLong(int index) {
            EcoDriveBlockEntity d = drive(index);
            return d == null ? 0L : d.cellHandler().getAmountAsLong(0);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            EcoDriveBlockEntity d = drive(index);
            return d == null ? 0L : d.cellHandler().getCapacityAsLong(0, resource);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            EcoDriveBlockEntity d = drive(index);
            return d != null && d.cellHandler().isValid(0, resource);
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            EcoDriveBlockEntity d = drive(index);
            return d == null ? 0 : d.cellHandler().insert(0, resource, amount, transaction);
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            EcoDriveBlockEntity d = drive(index);
            return d == null ? 0 : d.cellHandler().extract(0, resource, amount, transaction);
        }
    }
}
