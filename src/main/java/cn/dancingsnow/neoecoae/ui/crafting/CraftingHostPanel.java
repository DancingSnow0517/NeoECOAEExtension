package cn.dancingsnow.neoecoae.ui.crafting;

import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity.HostSnapshot;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity.WorkerCellInfo;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.crafting.CraftingStructures;
import cn.dancingsnow.neoecoae.crafting.CraftingCapabilitySnapshot;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingFrequency;
import cn.dancingsnow.neoecoae.ui.kit.EcoBuildPanel;
import cn.dancingsnow.neoecoae.ui.kit.EcoFluidTank;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.lowdragmc.lowdraglib2.gui.slot.LocalSlot;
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
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Modular 253x214 ECO Crafting Subsystem Host dashboard composed exclusively from {@code ui/kit/}
 * widgets and {@code assets/neoecoae/lss/eco.lss} rules (zero monolithic background PNGs, zero
 * inline visual styling, strictly 9px pixel-grid font sizes).
 */
public final class CraftingHostPanel {
    public static final int PANEL_WIDTH = 253;
    public static final int PANEL_HEIGHT = 219;
    public static final int INNER_WIDTH = 242;
    public static final int RACK_HEIGHT = 40;
    public static final int WORKER_SLOTS = 11;
    public static final int MIDDLE_HEIGHT = 52;
    public static final int BAR_INNER_WIDTH = 48;
    public static final int ENERGY_INNER_HEIGHT = 50;

    private static final int COLOR_QUEUE_ACCENT = 0x1D66C2;
    private static final int COLOR_PARALLEL_ACCENT = 0xB82885;
    private static final int COLOR_OVERFLOW_ACCENT = 0xB86600;
    private static final int COLOR_VIRTUAL_ACCENT = 0x7B2CBF;
    private static final int COLOR_SWITCH_NORMAL = 0x1D66C2;
    private static final int COLOR_SWITCH_HE = 0xC6352E;

    private CraftingHostPanel() {
    }

    public static ModularUI create(EcoCraftingSystemBlockEntity host, Player player) {
        return EcoModularUI.create(buildRoot(host, player), player);
    }

    /**
     * Builds a live, interactive preview of the Crafting Host UI without a world block entity
     * (used by the GuideME {@code <ModularUI>} extension).
     */
    public static UIElement createPreviewRoot(HostSnapshot initial, int tierLevel, ItemStack hostBlockStack) {
        return buildRoot(null, null, initial, tierLevel, hostBlockStack);
    }

    static UIElement buildRoot(EcoCraftingSystemBlockEntity host, Player player) {
        return buildRoot(host, player, host.snapshotHost(), host.tier().level(), new ItemStack(host.getBlockState().getBlock()));
    }

    private static UIElement buildRoot(
        @Nullable EcoCraftingSystemBlockEntity host,
        @Nullable Player player,
        HostSnapshot initial,
        int tierLevel,
        ItemStack hostBlockStack
    ) {
        AtomicReference<HostSnapshot> snapshotRef = new AtomicReference<>(initial);
        Runnable[] applyRef = new Runnable[1];

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-crafting-host-root")
            .layout(l -> l.width(PANEL_WIDTH).height(PANEL_HEIGHT));
        root.setOverflowVisible(true);

        // Server RPCs (or local interactive mutations in GuideME preview mode)
        Runnable onToggleOc;
        Runnable onToggleCool;
        Consumer<Integer> onAdjustFreq;
        if (host != null) {
            RPCEmitter toggleOcRpc = root.addRPCEvent(RPCEventBuilder.simple(() -> host.setOverclocked(!host.isOverclocked())));
            RPCEmitter toggleCoolRpc = root.addRPCEvent(RPCEventBuilder.simple(() -> host.setActiveCooling(!host.isActiveCooling())));
            RPCEmitter adjustFreqRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, delta -> {
                if (delta != null && delta != 0) {
                    host.setNetworkFrequency(EcoCraftingFrequency.normalize(host.networkFrequency() + delta));
                }
            }));
            onToggleOc = toggleOcRpc::send;
            onToggleCool = toggleCoolRpc::send;
            onAdjustFreq = adjustFreqRpc::send;
        } else {
            onToggleOc = () -> {
                snapshotRef.updateAndGet(CraftingHostPanel::previewToggleOc);
                if (applyRef[0] != null) {
                    applyRef[0].run();
                }
            };
            onToggleCool = () -> {
                snapshotRef.updateAndGet(CraftingHostPanel::previewToggleCool);
                if (applyRef[0] != null) {
                    applyRef[0].run();
                }
            };
            onAdjustFreq = delta -> {
                if (delta != null && delta != 0) {
                    snapshotRef.updateAndGet(s -> previewAdjustFreq(s, delta));
                    if (applyRef[0] != null) {
                        applyRef[0].run();
                    }
                }
            };
        }

        String tierDigitClass = tierLevel >= 3 ? "eco-host-tier-9" : (tierLevel >= 2 ? "eco-host-tier-6" : "eco-host-tier-4");
        String markerTopClass = tierLevel >= 3 ? "eco-host-marker-l9-top"
            : (tierLevel >= 2 ? "eco-host-marker-l6-top" : "eco-host-marker-l4-top");
        String markerBotClass = tierLevel >= 3 ? "eco-host-marker-l9-bot"
            : (tierLevel >= 2 ? "eco-host-marker-l6-bot" : "eco-host-marker-l4-bot");

        // ---------------------------------------------------------------------
        // Row 1: Header (242 x 18) — F4/F6/F9 badge + 9px Title + 9px Status + Full Divider
        // ---------------------------------------------------------------------
        UIElement tierF = new UIElement().addClass("eco-crafting-tier-f").layout(l -> l.width(13).height(18));
        UIElement tierDigit = new UIElement().addClass(tierDigitClass).layout(l -> l.width(13).height(18));
        UIElement tierBadge = EcoLayout.row(tierF, tierDigit)
            .layout(l -> l.width(28).height(18).marginLeft(2).gapColumn(2));

        TextElement titleLabel = new TextElement();
        titleLabel.setText("gui.neoecoae.crafting.title", true);
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(2).width(136).height(10));

        TextElement networkBadgeLabel = new TextElement();
        networkBadgeLabel.addClass("eco-label-xs-right");
        networkBadgeLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(2).top(2).width(64).height(10));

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
        // Row 2: Machine Rack (242 x 40, marginTop 3)
        //   Outer-framed Host (22 x 40) + Seamless Conduits (18 x 34) + Outer-framed 11 FX/FT Cells (202 x 40) = 242
        // ---------------------------------------------------------------------
        UIElement topMarker = new UIElement().addClass(markerTopClass).layout(l -> l.width(10).height(7));
        UIElement botMarker = new UIElement().addClass(markerBotClass).layout(l -> l.width(10).height(7));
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
            .layout(l -> l.width(22).height(RACK_HEIGHT));
        hostOuter.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            event.hoverTooltips = HoverTooltips.create(
                hostBlockStack.getHoverName().copy().withStyle(ChatFormatting.WHITE),
                Component.translatable(
                    s.core().formed()
                        ? "gui.neoecoae.crafting.host.status_formed"
                        : "gui.neoecoae.crafting.host.status_unformed",
                    s.core().physicalFx()
                ).withStyle(ChatFormatting.GRAY)
            );
        });

        UIElement conduits = new UIElement()
            .addClass("eco-crafting-conduits")
            .layout(l -> l.width(18).height(34));
        conduits.setAllowHitTest(false);

        List<WorkerCellView> cellViews = new ArrayList<>(WORKER_SLOTS);
        UIElement rackRow = EcoLayout.row().layout(l -> l.width(WORKER_SLOTS * 18).height(36));
        for (int i = 0; i < WORKER_SLOTS; i++) {
            WorkerCellView cell = new WorkerCellView();
            cellViews.add(cell);
            rackRow.addChild(cell.wrapper);
        }
        UIElement rackWell = EcoLayout.row(rackRow)
            .addClass("eco-computation-drive-well")
            .layout(l -> l.width(WORKER_SLOTS * 18).height(36));
        UIElement rackOuter = EcoLayout.row(rackWell)
            .addClass("eco-computation-well-outer")
            .layout(l -> l.width(WORKER_SLOTS * 18 + 4).height(RACK_HEIGHT));

        UIElement machineRow = EcoLayout.row(hostOuter, conduits, rackOuter)
            .layout(l -> l.width(INNER_WIDTH).height(RACK_HEIGHT).marginTop(3).alignItems(AlignItems.CENTER));
        root.addChild(machineRow);

        // ---------------------------------------------------------------------
        // Row 3: Section Headings (242 x 9, marginTop 2) — All 6 titles aligned in one 9px row
        //   Left 162px (44 + 3 + 56 + 3 + 56) flush with Player Inventory;
        //   Right 76px (18 + 1 + 28 + 1 + 28, ml 4) flush with Status Card
        // ---------------------------------------------------------------------
        TextElement controlsHeading = centeredHeading("gui.neoecoae.crafting.ui.controls", 44);
        TextElement queueHeading = centeredHeading("gui.neoecoae.crafting.ui.queue", 56);
        queueHeading.layout(l -> l.marginLeft(3));
        TextElement parallelHeading = centeredHeading("gui.neoecoae.crafting.ui.parallel", 56);
        parallelHeading.layout(l -> l.marginLeft(3));
        TextElement energyHeading = centeredHeading("gui.neoecoae.crafting.ui.energy_short", 18);
        energyHeading.layout(l -> l.marginLeft(4));
        TextElement coolantHeading = centeredHeading("gui.neoecoae.crafting.ui.coolant_short", 28);
        coolantHeading.layout(l -> l.marginLeft(1));
        TextElement outputHeading = centeredHeading("gui.neoecoae.crafting.ui.output_short", 28);
        outputHeading.layout(l -> l.marginLeft(1));

        UIElement headingsRow = EcoLayout.row(
            controlsHeading, queueHeading, parallelHeading, energyHeading, coolantHeading, outputHeading
        ).layout(l -> l.width(INNER_WIDTH).height(9).marginTop(2).alignItems(AlignItems.CENTER));
        root.addChild(headingsRow);

        // ---------------------------------------------------------------------
        // Row 4: Middle Dashboard (242 x 52, marginTop 1) — All 6 widgets level at 52px tall
        // ---------------------------------------------------------------------
        // Col 1: Controls Card (44 x 52)
        UIElement controlsTraces = new UIElement()
            .addClass("eco-crafting-controls-traces")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(42).height(50));
        controlsTraces.setAllowHitTest(false);

        TextElement coolLabel = centeredHeading("gui.neoecoae.crafting.ui.cool_short", 21);
        TextElement ocLabel = centeredHeading("gui.neoecoae.crafting.ui.oc_short", 19);
        ocLabel.layout(l -> l.marginLeft(1));
        UIElement switchLabelRow = EcoLayout.row(coolLabel, ocLabel)
            .layout(l -> l.width(41).height(9).marginTop(7));

        Button coolSwitch = new Button().noText();
        coolSwitch.addClass("eco-toggle-off");
        coolSwitch.layout(l -> l.width(15).height(26).paddingAll(0));
        coolSwitch.setOnClick(e -> {
            if (e.button == 0) {
                onToggleCool.run();
            }
        });
        coolSwitch.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            boolean on = s.core().activeCooling();
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.crafting.active_cooling"),
                    on ? Badge.ok(Component.translatable("gui.neoecoae.common.enabled"))
                        : Badge.muted(Component.translatable("gui.neoecoae.common.disabled"))
                )
                .toHoverTooltips();
        });

        Button ocSwitch = new Button().noText();
        ocSwitch.addClass("eco-toggle-off");
        ocSwitch.layout(l -> l.width(15).height(26).marginLeft(4).paddingAll(0));
        ocSwitch.setOnClick(e -> {
            if (e.button == 0) {
                onToggleOc.run();
            }
        });
        ocSwitch.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            boolean on = s.core().overclocked();
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.crafting.overclock"),
                    on ? Badge.ok(Component.translatable("gui.neoecoae.common.enabled"))
                        : Badge.muted(Component.translatable("gui.neoecoae.common.disabled"))
                )
                .toHoverTooltips();
        });

        UIElement switchRow = EcoLayout.row(coolSwitch, ocSwitch)
            .layout(l -> l.width(34).height(26).marginTop(4).alignItems(AlignItems.CENTER));

        UIElement controlsCard = EcoLayout.column(controlsTraces, switchLabelRow, switchRow)
            .addClass("eco-crafting-controls-card")
            .layout(l -> l.width(44).height(MIDDLE_HEIGHT).alignItems(AlignItems.CENTER));

        // Col 2: Queue Card (56 x 52, ml 3) — 3 lines of 9px large text + bordered 50x9 chevron bar
        TextElement queueLine1 = leftLargeLine(50);
        TextElement queueLine2 = leftLargeLine(50);
        TextElement queueLine3 = leftLargeLine(50);
        UIElement queueStats = EcoLayout.column(queueLine1, queueLine2, queueLine3)
            .layout(l -> l.width(50).height(31).gapRow(2));

        UIElement queueBarFill = new UIElement()
            .addClass("eco-crafting-bar-blue")
            .layout(l -> l.width(0).height(7));
        UIElement queueBarTrack = EcoLayout.row(queueBarFill)
            .addClass("eco-crafting-bar-track")
            .layout(l -> l.width(BAR_INNER_WIDTH).height(7).alignItems(AlignItems.CENTER));
        UIElement queueBarFrame = EcoLayout.row(queueBarTrack)
            .addClass("eco-crafting-bar-frame")
            .layout(l -> l.width(BAR_INNER_WIDTH + 2).height(9));

        UIElement queueCard = EcoLayout.column(queueStats, queueBarFrame)
            .addClass("eco-crafting-stat-card")
            .layout(l -> l.width(56).height(MIDDLE_HEIGHT).marginLeft(3)
                .alignItems(AlignItems.CENTER).justifyContent(AlignContent.SPACE_BETWEEN));
        queueCard.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            long queued = s.throughput().queuedCrafts();
            long cap = s.throughput().batchCapacity();
            boolean unbounded = cap < 0;
            double ratio = unbounded ? 1.0D : (cap == 0 ? 0.0D : Math.clamp((double) queued / (double) cap, 0.0D, 1.0D));
            Badge badge = unbounded
                ? Badge.purple(Component.literal("∞"))
                : (ratio >= 0.85D
                    ? Badge.warn(Component.literal(EcoHostFormat.percent(ratio)))
                    : Badge.info(Component.literal(EcoHostFormat.percent(ratio))));
            event.hoverTooltips = EcoTooltip.builder()
                .header(Component.translatable("gui.neoecoae.crafting.ui.queue"), badge)
                .progressBar(ratio, 0xFF63B8FF, 0xFF2B6AE0)
                .divider()
                .kv(Component.translatable("gui.neoecoae.tooltip.used"), EcoHostFormat.fullNumber(queued), EcoTooltip.COLOR_BLUE)
                .kv(Component.translatable("gui.neoecoae.tooltip.capacity"), unbounded ? "∞" : EcoHostFormat.fullNumber(cap), EcoTooltip.COLOR_VALUE)
                .kv(Component.translatable("gui.neoecoae.tooltip.active_fx"), s.core().activeFx() + " / " + s.core().physicalFx(), EcoTooltip.COLOR_CYAN)
                .toHoverTooltips();
        });

        // Col 3: Parallel Card (56 x 52, ml 3) — 4 lines of 9px large text + bordered 50x9 chevron bar
        TextElement parallelLine1 = leftLargeLine(50);
        TextElement parallelLine2 = leftLargeLine(50);
        TextElement parallelLine3 = leftLargeLine(50);
        TextElement parallelLine4 = leftLargeLine(50);
        UIElement parallelStats = EcoLayout.column(parallelLine1, parallelLine2, parallelLine3, parallelLine4)
            .layout(l -> l.width(50).height(36).gapRow(0));

        UIElement parallelBarFill = new UIElement()
            .addClass("eco-crafting-bar-pink")
            .layout(l -> l.width(0).height(7));
        UIElement parallelBarTrack = EcoLayout.row(parallelBarFill)
            .addClass("eco-crafting-bar-track")
            .layout(l -> l.width(BAR_INNER_WIDTH).height(7).alignItems(AlignItems.CENTER));
        UIElement parallelBarFrame = EcoLayout.row(parallelBarTrack)
            .addClass("eco-crafting-bar-frame")
            .layout(l -> l.width(BAR_INNER_WIDTH + 2).height(9));

        UIElement parallelCard = EcoLayout.column(parallelStats, parallelBarFrame)
            .addClass("eco-crafting-stat-card")
            .layout(l -> l.width(56).height(MIDDLE_HEIGHT).marginLeft(3)
                .alignItems(AlignItems.CENTER).justifyContent(AlignContent.SPACE_BETWEEN));
        parallelCard.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            var tp = s.throughput();
            boolean virtual = s.core().virtualMode();
            long overflow = Math.max(0L, tp.overflow());
            int overflowPct = tp.ftParallel() <= 0L ? 0 : (int) Math.clamp(overflow * 100L / tp.ftParallel(), 0L, 100L);
            double speedRatio = s.core().formed() ? (1.0D / Math.max(1, tp.executionTicks())) : 0.0D;
            Badge badge = virtual
                ? Badge.purple(Component.literal("∞"))
                : (overflow > 0L
                    ? Badge.warn(Component.literal("+" + overflowPct + "%"))
                    : Badge.ok(Component.literal("OC " + tp.effectiveOc() + "/" + tp.theoreticalOc())));
            EcoTooltip.Builder b = EcoTooltip.builder()
                .header(Component.translatable("gui.neoecoae.crafting.ui.parallel"), badge)
                .progressBar(speedRatio, 0xFFFA8CD8, 0xFFC23596)
                .divider()
                .kv(Component.translatable("gui.neoecoae.crafting.ui.parallel"),
                    virtual ? "∞" : EcoHostFormat.fullNumber(tp.ftParallel()), EcoTooltip.COLOR_PINK)
                .kv(Component.translatable("gui.neoecoae.tooltip.limit"),
                    virtual ? "∞" : EcoHostFormat.fullNumber(tp.parallelLimit()), EcoTooltip.COLOR_VALUE);
            if (!virtual && overflow > 0L) {
                b.kv(Component.translatable("gui.neoecoae.tooltip.overflow"),
                    EcoHostFormat.fullNumber(overflow) + " (" + overflowPct + "%)", EcoTooltip.COLOR_AMBER);
            }
            b.kv(Component.translatable("gui.neoecoae.tooltip.overclock"),
                    tp.effectiveOc() + " / " + tp.theoreticalOc(), EcoTooltip.COLOR_CYAN)
                .kv(Component.translatable("gui.neoecoae.tooltip.batch_speed"),
                    tp.executionTicks() + " tick", tp.executionTicks() <= 1 ? EcoTooltip.COLOR_GREEN : EcoTooltip.COLOR_VALUE);
            event.hoverTooltips = b.toHoverTooltips();
        });

        // Col 4: Framed Vertical AE Energy Gauge (18 x 52, ml 4; bar 10 x 52 centered)
        UIElement energyFill = new UIElement()
            .addClass("eco-crafting-energy-fill")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).bottom(0).width(8).height(0));
        UIElement energyTrack = new UIElement()
            .addClass("eco-crafting-energy-track")
            .addChild(energyFill)
            .layout(l -> l.width(8).height(ENERGY_INNER_HEIGHT));
        UIElement energyWell = EcoLayout.row(energyTrack)
            .addClass("eco-crafting-energy-well")
            .layout(l -> l.width(10).height(MIDDLE_HEIGHT));
        UIElement energyCol = EcoLayout.row(energyWell)
            .layout(l -> l.width(18).height(MIDDLE_HEIGHT).marginLeft(4).justifyContent(AlignContent.CENTER));
        energyCol.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            double stored = s.throughput().storedEnergy();
            double max = s.throughput().maxEnergy();
            double ratio = max <= 0.0D ? 0.0D : Math.clamp(stored / max, 0.0D, 1.0D);
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.crafting.ui.energy_short"),
                    Badge.purple(Component.literal(EcoHostFormat.percent(ratio)))
                )
                .progressBar(ratio, 0xFFDC7BFF, 0xFF8C36D9)
                .divider()
                .kv(
                    Component.translatable("gui.neoecoae.tooltip.stored_energy"),
                    EcoHostFormat.compactAmount(Math.round(stored)) + " / " + EcoHostFormat.compactAmount(Math.round(max)) + " AE",
                    EcoTooltip.COLOR_PURPLE
                )
                .kv(
                    Component.translatable("gui.neoecoae.tooltip.energy_drain"),
                    EcoHostFormat.compactAmount(s.throughput().energyUsage()) + " AE/t",
                    EcoTooltip.COLOR_AMBER
                )
                .toHoverTooltips();
        });

        // Col 5 & 6: Coolant & Output Fluid Gauges (28 + 1 + 28 = 57, ml 1; each tank 22 x 52 centered)
        ResourceHandler<FluidResource> coolantView = readOnlyFluidView(
            () -> snapshotRef.get().coolant().coolantFluid(),
            () -> snapshotRef.get().coolant().amount(),
            () -> Math.max(1, snapshotRef.get().coolant().capacity())
        );
        ResourceHandler<FluidResource> outputView = readOnlyFluidView(
            () -> snapshotRef.get().coolant().outputFluid(),
            () -> snapshotRef.get().coolant().outputFluid().getAmount(),
            () -> Math.max(1, snapshotRef.get().coolant().outputCapacity())
        );

        UIElement coolantTank = EcoFluidTank.createBordered(coolantView, 0, false, false, 22, MIDDLE_HEIGHT, 5);
        UIElement coolantCol = EcoLayout.row(coolantTank)
            .layout(l -> l.width(28).height(MIDDLE_HEIGHT).marginLeft(1).justifyContent(AlignContent.CENTER));

        UIElement outputTank = EcoFluidTank.createBordered(outputView, 0, false, false, 22, MIDDLE_HEIGHT, 5);
        UIElement outputCol = EcoLayout.row(outputTank)
            .layout(l -> l.width(28).height(MIDDLE_HEIGHT).marginLeft(1).justifyContent(AlignContent.CENTER));

        UIElement middleRow = EcoLayout.row(controlsCard, queueCard, parallelCard, energyCol, coolantCol, outputCol)
            .layout(l -> l.width(INNER_WIDTH).height(MIDDLE_HEIGHT).marginTop(1).alignItems(AlignItems.CENTER));
        root.addChild(middleRow);

        // 4px gauge-to-status conduit pipes strip (aligned directly under AE / Cool / Out gauges -> Status Card)
        UIElement gaugePipes = new UIElement()
            .addClass("eco-crafting-gauge-pipes")
            .layout(l -> l.width(76).height(4).marginLeft(166));
        gaugePipes.setAllowHitTest(false);
        UIElement pipesRow = EcoLayout.row(gaugePipes)
            .layout(l -> l.width(INNER_WIDTH).height(4));
        root.addChild(pipesRow);

        // ---------------------------------------------------------------------
        // Row 5: Bottom Row (242 x 76) — Player Inventory (162) + 4 + Status Card (76)
        // ---------------------------------------------------------------------
        InventorySlots playerInventory = EcoPlayerInventory.createPlayerInventory(
            player != null ? player.getInventory() : null,
            null
        );
        playerInventory.hotbar.layout(l -> l.marginTop(4));

        UIElement statusOcIcon = new UIElement().addClass("eco-crafting-status-oc-idle").layout(l -> l.width(12).height(12));
        UIElement statusOcSocket = EcoLayout.row(statusOcIcon)
            .addClass("eco-crafting-status-socket")
            .layout(l -> l.width(16).height(16).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement statusFxLine = leftLargeLine(51);
        TextElement statusFtLine = leftMutedLargeLine(51);
        UIElement statusRow1 = EcoLayout.row(
            statusOcSocket,
            EcoLayout.column(statusFxLine, statusFtLine).layout(l -> l.width(51).height(18).marginLeft(3).gapRow(0))
        ).layout(l -> l.width(74).height(24).paddingHorizontal(2).alignItems(AlignItems.CENTER));
        statusRow1.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.tooltip.active_fx"),
                    Badge.info(Component.literal(s.core().activeFx() + " / " + s.core().physicalFx()))
                )
                .divider()
                .kv(
                    Component.translatable("gui.neoecoae.crafting.ui.parallel"),
                    s.core().virtualMode() ? "∞" : EcoHostFormat.fullNumber(s.throughput().ftParallel()),
                    EcoTooltip.COLOR_PINK
                )
                .kv(
                    Component.translatable("gui.neoecoae.tooltip.limit"),
                    s.core().virtualMode() ? "∞" : EcoHostFormat.fullNumber(s.throughput().parallelLimit()),
                    EcoTooltip.COLOR_VALUE
                )
                .toHoverTooltips();
        });

        UIElement statusCoolIcon = new UIElement().addClass("eco-crafting-status-cool-idle").layout(l -> l.width(12).height(12));
        UIElement statusCoolSocket = EcoLayout.row(statusCoolIcon)
            .addClass("eco-crafting-status-socket")
            .layout(l -> l.width(16).height(16).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement statusCoolName = leftLargeLine(51);
        TextElement statusCoolOc = leftMutedLargeLine(51);
        UIElement statusRow2 = EcoLayout.row(
            statusCoolSocket,
            EcoLayout.column(statusCoolName, statusCoolOc).layout(l -> l.width(51).height(18).marginLeft(3).gapRow(0))
        ).layout(l -> l.width(74).height(24).paddingHorizontal(2).alignItems(AlignItems.CENTER));
        statusRow2.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            boolean hasCoolant = !s.coolant().coolantFluid().isEmpty();
            Component fluidName = hasCoolant
                ? s.coolant().coolantFluid().getHoverName()
                : Component.translatable("gui.neoecoae.large_workstation.no_coolant");
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    fluidName,
                    hasCoolant
                        ? Badge.info(Component.literal("OC " + s.throughput().effectiveOc() + "/" + s.throughput().theoreticalOc()))
                        : Badge.muted(Component.literal("-"))
                )
                .divider()
                .kv(
                    Component.translatable("gui.neoecoae.tooltip.overclock"),
                    s.throughput().effectiveOc() + " / " + s.throughput().theoreticalOc(),
                    EcoTooltip.COLOR_CYAN
                )
                .kv(
                    Component.translatable("gui.neoecoae.tooltip.batch_speed"),
                    s.throughput().executionTicks() + " tick",
                    EcoTooltip.COLOR_VALUE
                )
                .toHoverTooltips();
        });

        UIElement statusSwIcon = new UIElement().addClass("eco-crafting-status-sw-idle").layout(l -> l.width(12).height(12));
        UIElement statusSwSocket = EcoLayout.row(statusSwIcon)
            .addClass("eco-crafting-status-socket")
            .layout(l -> l.width(16).height(16).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement statusSwitchLine1 = leftLargeLine(51);
        TextElement statusSwitchLine2 = leftMutedLargeLine(51);
        UIElement statusRow3 = EcoLayout.row(
            statusSwSocket,
            EcoLayout.column(statusSwitchLine1, statusSwitchLine2).layout(l -> l.width(51).height(18).marginLeft(3).gapRow(0))
        ).layout(l -> l.width(74).height(24).paddingHorizontal(2).alignItems(AlignItems.CENTER));
        statusRow3.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            HostSnapshot s = snapshotRef.get();
            int mult = s.core().networkMultiplier();
            Component detail = mult > 0
                ? Component.literal("x" + mult)
                : Component.translatable("gui.neoecoae.crafting.tooltip.network_standalone");
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.tooltip.network"),
                    mult > 0
                        ? Badge.info(Component.literal("#" + s.core().networkFrequency()))
                        : Badge.muted(Component.literal("#" + s.core().networkFrequency()))
                )
                .divider()
                .kv(Component.translatable("gui.neoecoae.tooltip.channel"), "#" + s.core().networkFrequency(), EcoTooltip.COLOR_CYAN)
                .kv(Component.translatable("gui.neoecoae.tooltip.multiplier"), detail, mult > 0 ? EcoTooltip.COLOR_AMBER : EcoTooltip.COLOR_LABEL)
                .toHoverTooltips();
        });

        UIElement divider1 = new UIElement().addClass("eco-status-divider").layout(l -> l.width(74).height(1));
        UIElement divider2 = new UIElement().addClass("eco-status-divider").layout(l -> l.width(74).height(1));

        UIElement statusCard = EcoLayout.column(statusRow1, divider1, statusRow2, divider2, statusRow3)
            .addClass("eco-status-panel")
            .layout(l -> l.width(76).height(76).marginLeft(4));

        UIElement bottomRow = EcoLayout.row(playerInventory, statusCard)
            .layout(l -> l.width(INNER_WIDTH).height(76).alignItems(AlignItems.CENTER));
        root.addChild(bottomRow);

        // ---------------------------------------------------------------------
        // Floating Multiblock Builder + Left Side Toolbar + Right Status Info Tab
        // ---------------------------------------------------------------------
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
        builderBtn.setOnClick(e -> {
            if (builderWindow != null) {
                boolean open = builderWindow.isDisplayed();
                builderWindow.layout(l -> l.display(open ? TaffyDisplay.NONE : TaffyDisplay.FLEX));
            }
        });
        builderBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.builder.title").withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.crafting.builder_hint").withStyle(ChatFormatting.GRAY)
        ));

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

        Button guideBtn = player != null
            ? EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/crafting_system.md")
            : EcoSideBar.createGuideButton();
        root.addChild(EcoSideBar.leftButtons(List.of(guideBtn, builderBtn, freqBtn)));
        if (builderWindow != null) {
            root.addChild(builderWindow);
        }

        // Right-docked information status badge (standard 23x30 tab with 18x20 blue i button)
        root.addChild(EcoSideBar.rightInfoTab(() -> {
            HostSnapshot s = snapshotRef.get();
            List<Component> lines = new ArrayList<>();
            if (s.core().virtualMode()) {
                lines.add(Component.translatable("gui.neoecoae.crafting.status.virtual_active")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
                lines.add(Component.translatable(
                    "gui.neoecoae.crafting.tooltip.energy_usage",
                    EcoHostFormat.compactAmount(s.throughput().energyUsage())
                ).withStyle(ChatFormatting.GRAY));
            } else {
                lines.add(Component.translatable(
                    s.core().formed()
                        ? "gui.neoecoae.crafting.status.normal_active"
                        : "gui.neoecoae.crafting.host.status_unformed",
                    s.core().physicalFx()
                ).withStyle(ChatFormatting.WHITE));
                lines.add(Component.translatable(
                    "gui.neoecoae.crafting.status.virtual_hint",
                    EcoCraftingFrequency.HOST_LIMIT
                ).withStyle(ChatFormatting.GRAY));
            }
            return lines;
        }));

        // ---------------------------------------------------------------------
        // Live Snapshot Refresh + Open-UI Binding
        // ---------------------------------------------------------------------
        Runnable applySnapshot = () -> {
            HostSnapshot s = snapshotRef.get();
            var core = s.core();
            var tp = s.throughput();
            var cool = s.coolant();

            if (!core.formed()) {
                networkBadgeLabel.setText(Component.translatable("gui.neoecoae.crafting.ui.unformed_short"));
            } else if (core.virtualMode()) {
                networkBadgeLabel.setText(Component.literal("∞ VIRTUAL").withColor(COLOR_VIRTUAL_ACCENT));
            } else if (core.networkMultiplier() > 0) {
                networkBadgeLabel.setText(Component.literal("x" + core.networkMultiplier() + " CH" + core.networkFrequency()));
            } else {
                networkBadgeLabel.setText(Component.translatable(
                    core.online() ? "gui.neoecoae.storage_interface.connected" : "gui.neoecoae.storage_interface.disconnected"
                ));
            }

            // Toggle switches
            setToggleClass(coolSwitch, core.activeCooling());
            setToggleClass(ocSwitch, core.overclocked());

            // Worker cells (respect mirrored layout)
            List<WorkerCellInfo> cells = s.cells();
            for (int slot = 0; slot < WORKER_SLOTS; slot++) {
                int logicalIdx = core.mirrored() ? (WORKER_SLOTS - 1 - slot) : slot;
                if (core.formed() && logicalIdx >= 0 && logicalIdx < cells.size()) {
                    cellViews.get(slot).show(logicalIdx + 1, cells.get(logicalIdx));
                } else {
                    cellViews.get(slot).clear();
                }
            }

            // Queue card (9px large text)
            String capShort = tp.batchCapacity() < 0 ? "∞" : EcoHostFormat.compactAmount(tp.batchCapacity());
            int queuePct = tp.batchCapacity() < 0
                ? 100
                : (tp.batchCapacity() == 0 ? 0 : (int) Math.clamp(tp.queuedCrafts() * 100L / tp.batchCapacity(), 0L, 100L));
            queueLine1.setText(Component.translatable(
                "gui.neoecoae.crafting.ui.queue_count_short",
                EcoHostFormat.compactAmount(tp.queuedCrafts())
            ));
            queueLine2.setText(Component.translatable(
                "gui.neoecoae.crafting.ui.queue_capacity_short",
                capShort
            ));
            queueLine3.setText(Component.translatable(
                "gui.neoecoae.crafting.ui.queue_used_short",
                Component.literal(queuePct + "%").withColor(COLOR_QUEUE_ACCENT)
            ));
            int queueFillW = core.formed() ? Math.round(BAR_INNER_WIDTH * (queuePct / 100.0F)) : 0;
            queueBarFill.layout(l -> l.width(queueFillW));

            // Parallel card (4 lines of 9px large text matching 1.21.1 breakdown)
            if (core.virtualMode()) {
                parallelLine1.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.parallel_count_short",
                    Component.literal("∞").withColor(COLOR_PARALLEL_ACCENT)
                ));
                parallelLine2.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.parallel_limit_short",
                    "∞"
                ));
                parallelLine3.setText(Component.translatable("gui.neoecoae.crafting.ui.virtual_short")
                    .withColor(COLOR_VIRTUAL_ACCENT));
                parallelLine4.setText(Component.literal(tp.executionTicks() + "t"));
            } else {
                long overflow = Math.max(0L, tp.overflow());
                int overflowPct = tp.ftParallel() <= 0L
                    ? 0
                    : (int) Math.clamp(overflow * 100L / tp.ftParallel(), 0L, 100L);
                parallelLine1.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.parallel_count_short",
                    Component.literal(EcoHostFormat.compactAmount(tp.ftParallel())).withColor(COLOR_PARALLEL_ACCENT)
                ));
                parallelLine2.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.parallel_limit_short",
                    EcoHostFormat.compactAmount(tp.parallelLimit())
                ));
                parallelLine3.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.parallel_overflow_short",
                    EcoHostFormat.compactAmount(overflow)
                ));
                Component pctText = overflow > 0L
                    ? Component.literal(overflowPct + "%").withColor(COLOR_OVERFLOW_ACCENT)
                    : Component.literal(overflowPct + "%");
                parallelLine4.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.parallel_overflow_percent_short",
                    pctText
                ));
            }
            int speedFillW = core.formed()
                ? Math.round(BAR_INNER_WIDTH * (1.0F / Math.max(1, tp.executionTicks())))
                : 0;
            parallelBarFill.layout(l -> l.width(speedFillW));

            // Energy vertical bar
            double energyRatio = tp.maxEnergy() <= 0.0D ? 0.0D : Math.clamp(tp.storedEnergy() / tp.maxEnergy(), 0.0D, 1.0D);
            int energyH = core.formed() ? Math.round((float) (ENERGY_INNER_HEIGHT * energyRatio)) : 0;
            energyFill.layout(l -> l.height(energyH));

            // Bottom-right status card (9px large text in 3 rows)
            setClassGroup(
                statusOcIcon,
                core.virtualMode()
                    ? "eco-crafting-status-oc-virtual"
                    : (core.overclocked() ? "eco-crafting-status-oc-on" : "eco-crafting-status-oc-idle"),
                "eco-crafting-status-oc-idle",
                "eco-crafting-status-oc-on",
                "eco-crafting-status-oc-virtual"
            );
            statusFxLine.setText(Component.literal("FX " + core.activeFx() + "/" + core.physicalFx()));
            statusFtLine.setText(Component.literal("FT " + (core.virtualMode() ? "∞" : EcoHostFormat.compactAmount(tp.ftParallel()))));

            setClassGroup(
                statusCoolIcon,
                core.virtualMode()
                    ? "eco-crafting-status-cool-virtual"
                    : (core.activeCooling() ? "eco-crafting-status-cool-on" : "eco-crafting-status-cool-idle"),
                "eco-crafting-status-cool-idle",
                "eco-crafting-status-cool-on",
                "eco-crafting-status-cool-virtual"
            );
            Component fluidLabel = cool.coolantFluid().isEmpty()
                ? Component.translatable("gui.neoecoae.large_workstation.no_coolant")
                : cool.coolantFluid().getHoverName();
            statusCoolName.setText(fluidLabel);
            statusCoolOc.setText(Component.translatable(
                "gui.neoecoae.crafting.ui.coolant_oc_short",
                Math.max(0, cool.maxOverclock())
            ));

            String swClass = core.virtualMode()
                ? "eco-crafting-status-sw-virtual"
                : (core.highEnergySwitches() > 0
                    ? "eco-crafting-status-sw-he"
                    : (core.normalSwitches() > 0 ? "eco-crafting-status-sw-normal" : "eco-crafting-status-sw-idle"));
            setClassGroup(
                statusSwIcon,
                swClass,
                "eco-crafting-status-sw-idle",
                "eco-crafting-status-sw-normal",
                "eco-crafting-status-sw-he",
                "eco-crafting-status-sw-virtual"
            );
            if (core.normalSwitches() == 0 && core.highEnergySwitches() == 0) {
                statusSwitchLine1.setText(Component.translatable("gui.neoecoae.crafting.ui.switch_none"));
                statusSwitchLine2.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.network_channel_short",
                    core.networkFrequency()
                ));
            } else {
                statusSwitchLine1.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.switch_normal_short",
                    core.normalSwitches()
                ).withColor(COLOR_SWITCH_NORMAL));
                statusSwitchLine2.setText(Component.translatable(
                    "gui.neoecoae.crafting.ui.switch_he_short",
                    core.highEnergySwitches()
                ).withColor(COLOR_SWITCH_HE));
            }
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

    private static HostSnapshot previewToggleOc(HostSnapshot s) {
        var c = s.core();
        boolean nextOc = !c.overclocked();
        return recomputePreviewThroughput(
            new EcoCraftingSystemBlockEntity.CoreMetrics(
                c.formed(), c.online(), c.mirrored(), nextOc, c.activeCooling(), c.virtualMode(),
                c.networkFrequency(), c.networkMultiplier(), c.normalSwitches(), c.highEnergySwitches(),
                c.activeFx(), c.physicalFx()
            ),
            s
        );
    }

    private static HostSnapshot previewToggleCool(HostSnapshot s) {
        var c = s.core();
        boolean nextCool = !c.activeCooling();
        return recomputePreviewThroughput(
            new EcoCraftingSystemBlockEntity.CoreMetrics(
                c.formed(), c.online(), c.mirrored(), c.overclocked(), nextCool, c.virtualMode(),
                c.networkFrequency(), c.networkMultiplier(), c.normalSwitches(), c.highEnergySwitches(),
                c.activeFx(), c.physicalFx()
            ),
            s
        );
    }

    private static HostSnapshot previewAdjustFreq(HostSnapshot s, int delta) {
        var c = s.core();
        int nextFreq = EcoCraftingFrequency.normalize(c.networkFrequency() + delta);
        return new HostSnapshot(
            new EcoCraftingSystemBlockEntity.CoreMetrics(
                c.formed(), c.online(), c.mirrored(), c.overclocked(), c.activeCooling(), c.virtualMode(),
                nextFreq, c.networkMultiplier(), c.normalSwitches(), c.highEnergySwitches(),
                c.activeFx(), c.physicalFx()
            ),
            s.throughput(),
            s.coolant(),
            s.cells()
        );
    }

    private static HostSnapshot recomputePreviewThroughput(EcoCraftingSystemBlockEntity.CoreMetrics core, HostSnapshot prev) {
        var tp = prev.throughput();
        var cool = prev.coolant();
        int effectiveOc;
        if (!core.overclocked()) {
            effectiveOc = 0;
        } else if (core.activeCooling() && cool.amount() > 0 && cool.maxOverclock() > 0) {
            effectiveOc = Math.min(tp.theoreticalOc(), cool.maxOverclock());
        } else {
            effectiveOc = Math.min(tp.theoreticalOc(), 1);
        }
        int ticks = Math.max(1, 20 - effectiveOc * 2);
        var nextTp = new EcoCraftingSystemBlockEntity.ThroughputMetrics(
            tp.queuedCrafts(), tp.batchCapacity(), tp.ftParallel(), tp.overflow(), tp.parallelLimit(),
            tp.theoreticalOc(), effectiveOc, ticks, tp.energyUsage(), tp.storedEnergy(), tp.maxEnergy()
        );
        return new HostSnapshot(core, nextTp, cool, prev.cells());
    }

    private static List<EcoBuildPanel.VariantOption> buildVariantsFor(EcoCraftingSystemBlockEntity host) {
        if (host.tier().supportsFeature(EcoFeature.NETWORK_SWITCH)) {
            return List.of(
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.crafting.builder.variant_standard"),
                    Component.translatable("gui.neoecoae.crafting.builder.variant_standard_desc"),
                    () -> new ItemStack(CraftingContent.CRAFTING_CASING.get()),
                    () -> CraftingStructures.craftingSystem(host.tier())
                ),
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.crafting.builder.variant_switch"),
                    Component.translatable("gui.neoecoae.crafting.builder.variant_switch_desc"),
                    () -> new ItemStack(CraftingContent.CRAFTING_NETWORK_SWITCH.get()),
                    CraftingStructures::craftingSystemL9WithNormalSwitch
                ),
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.crafting.builder.variant_he_switch"),
                    Component.translatable("gui.neoecoae.crafting.builder.variant_he_switch_desc"),
                    () -> new ItemStack(CraftingContent.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH.get()),
                    CraftingStructures::craftingSystemL9WithHighEnergySwitch
                )
            );
        }
        return List.of(new EcoBuildPanel.VariantOption(
            Component.translatable("gui.neoecoae.crafting.builder.variant_standard"),
            () -> new ItemStack(CraftingContent.CRAFTING_CASING.get()),
            () -> CraftingStructures.craftingSystem(host.tier())
        ));
    }

    private static TextElement centeredHeading(String key, int width) {
        TextElement label = new TextElement();
        label.setText(key, true);
        label.addClass("eco-label-sm-center");
        label.layout(l -> l.width(width).height(9));
        label.setOverflowVisible(false);
        return label;
    }

    private static TextElement leftLargeLine(int width) {
        TextElement label = new TextElement();
        label.addClass("eco-label-sm");
        label.layout(l -> l.width(width).height(9));
        label.setOverflowVisible(false);
        return label;
    }

    private static TextElement leftMutedLargeLine(int width) {
        TextElement label = new TextElement();
        label.addClass("eco-label-xs");
        label.layout(l -> l.width(width).height(9));
        label.setOverflowVisible(false);
        return label;
    }

    private static void setToggleClass(Button button, boolean enabled) {
        button.removeClass(enabled ? "eco-toggle-off" : "eco-toggle-on");
        button.addClass(enabled ? "eco-toggle-on" : "eco-toggle-off");
    }

    private static void setClassGroup(UIElement el, String active, String... all) {
        for (String cls : all) {
            if (!cls.equals(active)) {
                el.removeClass(cls);
            }
        }
        el.addClass(active);
    }

    private static ResourceHandler<FluidResource> readOnlyFluidView(
        Supplier<FluidStack> fluidSupplier,
        IntSupplier amountSupplier,
        IntSupplier capacitySupplier
    ) {
        return new ResourceHandler<>() {
            @Override
            public int size() {
                return 1;
            }

            @Override
            public FluidResource getResource(int index) {
                FluidStack fs = fluidSupplier.get();
                return fs.isEmpty() ? FluidResource.EMPTY : FluidResource.of(fs);
            }

            @Override
            public long getAmountAsLong(int index) {
                return Math.max(0, amountSupplier.getAsInt());
            }

            @Override
            public long getCapacityAsLong(int index, FluidResource resource) {
                return Math.max(1, capacitySupplier.getAsInt());
            }

            @Override
            public boolean isValid(int index, FluidResource resource) {
                return false;
            }

            @Override
            public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
                return 0;
            }

            @Override
            public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
                return 0;
            }
        };
    }

    private static final class WorkerCellView {
        private final UIElement wrapper;
        private final UIElement cell;
        private final UIElement topPlus;
        private final ItemSlot outputSlot;
        private final TextElement countLabel;
        private final UIElement slotOverlayContainer;
        private final UIElement botPlus;
        private int fxNumber = 0;
        private int upperTier = 0;
        private int lowerTier = 0;
        private ItemStack currentOutput = ItemStack.EMPTY;
        private long currentAmount = 0L;

        private WorkerCellView() {
            this.topPlus = new UIElement().layout(l -> l.positionType(TaffyPosition.ABSOLUTE)
                .left(3).top(2).width(10).height(6).display(TaffyDisplay.NONE));
            this.topPlus.setAllowHitTest(false);

            this.outputSlot = new ItemSlot(new LocalSlot());
            this.outputSlot.addClass("eco-computation-drive-slot");
            this.outputSlot.slotStyle(s -> s.acceptQuickMove(false));
            this.outputSlot.layout(l -> l.width(18).height(18));
            this.outputSlot.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                if (fxNumber <= 0) {
                    return;
                }
                if (!currentOutput.isEmpty()) {
                    HoverTooltips base = event.hoverTooltips != null
                        ? event.hoverTooltips
                        : HoverTooltips.create(currentOutput.getHoverName().copy().withStyle(ChatFormatting.WHITE));
                    event.hoverTooltips = base
                        .append(Component.translatable(
                            "gui.neoecoae.crafting.ui.fx_slot_amount",
                            EcoHostFormat.fullNumber(currentAmount)
                        ).withStyle(ChatFormatting.GRAY))
                        .append(Component.translatable("gui.neoecoae.crafting.ui.fx_slot_title", fxNumber)
                            .withStyle(ChatFormatting.DARK_GRAY));
                } else {
                    event.hoverTooltips = HoverTooltips.create(
                        Component.translatable("gui.neoecoae.crafting.ui.fx_slot_title", fxNumber)
                            .withStyle(ChatFormatting.WHITE),
                        Component.translatable("gui.neoecoae.crafting.ui.fx_slot_idle")
                            .withStyle(ChatFormatting.GRAY),
                        Component.translatable(
                            "gui.neoecoae.crafting.ui.fx_slot_cores",
                            tierLabel(upperTier),
                            tierLabel(lowerTier)
                        ).withStyle(ChatFormatting.GRAY)
                    );
                }
            });

            this.countLabel = new TextElement();
            this.countLabel.addClass("eco-crafting-output-count");
            this.countLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE)
                .left(1).top(1).width(16).height(16).display(TaffyDisplay.NONE));
            this.countLabel.setAllowHitTest(false);

            this.slotOverlayContainer = EcoLayout.row(outputSlot, countLabel)
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE)
                    .left(0).top(9).width(18).height(18).display(TaffyDisplay.NONE));

            this.botPlus = new UIElement().layout(l -> l.positionType(TaffyPosition.ABSOLUTE)
                .left(3).top(26).width(10).height(5).display(TaffyDisplay.NONE));
            this.botPlus.setAllowHitTest(false);

            this.cell = new UIElement()
                .addClass("eco-crafting-cell-absent")
                .addChildren(topPlus, botPlus)
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(16).height(34));

            this.wrapper = new UIElement()
                .addChildren(cell, slotOverlayContainer)
                .layout(l -> l.width(18).height(36));
        }

        private void show(int fxIndex, WorkerCellInfo info) {
            fxNumber = fxIndex;
            upperTier = info.upperTier();
            lowerTier = info.lowerTier();
            cell.removeClass("eco-crafting-cell-absent");
            cell.addClass("eco-crafting-cell-bg");
            applyPlusClass(topPlus, upperTier, true);
            applyPlusClass(botPlus, lowerTier, false);
            slotOverlayContainer.layout(l -> l.display(TaffyDisplay.FLEX));

            ItemStack nextOutput = info.outputItem();
            long nextAmount = info.outputAmount();
            if (!ItemStack.isSameItemSameComponents(currentOutput, nextOutput)) {
                currentOutput = nextOutput.copy();
                outputSlot.setItem(nextOutput.isEmpty() ? ItemStack.EMPTY : nextOutput.copyWithCount(1), false);
            }
            currentAmount = nextAmount;
            if (!nextOutput.isEmpty() && nextAmount > 1L) {
                countLabel.setText(Component.literal(EcoHostFormat.compactAmount(nextAmount)));
                countLabel.layout(l -> l.display(TaffyDisplay.FLEX));
            } else {
                countLabel.layout(l -> l.display(TaffyDisplay.NONE));
            }
        }

        private void clear() {
            fxNumber = 0;
            upperTier = 0;
            lowerTier = 0;
            cell.removeClass("eco-crafting-cell-bg");
            cell.addClass("eco-crafting-cell-absent");
            topPlus.layout(l -> l.display(TaffyDisplay.NONE));
            botPlus.layout(l -> l.display(TaffyDisplay.NONE));
            slotOverlayContainer.layout(l -> l.display(TaffyDisplay.NONE));
            countLabel.layout(l -> l.display(TaffyDisplay.NONE));
            if (!currentOutput.isEmpty()) {
                currentOutput = ItemStack.EMPTY;
                outputSlot.setItem(ItemStack.EMPTY, false);
            }
            currentAmount = 0L;
        }

        private static String tierLabel(int tier) {
            return switch (tier) {
                case 1 -> "L4";
                case 2 -> "L6";
                case 3 -> "L9";
                default -> "-";
            };
        }

        private static void applyPlusClass(UIElement el, int tier, boolean top) {
            String prefix = top ? "eco-crafting-ft-top-" : "eco-crafting-ft-bot-";
            el.removeClass(prefix + "l4");
            el.removeClass(prefix + "l6");
            el.removeClass(prefix + "l9");
            if (tier <= 0) {
                el.layout(l -> l.display(TaffyDisplay.NONE));
                return;
            }
            String cls = tier >= 3 ? prefix + "l9" : (tier >= 2 ? prefix + "l6" : prefix + "l4");
            el.addClass(cls);
            el.layout(l -> l.display(TaffyDisplay.FLEX));
        }
    }
}
