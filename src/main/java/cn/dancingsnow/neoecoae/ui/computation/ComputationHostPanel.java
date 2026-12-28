package cn.dancingsnow.neoecoae.ui.computation;

import appeng.api.config.CpuSelectionMode;
import appeng.core.definitions.AEParts;
import appeng.core.localization.ButtonToolTips;
import cn.dancingsnow.neoecoae.api.computation.IEcoComputationCellItem;
import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.ActiveJobInfo;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.ColumnInfo;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.HostSnapshot;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.computation.ComputationStructures;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingFrequency;
import cn.dancingsnow.neoecoae.ui.kit.EcoBuildPanel;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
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
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Modular 253x231 ECO Computation Subsystem Host dashboard aligned with the original 1.21.1
 * proportions and visual hierarchy, built exclusively from modular micro-sprites and {@code eco.lss}
 * rules (zero monolithic background PNGs, zero inline visual styling, strictly 9px / 4.5px fonts).
 */
public final class ComputationHostPanel {
    public static final int PANEL_WIDTH = 253;
    public static final int PANEL_HEIGHT = 231;
    public static final int INNER_WIDTH = 242;
    public static final int DRIVE_COLS = 11;
    public static final int DRIVE_ROWS = 2;
    public static final int DRIVE_SLOTS = DRIVE_COLS * DRIVE_ROWS;
    public static final int RACK_HEIGHT = 58;
    public static final int CONTROLS_WIDTH = 70;
    public static final int STAT_CARD_WIDTH = 54;
    public static final int MIDDLE_HEIGHT = 43;
    public static final int BAR_INNER_WIDTH = 44;
    public static final int DRAWER_WIDTH = 90;
    public static final int DRAWER_HEIGHT = 166;
    private static final int VISIBLE_JOB_ROWS = 6;

    private static final int COLOR_TEXT = 0x3F3D52;
    private static final int COLOR_BLUE = 0x2D69E1;
    private static final int COLOR_PURPLE = 0x915DCD;
    private static final int COLOR_PINK = 0xB738A2;
    private static final int COLOR_GREEN = 0x2F8A4B;
    private static final int COLOR_WARN = 0xD95B25;
    private static final int COLOR_STATUS_ONLINE = 0x226B58;
    private static final int COLOR_STATUS_OFFLINE = 0xB8322A;
    private static final int COLOR_STATUS_CH = 0x1D66C2;
    private static final int COLOR_STATUS_HE = 0xC6352E;

    private ComputationHostPanel() {
    }

    public static ModularUI create(EcoComputationSystemBlockEntity host, Player player) {
        return EcoModularUI.create(buildRoot(host, player), player);
    }

    /**
     * Builds a live, interactive preview of the Computation Host UI without a world block entity
     * (used by the GuideME {@code <ModularUI>} extension).
     */
    public static UIElement createPreviewRoot(
        HostSnapshot initial,
        int tierLevel,
        ItemStack hostBlockStack,
        ItemStack sampleCell
    ) {
        return buildRoot(null, null, initial, tierLevel, hostBlockStack, sampleCell);
    }

    static UIElement buildRoot(EcoComputationSystemBlockEntity host, Player player) {
        return buildRoot(
            host,
            player,
            host.snapshotHost(),
            host.tier().level(),
            new ItemStack(host.getBlockState().getBlock()),
            ItemStack.EMPTY
        );
    }

    private static UIElement buildRoot(
        @Nullable EcoComputationSystemBlockEntity host,
        @Nullable Player player,
        HostSnapshot initial,
        int tierLevel,
        ItemStack hostBlockStack,
        ItemStack sampleCell
    ) {
        AtomicReference<HostSnapshot> snapshotRef = new AtomicReference<>(initial);
        Runnable[] applyRef = new Runnable[1];

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-crafting-host-root")
            .layout(l -> l.width(PANEL_WIDTH).height(PANEL_HEIGHT));
        root.setOverflowVisible(true);

        // Server RPCs (or local interactive mutations in GuideME preview mode)
        Runnable onCycleMode;
        Consumer<Integer> onAdjustFreq;
        Runnable onToggleDepth;
        Runnable onToggleCycle;
        Runnable onToggleFast;
        Consumer<Integer> onToggleJobSuspend;
        Consumer<Integer> onCancelJob;
        if (host != null) {
            RPCEmitter cycleModeRpc = root.addRPCEvent(RPCEventBuilder.simple(host::cycleCpuSelectionMode));
            RPCEmitter adjustFreqRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, delta -> {
                if (delta != null && delta != 0) {
                    host.setNetworkFrequency(EcoCraftingFrequency.normalize(host.networkFrequency() + delta));
                }
            }));
            RPCEmitter toggleDepthRpc = root.addRPCEvent(RPCEventBuilder.simple(host::toggleSubstitutions));
            RPCEmitter toggleCycleRpc = root.addRPCEvent(RPCEventBuilder.simple(host::toggleCyclePlanning));
            RPCEmitter toggleFastRpc = root.addRPCEvent(RPCEventBuilder.simple(host::toggleFastPlanner));
            RPCEmitter toggleJobSuspendRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, idx -> {
                if (idx != null && idx >= 0) {
                    host.toggleJobSuspendedByIndex(idx);
                }
            }));
            RPCEmitter cancelJobRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, idx -> {
                if (idx != null && idx >= 0) {
                    host.cancelJobByIndex(idx);
                }
            }));
            onCycleMode = cycleModeRpc::send;
            onAdjustFreq = adjustFreqRpc::send;
            onToggleDepth = toggleDepthRpc::send;
            onToggleCycle = toggleCycleRpc::send;
            onToggleFast = toggleFastRpc::send;
            onToggleJobSuspend = toggleJobSuspendRpc::send;
            onCancelJob = cancelJobRpc::send;
        } else {
            onCycleMode = () -> {
                snapshotRef.updateAndGet(ComputationHostPanel::previewCycleMode);
                if (applyRef[0] != null) applyRef[0].run();
            };
            onAdjustFreq = delta -> {
                if (delta != null && delta != 0) {
                    snapshotRef.updateAndGet(s -> previewAdjustFreq(s, delta));
                    if (applyRef[0] != null) applyRef[0].run();
                }
            };
            onToggleDepth = () -> {
                snapshotRef.updateAndGet(s -> previewToggleSwitch(s, 0));
                if (applyRef[0] != null) applyRef[0].run();
            };
            onToggleCycle = () -> {
                snapshotRef.updateAndGet(s -> previewToggleSwitch(s, 1));
                if (applyRef[0] != null) applyRef[0].run();
            };
            onToggleFast = () -> {
                snapshotRef.updateAndGet(s -> previewToggleSwitch(s, 2));
                if (applyRef[0] != null) applyRef[0].run();
            };
            onToggleJobSuspend = idx -> {
                if (idx != null) {
                    snapshotRef.updateAndGet(s -> previewToggleJobSuspend(s, idx));
                    if (applyRef[0] != null) applyRef[0].run();
                }
            };
            onCancelJob = idx -> {};
        }

        String tierDigitClass = tierLevel >= 3 ? "eco-host-tier-9" : (tierLevel >= 2 ? "eco-host-tier-6" : "eco-host-tier-4");
        String markerTopClass = tierLevel >= 3 ? "eco-computation-marker-l9-top"
            : (tierLevel >= 2 ? "eco-computation-marker-l6-top" : "eco-computation-marker-l4-top");
        String markerBotClass = tierLevel >= 3 ? "eco-computation-marker-l9-bot"
            : (tierLevel >= 2 ? "eco-computation-marker-l6-bot" : "eco-computation-marker-l4-bot");

        // ---------------------------------------------------------------------
        // Row 1: Header (242 x 18) — C4/C6/C9 badge + 9px Title + Divider
        // ---------------------------------------------------------------------
        UIElement tierC = new UIElement().addClass("eco-computation-tier-c").layout(l -> l.width(13).height(18));
        UIElement tierDigit = new UIElement().addClass(tierDigitClass).layout(l -> l.width(13).height(18));
        UIElement tierBadge = EcoLayout.row(tierC, tierDigit)
            .layout(l -> l.width(28).height(18).marginLeft(2).gapColumn(2));

        TextElement titleLabel = new TextElement();
        titleLabel.setText("gui.neoecoae.computation.title", true);
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(2).width(142).height(10));

        TextElement networkBadgeLabel = new TextElement();
        networkBadgeLabel.addClass("eco-label-xs-right");
        networkBadgeLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(2).top(2).width(58).height(10));

        UIElement headerDivider = new UIElement()
            .addClass("eco-host-header-divider")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(8).width(204).height(10));
        headerDivider.setAllowHitTest(false);

        UIElement headerRight = new UIElement()
            .layout(l -> l.width(204).height(18).marginLeft(6))
            .addChildren(titleLabel, networkBadgeLabel, headerDivider);

        UIElement headerRow = EcoLayout.row(tierBadge, headerRight)
            .layout(l -> l.width(INNER_WIDTH).height(18));
        root.addChild(headerRow);

        // ---------------------------------------------------------------------
        // Row 2: Drive Bay Rack (242 x 58, marginTop 3)
        //   Outer-framed Host (22 x 40) + Seamless Conduits (18 x 38) + Outer-framed 11-Column Rack (202 x 58) = 242
        // ---------------------------------------------------------------------
        UIElement topMarker = new UIElement().addClass(markerTopClass).layout(l -> l.width(14).height(8));
        UIElement botMarker = new UIElement().addClass(markerBotClass).layout(l -> l.width(14).height(8));
        UIElement hostBlockIcon = new UIElement().layout(l -> l.width(16).height(16));
        hostBlockIcon.getStyle().backgroundTexture(new ItemStackTexture(hostBlockStack));
        hostBlockIcon.setAllowHitTest(false);

        UIElement hostBadge = EcoLayout.column(topMarker, hostBlockIcon, botMarker)
            .addClass("eco-host-icon-bg")
            .layout(l -> l.width(16).height(34).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        UIElement hostWell = EcoLayout.row(hostBadge)
            .addClass("eco-host-drive-well")
            .layout(l -> l.width(18).height(36));
        UIElement hostOuter = EcoLayout.row(hostWell)
            .addClass("eco-computation-well-outer")
            .layout(l -> l.width(22).height(40));
        hostOuter.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            event.hoverTooltips = HoverTooltips.create(
                hostBlockStack.getHoverName().copy().withStyle(ChatFormatting.WHITE),
                Component.translatable(
                    s.core().formed()
                        ? "gui.neoecoae.computation.host.status_formed"
                        : "gui.neoecoae.computation.host.status_unformed",
                    s.core().columnCount()
                ).withStyle(ChatFormatting.GRAY)
            );
        });

        UIElement conduits = new UIElement()
            .addClass("eco-computation-conduits")
            .layout(l -> l.width(18).height(38));
        conduits.setAllowHitTest(false);

        ItemResource previewCellRes = sampleCell.isEmpty() ? ItemResource.EMPTY : ItemResource.of(sampleCell);
        ResourceHandler<ItemResource> driveBayHandler = host != null
            ? new ResourceHandler<>() {
                private @Nullable EcoComputationDriveBlockEntity resolveDrive(int slotIndex) {
                    int row = slotIndex / DRIVE_COLS;
                    int col = slotIndex % DRIVE_COLS;
                    int logicalCol = host.isMirrored() ? (DRIVE_COLS - 1 - col) : col;
                    List<EcoComputationDriveBlockEntity> list = row == 0 ? host.upperDrives() : host.lowerDrives();
                    return logicalCol >= 0 && logicalCol < list.size() ? list.get(logicalCol) : null;
                }

                @Override
                public int size() {
                    return DRIVE_SLOTS;
                }

                @Override
                public ItemResource getResource(int index) {
                    EcoComputationDriveBlockEntity drive = resolveDrive(index);
                    return drive == null ? ItemResource.EMPTY : drive.cellHandler().getResource(0);
                }

                @Override
                public long getAmountAsLong(int index) {
                    EcoComputationDriveBlockEntity drive = resolveDrive(index);
                    return drive == null ? 0L : drive.cellHandler().getAmountAsLong(0);
                }

                @Override
                public long getCapacityAsLong(int index, ItemResource resource) {
                    return resolveDrive(index) == null ? 0L : 1L;
                }

                @Override
                public boolean isValid(int index, ItemResource resource) {
                    EcoComputationDriveBlockEntity drive = resolveDrive(index);
                    return drive != null && !resource.isEmpty() && IEcoComputationCellItem.of(resource.toStack(1)) != null;
                }

                @Override
                public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    EcoComputationDriveBlockEntity drive = resolveDrive(index);
                    return drive == null ? 0 : drive.cellHandler().insert(0, resource, amount, transaction);
                }

                @Override
                public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    EcoComputationDriveBlockEntity drive = resolveDrive(index);
                    return drive == null ? 0 : drive.cellHandler().extract(0, resource, amount, transaction);
                }
            }
            : new ResourceHandler<>() {
                private boolean activeSlot(int index) {
                    int col = index % DRIVE_COLS;
                    return col < snapshotRef.get().core().columnCount() && !previewCellRes.isEmpty();
                }

                @Override
                public int size() {
                    return DRIVE_SLOTS;
                }

                @Override
                public ItemResource getResource(int index) {
                    return activeSlot(index) ? previewCellRes : ItemResource.EMPTY;
                }

                @Override
                public long getAmountAsLong(int index) {
                    return activeSlot(index) ? 1L : 0L;
                }

                @Override
                public long getCapacityAsLong(int index, ItemResource resource) {
                    return 1L;
                }

                @Override
                public boolean isValid(int index, ItemResource resource) {
                    return false;
                }

                @Override
                public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    return 0;
                }

                @Override
                public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    return 0;
                }
            };

        List<ColumnView> columnViews = new ArrayList<>(DRIVE_COLS);
        UIElement columnsRow = EcoLayout.row()
            .layout(l -> l.width(198).height(54).gapColumn(0));
        for (int c = 0; c < DRIVE_COLS; c++) {
            final int colIdx = c;
            UIElement colArt = new UIElement()
                .addClass("eco-computation-col-absent")
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(16).height(52));
            colArt.setAllowHitTest(false);

            ItemSlot upperSlot = new ItemSlot(new ItemResourceHandlerSlot(driveBayHandler, colIdx));
            upperSlot.addClass("eco-computation-drive-slot");
            upperSlot.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(18).height(18));

            UIElement upperGlyph = new UIElement()
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(4).top(18).width(10).height(5).display(TaffyDisplay.NONE));
            upperGlyph.setAllowHitTest(false);

            UIElement coreGlyph = new UIElement()
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(4).top(24).width(10).height(6).display(TaffyDisplay.NONE));
            coreGlyph.setAllowHitTest(false);

            UIElement lowerGlyph = new UIElement()
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(4).top(31).width(10).height(6).display(TaffyDisplay.NONE));
            lowerGlyph.setAllowHitTest(false);

            ItemSlot lowerSlot = new ItemSlot(new ItemResourceHandlerSlot(driveBayHandler, DRIVE_COLS + colIdx));
            lowerSlot.addClass("eco-computation-drive-slot");
            lowerSlot.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(36).width(18).height(18));

            UIElement colBox = new UIElement()
                .layout(l -> l.width(18).height(54))
                .addChildren(colArt, upperGlyph, coreGlyph, lowerGlyph, upperSlot, lowerSlot);
            columnsRow.addChild(colBox);
            columnViews.add(new ColumnView(colArt, upperSlot, lowerSlot, upperGlyph, coreGlyph, lowerGlyph));
        }

        UIElement driveBayWell = EcoLayout.row(columnsRow)
            .addClass("eco-computation-drive-well")
            .layout(l -> l.width(198).height(54));
        UIElement driveBayOuter = EcoLayout.row(driveBayWell)
            .addClass("eco-computation-well-outer")
            .layout(l -> l.width(202).height(RACK_HEIGHT));

        UIElement rackRow = EcoLayout.row(hostOuter, conduits, driveBayOuter)
            .layout(l -> l.width(INNER_WIDTH).height(RACK_HEIGHT).marginTop(3).alignItems(AlignItems.CENTER));
        root.addChild(rackRow);

        // ---------------------------------------------------------------------
        // Row 3: Middle Section Headings (242 x 9, marginTop 3)
        //   Controls (70) + ml 4 + CPU (54) + ml 3 + Threads (54) + ml 3 + Parallel (54) = 242
        // ---------------------------------------------------------------------
        TextElement controlsHdr = sectionHeading("gui.neoecoae.computation.ui.controls", CONTROLS_WIDTH);
        TextElement cpuHdr = sectionHeading("gui.neoecoae.computation.ui.cpu", STAT_CARD_WIDTH);
        cpuHdr.layout(l -> l.marginLeft(4));
        TextElement thrHdr = sectionHeading("gui.neoecoae.computation.ui.threads", STAT_CARD_WIDTH);
        thrHdr.layout(l -> l.marginLeft(3));
        TextElement parHdr = sectionHeading("gui.neoecoae.computation.ui.parallel", STAT_CARD_WIDTH);
        parHdr.layout(l -> l.marginLeft(3));

        UIElement headingsRow = EcoLayout.row(controlsHdr, cpuHdr, thrHdr, parHdr)
            .layout(l -> l.width(INNER_WIDTH).height(9).marginTop(3));
        root.addChild(headingsRow);

        // ---------------------------------------------------------------------
        // Row 4: Middle Controls & 3 Stat Cards (242 x 43, marginTop 1)
        // ---------------------------------------------------------------------
        TextElement depthLbl = tinyCenteredLabel("gui.neoecoae.computation.ui.switch.depth", 22);
        depthLbl.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(4));
        TextElement cycleLbl = tinyCenteredLabel("gui.neoecoae.computation.ui.switch.cycle", 22);
        cycleLbl.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(24).top(4));
        TextElement fastLbl = tinyCenteredLabel("gui.neoecoae.computation.ui.switch.fast", 22);
        fastLbl.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(47).top(4));

        Button depthToggle = createVerticalSwitch(
            () -> snapshotRef.get().core().allowSubstitutions(),
            "depth",
            onToggleDepth
        );
        depthToggle.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(4).top(14).width(15).height(26));

        Button cycleToggle = createVerticalSwitch(
            () -> snapshotRef.get().core().cyclePlanning(),
            "cycle",
            onToggleCycle
        );
        cycleToggle.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(27).top(14).width(15).height(26));

        Button fastToggle = createVerticalSwitch(
            () -> snapshotRef.get().core().fastPlanner(),
            "fast",
            onToggleFast
        );
        fastToggle.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(50).top(14).width(15).height(26));

        UIElement controlsCard = new UIElement()
            .addClass("eco-computation-controls-bg")
            .layout(l -> l.width(CONTROLS_WIDTH).height(MIDDLE_HEIGHT))
            .addChildren(depthLbl, cycleLbl, fastLbl, depthToggle, cycleToggle, fastToggle);

        // Card 1: CPU Memory (54 x 43)
        StatRow cpuRow1 = statRow("gui.neoecoae.computation.ui.stat.used");
        StatRow cpuRow2 = statRow("gui.neoecoae.computation.ui.stat.cap");
        StatRow cpuRow3 = statRow("gui.neoecoae.computation.ui.stat.free");
        UIElement cpuBarFill = new UIElement().addClass("eco-crafting-bar-blue").layout(l -> l.width(0).height(7));
        UIElement cpuCard = buildStatCard(cpuRow1, cpuRow2, cpuRow3, cpuBarFill, 4);
        cpuCard.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            boolean endgame = s.core().endgameActive();
            long used = s.capacity().usedBytes();
            long total = s.capacity().totalBytes();
            double ratio = endgame ? 1.0D : (total <= 0L ? 0.0D : Math.clamp((double) used / (double) total, 0.0D, 1.0D));
            Badge badge = endgame
                ? Badge.purple(Component.literal("∞"))
                : (ratio >= 0.85D
                    ? Badge.warn(Component.literal(EcoHostFormat.percent(ratio)))
                    : Badge.info(Component.literal(EcoHostFormat.percent(ratio))));
            event.hoverTooltips = EcoTooltip.builder()
                .header(Component.translatable("gui.neoecoae.computation.ui.storage"), badge)
                .progressBar(ratio, 0xFF63C5FF, 0xFF296CE0)
                .divider()
                .kv(Component.translatable("gui.neoecoae.tooltip.used"), EcoHostFormat.compactBinaryBytes(used), EcoTooltip.COLOR_CYAN)
                .kv(Component.translatable("gui.neoecoae.tooltip.limit"), endgame ? "∞" : EcoHostFormat.compactBinaryBytes(total), EcoTooltip.COLOR_VALUE)
                .kv(Component.translatable("gui.neoecoae.tooltip.free"), endgame ? "∞" : EcoHostFormat.compactBinaryBytes(s.capacity().availableBytes()), EcoTooltip.COLOR_GREEN)
                .toHoverTooltips();
        });

        // Card 2: Threads (54 x 43)
        StatRow thrRow1 = statRow("gui.neoecoae.computation.ui.stat.run");
        StatRow thrRow2 = statRow("gui.neoecoae.computation.ui.stat.tot");
        StatRow thrRow3 = statRow("gui.neoecoae.computation.ui.stat.free");
        UIElement thrBarFill = new UIElement().addClass("eco-computation-bar-purple").layout(l -> l.width(0).height(7));
        UIElement thrCard = buildStatCard(thrRow1, thrRow2, thrRow3, thrBarFill, 3);
        thrCard.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            boolean endgame = s.core().endgameActive();
            int active = s.capacity().activeThreads();
            int max = s.capacity().maxThreads();
            double ratio = endgame ? 1.0D : (max <= 0 ? 0.0D : Math.clamp((double) active / (double) max, 0.0D, 1.0D));
            Badge badge = endgame
                ? Badge.purple(Component.literal("∞"))
                : Badge.purple(Component.literal(active + "/" + max));
            event.hoverTooltips = EcoTooltip.builder()
                .header(Component.translatable("gui.neoecoae.computation.ui.threads"), badge)
                .progressBar(ratio, 0xFFC59CFF, 0xFF7A42D4)
                .divider()
                .kv(Component.translatable("gui.neoecoae.tooltip.running"), EcoHostFormat.fullNumber(active), EcoTooltip.COLOR_PURPLE)
                .kv(Component.translatable("gui.neoecoae.tooltip.limit"), endgame ? "∞" : EcoHostFormat.fullNumber(max), EcoTooltip.COLOR_VALUE)
                .kv(Component.translatable("gui.neoecoae.tooltip.free"), endgame ? "∞" : EcoHostFormat.fullNumber(Math.max(0, max - active)), EcoTooltip.COLOR_GREEN)
                .toHoverTooltips();
        });

        // Card 3: Parallel (54 x 43)
        StatRow parRow1 = statRow("gui.neoecoae.computation.ui.stat.par");
        StatRow parRow2 = statRow("gui.neoecoae.computation.ui.stat.mult");
        StatRow parRow3 = statRow("gui.neoecoae.computation.ui.stat.thr");
        UIElement parBarFill = new UIElement().addClass("eco-crafting-bar-pink").layout(l -> l.width(0).height(7));
        UIElement parCard = buildStatCard(parRow1, parRow2, parRow3, parBarFill, 3);
        parCard.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            boolean endgame = s.core().endgameActive();
            int cop = s.capacity().coProcessors();
            int full = s.capacity().fullCoProcessors();
            int mult = Math.max(1, s.core().networkMultiplier());
            double ratio = endgame ? 1.0D : (full <= 0 ? 0.0D : Math.clamp((double) cop / (double) full, 0.0D, 1.0D));
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.computation.ui.parallel"),
                    endgame ? Badge.purple(Component.literal("∞")) : Badge.warn(Component.literal("x" + mult))
                )
                .progressBar(ratio, 0xFFFA8CD8, 0xFFC23596)
                .divider()
                .kv(Component.translatable("gui.neoecoae.computation.ui.parallel"), endgame ? "∞" : EcoHostFormat.fullNumber(cop), EcoTooltip.COLOR_PINK)
                .kv(Component.translatable("gui.neoecoae.tooltip.limit"), endgame ? "∞" : EcoHostFormat.fullNumber(full), EcoTooltip.COLOR_VALUE)
                .kv(Component.translatable("gui.neoecoae.tooltip.multiplier"), "x" + mult, EcoTooltip.COLOR_AMBER)
                .toHoverTooltips();
        });

        UIElement middleRow = EcoLayout.row(controlsCard, cpuCard, thrCard, parCard)
            .layout(l -> l.width(INNER_WIDTH).height(MIDDLE_HEIGHT).marginTop(1));
        root.addChild(middleRow);

        // ---------------------------------------------------------------------
        // Row 5: Bottom Row (242 x 76, marginTop 5)
        //   Player Inventory (162 x 76) + Status Card (76 x 76, ml 4)
        // ---------------------------------------------------------------------
        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(
            player != null ? player.getInventory() : null,
            null
        );
        playerInv.hotbar.layout(l -> l.marginTop(4));

        // Status Row 1: Connection + Net Channel
        UIElement statusConnOverlay = new UIElement()
            .layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement statusConnSocket = EcoLayout.row(statusConnOverlay)
            .addClass("eco-computation-socket-conn-idle")
            .layout(l -> l.width(16).height(16).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        TextElement statusConnLine1 = statusLine(50);
        TextElement statusConnLine2 = statusLine(50);
        UIElement statusRow1 = EcoLayout.row(
            statusConnSocket,
            EcoLayout.column(statusConnLine1, statusConnLine2).layout(l -> l.width(50).height(18).marginLeft(4).gapRow(1))
        ).layout(l -> l.width(74).height(24).paddingHorizontal(2).alignItems(AlignItems.CENTER));

        // Status Row 2: 3 Horizontal Sockets (Depth / Cycle / Fast)
        UIElement statusDepthOverlay = new UIElement().layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement statusDepthSocket = EcoLayout.row(statusDepthOverlay)
            .addClass("eco-computation-socket-depth-idle")
            .layout(l -> l.width(16).height(16).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        attachSwitchStatusTooltip(statusDepthSocket, () -> snapshotRef.get().core().allowSubstitutions(), "depth");

        UIElement statusCycleOverlay = new UIElement().layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement statusCycleSocket = EcoLayout.row(statusCycleOverlay)
            .addClass("eco-computation-socket-cycle-idle")
            .layout(l -> l.width(16).height(16).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        attachSwitchStatusTooltip(statusCycleSocket, () -> snapshotRef.get().core().cyclePlanning(), "cycle");

        UIElement statusFastOverlay = new UIElement().layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement statusFastSocket = EcoLayout.row(statusFastOverlay)
            .addClass("eco-computation-socket-fast-idle")
            .layout(l -> l.width(16).height(16).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        attachSwitchStatusTooltip(statusFastSocket, () -> snapshotRef.get().core().fastPlanner(), "fast");

        UIElement statusRow2 = EcoLayout.row(statusDepthSocket, statusCycleSocket, statusFastSocket)
            .layout(l -> l.width(74).height(24).paddingHorizontal(2)
                .justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));

        // Status Row 3: Network Switch + Multiplier
        UIElement statusSwOverlay = new UIElement()
            .layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement statusSwSocket = EcoLayout.row(statusSwOverlay)
            .addClass("eco-computation-socket-switch-idle")
            .layout(l -> l.width(16).height(16).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        TextElement statusSwLine1 = statusLine(50);
        TextElement statusSwLine2 = statusLine(50);
        UIElement statusRow3 = EcoLayout.row(
            statusSwSocket,
            EcoLayout.column(statusSwLine1, statusSwLine2).layout(l -> l.width(50).height(18).marginLeft(4).gapRow(1))
        ).layout(l -> l.width(74).height(24).paddingHorizontal(2).alignItems(AlignItems.CENTER));

        UIElement statusDiv1 = new UIElement().addClass("eco-status-divider").layout(l -> l.width(74).height(1));
        UIElement statusDiv2 = new UIElement().addClass("eco-status-divider").layout(l -> l.width(74).height(1));

        UIElement statusPanel = EcoLayout.column(statusRow1, statusDiv1, statusRow2, statusDiv2, statusRow3)
            .addClass("eco-status-panel")
            .layout(l -> l.width(76).height(76).marginLeft(4));

        UIElement bottomRow = EcoLayout.row(playerInv, statusPanel)
            .layout(l -> l.width(INNER_WIDTH).height(76).marginTop(5));
        root.addChild(bottomRow);

        // ---------------------------------------------------------------------
        // Right-Docked Processor / Active CPU Jobs Side Drawer (90 x 166 at left 251)
        // ---------------------------------------------------------------------
        int[] jobScroll = {0};
        TextElement drawerHeader = new TextElement();
        drawerHeader.setText(Component.translatable("gui.neoecoae.computation.ui.processors_header", 0));
        drawerHeader.addClass("eco-title");
        drawerHeader.layout(l -> l.width(78).height(10));

        List<DrawerJobSlot> jobSlots = new ArrayList<>(VISIBLE_JOB_ROWS);
        UIElement drawerListCol = EcoLayout.column()
            .addClass("eco-task-viewport")
            .layout(l -> l.width(69).height(139));
        for (int r = 0; r < VISIBLE_JOB_ROWS; r++) {
            if (r > 0) {
                drawerListCol.addChild(new UIElement().addClass("eco-task-row-divider").layout(l -> l.width(67).height(1)));
            }
            DrawerJobSlot slotView = new DrawerJobSlot(onToggleJobSuspend, onCancelJob);
            jobSlots.add(slotView);
            drawerListCol.addChild(slotView.row);
        }

        UIElement drawerThumb = new UIElement()
            .addClass("eco-scrollbar-thumb")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(6).height(139));
        UIElement drawerScrollTrack = new UIElement()
            .addClass("eco-scrollbar-track")
            .layout(l -> l.width(6).height(139).marginLeft(3))
            .addChild(drawerThumb);

        UIElement drawerBody = EcoLayout.row(drawerListCol, drawerScrollTrack)
            .layout(l -> l.width(78).height(139).marginTop(3));

        UIElement cpuDrawer = EcoLayout.column(drawerHeader, drawerBody)
            .addClass("eco-computation-cpu-drawer")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE)
                .left(PANEL_WIDTH - 2).top(0).width(DRAWER_WIDTH).height(DRAWER_HEIGHT).display(TaffyDisplay.NONE));

        Runnable refreshDrawer = () -> {
            List<ActiveJobInfo> jobs = snapshotRef.get().jobs();
            drawerHeader.setText(Component.translatable("gui.neoecoae.computation.ui.processors_header", jobs.size()));
            int maxScroll = Math.max(0, jobs.size() - VISIBLE_JOB_ROWS);
            jobScroll[0] = Math.clamp(jobScroll[0], 0, maxScroll);
            for (int i = 0; i < VISIBLE_JOB_ROWS; i++) {
                int idx = jobScroll[0] + i;
                if (idx < jobs.size()) {
                    jobSlots.get(i).show(jobs.get(idx));
                } else {
                    jobSlots.get(i).clear();
                }
            }
            int trackH = 139;
            if (maxScroll == 0) {
                drawerThumb.layout(l -> l.top(0).height(trackH));
            } else {
                int thumbH = Math.max(16, Math.round(trackH * ((float) VISIBLE_JOB_ROWS / (float) jobs.size())));
                int thumbTop = Math.round((trackH - thumbH) * ((float) jobScroll[0] / (float) maxScroll));
                drawerThumb.layout(l -> l.top(thumbTop).height(thumbH));
            }
        };

        cpuDrawer.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            int maxScroll = Math.max(0, snapshotRef.get().jobs().size() - VISIBLE_JOB_ROWS);
            if (maxScroll > 0 && event.deltaY != 0) {
                jobScroll[0] = Math.clamp(jobScroll[0] + (event.deltaY > 0 ? -1 : 1), 0, maxScroll);
                refreshDrawer.run();
                event.stopPropagation();
            }
        });

        // ---------------------------------------------------------------------
        // Floating Multiblock Builder + Left Side Toolbar + Right Status Info Tab
        // ---------------------------------------------------------------------
        UIElement rightInfoTab = EcoSideBar.rightInfoTab(() -> {
            HostSnapshot s = snapshotRef.get();
            List<Component> lines = new ArrayList<>();
            if (s.core().endgameActive()) {
                lines.add(Component.translatable("gui.neoecoae.computation.status.endgame_active")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else {
                lines.add(Component.translatable(
                    s.core().formed()
                        ? "gui.neoecoae.computation.host.status_formed"
                        : "gui.neoecoae.computation.host.status_unformed",
                    s.core().columnCount()
                ).withStyle(ChatFormatting.WHITE));
                lines.add(Component.translatable("gui.neoecoae.computation.status.endgame_hint")
                    .withStyle(ChatFormatting.GRAY));
            }
            return lines;
        });

        UIElement builderWindow = (host != null && player != null)
            ? EcoBuildPanel.createFloatingWindow(
                Component.translatable("gui.neoecoae.builder.title"),
                player,
                host.getBlockPos(),
                host::frontFacing,
                buildVariantsFor(host),
                () -> {
                    if (host.getLevel() instanceof ServerLevel serverLevel) {
                        host.recheckStructure(serverLevel);
                    }
                }
            )
            : null;

        Button builderBtn = EcoSideBar.createIconButton("eco-icon-builder");
        Button jobsBtn = EcoSideBar.createIconButton("eco-icon-cpu-selector-closed");

        builderBtn.setOnClick(e -> {
            if (builderWindow != null) {
                boolean open = builderWindow.isDisplayed();
                builderWindow.layout(l -> l.display(open ? TaffyDisplay.NONE : TaffyDisplay.FLEX));
            }
        });
        builderBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.builder.title").withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.computation.builder_hint").withStyle(ChatFormatting.GRAY)
        ));

        Button modeBtn = new Button().noText();
        modeBtn.addClass("eco-toolbar-btn");
        UIElement modeIconAny = new UIElement()
            .addClass("eco-icon-layer")
            .addClass("eco-icon-ae2-craft-hammer")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(16).height(16));
        modeIconAny.setAllowHitTest(false);
        UIElement modeIconPlayer = new UIElement()
            .addClass("eco-icon-layer")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(16).height(16).display(TaffyDisplay.NONE));
        modeIconPlayer.getStyle().backgroundTexture(new ItemStackTexture(AEParts.TERMINAL.stack()));
        modeIconPlayer.setAllowHitTest(false);
        UIElement modeIconMachine = new UIElement()
            .addClass("eco-icon-layer")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(16).height(16).display(TaffyDisplay.NONE));
        modeIconMachine.getStyle().backgroundTexture(new ItemStackTexture(AEParts.EXPORT_BUS.stack()));
        modeIconMachine.setAllowHitTest(false);
        modeBtn.addChildren(modeIconAny, modeIconPlayer, modeIconMachine);
        modeBtn.addEventListener(UIEvents.MOUSE_ENTER, e -> {
            modeIconAny.layout(l -> l.top(2));
            modeIconPlayer.layout(l -> l.top(2));
            modeIconMachine.layout(l -> l.top(2));
        });
        modeBtn.addEventListener(UIEvents.MOUSE_LEAVE, e -> {
            modeIconAny.layout(l -> l.top(1));
            modeIconPlayer.layout(l -> l.top(1));
            modeIconMachine.layout(l -> l.top(1));
        });
        modeBtn.setOnClick(e -> {
            if (e.button == 0) {
                onCycleMode.run();
            }
        });
        modeBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            event.hoverTooltips = HoverTooltips.create(
                ButtonToolTips.CpuSelectionMode.text().withStyle(ChatFormatting.WHITE),
                selectionModeTooltip(s.core().selectionModeOrdinal()).withStyle(ChatFormatting.GRAY)
            );
        });

        Button freqBtn = EcoSideBar.createIconButton("eco-icon-priority");
        freqBtn.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            if (e.button == 0) {
                onAdjustFreq.accept(1);
                e.hasHandler = true;
                e.stopImmediatePropagation();
            } else if (e.button == 1) {
                onAdjustFreq.accept(-1);
                e.hasHandler = true;
                e.stopImmediatePropagation();
            }
        });
        freqBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            event.hoverTooltips = HoverTooltips.create(
                Component.translatable("gui.neoecoae.crafting.frequency", s.core().networkFrequency())
                    .withStyle(ChatFormatting.WHITE),
                Component.translatable("gui.neoecoae.crafting.frequency_hint").withStyle(ChatFormatting.GRAY)
            );
        });

        jobsBtn.setOnClick(e -> {
            boolean show = !cpuDrawer.isDisplayed();
            cpuDrawer.layout(l -> l.display(show ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            rightInfoTab.layout(l -> l.display(show ? TaffyDisplay.NONE : TaffyDisplay.FLEX));
            UIElement icon = EcoSideBar.iconChild(jobsBtn);
            setClassGroup(
                icon,
                show ? "eco-icon-cpu-selector-open" : "eco-icon-cpu-selector-closed",
                "eco-icon-cpu-selector-closed",
                "eco-icon-cpu-selector-open"
            );
            if (show) {
                refreshDrawer.run();
            }
        });
        jobsBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.computation.ui.jobs_toggle").withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.computation.ui.jobs_toggle_hint").withStyle(ChatFormatting.GRAY)
        ));

        Button guideBtn = player != null
            ? EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/computation_system.md")
            : EcoSideBar.createGuideButton();
        root.addChild(EcoSideBar.leftButtons(List.of(
            guideBtn,
            builderBtn,
            modeBtn,
            freqBtn,
            jobsBtn
        )));
        if (builderWindow != null) {
            root.addChild(builderWindow);
        }
        root.addChild(rightInfoTab);
        root.addChild(cpuDrawer);

        // ---------------------------------------------------------------------
        // Live Snapshot Refresh + Open-UI Binding
        // ---------------------------------------------------------------------
        Runnable applySnapshot = () -> {
            HostSnapshot s = snapshotRef.get();
            var core = s.core();
            var cap = s.capacity();

            if (!core.formed()) {
                networkBadgeLabel.setText(Component.translatable("gui.neoecoae.crafting.ui.unformed_short"));
            } else if (core.endgameActive()) {
                networkBadgeLabel.setText(Component.literal("∞ ENDGAME").withColor(COLOR_PINK));
            } else if (core.networkMultiplier() > 1) {
                networkBadgeLabel.setText(Component.literal("x" + core.networkMultiplier() + " CH" + core.networkFrequency()));
            } else {
                networkBadgeLabel.setText(Component.empty());
            }

            // 11-column drive bay active/absent visuals + per-column core tier glyphs
            int cols = core.formed() ? Math.min(DRIVE_COLS, core.columnCount()) : 0;
            List<ColumnInfo> colInfos = s.columns();
            for (int c = 0; c < DRIVE_COLS; c++) {
                int logicalCol = core.mirrored() ? (DRIVE_COLS - 1 - c) : c;
                boolean active = logicalCol >= 0 && logicalCol < cols;
                ColumnInfo info = active && logicalCol < colInfos.size() ? colInfos.get(logicalCol) : null;
                columnViews.get(c).update(active, info);
            }

            // Controls toggle switches
            updateToggleClass(depthToggle, core.allowSubstitutions());
            updateToggleClass(cycleToggle, core.cyclePlanning());
            updateToggleClass(fastToggle, core.fastPlanner());

            // Card 1: CPU Memory
            String usedMem = compactCardBytes(cap.usedBytes());
            String totMem = core.endgameActive() ? "∞" : compactCardBytes(cap.totalBytes());
            String freeMem = core.endgameActive() ? "∞" : compactCardBytes(cap.availableBytes());
            cpuRow1.value.setText(Component.literal(usedMem).withColor(COLOR_BLUE));
            cpuRow2.value.setText(Component.literal(totMem).withColor(COLOR_TEXT));
            cpuRow3.value.setText(Component.literal(freeMem)
                .withColor(cap.availableBytes() == 0L && cap.totalBytes() > 0L ? COLOR_WARN : COLOR_GREEN));
            double memRatio = core.endgameActive() || cap.totalBytes() <= 0L
                ? 0.0D
                : Math.clamp((double) cap.usedBytes() / (double) cap.totalBytes(), 0.0D, 1.0D);
            cpuBarFill.layout(l -> l.width(core.formed() ? Math.round((float) (BAR_INNER_WIDTH * memRatio)) : 0));

            // Card 2: Threads
            String maxThr = core.endgameActive() ? "∞" : EcoHostFormat.compactAmount(cap.maxThreads());
            String freeThr = core.endgameActive()
                ? "∞"
                : EcoHostFormat.compactAmount(Math.max(0, cap.maxThreads() - cap.activeThreads()));
            thrRow1.value.setText(Component.literal(EcoHostFormat.compactAmount(cap.activeThreads())).withColor(COLOR_PURPLE));
            thrRow2.value.setText(Component.literal(maxThr).withColor(COLOR_TEXT));
            thrRow3.value.setText(Component.literal(freeThr)
                .withColor(cap.maxThreads() > 0 && cap.activeThreads() >= cap.maxThreads() ? COLOR_WARN : COLOR_GREEN));
            double thrRatio = core.endgameActive() || cap.maxThreads() <= 0
                ? 0.0D
                : Math.clamp((double) cap.activeThreads() / (double) cap.maxThreads(), 0.0D, 1.0D);
            thrBarFill.layout(l -> l.width(core.formed() ? Math.round((float) (BAR_INNER_WIDTH * thrRatio)) : 0));

            // Card 3: Parallel
            String copStr = core.endgameActive() ? "∞" : EcoHostFormat.compactAmount(cap.coProcessors());
            parRow1.value.setText(Component.literal(copStr).withColor(COLOR_PINK));
            parRow2.value.setText(Component.literal("x" + Math.max(1, core.networkMultiplier()))
                .withColor(core.networkMultiplier() > 1 ? COLOR_WARN : COLOR_TEXT));
            parRow3.value.setText(Component.literal(maxThr).withColor(COLOR_TEXT));
            double parRatio = core.endgameActive()
                ? 1.0D
                : (cap.fullCoProcessors() <= 0 ? 0.0D : Math.clamp((double) cap.coProcessors() / (double) cap.fullCoProcessors(), 0.0D, 1.0D));
            parBarFill.layout(l -> l.width(core.formed() ? Math.round((float) (BAR_INNER_WIDTH * parRatio)) : 0));

            // Update CPU selection mode toolbar icon
            CpuSelectionMode mode = resolveSelectionMode(core.selectionModeOrdinal());
            modeIconAny.layout(l -> l.display(mode == CpuSelectionMode.ANY ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            modeIconPlayer.layout(l -> l.display(mode == CpuSelectionMode.PLAYER_ONLY ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            modeIconMachine.layout(l -> l.display(mode == CpuSelectionMode.MACHINE_ONLY ? TaffyDisplay.FLEX : TaffyDisplay.NONE));

            // Status Card Row 1: Connection
            boolean connected = core.formed() && core.online();
            boolean endgame = core.endgameActive();
            updateStatusOverlay(
                statusConnOverlay,
                connected,
                endgame ? "eco-computation-status-conn-endgame" : "eco-computation-status-conn-on",
                "eco-computation-status-conn-on",
                "eco-computation-status-conn-endgame"
            );
            statusConnLine1.setText(Component.translatable(
                connected ? "gui.neoecoae.storage_interface.connected" : "gui.neoecoae.storage_interface.disconnected"
            ).withColor(connected ? COLOR_STATUS_ONLINE : COLOR_STATUS_OFFLINE));
            statusConnLine2.setText(Component.translatable(
                "gui.neoecoae.crafting.ui.network_channel_short", core.networkFrequency()
            ).withColor(COLOR_STATUS_CH));

            // Status Card Row 2: 3 Control Sockets
            updateStatusOverlay(
                statusDepthOverlay,
                connected && core.allowSubstitutions(),
                endgame ? "eco-computation-status-depth-endgame" : "eco-computation-status-depth-on",
                "eco-computation-status-depth-on",
                "eco-computation-status-depth-endgame"
            );
            updateStatusOverlay(
                statusCycleOverlay,
                connected && core.cyclePlanning(),
                endgame ? "eco-computation-status-cycle-endgame" : "eco-computation-status-cycle-on",
                "eco-computation-status-cycle-on",
                "eco-computation-status-cycle-endgame"
            );
            updateStatusOverlay(
                statusFastOverlay,
                connected && core.fastPlanner(),
                endgame ? "eco-computation-status-fast-endgame" : "eco-computation-status-fast-on",
                "eco-computation-status-fast-on",
                "eco-computation-status-fast-endgame"
            );

            // Status Card Row 3: Network Switch
            boolean swLit = connected && (core.networkMultiplier() > 1 || endgame);
            String swClass = endgame
                ? "eco-computation-status-switch-endgame"
                : (core.highEnergySwitches() > 0
                    ? "eco-computation-status-switch-he"
                    : "eco-computation-status-switch-normal");
            updateStatusOverlay(
                statusSwOverlay,
                swLit,
                swClass,
                "eco-computation-status-switch-normal",
                "eco-computation-status-switch-he",
                "eco-computation-status-switch-endgame"
            );
            if (core.normalSwitches() == 0 && core.highEnergySwitches() == 0) {
                statusSwLine1.setText(Component.translatable("gui.neoecoae.crafting.ui.switch_none"));
                statusSwLine2.setText(Component.literal("x" + Math.max(1, core.networkMultiplier())));
            } else {
                statusSwLine1.setText(Component.translatable("gui.neoecoae.crafting.ui.switch_normal_short", core.normalSwitches())
                    .withColor(endgame ? COLOR_PINK : COLOR_STATUS_CH));
                statusSwLine2.setText(Component.translatable("gui.neoecoae.crafting.ui.switch_he_short", core.highEnergySwitches())
                    .withColor(COLOR_STATUS_HE));
            }

            // Side drawer list
            refreshDrawer.run();
        };

        applyRef[0] = applySnapshot;
        if (host != null) {
            BindableValue<HostSnapshot> snapshotBind = new BindableValue<>(initial);
            snapshotBind.setDisplay(false);
            snapshotBind.bind(DataBindingBuilder.create(host::snapshotHost, v -> {})
                .syncType(HostSnapshot.class)
                .s2cStrategy(SyncStrategy.CHANGED_PERIODIC)
                .build());
            snapshotBind.registerValueListener(next -> {
                if (next != null) {
                    snapshotRef.set(next);
                    applySnapshot.run();
                }
            });
            root.addChild(snapshotBind);
        }

        applySnapshot.run();
        return root;
    }

    private static HostSnapshot previewToggleSwitch(HostSnapshot s, int which) {
        var c = s.core();
        boolean depth = which == 0 ? !c.allowSubstitutions() : c.allowSubstitutions();
        boolean cycle = which == 1 ? !c.cyclePlanning() : c.cyclePlanning();
        boolean fast = which == 2 ? !c.fastPlanner() : c.fastPlanner();
        return new HostSnapshot(
            new EcoComputationSystemBlockEntity.CoreMetrics(
                c.formed(), c.mirrored(), c.online(), c.endgameActive(),
                depth, cycle, fast,
                c.networkFrequency(), c.networkMultiplier(),
                c.normalSwitches(), c.highEnergySwitches(),
                c.selectionModeOrdinal(), c.columnCount()
            ),
            s.capacity(),
            s.endgameBlockers(),
            s.jobs(),
            s.columns()
        );
    }

    private static HostSnapshot previewCycleMode(HostSnapshot s) {
        var c = s.core();
        int nextMode = (c.selectionModeOrdinal() + 1) % 3;
        return new HostSnapshot(
            new EcoComputationSystemBlockEntity.CoreMetrics(
                c.formed(), c.mirrored(), c.online(), c.endgameActive(),
                c.allowSubstitutions(), c.cyclePlanning(), c.fastPlanner(),
                c.networkFrequency(), c.networkMultiplier(),
                c.normalSwitches(), c.highEnergySwitches(),
                nextMode, c.columnCount()
            ),
            s.capacity(),
            s.endgameBlockers(),
            s.jobs(),
            s.columns()
        );
    }

    private static HostSnapshot previewAdjustFreq(HostSnapshot s, int delta) {
        var c = s.core();
        int nextFreq = EcoCraftingFrequency.normalize(c.networkFrequency() + delta);
        return new HostSnapshot(
            new EcoComputationSystemBlockEntity.CoreMetrics(
                c.formed(), c.mirrored(), c.online(), c.endgameActive(),
                c.allowSubstitutions(), c.cyclePlanning(), c.fastPlanner(),
                nextFreq, c.networkMultiplier(),
                c.normalSwitches(), c.highEnergySwitches(),
                c.selectionModeOrdinal(), c.columnCount()
            ),
            s.capacity(),
            s.endgameBlockers(),
            s.jobs(),
            s.columns()
        );
    }

    private static HostSnapshot previewToggleJobSuspend(HostSnapshot s, int index) {
        List<ActiveJobInfo> updated = new ArrayList<>(s.jobs().size());
        for (ActiveJobInfo job : s.jobs()) {
            if (job.index() == index) {
                updated.add(new ActiveJobInfo(
                    job.index(), job.outputItem(), job.outputAmount(),
                    job.startItems(), job.remainingItems(), job.reservedBytes(), !job.suspended(), job.cantStoreItems()
                ));
            } else {
                updated.add(job);
            }
        }
        return new HostSnapshot(s.core(), s.capacity(), s.endgameBlockers(), List.copyOf(updated), s.columns());
    }

    private static UIElement buildStatCard(
        StatRow r1,
        StatRow r2,
        StatRow r3,
        UIElement barFill,
        int marginLeft
    ) {
        UIElement barTrack = new UIElement()
            .addClass("eco-crafting-bar-track")
            .layout(l -> l.width(BAR_INNER_WIDTH).height(7))
            .addChild(barFill);
        UIElement barFrame = EcoLayout.row(barTrack)
            .addClass("eco-crafting-bar-frame")
            .layout(l -> l.width(BAR_INNER_WIDTH + 2).height(9).marginTop(7));
        return EcoLayout.column(r1.row, r2.row, r3.row, barFrame)
            .addClass("eco-computation-stat-card")
            .layout(l -> l.width(STAT_CARD_WIDTH).height(MIDDLE_HEIGHT).marginLeft(marginLeft)
                .gapRow(2).alignItems(AlignItems.CENTER));
    }

    private static StatRow statRow(String labelKey) {
        TextElement label = new TextElement();
        label.setText(labelKey, true);
        label.addClass("eco-label-xs-2xs");
        label.layout(l -> l.width(20).height(6));
        label.setOverflowVisible(false);

        TextElement value = new TextElement();
        value.addClass("eco-label-sm-2xs-right");
        value.layout(l -> l.width(28).height(6));
        value.setOverflowVisible(false);

        UIElement row = EcoLayout.row(label, value)
            .layout(l -> l.width(48).height(6).alignItems(AlignItems.CENTER));
        return new StatRow(row, value);
    }

    private static Button createVerticalSwitch(
        java.util.function.BooleanSupplier stateSupplier,
        String key,
        Runnable onToggle
    ) {
        Button btn = new Button().noText();
        btn.addClass("eco-toggle-switch");
        btn.addClass("eco-toggle-off");
        btn.setOnClick(e -> {
            if (e.button == 0) {
                onToggle.run();
            }
        });
        attachSwitchStatusTooltip(btn, stateSupplier, key);
        return btn;
    }

    private static void attachSwitchStatusTooltip(
        UIElement target,
        java.util.function.BooleanSupplier stateSupplier,
        String key
    ) {
        target.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            boolean on = stateSupplier.getAsBoolean();
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.computation.ui.switch." + key + "_title"),
                    on ? Badge.ok(Component.translatable("gui.neoecoae.computation.ui.switch.on"))
                        : Badge.muted(Component.translatable("gui.neoecoae.computation.ui.switch.off"))
                )
                .divider()
                .text(Component.translatable("gui.neoecoae.computation.ui.switch." + key + "_desc"), EcoTooltip.COLOR_LABEL)
                .toHoverTooltips();
        });
    }

    private static void updateToggleClass(Button btn, boolean on) {
        btn.removeClass(on ? "eco-toggle-off" : "eco-toggle-on");
        btn.addClass(on ? "eco-toggle-on" : "eco-toggle-off");
    }

    private static void updateStatusOverlay(UIElement el, boolean visible, String activeClass, String... allClasses) {
        if (!visible) {
            el.layout(l -> l.display(TaffyDisplay.NONE));
            return;
        }
        setClassGroup(el, activeClass, allClasses);
        el.layout(l -> l.display(TaffyDisplay.FLEX));
    }

    private static String compactCardBytes(long bytes) {
        return EcoHostFormat.compactBinaryBytes(bytes).replace(" ", "");
    }

    private static List<EcoBuildPanel.VariantOption> buildVariantsFor(EcoComputationSystemBlockEntity host) {
        if (host.tier().supportsFeature(EcoFeature.NETWORK_SWITCH)) {
            return List.of(
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.computation.builder.variant_standard"),
                    Component.translatable("gui.neoecoae.computation.builder.variant_standard_desc"),
                    () -> new ItemStack(ComputationContent.COMPUTATION_CASING.get()),
                    () -> ComputationStructures.computationSystem(host.tier())
                ),
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.computation.builder.variant_switch"),
                    Component.translatable("gui.neoecoae.computation.builder.variant_switch_desc"),
                    () -> new ItemStack(ComputationContent.COMPUTATION_NETWORK_SWITCH.get()),
                    ComputationStructures::computationSystemL9WithNormalSwitch
                ),
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.computation.builder.variant_he_switch"),
                    Component.translatable("gui.neoecoae.computation.builder.variant_he_switch_desc"),
                    () -> new ItemStack(ComputationContent.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH.get()),
                    ComputationStructures::computationSystemL9WithHighEnergySwitch
                )
            );
        }
        return List.of(new EcoBuildPanel.VariantOption(
            Component.translatable("gui.neoecoae.computation.builder.variant_standard"),
            () -> new ItemStack(ComputationContent.COMPUTATION_CASING.get()),
            () -> ComputationStructures.computationSystem(host.tier())
        ));
    }

    private static CpuSelectionMode resolveSelectionMode(int ordinal) {
        CpuSelectionMode[] values = CpuSelectionMode.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : CpuSelectionMode.ANY;
    }

    private static net.minecraft.network.chat.MutableComponent selectionModeTooltip(int ordinal) {
        return switch (resolveSelectionMode(ordinal)) {
            case PLAYER_ONLY -> ButtonToolTips.CpuSelectionModePlayersOnly.text();
            case MACHINE_ONLY -> ButtonToolTips.CpuSelectionModeAutomationOnly.text();
            default -> ButtonToolTips.CpuSelectionModeAny.text();
        };
    }

    private static TextElement sectionHeading(String key, int width) {
        TextElement label = new TextElement();
        label.setText(key, true);
        label.addClass("eco-label-sm");
        label.layout(l -> l.width(width).height(9));
        label.setOverflowVisible(false);
        return label;
    }

    private static TextElement tinyCenteredLabel(String key, int width) {
        TextElement label = new TextElement();
        label.setText(key, true);
        label.addClass("eco-label-sm-2xs-center");
        label.layout(l -> l.width(width).height(6));
        label.setOverflowVisible(false);
        return label;
    }

    private static TextElement statusLine(int width) {
        TextElement label = new TextElement();
        label.addClass("eco-label-sm");
        label.layout(l -> l.width(width).height(9));
        label.setOverflowVisible(false);
        return label;
    }

    private static void setClassGroup(UIElement el, String active, String... all) {
        for (String cls : all) {
            if (!cls.equals(active)) {
                el.removeClass(cls);
            }
        }
        el.addClass(active);
    }

    private record StatRow(UIElement row, TextElement value) {
    }

    private record ColumnView(
        UIElement box,
        ItemSlot upperSlot,
        ItemSlot lowerSlot,
        UIElement upperGlyph,
        UIElement coreGlyph,
        UIElement lowerGlyph
    ) {
        private void update(boolean active, @Nullable ColumnInfo info) {
            setClassGroup(
                box,
                active ? "eco-computation-col-active" : "eco-computation-col-absent",
                "eco-computation-col-active",
                "eco-computation-col-absent"
            );
            upperSlot.layout(l -> l.display(active ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            lowerSlot.layout(l -> l.display(active ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            upperSlot.setAllowHitTest(active);
            lowerSlot.setAllowHitTest(active);
            if (!active || info == null) {
                upperGlyph.layout(l -> l.display(TaffyDisplay.NONE));
                coreGlyph.layout(l -> l.display(TaffyDisplay.NONE));
                lowerGlyph.layout(l -> l.display(TaffyDisplay.NONE));
                return;
            }
            applyGlyph(upperGlyph, info.upperParallelTier(), "upper");
            applyGlyph(coreGlyph, info.threadingTier(), "core");
            applyGlyph(lowerGlyph, info.lowerParallelTier(), "lower");
        }

        private static void applyGlyph(UIElement el, int tierLevel, String kind) {
            if (tierLevel <= 0) {
                el.layout(l -> l.display(TaffyDisplay.NONE));
                return;
            }
            String tierSuffix = tierLevel >= 3 ? "l9" : (tierLevel >= 2 ? "l6" : "l4");
            String prefix = "eco-computation-glyph-" + kind + "-";
            setClassGroup(el, prefix + tierSuffix, prefix + "l4", prefix + "l6", prefix + "l9");
            el.layout(l -> l.display(TaffyDisplay.FLEX));
        }
    }

    private static final class DrawerJobSlot {
        private final UIElement row;
        private final UIElement iconEl;
        private final TextElement titleLabel;
        private final TextElement subLabel;
        private final UIElement progressFill;
        private @Nullable ActiveJobInfo currentInfo;

        private DrawerJobSlot(Consumer<Integer> onToggleSuspend, Consumer<Integer> onCancel) {
            this.iconEl = new UIElement()
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(52).top(6).width(12).height(12).display(TaffyDisplay.NONE));
            this.iconEl.setAllowHitTest(false);

            this.titleLabel = new TextElement();
            this.titleLabel.addClass("eco-label-xs-2xs");
            this.titleLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(2).width(61).height(6));
            this.titleLabel.setOverflowVisible(false);

            this.subLabel = new TextElement();
            this.subLabel.addClass("eco-label-xs-2xs");
            this.subLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(11).width(47).height(6));
            this.subLabel.setOverflowVisible(false);

            this.progressFill = new UIElement()
                .addClass("eco-cpu-drawer-progress")
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).bottom(1).width(0).height(1));
            this.progressFill.setAllowHitTest(false);

            this.row = new UIElement()
                .addClass("eco-cpu-drawer-row-empty")
                .layout(l -> l.width(67).height(22))
                .addChildren(titleLabel, subLabel, iconEl, progressFill);

            this.row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                ActiveJobInfo info = currentInfo;
                if (info == null) {
                    return;
                }
                if (e.button == 0) {
                    onToggleSuspend.accept(info.index());
                    e.hasHandler = true;
                    e.stopImmediatePropagation();
                } else if (e.button == 1) {
                    onCancel.accept(info.index());
                    e.hasHandler = true;
                    e.stopImmediatePropagation();
                }
            });
            this.row.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                ActiveJobInfo info = currentInfo;
                if (info == null) {
                    return;
                }
                long start = Math.max(0L, info.startItems());
                long done = Math.max(0L, start - info.remainingItems());
                double ratio = start <= 0L ? 0.0D : Math.clamp((double) done / (double) start, 0.0D, 1.0D);
                Component title = info.outputItem().isEmpty()
                    ? Component.literal("CPU #" + (info.index() + 1))
                    : info.outputItem().getHoverName();
                Badge badge = info.suspended()
                    ? Badge.warn(Component.translatable("gui.neoecoae.tooltip.paused"))
                    : Badge.info(Component.literal(EcoHostFormat.percent(ratio)));
                int barStart = info.suspended() ? 0xFFFFB85C : (info.cantStoreItems() ? 0xFFFF6B73 : 0xFF5EE39A);
                int barEnd = info.suspended() ? 0xFFC97B24 : (info.cantStoreItems() ? 0xFFC42B35 : 0xFF289E68);
                event.hoverTooltips = EcoTooltip.builder()
                    .header(title, badge)
                    .progressBar(ratio, barStart, barEnd)
                    .divider()
                    .kv(
                        Component.translatable("gui.neoecoae.tooltip.count"),
                        "×" + EcoHostFormat.fullNumber(info.outputAmount()),
                        EcoTooltip.COLOR_VALUE
                    )
                    .kv(
                        Component.translatable("gui.neoecoae.tooltip.progress"),
                        EcoHostFormat.compactAmount(done) + " / " + EcoHostFormat.compactAmount(start),
                        EcoTooltip.COLOR_GREEN
                    )
                    .kv(
                        Component.translatable("gui.neoecoae.computation.ui.storage"),
                        EcoHostFormat.compactBinaryBytes(info.reservedBytes()),
                        EcoTooltip.COLOR_CYAN
                    )
                    .divider()
                    .hint(Component.translatable("gui.neoecoae.computation.ui.job_controls_hint"))
                    .toHoverTooltips();
            });
        }

        private void show(ActiveJobInfo info) {
            this.currentInfo = info;
            setClassGroup(row, "eco-cpu-drawer-row", "eco-cpu-drawer-row", "eco-cpu-drawer-row-empty");
            iconEl.getStyle().backgroundTexture(new ItemStackTexture(info.outputItem()));
            iconEl.layout(l -> l.display(TaffyDisplay.FLEX));
            String title = info.outputItem().isEmpty()
                ? "CPU #" + (info.index() + 1)
                : info.outputItem().getHoverName().getString();
            titleLabel.setText(Component.literal(title).withColor(info.suspended() ? COLOR_WARN : COLOR_TEXT));
            long done = Math.max(0L, info.startItems() - info.remainingItems());
            int pct = info.startItems() <= 0L ? 0 : (int) Math.clamp(done * 100L / info.startItems(), 0L, 100L);
            subLabel.setText(Component.literal("×" + EcoHostFormat.compactAmount(info.outputAmount()) + " " + pct + "%")
                .withColor(COLOR_BLUE));
            int fillW = Math.round(65.0F * pct / 100.0F);
            progressFill.layout(l -> l.width(fillW));
        }

        private void clear() {
            this.currentInfo = null;
            setClassGroup(row, "eco-cpu-drawer-row-empty", "eco-cpu-drawer-row", "eco-cpu-drawer-row-empty");
            iconEl.layout(l -> l.display(TaffyDisplay.NONE));
            titleLabel.setText(Component.empty());
            subLabel.setText(Component.empty());
            progressFill.layout(l -> l.width(0));
        }
    }
}
