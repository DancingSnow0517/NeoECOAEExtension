package cn.dancingsnow.neoecoae.ui.storage;

import appeng.api.stacks.AEKey;
import appeng.core.localization.Tooltips;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.storage.PrimaryEcoCellType;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity.HostSnapshot;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity.InfiniteChannelStats;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.content.storage.StorageStructures;
import cn.dancingsnow.neoecoae.item.storage.EcoInfiniteKeyCellItem;
import cn.dancingsnow.neoecoae.ui.kit.EcoBuildPanel;
import cn.dancingsnow.neoecoae.ui.kit.EcoCardGrid;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoPriorityWindow;
import cn.dancingsnow.neoecoae.ui.kit.EcoProgressBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTextures;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Segment;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.slot.LocalSlot;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.SyncStrategy;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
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

    private static final int COLOR_SLASH_GRAY = 0xFF9096A8;
    private static final int COLOR_TOTAL_PURPLE = 0xFF32204F;
    private static final int COLOR_UNKNOWN_CHANNEL = 0xFF8C92A4;
    private static final Identifier UNKNOWN_DISTRIBUTION_ID = NeoECOAE.id("__unknown_distribution");
    private static final Map<Identifier, IGuiTexture> ICON_TEXTURE_CACHE = new ConcurrentHashMap<>();

    private record BarSegment(Identifier channelId, UIElement element) {
    }

    private record DistributionEntry(Identifier bucketId, ExactAmount usedBytes) {
    }

    private record ChannelStats(
        Identifier channelId,
        EcoCellType.CardStyle cardStyle,
        long usedTypes,
        long totalTypes,
        ExactAmount usedBytes,
        long totalBytes,
        boolean unboundedBytes,
        boolean unboundedTypes,
        int infiniteSuppliedCount,
        List<StorageInfiniteResourcesWindow.ResourceEntry> singularityEntries,
        List<AEKey> infiniteKeys
    ) {
        boolean isSingularityCard() {
            return cardStyle == EcoCellType.CardStyle.SINGULARITY;
        }

        boolean isInfiniteResourcesCard() {
            return cardStyle == EcoCellType.CardStyle.INFINITE_RESOURCES;
        }
    }

    private record LocalStats(
        ExactAmount totalUsedBytes,
        long totalMaxBytes,
        boolean unbounded,
        boolean infiniteDomainActive,
        List<ChannelStats> channels
    ) {
        static final LocalStats EMPTY = new LocalStats(ExactAmount.ZERO, 0L, false, false, List.of());
    }

    private StorageHostPanel() {
    }

    public static ModularUI create(EcoStorageSystemBlockEntity host, Player player) {
        return EcoModularUI.create(buildRoot(host, player), player);
    }

    static UIElement buildRoot(EcoStorageSystemBlockEntity host, Player player) {
        HostSnapshot initialSnapshot = host.snapshotHost();
        AtomicReference<HostSnapshot> snapshotRef = new AtomicReference<>(initialSnapshot);
        AtomicReference<LocalStats> statsRef = new AtomicReference<>(computeLocalStats(host, host.mountedDrives(), initialSnapshot));
        AtomicInteger drivePageOffset = new AtomicInteger(0);
        AtomicReference<@Nullable BlockPos> selectedPriorityDrive = new AtomicReference<>(null);
        AtomicReference<@Nullable Identifier> openOverviewChannel = new AtomicReference<>(null);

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
        String tierDigitClass = tierLevel >= 3 ? "eco-host-tier-9" : (tierLevel >= 2 ? "eco-host-tier-6" : "eco-host-tier-4");
        String markerTopClass = tierLevel >= 3 ? "eco-host-marker-l9-top"
            : (tierLevel >= 2 ? "eco-host-marker-l6-top" : "eco-host-marker-l4-top");
        String markerBotClass = tierLevel >= 3 ? "eco-host-marker-l9-bot"
            : (tierLevel >= 2 ? "eco-host-marker-l6-bot" : "eco-host-marker-l4-bot");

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

        StorageInfiniteResourcesWindow infiniteResourcesWindow = StorageInfiniteResourcesWindow.create();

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
                            infiniteResourcesWindow.close();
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
                    if (drive.isInfiniteMember()) {
                        lines.add(Component.translatable("gui.neoecoae.storage.host.infinite_member_hint")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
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
        energyCaptionRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = energyTooltip(snapshotRef.get()));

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
                .marginTop(1)
                .alignItems(AlignItems.CENTER)
                .justifyContent(AlignContent.SPACE_BETWEEN));
        capacityCaptionRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = capacityTooltip(statsRef.get()));

        UIElement infiniteBarLeftFill = new UIElement()
            .addClass("eco-host-infinite-bar-fill")
            .layout(l -> l.flexGrow(1).height(8));
        infiniteBarLeftFill.setAllowHitTest(false);
        UIElement infiniteBarSymbol = new UIElement()
            .addClass("eco-host-infinite-bar-symbol")
            .layout(l -> l.width(16).height(8));
        infiniteBarSymbol.setAllowHitTest(false);
        UIElement infiniteBarRightFill = new UIElement()
            .addClass("eco-host-infinite-bar-fill")
            .layout(l -> l.flexGrow(1).height(8));
        infiniteBarRightFill.setAllowHitTest(false);
        UIElement infiniteCapacityOverlay = EcoLayout.row(infiniteBarLeftFill, infiniteBarSymbol, infiniteBarRightFill)
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(1)
                .top(1)
                .width(BAR_INNER_WIDTH)
                .height(8)
                .display(TaffyDisplay.NONE));
        infiniteCapacityOverlay.setAllowHitTest(false);

        UIElement capacityBar = EcoLayout.row(infiniteCapacityOverlay)
            .addClass("eco-host-bar-track")
            .layout(l -> l.width(162).height(10).marginTop(1));
        capacityBar.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = capacityTooltip(statsRef.get()));

        TextElement resourceCaption = new TextElement();
        resourceCaption.setText(Component.translatable("gui.neoecoae.storage.host.resource_distribution"));
        resourceCaption.addClass("eco-label-sm");
        resourceCaption.layout(l -> l.width(162).height(9).marginTop(2));
        resourceCaption.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = resourceTooltip(statsRef.get()));

        UIElement resourceBar = EcoLayout.row()
            .addClass("eco-host-bar-track")
            .layout(l -> l.width(162).height(10).marginTop(1));
        resourceBar.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = resourceTooltip(statsRef.get()));

        // Dynamically populate one multiply-tinted bar segment per registered PrimaryEcoCellType
        // plus one trailing grey "Unknown" segment for any unmapped AEKeyType.
        List<BarSegment> capSegments = new ArrayList<>();
        List<BarSegment> resSegments = new ArrayList<>();
        for (EcoCellType cellType : NERegistries.ECO_CELL_TYPE) {
            if (!(cellType instanceof PrimaryEcoCellType)) {
                continue;
            }
            Identifier channelId = NERegistries.ECO_CELL_TYPE.getKey(cellType);
            if (channelId == null) {
                continue;
            }
            int accent = cellType.accentColor();
            UIElement capSeg = createBarSegment(
                accent,
                () -> capacitySegmentTooltip(statsRef.get(), channelId, accent)
            );
            UIElement resSeg = createBarSegment(
                accent,
                () -> resourceSegmentTooltip(statsRef.get(), channelId, accent)
            );
            capSegments.add(new BarSegment(channelId, capSeg));
            resSegments.add(new BarSegment(channelId, resSeg));
            capacityBar.addChild(capSeg);
            resourceBar.addChild(resSeg);
        }
        UIElement unknownCapSeg = createBarSegment(
            COLOR_UNKNOWN_CHANNEL,
            () -> capacitySegmentTooltip(statsRef.get(), UNKNOWN_DISTRIBUTION_ID, COLOR_UNKNOWN_CHANNEL)
        );
        UIElement unknownResSeg = createBarSegment(
            COLOR_UNKNOWN_CHANNEL,
            () -> resourceSegmentTooltip(statsRef.get(), UNKNOWN_DISTRIBUTION_ID, COLOR_UNKNOWN_CHANNEL)
        );
        capSegments.add(new BarSegment(UNKNOWN_DISTRIBUTION_ID, unknownCapSeg));
        resSegments.add(new BarSegment(UNKNOWN_DISTRIBUTION_ID, unknownResSeg));
        capacityBar.addChild(unknownCapSeg);
        resourceBar.addChild(unknownResSeg);

        var playerInventory = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInventory.hotbar.layout(l -> l.marginTop(4));
        playerInventory.layout(l -> l.marginTop(3));

        UIElement leftCol = EcoLayout.column(
            energyCaptionRow,
            capacityCaptionRow,
            capacityBar,
            resourceCaption,
            resourceBar,
            playerInventory
        ).layout(l -> l.width(162).height(132).marginLeft(1));

        // ---- 3B. Right Column (x=172..247, 76 x 131) ----
        UIElement energyFill = new UIElement()
            .addClass("eco-host-energy-fill")
            .layout(l -> l.width(0).height(7));
        UIElement energyBar = EcoLayout.row(energyFill)
            .addClass("eco-host-energy-track")
            .layout(l -> l.width(76).height(9));
        energyBar.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = energyTooltip(snapshotRef.get()));

        // 3-slot channel list (70x89 framed well + 6x89 scrollbar = 76x89) powered by EcoCardGrid
        // for frame-rate-independent pixel-smooth scrolling without flicker.
        UIElement[] builderWindowRef = new UIElement[1];
        EcoCardGrid.StyleConfig channelGridStyle = new EcoCardGrid.StyleConfig(
            0,
            0,
            6,
            6,
            6,
            0,
            "eco-host-type-well",
            "eco-card-grid-viewport",
            "eco-host-type-scrollbar",
            "eco-scroll-thumb-active",
            "eco-scroll-thumb-idle"
        );
        EcoCardGrid<ChannelStats, TypeCardWidgets> typeCardGrid = EcoCardGrid.create(
            1,
            VISIBLE_TYPE_CARDS,
            68,
            29,
            () -> {
                TypeCardWidgets card = createTypeCard();
                card.root.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                    ChannelStats ch = card.boundEntry.get();
                    if (ch != null) {
                        e.hoverTooltips = channelCardTooltip(ch);
                    }
                });
                // Capture-phase click opens the full overview window even when clicking directly on a mini ItemSlot.
                card.root.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                    if (e.button != 0) {
                        return;
                    }
                    ChannelStats ch = card.boundEntry.get();
                    if (ch == null) {
                        return;
                    }
                    if (ch.isInfiniteResourcesCard() && !ch.infiniteKeys().isEmpty()) {
                        if (builderWindowRef[0] != null) {
                            builderWindowRef[0].layout(l -> l.display(TaffyDisplay.NONE));
                        }
                        hostPriorityWindow.close();
                        cellPriorityWindow.close();
                        openOverviewChannel.set(ch.channelId());
                        infiniteResourcesWindow.updateKeys(
                            channelDisplayName(ch.channelId()),
                            ch.infiniteKeys()
                        );
                        infiniteResourcesWindow.open();
                        e.hasHandler = true;
                        e.stopImmediatePropagation();
                    } else if (ch.isSingularityCard() && !ch.singularityEntries().isEmpty()) {
                        if (builderWindowRef[0] != null) {
                            builderWindowRef[0].layout(l -> l.display(TaffyDisplay.NONE));
                        }
                        hostPriorityWindow.close();
                        cellPriorityWindow.close();
                        openOverviewChannel.set(ch.channelId());
                        infiniteResourcesWindow.updateSingularityEntries(
                            channelDisplayName(ch.channelId()),
                            ch.singularityEntries()
                        );
                        infiniteResourcesWindow.open();
                        e.hasHandler = true;
                        e.stopImmediatePropagation();
                    }
                }, true);
                return card;
            },
            card -> card.root,
            (card, ch) -> {
                card.boundEntry.set(ch);
                if (ch != null) {
                    applyTypeCard(card, ch);
                } else {
                    card.root.layout(l -> l.display(TaffyDisplay.NONE));
                }
            },
            channelGridStyle
        );

        UIElement typePanelRow = typeCardGrid.root();
        typePanelRow.layout(l -> l.marginTop(3));

        // Vertical conduits dropping from type well into infinite well & component slot (76x7)
        UIElement infiniteConduits = new UIElement()
            .addClass("eco-host-infinite-conduits")
            .layout(l -> l.width(76).height(7));
        infiniteConduits.setAllowHitTest(false);

        // Bottom-right Infinite Well (50x23) + 2px gap + Infinite Component Slot Frame (24x23) = 76x23
        UIElement infActiveAnim = new UIElement()
            .addClass("eco-host-infinite-anim-active")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(5).top(5).width(12).height(12).display(TaffyDisplay.NONE));
        infActiveAnim.setAllowHitTest(false);

        UIElement infActiveBadge = new UIElement()
            .addClass("eco-host-infinity-active")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(22).top(6).width(24).height(10).display(TaffyDisplay.NONE));
        infActiveBadge.setAllowHitTest(false);

        UIElement infStatusWell = new UIElement()
            .addClass("eco-host-infinite-well")
            .layout(l -> l.width(50).height(23))
            .addChildren(infActiveAnim, infActiveBadge);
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
        builderWindowRef[0] = builderWindow;
        if (!host.isMultiblockFormed()) {
            builderWindow.layout(l -> l.display(TaffyDisplay.FLEX));
        }

        Button builderBtn = EcoSideBar.createIconButton("eco-icon-builder");
        builderBtn.setOnClick(e -> {
            hostPriorityWindow.close();
            cellPriorityWindow.close();
            infiniteResourcesWindow.close();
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
            infiniteResourcesWindow.close();
            hostPriorityWindow.open();
        });
        hostPriorityBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.ae2.Priority").withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.storage.host.priority_line", host.getPriority())
                .withStyle(ChatFormatting.GRAY)
        ));

        root.addChild(EcoSideBar.leftButtons(List.of(
            EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/storage_system.md"),
            builderBtn,
            hostPriorityBtn
        )));
        root.addChild(EcoSideBar.rightInfoTab(() -> domainTooltipLines(host, statsRef.get())));
        root.addChild(builderWindow);
        root.addChild(hostPriorityWindow.element());
        root.addChild(cellPriorityWindow.element());
        root.addChild(infiniteResourcesWindow.element());

        // ---------------------------------------------------------------------
        // 5. Client-Side Refresh + Minimal 24-byte Open-UI Energy Sync
        // ---------------------------------------------------------------------
        Runnable refreshTypeCards = () -> typeCardGrid.setItems(statsRef.get().channels());

        Runnable refreshDashboard = () -> {
            boolean formed = host.isMultiblockFormed();
            List<EcoDriveBlockEntity> drives = host.mountedDrives();
            HostSnapshot snapshot = snapshotRef.get();
            LocalStats stats = computeLocalStats(host, drives, snapshot);
            statsRef.set(stats);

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
            long storedAe = Math.round(snapshot.storedEnergy());
            long maxAe = Math.round(snapshot.maxEnergy());
            long drainAe = Math.round(snapshot.idleDrain());
            energyStoredLabel.setText(Component.translatable(
                "gui.neoecoae.storage.host.energy_short",
                EcoHostFormat.compactAmount(storedAe),
                EcoHostFormat.compactAmount(maxAe)
            ));
            energyDrainLabel.setText(Component.translatable(
                "gui.neoecoae.storage.host.drain_short",
                EcoHostFormat.compactAmount(drainAe)
            ));
            int energyPx = maxAe > 0L && storedAe > 0L
                ? Math.max(2, Math.round(ENERGY_INNER_WIDTH * EcoHostFormat.usageRatio(storedAe, maxAe)))
                : 0;
            energyFill.layout(l -> l.width(energyPx));

            // Capacity captions using AE2's native ratio color scale
            double usage = stats.unbounded()
                ? 1.0D
                : EcoHostFormat.usageRatio(stats.totalUsedBytes().toLongClamped(), stats.totalMaxBytes());
            Component usedComp = stats.unbounded()
                ? Component.literal(EcoHostFormat.compactAmount(stats.totalUsedBytes())).withColor(COLOR_TOTAL_PURPLE)
                : Component.literal(EcoHostFormat.compactAmount(stats.totalUsedBytes()))
                    .withStyle(Tooltips.colorFromRatio(usage, false));
            Component totalComp = Component.literal(stats.unbounded() ? "∞" : EcoHostFormat.compactAmount(stats.totalMaxBytes()))
                .withColor(COLOR_TOTAL_PURPLE);
            capacityBytesLabel.setText(Component.translatable(
                "gui.neoecoae.storage.host.bytes_short",
                usedComp,
                totalComp
            ));
            capacityPctLabel.setText(Component.literal(stats.unbounded() ? "∞" : EcoHostFormat.percent(usage)));

            if (stats.unbounded()) {
                infiniteCapacityOverlay.layout(l -> l.display(TaffyDisplay.FLEX));
                applyStackedSegments(0, capSegments, stats);
            } else {
                infiniteCapacityOverlay.layout(l -> l.display(TaffyDisplay.NONE));
                int capWidth = stats.totalUsedBytes().isPositive()
                    ? Math.max(2, Math.round(BAR_INNER_WIDTH * (float) usage))
                    : 0;
                applyStackedSegments(capWidth, capSegments, stats);
            }
            applyStackedSegments(BAR_INNER_WIDTH, resSegments, stats);

            infActiveAnim.layout(l -> l.display(stats.infiniteDomainActive() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            infActiveBadge.layout(l -> l.display(stats.infiniteDomainActive() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            Identifier overviewChId = openOverviewChannel.get();
            if (overviewChId != null) {
                ChannelStats matched = null;
                for (ChannelStats ch : stats.channels()) {
                    if (overviewChId.equals(ch.channelId())) {
                        matched = ch;
                        break;
                    }
                }
                if (matched == null) {
                    openOverviewChannel.set(null);
                    if (infiniteResourcesWindow.isOpen()) {
                        infiniteResourcesWindow.close();
                    }
                } else if (matched.isInfiniteResourcesCard()) {
                    if (matched.infiniteKeys().isEmpty()) {
                        openOverviewChannel.set(null);
                        if (infiniteResourcesWindow.isOpen()) {
                            infiniteResourcesWindow.close();
                        }
                    } else {
                        infiniteResourcesWindow.updateKeys(
                            channelDisplayName(matched.channelId()),
                            matched.infiniteKeys()
                        );
                    }
                } else if (matched.isSingularityCard()) {
                    if (matched.singularityEntries().isEmpty()) {
                        openOverviewChannel.set(null);
                        if (infiniteResourcesWindow.isOpen()) {
                            infiniteResourcesWindow.close();
                        }
                    } else {
                        infiniteResourcesWindow.updateSingularityEntries(
                            channelDisplayName(matched.channelId()),
                            matched.singularityEntries()
                        );
                    }
                } else {
                    openOverviewChannel.set(null);
                    if (infiniteResourcesWindow.isOpen()) {
                        infiniteResourcesWindow.close();
                    }
                }
            }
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

        BindableValue<HostSnapshot> snapshotSync = new BindableValue<>(snapshotRef.get());
        snapshotSync.bind(DataBindingBuilder.create(host::snapshotHost, v -> {})
            .syncType(HostSnapshot.class)
            .c2sStrategy(SyncStrategy.NONE)
            .build());
        snapshotSync.registerValueListener(synced -> {
            if (synced != null) {
                snapshotRef.set(synced);
                refreshDashboard.run();
            }
        });
        snapshotSync.setDisplay(false);
        root.addChild(snapshotSync);

        if (player.level().isClientSide()) {
            root.addEventListener(UIEvents.TICK, e -> refreshDashboard.run());
        }

        refreshDashboard.run();
        return root;
    }

    private static final class ChannelAccumulator {
        long usedTypes = 0L;
        long totalTypes = 0L;
        ExactAmount usedBytes = ExactAmount.ZERO;
        long totalBytes = 0L;
        boolean unboundedBytes = false;
        boolean unboundedTypes = false;
        final Map<AEKey, ExactAmount> singularityStored = new LinkedHashMap<>();
        final Set<AEKey> infiniteKeys = new LinkedHashSet<>();
    }

    private static LocalStats computeLocalStats(
        EcoStorageSystemBlockEntity host,
        List<EcoDriveBlockEntity> drives,
        HostSnapshot snapshot
    ) {
        if (!host.isMultiblockFormed() || drives.isEmpty()) {
            return LocalStats.EMPTY;
        }
        boolean infiniteActive = snapshot.infiniteActive() || host.isInfiniteModeActive();
        boolean anyUnboundedBytes = infiniteActive;
        Map<Identifier, ChannelAccumulator> channelAcc = new LinkedHashMap<>();
        for (EcoCellType registered : NERegistries.ECO_CELL_TYPE) {
            Identifier id = NERegistries.ECO_CELL_TYPE.getKey(registered);
            if (id != null) {
                channelAcc.put(id, new ChannelAccumulator());
            }
        }

        ExactAmount totalUsedBytes = infiniteActive ? snapshot.infiniteUsedBytes() : ExactAmount.ZERO;
        long totalMaxBytes = 0L;
        Set<AEKey> infiniteKeySet = new LinkedHashSet<>();

        if (infiniteActive) {
            for (InfiniteChannelStats infCh : snapshot.infiniteChannels()) {
                ChannelAccumulator acc = channelAcc.computeIfAbsent(infCh.channelId(), k -> new ChannelAccumulator());
                acc.usedTypes = saturatingAdd(acc.usedTypes, Math.max(0L, infCh.storedTypes()));
                acc.usedBytes = acc.usedBytes.add(infCh.usedBytes());
                acc.unboundedBytes = true;
                acc.unboundedTypes = true;
            }
            for (Identifier baseId : List.of(StorageContent.CELL_TYPE_ITEM.getId(), StorageContent.CELL_TYPE_FLUID.getId())) {
                ChannelAccumulator acc = channelAcc.get(baseId);
                if (acc != null) {
                    acc.unboundedBytes = true;
                    acc.unboundedTypes = true;
                }
            }
        }

        for (EcoDriveBlockEntity drive : drives) {
            ItemStack stack = drive.cellStack();
            if (stack.isEmpty()) {
                continue;
            }
            // Key-scoped infinite matrices (Base Resource / Creative) populate their InfiniteEcoCellType
            // channel without expanding general byte storage or activating the L9 Infinite Storage Domain.
            if (stack.getItem() instanceof EcoInfiniteKeyCellItem infiniteItem) {
                if (host.tier().supportsComponentTier(infiniteItem.tier())) {
                    var supplied = infiniteItem.suppliedKeys(stack);
                    infiniteKeySet.addAll(supplied);
                    Identifier channelId = NERegistries.ECO_CELL_TYPE.getKey(infiniteItem.cellType());
                    if (channelId != null && !supplied.isEmpty()) {
                        ChannelAccumulator acc = channelAcc.computeIfAbsent(channelId, k -> new ChannelAccumulator());
                        acc.infiniteKeys.addAll(supplied);
                    }
                }
                continue;
            }
            if (infiniteActive && drive.isInfiniteMember()) {
                continue;
            }
            EcoStorageCell cell = drive.mountedCell(host);
            if (cell == null || cell.isInfinite()) {
                continue;
            }
            ExactAmount ub = cell.exactUsedBytes();
            boolean cellUnbounded = cell.isUnboundedCapacity();
            long tb = cellUnbounded ? 0L : Math.max(0L, cell.totalBytes());
            long ut = Math.max(0L, cell.usedTypes());
            long tt = Math.max(0L, cell.totalTypes());

            totalUsedBytes = totalUsedBytes.add(ub);
            if (cellUnbounded) {
                anyUnboundedBytes = true;
            } else {
                totalMaxBytes = saturatingAdd(totalMaxBytes, tb);
            }

            Identifier channelId = NERegistries.ECO_CELL_TYPE.getKey(cell.cellType());
            if (channelId != null) {
                ChannelAccumulator acc = channelAcc.computeIfAbsent(channelId, k -> new ChannelAccumulator());
                acc.usedTypes = saturatingAdd(acc.usedTypes, ut);
                acc.totalTypes = saturatingAdd(acc.totalTypes, tt);
                acc.usedBytes = acc.usedBytes.add(ub);
                if (cellUnbounded) {
                    acc.unboundedBytes = true;
                    for (var entry : cell.exactEntries().entrySet()) {
                        if (entry.getValue().isPositive()) {
                            acc.singularityStored.merge(entry.getKey(), entry.getValue(), ExactAmount::add);
                        }
                    }
                    for (AEKey partitioned : cell.partitionedKeys()) {
                        acc.singularityStored.putIfAbsent(partitioned, ExactAmount.ZERO);
                    }
                } else {
                    acc.totalBytes = saturatingAdd(acc.totalBytes, tb);
                }
            }
        }

        Map<Identifier, Integer> infiniteByChannel = new LinkedHashMap<>();
        for (AEKey key : infiniteKeySet) {
            Identifier channelId = EcoCellType.resolvePrimaryChannelId(key.getType());
            infiniteByChannel.merge(channelId, 1, Integer::sum);
        }

        List<ChannelStats> channels = new ArrayList<>(channelAcc.size());
        for (var entry : channelAcc.entrySet()) {
            Identifier channelId = entry.getKey();
            ChannelAccumulator acc = entry.getValue();
            EcoCellType registeredType = NERegistries.ECO_CELL_TYPE.getValue(channelId);
            if (registeredType != null && !registeredType.visible()) {
                continue;
            }
            EcoCellType.CardStyle cardStyle = registeredType != null
                ? registeredType.cardStyle()
                : (acc.unboundedBytes && !acc.unboundedTypes
                    ? EcoCellType.CardStyle.SINGULARITY
                    : EcoCellType.CardStyle.STANDARD);

            boolean showInInfinite = infiniteActive && (acc.usedTypes > 0L || acc.usedBytes.isPositive()
                || StorageContent.CELL_TYPE_ITEM.getId().equals(channelId)
                || StorageContent.CELL_TYPE_FLUID.getId().equals(channelId));
            boolean hasContent = showInInfinite
                || !acc.infiniteKeys.isEmpty()
                || acc.usedTypes > 0L
                || acc.totalTypes > 0L
                || acc.usedBytes.isPositive()
                || acc.totalBytes > 0L
                || acc.unboundedBytes;
            if (!hasContent) {
                continue;
            }

            List<StorageInfiniteResourcesWindow.ResourceEntry> singularityList = List.of();
            if (cardStyle == EcoCellType.CardStyle.SINGULARITY && !acc.singularityStored.isEmpty()) {
                List<StorageInfiniteResourcesWindow.ResourceEntry> sorted = new ArrayList<>(acc.singularityStored.size());
                for (var se : acc.singularityStored.entrySet()) {
                    sorted.add(new StorageInfiniteResourcesWindow.ResourceEntry(se.getKey(), se.getValue()));
                }
                sorted.sort((a, b) -> {
                    ExactAmount amtA = a.amount() != null ? a.amount() : ExactAmount.ZERO;
                    ExactAmount amtB = b.amount() != null ? b.amount() : ExactAmount.ZERO;
                    return amtB.compareTo(amtA);
                });
                singularityList = List.copyOf(sorted);
            }
            channels.add(new ChannelStats(
                channelId,
                cardStyle,
                acc.usedTypes,
                acc.totalTypes,
                acc.usedBytes,
                acc.totalBytes,
                acc.unboundedBytes,
                acc.unboundedTypes,
                infiniteByChannel.getOrDefault(channelId, 0),
                singularityList,
                acc.infiniteKeys.isEmpty() ? List.of() : List.copyOf(acc.infiniteKeys)
            ));
        }
        // Keep STANDARD channels at top, SINGULARITY below them, INFINITE_RESOURCES at the bottom
        // while preserving registration order within each group.
        channels.sort(Comparator.comparingInt(ch -> ch.cardStyle().ordinal()));
        return new LocalStats(totalUsedBytes, totalMaxBytes, anyUnboundedBytes, infiniteActive, channels);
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

    private static UIElement createBarSegment(
        int accentColor,
        Supplier<@Nullable HoverTooltips> tooltipSupplier
    ) {
        UIElement hoverOverlay = new UIElement()
            .addClass("eco-host-resource-hover")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(0)
                .widthPercent(100)
                .heightPercent(100)
                .display(TaffyDisplay.NONE));
        hoverOverlay.setAllowHitTest(false);

        UIElement seg = new UIElement()
            .layout(l -> l.width(0).height(8))
            .addChild(hoverOverlay);
        seg.getStyle().backgroundTexture(EcoTextures.barSwatch(accentColor));
        seg.addEventListener(UIEvents.MOUSE_ENTER, e -> hoverOverlay.layout(l -> l.display(TaffyDisplay.FLEX)));
        seg.addEventListener(UIEvents.MOUSE_LEAVE, e -> hoverOverlay.layout(l -> l.display(TaffyDisplay.NONE)));
        seg.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
            HoverTooltips tip = tooltipSupplier.get();
            if (tip != null) {
                e.hoverTooltips = tip;
                e.stopImmediatePropagation();
            }
        });
        return seg;
    }

    private static MutableComponent coloredRatio(long used, long total, boolean unbounded) {
        double ratio = unbounded ? 0.0D : EcoHostFormat.usageRatio(used, total);
        MutableComponent out = unbounded
            ? Component.literal(EcoHostFormat.compactAmount(used)).withColor(COLOR_TOTAL_PURPLE)
            : Component.literal(EcoHostFormat.compactAmount(used))
                .withStyle(Tooltips.colorFromRatio(ratio, false));
        out.append(Component.literal("/").withColor(COLOR_SLASH_GRAY));
        out.append(Component.literal(unbounded ? "∞" : EcoHostFormat.compactAmount(total))
            .withColor(COLOR_TOTAL_PURPLE));
        return out;
    }

    private static MutableComponent coloredBytesRatio(ExactAmount used, long total, boolean unbounded) {
        double ratio = unbounded ? 0.0D : EcoHostFormat.usageRatio(used.toLongClamped(), total);
        MutableComponent out = unbounded
            ? Component.literal(EcoHostFormat.compactAmount(used)).withColor(COLOR_TOTAL_PURPLE)
            : Component.literal(EcoHostFormat.compactAmount(used))
                .withStyle(Tooltips.colorFromRatio(ratio, false));
        out.append(Component.literal("/").withColor(COLOR_SLASH_GRAY));
        out.append(Component.literal(unbounded ? "∞" : EcoHostFormat.compactAmount(total))
            .withColor(COLOR_TOTAL_PURPLE));
        return out;
    }

    private static void applyStackedSegments(
        int totalPixels,
        List<BarSegment> segments,
        LocalStats stats
    ) {
        int count = segments.size();
        if (count == 0) {
            return;
        }
        ExactAmount[] bytes = new ExactAmount[count];
        ExactAmount sum = ExactAmount.ZERO;
        for (int i = 0; i < count; i++) {
            ExactAmount b = distributionUsedBytes(stats, segments.get(i).channelId());
            bytes[i] = b;
            sum = sum.add(b);
        }
        if (totalPixels <= 0 || sum.isZero()) {
            for (BarSegment seg : segments) {
                seg.element().layout(l -> l.width(0));
            }
            return;
        }

        int[] widths = new int[count];
        int allocated = 0;
        for (int i = 0; i < count; i++) {
            if (bytes[i].isPositive()) {
                double share = EcoHostFormat.shareRatio(bytes[i], sum);
                widths[i] = Math.max(1, (int) Math.round(totalPixels * share));
                allocated += widths[i];
            }
        }
        while (allocated > totalPixels) {
            int maxIdx = -1;
            int maxW = 0;
            for (int i = 0; i < count; i++) {
                if (widths[i] > maxW) {
                    maxW = widths[i];
                    maxIdx = i;
                }
            }
            if (maxIdx < 0 || widths[maxIdx] <= 0) {
                break;
            }
            widths[maxIdx]--;
            allocated--;
        }
        if (allocated < totalPixels) {
            int lastNonZero = -1;
            for (int i = count - 1; i >= 0; i--) {
                if (bytes[i].isPositive()) {
                    lastNonZero = i;
                    break;
                }
            }
            if (lastNonZero >= 0) {
                widths[lastNonZero] += (totalPixels - allocated);
            }
        }
        for (int i = 0; i < count; i++) {
            int w = widths[i];
            segments.get(i).element().layout(l -> l.width(w));
        }
    }

    private static final class MiniIconSlot {
        final UIElement container;
        final ItemSlot itemSlot;
        final UIElement overflowBox;
        final TextElement moreLabel;
        @Nullable AEKey cachedKey;
        @Nullable ExactAmount exactAmount;

        MiniIconSlot() {
            this.itemSlot = new ItemSlot(new LocalSlot());
            this.itemSlot.addClass("eco-host-infinite-mini-slot");
            this.itemSlot.layout(l -> l.width(14).height(14).display(TaffyDisplay.NONE));
            this.itemSlot.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                AEKey key = this.cachedKey;
                ExactAmount amt = this.exactAmount;
                if (key != null && amt != null) {
                    e.hoverTooltips = singularityEntryTooltip(key, amt);
                    e.stopImmediatePropagation();
                }
            });

            this.moreLabel = new TextElement();
            this.moreLabel.addClass("eco-label-xxs-center");
            this.moreLabel.layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(4)
                .width(14)
                .height(6));
            this.moreLabel.setAllowHitTest(false);

            this.overflowBox = EcoLayout.row(this.moreLabel)
                .addClass("eco-host-infinite-more-slot")
                .layout(l -> l.width(14).height(14).display(TaffyDisplay.NONE));

            this.container = EcoLayout.row(this.itemSlot, this.overflowBox)
                .layout(l -> l.width(14).height(14).display(TaffyDisplay.NONE));
        }

        void showKey(AEKey key, @Nullable ExactAmount amount) {
            this.exactAmount = amount;
            this.container.layout(l -> l.display(TaffyDisplay.FLEX));
            this.overflowBox.layout(l -> l.display(TaffyDisplay.NONE));
            this.itemSlot.layout(l -> l.display(TaffyDisplay.FLEX));
            if (!Objects.equals(this.cachedKey, key)) {
                this.cachedKey = key;
                this.itemSlot.setItem(EcoFilterSlot.toDisplayStack(key), false);
            }
        }

        void showOverflow(int remaining) {
            this.exactAmount = null;
            this.container.layout(l -> l.display(TaffyDisplay.FLEX));
            this.itemSlot.layout(l -> l.display(TaffyDisplay.NONE));
            if (this.cachedKey != null) {
                this.cachedKey = null;
                this.itemSlot.setItem(ItemStack.EMPTY, false);
            }
            this.moreLabel.setText(Component.literal("+" + remaining));
            this.overflowBox.layout(l -> l.display(TaffyDisplay.FLEX));
        }

        void hide() {
            this.exactAmount = null;
            this.container.layout(l -> l.display(TaffyDisplay.NONE));
        }
    }

    private record TypeCardWidgets(
        UIElement root,
        UIElement headerTag,
        UIElement icon,
        TextElement name,
        TextElement typesText,
        TextElement bytesText,
        EcoProgressBar.StorageBar typesBar,
        EcoProgressBar.StorageBar bytesBar,
        UIElement infiniteRow,
        List<MiniIconSlot> miniSlots,
        AtomicReference<@Nullable ChannelStats> boundEntry
    ) {
    }

    private static TypeCardWidgets createTypeCard() {
        UIElement icon = new UIElement()
            .addClass("eco-host-icon-item")
            .layout(l -> l.width(6).height(6).flexShrink(0));
        icon.setAllowHitTest(false);

        TextElement name = new TextElement();
        name.addClass("eco-label-item-channel");
        name.textStyle(s -> s.adaptiveWidth(true));
        name.layout(l -> l.height(6).maxWidth(52));
        name.setAllowHitTest(false);

        // Nine-slice beveled title header auto-sizing to icon + title length up to full 68px card width
        UIElement headerTag = EcoLayout.row(icon, name)
            .addClass("eco-host-type-card-header")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(0)
                .height(11)
                .maxWidth(68)
                .paddingLeft(2)
                .paddingTop(2)
                .paddingRight(6)
                .paddingBottom(3)
                .gapColumn(2)
                .alignItems(AlignItems.FLEX_START));
        headerTag.setAllowHitTest(false);

        TextElement typesText = new TextElement();
        typesText.addClass("eco-label-xxs");
        typesText.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(13).width(30).height(7));

        TextElement bytesText = new TextElement();
        bytesText.addClass("eco-label-xxs");
        bytesText.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(35).top(13).width(31).height(7));

        EcoProgressBar.StorageBar typesBar = EcoProgressBar.storageBar(
            29, 4, "eco-host-type-bar-track", "eco-host-type-bar-blue"
        );
        typesBar.element().layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(21));

        EcoProgressBar.StorageBar bytesBar = EcoProgressBar.storageBar(
            29, 4, "eco-host-type-bar-track", "eco-host-type-bar-pink"
        );
        bytesBar.element().layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(36).top(21));

        List<MiniIconSlot> miniSlots = new ArrayList<>(4);
        UIElement infiniteRow = EcoLayout.row()
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(3)
                .top(12)
                .width(62)
                .height(14)
                .gapColumn(2)
                .alignItems(AlignItems.CENTER)
                .display(TaffyDisplay.NONE));
        for (int i = 0; i < 4; i++) {
            MiniIconSlot slot = new MiniIconSlot();
            miniSlots.add(slot);
            infiniteRow.addChild(slot.container);
        }

        UIElement card = new UIElement()
            .addClass("eco-host-type-card")
            .layout(l -> l.width(68).height(29).display(TaffyDisplay.NONE))
            .addChildren(
                headerTag,
                typesText,
                bytesText,
                typesBar.element(),
                bytesBar.element(),
                infiniteRow
            );
        return new TypeCardWidgets(
            card,
            headerTag,
            icon,
            name,
            typesText,
            bytesText,
            typesBar,
            bytesBar,
            infiniteRow,
            miniSlots,
            new AtomicReference<>()
        );
    }

    private static IGuiTexture resolveIconTexture(@Nullable EcoCellType cellType) {
        Identifier tex = cellType != null ? cellType.iconTexture() : null;
        if (tex == null) {
            return EcoTextures.HOST_ICON_ITEM;
        }
        return ICON_TEXTURE_CACHE.computeIfAbsent(tex, SpriteTexture::of);
    }

    private static void applyTypeCard(TypeCardWidgets card, ChannelStats ch) {
        card.root.layout(l -> l.display(TaffyDisplay.FLEX));
        EcoCellType cellType = NERegistries.ECO_CELL_TYPE.getValue(ch.channelId());
        card.icon.getStyle().backgroundTexture(resolveIconTexture(cellType));

        int titleArgb = cellType != null
            ? (0xFF000000 | (cellType.titleColor() & 0x00FFFFFF))
            : 0xFFEC8600;
        card.name.textStyle(ts -> ts.textColor(titleArgb));
        card.name.setText(channelDisplayName(ch.channelId()));

        if (ch.isSingularityCard()) {
            card.typesText.layout(l -> l.display(TaffyDisplay.NONE));
            card.bytesText.layout(l -> l.display(TaffyDisplay.NONE));
            card.typesBar.setVisible(false);
            card.bytesBar.setVisible(false);
            card.infiniteRow.layout(l -> l.display(TaffyDisplay.FLEX));

            List<StorageInfiniteResourcesWindow.ResourceEntry> entries = ch.singularityEntries();
            int total = entries.size();
            boolean overflow = total > 4;
            int directIcons = overflow ? 3 : total;
            for (int i = 0; i < 4; i++) {
                MiniIconSlot slot = card.miniSlots.get(i);
                if (i < directIcons) {
                    var entry = entries.get(i);
                    slot.showKey(entry.key(), entry.amount());
                } else if (overflow && i == 3) {
                    slot.showOverflow(total - 3);
                } else {
                    slot.hide();
                }
            }
            return;
        }

        if (ch.isInfiniteResourcesCard()) {
            card.typesText.layout(l -> l.display(TaffyDisplay.NONE));
            card.bytesText.layout(l -> l.display(TaffyDisplay.NONE));
            card.typesBar.setVisible(false);
            card.bytesBar.setVisible(false);
            card.infiniteRow.layout(l -> l.display(TaffyDisplay.FLEX));

            List<AEKey> keys = ch.infiniteKeys();
            int total = keys.size();
            boolean overflow = total > 4;
            int directIcons = overflow ? 3 : total;
            for (int i = 0; i < 4; i++) {
                MiniIconSlot slot = card.miniSlots.get(i);
                if (i < directIcons) {
                    slot.showKey(keys.get(i), null);
                } else if (overflow && i == 3) {
                    slot.showOverflow(total - 3);
                } else {
                    slot.hide();
                }
            }
            return;
        }

        card.infiniteRow.layout(l -> l.display(TaffyDisplay.NONE));
        card.typesText.layout(l -> l.display(TaffyDisplay.FLEX));
        card.bytesText.layout(l -> l.display(TaffyDisplay.FLEX));
        card.typesBar.setVisible(true);
        card.bytesBar.setVisible(true);

        card.typesText.setText(coloredRatio(ch.usedTypes(), ch.totalTypes(), ch.unboundedTypes()));
        card.bytesText.setText(coloredBytesRatio(ch.usedBytes(), ch.totalBytes(), ch.unboundedBytes()));

        float typesRatio = ch.unboundedTypes() ? 1.0F : EcoHostFormat.usageRatio(ch.usedTypes(), ch.totalTypes());
        float bytesRatio = ch.unboundedBytes() ? 1.0F : EcoHostFormat.usageRatio(ch.usedBytes().toLongClamped(), ch.totalBytes());
        card.typesBar.setRatio(typesRatio, ch.unboundedTypes() || ch.usedTypes() > 0L);
        card.bytesBar.setRatio(bytesRatio, ch.unboundedBytes() || ch.usedBytes().isPositive());
    }

    private static Component channelDisplayName(Identifier id) {
        if (UNKNOWN_DISTRIBUTION_ID.equals(id)) {
            return Component.translatable("gui.neoecoae.storage.host.unknown_channel");
        }
        EcoCellType type = NERegistries.ECO_CELL_TYPE.getValue(id);
        return type != null ? type.displayName() : Component.literal(id.getPath());
    }

    private static HoverTooltips energyTooltip(HostSnapshot e) {
        long stored = Math.round(e.storedEnergy());
        long max = Math.round(e.maxEnergy());
        long drain = Math.round(e.idleDrain());
        double ratio = EcoHostFormat.usageRatio(stored, max);
        return EcoTooltip.builder()
            .header(
                Component.translatable("gui.neoecoae.crafting.ui.energy_short"),
                Badge.purple(Component.literal(EcoHostFormat.percent(ratio)))
            )
            .progressBar(ratio, 0xFFDC7BFF, 0xFF8C36D9)
            .divider()
            .kv(
                Component.translatable("gui.neoecoae.tooltip.stored_energy"),
                EcoHostFormat.fullNumber(stored) + " / " + EcoHostFormat.fullNumber(max) + " AE",
                EcoTooltip.COLOR_PURPLE
            )
            .kv(
                Component.translatable("gui.neoecoae.tooltip.energy_drain"),
                EcoHostFormat.fullNumber(drain) + " AE/t",
                EcoTooltip.COLOR_AMBER
            )
            .toHoverTooltips();
    }

    private static HoverTooltips capacityTooltip(LocalStats s) {
        return buildCapacityTooltip(s, null, 0).toHoverTooltips();
    }

    private static @Nullable HoverTooltips capacitySegmentTooltip(LocalStats s, Identifier bucketId, int accentColor) {
        ExactAmount segBytes = distributionUsedBytes(s, bucketId);
        if (segBytes.isZero()) {
            return null;
        }
        return buildCapacityTooltip(s, bucketId, accentColor).toHoverTooltips();
    }

    private static EcoTooltip.Builder buildCapacityTooltip(
        LocalStats s,
        @Nullable Identifier highlightChannel,
        int highlightColor
    ) {
        double ratio = s.unbounded() ? 1.0D : EcoHostFormat.usageRatio(s.totalUsedBytes().toLongClamped(), s.totalMaxBytes());
        Badge badge = s.unbounded()
            ? Badge.purple(Component.literal("∞"))
            : ratioBadge(ratio);
        int usageColor = s.unbounded() ? EcoTooltip.COLOR_PURPLE : ratioValueColor(ratio);
        EcoTooltip.Builder b = EcoTooltip.builder()
            .header(Component.translatable("gui.neoecoae.tooltip.total_bytes"), badge)
            .progressBar(ratio, s.unbounded() ? 0xFFF279C7 : 0xFF63C5FF, s.unbounded() ? 0xFFB034A6 : 0xFF2B6AE0)
            .divider()
            .kv(Component.translatable("gui.neoecoae.tooltip.used"), EcoHostFormat.fullNumber(s.totalUsedBytes()) + " B", EcoTooltip.COLOR_CYAN)
            .kv(
                Component.translatable("gui.neoecoae.tooltip.capacity"),
                s.unbounded() ? "∞" : EcoHostFormat.fullNumber(s.totalMaxBytes()) + " B",
                EcoTooltip.COLOR_VALUE
            )
            .kv(
                Component.translatable("gui.neoecoae.tooltip.usage"),
                s.unbounded() ? "∞" : EcoHostFormat.percent(ratio),
                usageColor
            );
        if (highlightChannel != null) {
            ExactAmount segBytes = distributionUsedBytes(s, highlightChannel);
            ExactAmount totalUsed = totalChannelUsedBytes(s);
            double share = EcoHostFormat.shareRatio(segBytes, totalUsed);
            b.divider().swatchKv(
                highlightColor,
                channelDisplayName(highlightChannel),
                Component.literal(EcoHostFormat.fullNumber(segBytes) + " B (" + EcoHostFormat.percent(share) + ")"),
                highlightColor | 0xFF000000
            );
        }
        return b;
    }

    private static @Nullable HoverTooltips resourceSegmentTooltip(LocalStats s, Identifier bucketId, int accentColor) {
        ExactAmount segBytes = distributionUsedBytes(s, bucketId);
        if (segBytes.isZero()) {
            return null;
        }
        ExactAmount totalUsed = totalChannelUsedBytes(s);
        double share = EcoHostFormat.shareRatio(segBytes, totalUsed);
        List<Segment> segments = buildResourceSegments(s, totalUsed);
        EcoTooltip.Builder b = EcoTooltip.builder()
            .header(
                Component.translatable("gui.neoecoae.storage.host.resource_distribution"),
                Badge.info(Component.literal(EcoHostFormat.percent(share)))
            );
        if (!segments.isEmpty()) {
            b.segmentedBar(segments);
        }
        return b.divider()
            .swatchKv(
                accentColor,
                channelDisplayName(bucketId),
                Component.literal(EcoHostFormat.fullNumber(segBytes) + " B (" + EcoHostFormat.percent(share) + ")"),
                accentColor | 0xFF000000
            )
            .toHoverTooltips();
    }

    private static HoverTooltips resourceTooltip(LocalStats s) {
        ExactAmount total = totalChannelUsedBytes(s);
        List<DistributionEntry> entries = distributionEntries(s);
        List<Segment> segments = buildResourceSegments(entries, total);
        EcoTooltip.Builder b = EcoTooltip.builder()
            .header(
                Component.translatable("gui.neoecoae.storage.host.resource_distribution"),
                segments.isEmpty()
                    ? Badge.muted(Component.literal("0"))
                    : Badge.info(Component.literal(Integer.toString(segments.size())))
            );
        if (!segments.isEmpty()) {
            b.segmentedBar(segments).divider();
            for (DistributionEntry entry : entries) {
                double share = EcoHostFormat.shareRatio(entry.usedBytes(), total);
                int accent = channelAccentColor(entry.bucketId());
                b.swatchKv(
                    accent,
                    channelDisplayName(entry.bucketId()),
                    Component.literal(EcoHostFormat.fullNumber(entry.usedBytes()) + " B (" + EcoHostFormat.percent(share) + ")"),
                    EcoTooltip.COLOR_VALUE
                );
            }
        }
        return b.toHoverTooltips();
    }

    static HoverTooltips singularityEntryTooltip(AEKey key, ExactAmount amount) {
        List<Object> lines = new ArrayList<>();
        lines.add(key.getDisplayName().copy().withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(
            "gui.neoecoae.storage.host.singularity_amount",
            EcoHostFormat.formattedAmountComponent(key, amount)
        ).withStyle(ChatFormatting.GRAY));
        String decimal = amount.toString();
        if (decimal.length() >= 4 && decimal.length() <= 30) {
            String unitSuffix = EcoHostFormat.isMillibucketUnit(key.getType()) ? " mB" : "";
            lines.add(Component.literal("(" + EcoHostFormat.fullNumber(amount) + unitSuffix + ")")
                .withStyle(ChatFormatting.DARK_GRAY));
        }
        return HoverTooltips.create(lines.toArray());
    }

    private static HoverTooltips channelCardTooltip(ChannelStats ch) {
        if (ch.isInfiniteResourcesCard()) {
            return infiniteCardTooltip(ch.infiniteKeys());
        }
        if (ch.isSingularityCard()) {
            EcoTooltip.Builder b = EcoTooltip.builder()
                .header(
                    channelDisplayName(ch.channelId()),
                    Badge.purple(Component.literal(ch.usedTypes() + " / " + ch.totalTypes()))
                );
            List<StorageInfiniteResourcesWindow.ResourceEntry> entries = ch.singularityEntries();
            if (entries.isEmpty()) {
                b.divider().hint(Component.translatable("gui.neoecoae.storage.host.singularity_empty"));
            } else {
                b.divider();
                int preview = Math.min(6, entries.size());
                for (int i = 0; i < preview; i++) {
                    var entry = entries.get(i);
                    ExactAmount amt = entry.amount() != null ? entry.amount() : ExactAmount.ZERO;
                    b.kv(
                        entry.key().getDisplayName(),
                        EcoHostFormat.formattedAmountComponent(entry.key(), amt),
                        EcoTooltip.COLOR_VALUE
                    );
                }
                if (entries.size() > preview) {
                    b.hint(Component.translatable("gui.neoecoae.storage.host.infinite_card_more", entries.size() - preview));
                }
                b.hint(Component.translatable("gui.neoecoae.storage.host.singularity_card_hint"));
            }
            return b.toHoverTooltips();
        }
        double bytesRatio = ch.unboundedBytes()
            ? 1.0D
            : EcoHostFormat.usageRatio(ch.usedBytes().toLongClamped(), ch.totalBytes());
        int accent = channelAccentColor(ch.channelId()) | 0xFF000000;
        Badge badge = ch.unboundedBytes() ? Badge.purple(Component.literal("∞")) : ratioBadge(bytesRatio);
        EcoTooltip.Builder b = EcoTooltip.builder()
            .header(channelDisplayName(ch.channelId()), badge)
            .progressBar(bytesRatio, accent, accent)
            .divider()
            .kv(
                Component.translatable("gui.neoecoae.tooltip.types"),
                EcoHostFormat.compactAmount(ch.usedTypes()) + " / " + (ch.unboundedTypes() ? "∞" : EcoHostFormat.compactAmount(ch.totalTypes())),
                EcoTooltip.COLOR_BLUE
            )
            .kv(
                Component.translatable("gui.neoecoae.tooltip.bytes"),
                EcoHostFormat.fullNumber(ch.usedBytes()) + " / " + (ch.unboundedBytes() ? "∞" : EcoHostFormat.fullNumber(ch.totalBytes())),
                EcoTooltip.COLOR_PINK
            );
        if (ch.infiniteSuppliedCount() > 0) {
            b.kv(
                Component.translatable("gui.neoecoae.tooltip.infinite_supply"),
                Integer.toString(ch.infiniteSuppliedCount()),
                EcoTooltip.COLOR_CYAN
            );
        }
        return b.toHoverTooltips();
    }

    private static Identifier resolveDistributionBucket(Identifier channelId) {
        EcoCellType cellType = NERegistries.ECO_CELL_TYPE.getValue(channelId);
        if (cellType instanceof PrimaryEcoCellType) {
            return channelId;
        }
        if (cellType instanceof KeyedEcoCellType keyed) {
            Identifier primary = EcoCellType.findPrimaryChannelId(keyed.keyType());
            return primary != null ? primary : UNKNOWN_DISTRIBUTION_ID;
        }
        return UNKNOWN_DISTRIBUTION_ID;
    }

    private static List<DistributionEntry> distributionEntries(LocalStats s) {
        Map<Identifier, ExactAmount> totals = new LinkedHashMap<>();
        for (EcoCellType cellType : NERegistries.ECO_CELL_TYPE) {
            if (cellType instanceof PrimaryEcoCellType) {
                Identifier id = NERegistries.ECO_CELL_TYPE.getKey(cellType);
                if (id != null) {
                    totals.put(id, ExactAmount.ZERO);
                }
            }
        }
        totals.put(UNKNOWN_DISTRIBUTION_ID, ExactAmount.ZERO);
        for (ChannelStats ch : s.channels()) {
            if (ch.usedBytes().isPositive()) {
                Identifier bucket = resolveDistributionBucket(ch.channelId());
                totals.merge(bucket, ch.usedBytes(), ExactAmount::add);
            }
        }
        List<DistributionEntry> entries = new ArrayList<>();
        for (var entry : totals.entrySet()) {
            if (entry.getValue().isPositive()) {
                entries.add(new DistributionEntry(entry.getKey(), entry.getValue()));
            }
        }
        return entries;
    }

    private static List<Segment> buildResourceSegments(LocalStats s, ExactAmount total) {
        return buildResourceSegments(distributionEntries(s), total);
    }

    private static List<Segment> buildResourceSegments(List<DistributionEntry> entries, ExactAmount total) {
        if (!total.isPositive() || entries.isEmpty()) {
            return List.of();
        }
        List<Segment> segments = new ArrayList<>(entries.size());
        for (DistributionEntry entry : entries) {
            double share = EcoHostFormat.shareRatio(entry.usedBytes(), total);
            segments.add(new Segment(share, channelAccentColor(entry.bucketId())));
        }
        return segments;
    }

    private static int channelAccentColor(Identifier id) {
        if (UNKNOWN_DISTRIBUTION_ID.equals(id)) {
            return COLOR_UNKNOWN_CHANNEL;
        }
        EcoCellType type = NERegistries.ECO_CELL_TYPE.getValue(id);
        return type != null ? type.accentColor() : COLOR_UNKNOWN_CHANNEL;
    }

    private static Badge ratioBadge(double ratio) {
        Component pct = Component.literal(EcoHostFormat.percent(ratio));
        if (ratio >= 0.90D) {
            return Badge.danger(pct);
        }
        if (ratio >= 0.75D) {
            return Badge.warn(pct);
        }
        return Badge.info(pct);
    }

    private static int ratioValueColor(double ratio) {
        if (ratio >= 0.90D) {
            return EcoTooltip.COLOR_RED;
        }
        if (ratio >= 0.75D) {
            return EcoTooltip.COLOR_AMBER;
        }
        return EcoTooltip.COLOR_GREEN;
    }

    private static ExactAmount distributionUsedBytes(LocalStats s, Identifier bucketId) {
        ExactAmount sum = ExactAmount.ZERO;
        for (ChannelStats ch : s.channels()) {
            if (ch.usedBytes().isPositive() && bucketId.equals(resolveDistributionBucket(ch.channelId()))) {
                sum = sum.add(ch.usedBytes());
            }
        }
        return sum;
    }

    private static ExactAmount totalChannelUsedBytes(LocalStats s) {
        ExactAmount sum = ExactAmount.ZERO;
        for (ChannelStats ch : s.channels()) {
            sum = sum.add(ch.usedBytes());
        }
        return sum;
    }

    private static HoverTooltips infiniteCardTooltip(List<AEKey> keys) {
        List<Object> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.neoecoae.storage.host.infinite_card_title", keys.size())
            .withStyle(ChatFormatting.WHITE));
        int preview = Math.min(6, keys.size());
        for (int i = 0; i < preview; i++) {
            lines.add(Component.literal("• ").append(keys.get(i).getDisplayName()).withStyle(ChatFormatting.GRAY));
        }
        if (keys.size() > preview) {
            lines.add(Component.translatable("gui.neoecoae.storage.host.infinite_card_more", keys.size() - preview)
                .withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(Component.translatable("gui.neoecoae.storage.host.infinite_card_hint")
            .withStyle(ChatFormatting.DARK_GRAY));
        return HoverTooltips.create(lines.toArray());
    }

    private static HoverTooltips domainTooltip(EcoStorageSystemBlockEntity host, LocalStats s) {
        return HoverTooltips.create(domainTooltipLines(host, s).toArray());
    }

    private static List<Component> domainTooltipLines(EcoStorageSystemBlockEntity host, LocalStats s) {
        boolean formed = host.isMultiblockFormed();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(
            s.infiniteDomainActive()
                ? "gui.neoecoae.storage.host.domain_infinite"
                : (formed ? "gui.neoecoae.storage.host.domain_normal" : "gui.neoecoae.storage.status_unformed")
        ).withStyle(s.infiniteDomainActive() ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.WHITE));
        java.util.UUID domainId = host.infiniteDomainId();
        if (domainId != null) {
            lines.add(Component.literal("UUID: " + domainId).withStyle(ChatFormatting.AQUA));
        }
        if (formed && host.supportsInfiniteStorage() && !s.infiniteDomainActive()) {
            long installed = host.infiniteComponentSlot().getAmountAsLong(0);
            long missingComps = Math.max(0L, EcoStorageSystemBlockEntity.INFINITE_COMPONENT_REQUIRED - installed);
            if (missingComps > 0L) {
                lines.add(Component.translatable("gui.neoecoae.storage.host.missing_components", missingComps)
                    .withStyle(ChatFormatting.RED));
            }
            int missingDisks = host.infiniteMissingDisks();
            if (missingDisks > 0) {
                lines.add(Component.translatable("gui.neoecoae.storage.host.missing_disks", missingDisks)
                    .withStyle(ChatFormatting.RED));
            }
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
