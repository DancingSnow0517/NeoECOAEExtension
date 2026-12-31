package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.config.PowerUnit;
import appeng.api.stacks.AEKey;
import appeng.core.AEConfig;
import appeng.core.localization.ButtonToolTips;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity.ActiveJob;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity.Telemetry;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoCardGrid;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoFluidTank;
import cn.dancingsnow.neoecoae.ui.kit.EcoGauge;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import cn.dancingsnow.neoecoae.util.TemperatureFormat;
import cn.dancingsnow.neoecoae.util.WorkstationOverclock;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.slot.LocalSlot;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.SyncStrategy;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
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
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import org.jspecify.annotations.Nullable;

/**
 * Component-composed LDLib2 panel for the formed 3x2x2 Large Integrated Working Station,
 * faithfully matching the original 253px two-column ECO layout using pure Flexbox and {@code eco.lss}.
 */
public final class LargeWorkstationPanel {
    private static final int VISIBLE_TASK_ROWS = 3;

    private final @Nullable LargeIntegratedWorkingStationBlockEntity controller;
    private Telemetry telemetry;
    private boolean previewOverclock;
    private boolean previewActiveCooling;
    private int previewCoolantTier;
    private int previewPreheatTier;
    private ItemStack previewModuleStack = ItemStack.EMPTY;
    private FluidStack previewInputFluid = FluidStack.EMPTY;
    private FluidStack previewOutputFluid = FluidStack.EMPTY;

    private LargeWorkstationPanel(LargeIntegratedWorkingStationBlockEntity controller) {
        this.controller = controller;
        this.telemetry = controller.snapshotTelemetry();
    }

    private LargeWorkstationPanel(
        Telemetry telemetry,
        boolean overclock,
        boolean activeCooling,
        int coolantTier,
        int preheatTier,
        ItemStack installedModule,
        FluidStack inputFluid,
        FluidStack outputFluid
    ) {
        this.controller = null;
        this.telemetry = telemetry;
        this.previewOverclock = overclock;
        this.previewActiveCooling = activeCooling;
        this.previewCoolantTier = coolantTier;
        this.previewPreheatTier = preheatTier;
        this.previewModuleStack = installedModule;
        this.previewInputFluid = inputFluid;
        this.previewOutputFluid = outputFluid;
    }

    public static ModularUI create(LargeIntegratedWorkingStationBlockEntity controller, Player player) {
        return EcoModularUI.create(new LargeWorkstationPanel(controller).buildRoot(player), player);
    }

    /**
     * Builds a live, interactive preview of the Large Integrated Working Station UI without a
     * world block entity (used by the GuideME {@code <ModularUI>} extension).
     */
    public static UIElement createPreviewRoot(
        Telemetry telemetry,
        boolean overclock,
        boolean activeCooling,
        int coolantTier,
        int preheatTier,
        ItemStack installedModule,
        FluidStack inputFluid,
        FluidStack outputFluid
    ) {
        return new LargeWorkstationPanel(
            telemetry,
            overclock,
            activeCooling,
            coolantTier,
            preheatTier,
            installedModule,
            inputFluid,
            outputFluid
        ).buildRoot(null);
    }

    private UIElement buildRoot(@Nullable Player player) {
        Runnable[] refreshRef = new Runnable[1];
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-large-panel-root");
        root.setOverflowVisible(true);

        // 1. Header bar: 15x15 module badge + title + angled tech divider
        UIElement moduleBadge = new UIElement()
            .addClass("eco-module-badge-0")
            .layout(l -> l.width(15).height(15).flexShrink(0));

        TextElement headerTitle = new TextElement();
        headerTitle.setText("gui.neoecoae.large_workstation.title", true);
        headerTitle.addClass("eco-title-large");
        headerTitle.layout(l -> l.width(114).height(10).marginLeft(4));
        headerTitle.setOverflowVisible(false);

        UIElement headerDivider = new UIElement()
            .addClass("eco-header-divider")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(18)
                .top(5)
                .width(221)
                .height(10));
        headerDivider.setAllowHitTest(false);

        UIElement headerRow = EcoLayout.row(moduleBadge, headerTitle, headerDivider)
            .layout(l -> l.width(239).height(16).alignItems(AlignItems.CENTER));
        root.addChild(headerRow);

        // 2. Main two-column body (162 left + 7 gap + 70 right = 239 content, 253 total panel width)
        // ---- LEFT COLUMN (162px wide) ----
        // 2a. Task Queue (82px wide)
        TextElement queueHeading = label("gui.neoecoae.large_workstation.queue_heading", "eco-label-sm", 8);
        TextElement queueCountText = new TextElement();
        queueCountText.addClass("eco-label-xs-center");
        queueCountText.layout(l -> l.width(82).height(8));

        TextElement emptyTitle = new TextElement();
        emptyTitle.setText("gui.neoecoae.large_workstation.empty_task", true);
        emptyTitle.addClass("eco-label-sm-center");
        emptyTitle.layout(l -> l.width(69).height(9));

        TextElement emptyHint = new TextElement();
        emptyHint.setText("gui.neoecoae.large_workstation.queue_empty_hint", true);
        emptyHint.addClass("eco-label-xxs-muted-center");
        emptyHint.layout(l -> l.width(69).height(6));
        emptyHint.setOverflowVisible(false);

        UIElement emptyOverlay = EcoLayout.column(emptyTitle, emptyHint)
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(1)
                .top(1)
                .width(71)
                .height(78)
                .gapAll(2)
                .justifyContent(AlignContent.CENTER)
                .alignItems(AlignItems.CENTER));
        emptyOverlay.setAllowHitTest(false);

        RPCEmitter cancelJobRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, idx -> {
            if (controller != null && idx != null) {
                controller.cancelJob(idx);
            }
        }));

        EcoCardGrid.StyleConfig taskGridStyle = new EcoCardGrid.StyleConfig(
            0,
            0,
            8,
            8,
            6,
            1,
            "eco-tank-frame",
            "eco-card-grid-viewport",
            "eco-scrollbar-track",
            "eco-scroll-thumb-active",
            "eco-scroll-thumb-idle"
        );
        EcoCardGrid<IndexedJob, TaskCardView> taskGrid = EcoCardGrid.create(
            1,
            VISIBLE_TASK_ROWS,
            71,
            26,
            () -> createTaskCardView(cancelJobRpc),
            view -> view.slotContainer,
            (view, entry) -> {
                if (entry != null) {
                    view.show(entry);
                } else {
                    view.clear();
                }
            },
            taskGridStyle
        );
        taskGrid.frame().addChild(emptyOverlay);

        UIElement queueBox = taskGrid.root();
        queueBox.layout(l -> l.marginTop(1));

        queueCountText.layout(l -> l.width(82).height(8).marginTop(2));

        // 8 (heading) + 1 + 80 (box) + 2 + 8 (caption) = 99px; box spans y=9..89
        UIElement queueCol = EcoLayout.column(queueHeading, queueBox, queueCountText)
            .layout(l -> l.width(82).height(99));

        // 2b. Middle Controls Column (65px wide = 3px pad + 59px parallelBar + 3px pad, symmetric margins!)
        TextElement parallelTitle = label("gui.neoecoae.large_workstation.parallel_title", "eco-label-xxs", 6);
        parallelTitle.layout(l -> l.width(59));
        parallelTitle.setOverflowVisible(false);
        TextElement parallelCounter = new TextElement();
        parallelCounter.addClass("eco-label-compact");
        parallelCounter.layout(l -> l.width(59).height(9));
        parallelCounter.setOverflowVisible(false);

        UIElement parallelBar = EcoGauge.parallelBarRich(
            () -> {
                int max = telemetry.parallelMax();
                long used = telemetry.parallelUsed();
                return max > 0 ? Math.min(1.0, used / (double) max) : 0.0;
            },
            this::parallelRichTooltip
        );

        // 2 + 6 + 1 + 9 + 1 + 9 + 2 = 30px inside 32px -> spans y=9..41
        UIElement parallelCard = EcoLayout.column(parallelTitle, parallelCounter, parallelBar)
            .addClass("eco-group-frame-compact")
            .layout(l -> l.width(65).height(32).marginTop(9).gapAll(1));

        TextElement controlsTitle = label("gui.neoecoae.large_workstation.controls_heading", "eco-label-xxs", 6);
        controlsTitle.layout(l -> l.width(59));
        controlsTitle.setOverflowVisible(false);

        TextElement ocLabel = sizedLabel("gui.neoecoae.large_workstation.overclock_short", 22, "eco-label-xxs-center", 6);
        Button ocSwitch = new Button().noText();
        ocSwitch.addClass(isOverclockEnabled() ? "eco-toggle-on" : "eco-toggle-off");
        ocSwitch.layout(l -> l.width(15).height(26).marginTop(1).paddingAll(0));
        if (controller != null) {
            ocSwitch.setOnServerClick(e -> {
                if (e.button == 1) {
                    controller.togglePreheat();
                } else {
                    controller.setOverclockEnabled(!controller.isOverclockEnabled());
                }
            });
        } else {
            ocSwitch.setOnClick(e -> {
                if (e.button == 1) {
                    previewPreheatTier = previewPreheatTier == 0 ? 4 : (previewPreheatTier == 4 ? 6 : (previewPreheatTier == 6 ? 9 : 0));
                } else {
                    previewOverclock = !previewOverclock;
                }
                if (refreshRef[0] != null) refreshRef[0].run();
            });
        }
        ocSwitch.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = overclockRichTooltip());
        UIElement ocCol = EcoLayout.column(ocLabel, ocSwitch)
            .layout(l -> l.width(22).alignItems(AlignItems.CENTER));

        TextElement coolLabel = sizedLabel("gui.neoecoae.large_workstation.cooling_short", 22, "eco-label-xxs-center", 6);
        Button coolSwitch = new Button().noText();
        coolSwitch.addClass(isActiveCoolingEnabled() ? "eco-toggle-on" : "eco-toggle-off");
        coolSwitch.layout(l -> l.width(15).height(26).marginTop(1).paddingAll(0));
        if (controller != null) {
            coolSwitch.setOnServerClick(e -> controller.setActiveCoolingEnabled(!controller.isActiveCoolingEnabled()));
        } else {
            coolSwitch.setOnClick(e -> {
                previewActiveCooling = !previewActiveCooling;
                if (refreshRef[0] != null) refreshRef[0].run();
            });
        }
        coolSwitch.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = coolingRichTooltip());
        UIElement coolCol = EcoLayout.column(coolLabel, coolSwitch)
            .layout(l -> l.width(22).alignItems(AlignItems.CENTER));

        UIElement switchesRow = EcoLayout.row(ocCol, coolCol)
            .layout(l -> l.width(59).marginTop(1).gapColumn(4)
                .justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));

        // 2 + 6 + 2 + 32 + 2 = 44px inside 46px -> spans y=43..89 (2px below parallelCard, flush with queueBox!)
        UIElement controlsCard = EcoLayout.column(controlsTitle, switchesRow)
            .addClass("eco-group-frame-compact")
            .layout(l -> l.width(65).height(46).marginTop(2));

        TextElement bandCaption = new TextElement();
        bandCaption.addClass("eco-label-xxs-muted-center");
        bandCaption.layout(l -> l.width(65).height(7).marginTop(2));
        bandCaption.setOverflowVisible(false);

        UIElement centerCol = EcoLayout.column(parallelCard, controlsCard, bandCaption)
            .layout(l -> l.width(65).height(99));

        // 82 (queue) + 10 (gap) + 65 (center) = 157px inside 162px -> 10px gap to thermometer on the right too!
        UIElement leftUpper = EcoLayout.row(queueCol, centerCol)
            .layout(l -> l.width(162).height(99).gapColumn(10));

        var playerInv = EcoPlayerInventory.createPlayerInventory(player != null ? player.getInventory() : null, null);
        playerInv.hotbar.layout(l -> l.marginTop(4));

        // 99 + 3 gap + 76 playerInv = 178px exact (matches right column 41 + 3 + 6 + 52 + 76 = 178px!)
        UIElement leftColumn = EcoLayout.column(leftUpper, playerInv)
            .layout(l -> l.width(162).gapAll(3));

        // ---- RIGHT COLUMN (72px wide, right-aligned to 70px module & status cards) ----
        // 2c. Module Dark Tech Card (70x32) — starts at y=9 flush with queueBox & parallelCard!
        TextElement moduleHeading = label("gui.neoecoae.large_workstation.module_slot", "eco-label-xxs", 6);
        moduleHeading.layout(l -> l.width(70).marginTop(2));
        moduleHeading.setOverflowVisible(false);

        TextElement moduleNameText = new TextElement();
        moduleNameText.addClass("eco-label-light-xxs");
        moduleNameText.layout(l -> l.width(42).height(7));
        moduleNameText.setOverflowVisible(false);

        TextElement moduleStateText = new TextElement();
        moduleStateText.addClass("eco-label-light-muted-xxs");
        moduleStateText.layout(l -> l.width(42).height(7));
        moduleStateText.setOverflowVisible(false);

        UIElement moduleTextCol = EcoLayout.column(moduleNameText, moduleStateText)
            .layout(l -> l.width(46).paddingLeft(5).paddingTop(8).gapAll(2));

        UIElement circuitOverlay = new UIElement()
            .addClass("eco-module-circuit-1")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(41).top(3).width(28).height(28));
        circuitOverlay.setAllowHitTest(false);
        circuitOverlay.layout(l -> l.display(hasInstalledModule() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));

        ItemSlot moduleSlot;
        if (controller != null) {
            moduleSlot = new ItemSlot(new ItemResourceHandlerSlot(
                controller.moduleInventory().toResourceHandler(), 0
            ).setCanPlace(LargeWorkstationPanel::isAllowedModule));
        } else {
            ItemStacksResourceHandler previewModuleHandler = new ItemStacksResourceHandler(1);
            if (!previewModuleStack.isEmpty()) {
                previewModuleHandler.set(0, ItemResource.of(previewModuleStack), 1);
            }
            moduleSlot = new ItemSlot(new ItemResourceHandlerSlot(previewModuleHandler, 0)
                .setCanPlace(s -> false)
                .setCanTake(p -> false));
        }
        moduleSlot.addClass("eco-module-card-slot");
        moduleSlot.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(51).top(8).width(16).height(16));

        UIElement moduleCard = EcoLayout.row(moduleTextCol, circuitOverlay, moduleSlot)
            .addClass("eco-module-card")
            .layout(l -> l.width(70).height(32));

        UIElement moduleSection = EcoLayout.column(moduleHeading, moduleCard)
            .layout(l -> l.width(70).gapAll(1));

        // 2d. Telemetry Gauges Row (exact 72px: 12 + 5 + 10 + 2 + 20 + 3 + 20 = 72 matching gauge_conduits.png)
        TextElement energyHeaderLabel = new TextElement();
        energyHeaderLabel.setText(Component.literal(selectedPowerUnit().getSymbolName()));
        energyHeaderLabel.addClass("eco-label-xxs-center");
        energyHeaderLabel.layout(l -> l.width(12).height(6).marginLeft(2));

        TextElement inHeaderLabel = sizedLabel("gui.neoecoae.large_workstation.input_short", 20, "eco-label-xxs-center", 6);
        inHeaderLabel.layout(l -> l.marginLeft(1));

        TextElement outHeaderLabel = sizedLabel("gui.neoecoae.large_workstation.output_short", 20, "eco-label-xxs-center", 6);
        outHeaderLabel.layout(l -> l.marginLeft(3));

        UIElement gaugeLabels = EcoLayout.row(
            sizedLabel("gui.neoecoae.large_workstation.thermal_short", 14, "eco-label-xxs-center", 6),
            energyHeaderLabel,
            inHeaderLabel,
            outHeaderLabel
        ).layout(l -> l.width(72).height(6).alignItems(AlignItems.CENTER));

        FluidStacksResourceHandler inTankHandler;
        FluidStacksResourceHandler outTankHandler;
        if (controller != null) {
            LargeWorkstationInputHatchBlockEntity inHatch = controller.findInputHatch();
            LargeWorkstationOutputHatchBlockEntity outHatch = controller.findOutputHatch();
            inTankHandler = inHatch != null
                ? inHatch.internalTank()
                : new FluidStacksResourceHandler(1, LargeWorkstationInputHatchBlockEntity.CAPACITY);
            outTankHandler = outHatch != null
                ? outHatch.internalTank()
                : new FluidStacksResourceHandler(1, LargeWorkstationOutputHatchBlockEntity.CAPACITY);
        } else {
            inTankHandler = new FluidStacksResourceHandler(1, LargeWorkstationInputHatchBlockEntity.CAPACITY);
            if (!previewInputFluid.isEmpty()) {
                inTankHandler.set(0, FluidResource.of(previewInputFluid), previewInputFluid.getAmount());
            }
            outTankHandler = new FluidStacksResourceHandler(1, LargeWorkstationOutputHatchBlockEntity.CAPACITY);
            if (!previewOutputFluid.isEmpty()) {
                outTankHandler.set(0, FluidResource.of(previewOutputFluid), previewOutputFluid.getAmount());
            }
        }

        UIElement thermometer = EcoGauge.thermometerRich(this::temperatureRatio, this::temperatureRichTooltip);
        UIElement energyBar = EcoGauge.energyBarRich(this::energyRatio, this::energyRichTooltip);
        energyBar.layout(l -> l.marginLeft(5));
        UIElement inTank = EcoFluidTank.createBordered(inTankHandler, 0, controller != null, controller != null, 20, 48, 5);
        inTank.layout(l -> l.marginLeft(2));
        UIElement outTank = EcoFluidTank.createBordered(outTankHandler, 0, controller != null, false, 20, 48, 5);
        outTank.layout(l -> l.marginLeft(3));

        UIElement gaugesRow = EcoLayout.row(thermometer, energyBar, inTank, outTank)
            .addClass("eco-gauge-conduits")
            .layout(l -> l.width(72).height(52).alignItems(AlignItems.FLEX_START));

        UIElement gaugesSection = EcoLayout.column(gaugeLabels, gaugesRow)
            .layout(l -> l.width(72).marginTop(3));

        // 2e. Bottom-Right 3-Row Status Panel (70x76, aligns flush top & bottom with 76px player inventory!)
        UIElement tempChip = new UIElement()
            .addClass("eco-temp-icon-base")
            .layout(l -> l.width(12).height(12));
        UIElement tempSocket = EcoLayout.row(tempChip)
            .addClass("eco-status-icon-temp-idle")
            .layout(l -> l.width(18).height(16).paddingLeft(2).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement tempRowTitle = new TextElement();
        tempRowTitle.addClass("eco-label-xxs");
        tempRowTitle.layout(l -> l.width(45).height(6));
        tempRowTitle.setOverflowVisible(false);
        TextElement tempRowSub = new TextElement();
        tempRowSub.addClass("eco-label-xxs-muted");
        tempRowSub.layout(l -> l.width(45).height(6));
        tempRowSub.setOverflowVisible(false);
        UIElement tempStatusRow = EcoLayout.row(tempSocket, EcoLayout.column(tempRowTitle, tempRowSub).layout(l -> l.gapAll(2)))
            .layout(l -> l.width(68).height(24).gapColumn(2).alignItems(AlignItems.CENTER));
        tempStatusRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e ->
            e.hoverTooltips = temperatureRichTooltip());

        UIElement coolChip = new UIElement()
            .addClass("eco-cool-icon-2")
            .layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement coolSocket = EcoLayout.row(coolChip)
            .addClass("eco-status-icon-coolant-idle")
            .layout(l -> l.width(18).height(16).paddingLeft(2).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement coolRowTitle = new TextElement();
        coolRowTitle.addClass("eco-label-xxs");
        coolRowTitle.layout(l -> l.width(45).height(6));
        coolRowTitle.setOverflowVisible(false);
        TextElement coolRowSub = new TextElement();
        coolRowSub.addClass("eco-label-xxs-muted");
        coolRowSub.layout(l -> l.width(45).height(6));
        coolRowSub.setOverflowVisible(false);
        UIElement coolStatusRow = EcoLayout.row(coolSocket, EcoLayout.column(coolRowTitle, coolRowSub).layout(l -> l.gapAll(2)))
            .layout(l -> l.width(68).height(24).gapColumn(2).alignItems(AlignItems.CENTER));
        coolStatusRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e ->
            e.hoverTooltips = coolingRichTooltip());

        UIElement ocChip = new UIElement()
            .addClass("eco-overclock-icon-active")
            .layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement ocSocket = EcoLayout.row(ocChip)
            .addClass("eco-status-icon-overclock-idle")
            .layout(l -> l.width(18).height(16).paddingLeft(2).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement ocRowTitle = new TextElement();
        ocRowTitle.addClass("eco-label-xxs");
        ocRowTitle.layout(l -> l.width(45).height(6));
        ocRowTitle.setOverflowVisible(false);
        TextElement ocRowSub = new TextElement();
        ocRowSub.addClass("eco-label-xxs-muted");
        ocRowSub.layout(l -> l.width(45).height(6));
        ocRowSub.setOverflowVisible(false);
        UIElement ocStatusRow = EcoLayout.row(ocSocket, EcoLayout.column(ocRowTitle, ocRowSub).layout(l -> l.gapAll(2)))
            .layout(l -> l.width(68).height(24).gapColumn(2).alignItems(AlignItems.CENTER));
        ocStatusRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e ->
            e.hoverTooltips = overclockRichTooltip());

        UIElement statusPanel = EcoLayout.column(
            tempStatusRow,
            statusDivider(),
            coolStatusRow,
            statusDivider(),
            ocStatusRow
        ).addClass("eco-status-panel")
            .layout(l -> l.width(70).height(76).justifyContent(AlignContent.SPACE_BETWEEN));

        UIElement rightColumn = EcoLayout.column(moduleSection, gaugesSection, statusPanel)
            .layout(l -> l.width(72).alignItems(AlignItems.FLEX_END));

        UIElement bodyRow = EcoLayout.row(leftColumn, rightColumn)
            .layout(l -> l.width(239).gapColumn(5).alignItems(AlignItems.FLEX_START));
        root.addChild(bodyRow);

        // ---- Live refresh callback (high-frequency telemetry via single UI binding; low-frequency config via @DescSynced) ----
        Runnable refreshAll = () -> {
            ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
            boolean tempOn = WorkstationThermal.temperatureEnabled(diff);
            TemperatureUnit unit = NEClientConfig.temperatureUnit();

            Telemetry t = this.telemetry;
            double kelvin = t.temperature();
            boolean overheated = t.overheated();
            int parallelMax = t.parallelMax();
            long parallelUsed = t.parallelUsed();
            boolean overclock = isOverclockEnabled();
            boolean cooling = isActiveCoolingEnabled();
            int coolantTier = currentCoolantTier();
            double coolingPerSec = t.coolingPerSecond();
            double naturalCoolingPerSec = t.naturalCoolingPerSecond();
            boolean moduleInstalled = hasInstalledModule();
            List<ActiveJob> jobs = t.activeJobs();

            // Parallel & queue
            parallelCounter.setText(Component.literal(formatCompact(parallelUsed) + " / " + formatCompact(parallelMax)));
            queueCountText.setText(Component.translatable("gui.neoecoae.large_workstation.task_count", jobs.size()));

            emptyOverlay.layout(l -> l.display(jobs.isEmpty() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            List<IndexedJob> indexedJobs = new ArrayList<>(jobs.size());
            for (int i = 0; i < jobs.size(); i++) {
                indexedJobs.add(new IndexedJob(i, jobs.get(i)));
            }
            taskGrid.setItems(indexedJobs);

            // Controls switches
            ocSwitch.removeClass(overclock ? "eco-toggle-off" : "eco-toggle-on");
            ocSwitch.addClass(overclock ? "eco-toggle-on" : "eco-toggle-off");
            coolSwitch.removeClass(cooling ? "eco-toggle-off" : "eco-toggle-on");
            coolSwitch.addClass(cooling ? "eco-toggle-on" : "eco-toggle-off");

            Component bandName = temperatureBandName(tempOn, diff);
            bandCaption.setText(tempOn
                ? Component.translatable("gui.neoecoae.large_workstation.current_band", bandName)
                : Component.translatable("gui.neoecoae.large_workstation.coolant_mode"));

            // Module card
            moduleNameText.setText(Component.literal(resolveModuleTitle()));
            moduleStateText.setText(Component.translatable(moduleInstalled
                ? "gui.neoecoae.large_workstation.module_installed"
                : "gui.neoecoae.large_workstation.module_empty"));
            circuitOverlay.layout(l -> l.display(moduleInstalled ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            moduleBadge.removeClass(moduleInstalled ? "eco-module-badge-0" : "eco-module-badge-1");
            moduleBadge.addClass(moduleInstalled ? "eco-module-badge-1" : "eco-module-badge-0");

            // Status row 1: temperature
            int band = temperatureBand(kelvin);
            tempChip.removeClass("eco-temp-icon-base");
            tempChip.removeClass("eco-temp-icon-4");
            tempChip.removeClass("eco-temp-icon-6");
            tempChip.removeClass("eco-temp-icon-9");
            tempChip.addClass(switch (band) {
                case 4 -> "eco-temp-icon-4";
                case 6 -> "eco-temp-icon-6";
                case 9 -> "eco-temp-icon-9";
                default -> "eco-temp-icon-base";
            });
            tempRowTitle.setText(bandName);
            tempRowTitle.removeClass(overheated ? "eco-label-xxs" : "eco-label-xxs-danger");
            tempRowTitle.addClass(overheated ? "eco-label-xxs-danger" : "eco-label-xxs");
            tempRowSub.setText(tempOn
                ? Component.translatable("gui.neoecoae.large_workstation.temp_short",
                    TemperatureFormat.format(kelvin, unit, diff))
                : Component.translatable("gui.neoecoae.large_workstation.coolant_mode"));

            // Status row 2: coolant
            coolChip.removeClass("eco-cool-icon-2");
            coolChip.removeClass("eco-cool-icon-6");
            coolChip.removeClass("eco-cool-icon-9");
            if (coolantTier > 0) {
                coolChip.addClass(switch (coolantTier) {
                    case 6 -> "eco-cool-icon-6";
                    case 9 -> "eco-cool-icon-9";
                    default -> "eco-cool-icon-2";
                });
                coolChip.layout(l -> l.display(TaffyDisplay.FLEX));
            } else {
                coolChip.layout(l -> l.display(TaffyDisplay.NONE));
            }
            coolRowTitle.setText(coolantName(coolantTier));
            coolRowSub.setText(Component.literal(formatCoolingRate(
                coolingPerSec + naturalCoolingPerSec, unit, diff)));

            // Status row 3: overclock
            ocChip.layout(l -> l.display(overclock ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            ocRowTitle.setText(Component.translatable(overclock
                ? "gui.neoecoae.large_workstation.overclock_on"
                : "gui.neoecoae.large_workstation.overclock_off"));
            ocRowTitle.removeClass(overclock ? "eco-label-xxs" : "eco-label-xxs-ok");
            ocRowTitle.addClass(overclock ? "eco-label-xxs-ok" : "eco-label-xxs");
            ocRowSub.setText(Component.translatable("gui.neoecoae.large_workstation.parallel_cap_short",
                formatCompact(parallelMax)));
        };
        refreshRef[0] = refreshAll;
        refreshAll.run();

        if (controller != null && player != null) {
            // Single open-UI-only S2C binding for high-frequency runtime telemetry (zero idle network traffic when UI closed)
            BindableValue<Telemetry> telemetrySync = new BindableValue<>(telemetry);
            telemetrySync.bind(DataBindingBuilder.create(controller::snapshotTelemetry, v -> {})
                .syncType(Telemetry.class)
                .c2sStrategy(SyncStrategy.NONE)
                .build());
            telemetrySync.registerValueListener(v -> {
                if (v != null) {
                    telemetry = v;
                    refreshAll.run();
                }
            });
            telemetrySync.setDisplay(false);
            root.addChild(telemetrySync);

            if (player.level().isClientSide()) {
                root.addEventListener(UIEvents.TICK, e -> refreshAll.run());
            }
        }

        // 3. Out-of-flow Left 3-button rail (?, AE/FE display unit, K/°C/°F/%) + Right-top blue info tab
        Button guideBtn = player != null
            ? EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/large_integrated_working_station.md")
            : EcoSideBar.createGuideButton();
        root.addChild(EcoSideBar.leftButtons(List.of(
            guideBtn,
            buildPowerUnitButton(energyHeaderLabel),
            buildTempUnitButton(refreshAll)
        )));
        root.addChild(EcoSideBar.rightInfoTab(this::statusInfoTooltip));
        return root;
    }

    private Button buildPowerUnitButton(TextElement energyHeaderLabel) {
        PowerUnit initial = selectedPowerUnit();
        Button button = EcoSideBar.createIconButton(initial == PowerUnit.FE ? "eco-icon-power-fe" : "eco-icon-power-ae");
        UIElement icon = EcoSideBar.iconChild(button);
        button.setOnClick(e -> {
            AEConfig.instance().nextEnergyUnit(e.button == 1);
            PowerUnit unit = selectedPowerUnit();
            boolean useFe = unit == PowerUnit.FE;
            icon.removeClass(useFe ? "eco-icon-power-ae" : "eco-icon-power-fe");
            icon.addClass(useFe ? "eco-icon-power-fe" : "eco-icon-power-ae");
            energyHeaderLabel.setText(Component.literal(unit.getSymbolName()));
        });
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            PowerUnit unit = selectedPowerUnit();
            event.hoverTooltips = HoverTooltips.create(
                ButtonToolTips.PowerUnits.text().withStyle(ChatFormatting.WHITE),
                unit.textComponent().copy().withStyle(ChatFormatting.GRAY)
            );
        });
        return button;
    }

    private Button buildTempUnitButton(Runnable refreshAll) {
        TemperatureUnit initial = NEClientConfig.temperatureUnit();
        Button button = EcoSideBar.createIconButton(initial.iconClass());
        UIElement icon = EcoSideBar.iconChild(button);
        TemperatureUnit[] displayed = {initial};
        Runnable syncIcon = () -> {
            TemperatureUnit current = NEClientConfig.temperatureUnit();
            if (displayed[0] != current) {
                icon.removeClass(displayed[0].iconClass());
                icon.addClass(current.iconClass());
                displayed[0] = current;
            }
        };
        button.setOnClick(e -> {
            TemperatureUnit next = NEClientConfig.temperatureUnit().next();
            NEClientConfig.setTemperatureUnit(next);
            syncIcon.run();
            refreshAll.run();
        });
        button.addEventListener(UIEvents.TICK, e -> syncIcon.run());
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.large_workstation.temp_unit").withStyle(ChatFormatting.WHITE),
            Component.literal(NEClientConfig.temperatureUnit().symbol()).withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private boolean isOverclockEnabled() {
        return controller != null ? controller.isOverclockEnabled() : previewOverclock;
    }

    private boolean isActiveCoolingEnabled() {
        return controller != null ? controller.isActiveCoolingEnabled() : previewActiveCooling;
    }

    private int currentCoolantTier() {
        return controller != null ? controller.currentCoolantTier() : previewCoolantTier;
    }

    private int preheatTargetTier() {
        return controller != null ? controller.preheatTargetTier() : previewPreheatTier;
    }

    private boolean hasInstalledModule() {
        return controller != null ? controller.hasInstalledModule() : !previewModuleStack.isEmpty();
    }

    private List<Component> statusInfoTooltip() {
        List<Component> lines = new ArrayList<>();
        int jobCount = telemetry.activeJobs().size();
        int preheatTier = preheatTargetTier();
        lines.add(Component.translatable("gui.neoecoae.large_workstation.machine_status").withStyle(ChatFormatting.WHITE));
        if (telemetry.overheated()) {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.status_overheated").withStyle(ChatFormatting.RED));
        } else if (preheatTier > 0) {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.preheat_active", preheatTier)
                .withStyle(ChatFormatting.GRAY));
        } else if (jobCount > 0) {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.status_running").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.status_idle").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("gui.neoecoae.large_workstation.task_count", jobCount)
            .withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private HoverTooltips parallelRichTooltip() {
        int max = telemetry.parallelMax();
        long used = telemetry.parallelUsed();
        double ratio = max > 0 ? Math.clamp(used / (double) max, 0.0D, 1.0D) : 0.0D;
        return EcoTooltip.builder()
            .header(
                Component.translatable("gui.neoecoae.large_workstation.parallel_title"),
                Badge.info(Component.literal(EcoHostFormat.percent(ratio)))
            )
            .progressBar(ratio, 0xFFFA8CD8, 0xFFC23596)
            .divider()
            .kv(Component.translatable("gui.neoecoae.tooltip.used"), formatCompact(used), EcoTooltip.COLOR_PINK)
            .kv(Component.translatable("gui.neoecoae.tooltip.limit"), formatCompact(max), EcoTooltip.COLOR_VALUE)
            .toHoverTooltips();
    }

    private double temperatureRatio() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        if (!WorkstationThermal.temperatureEnabled(diff)) {
            return 0.0;
        }
        double kelvin = controller != null ? controller.thermalState().temperature() : telemetry.temperature();
        return WorkstationThermal.toPercent(kelvin, diff) / 100.0;
    }

    private double energyRatio() {
        double stored = controller != null ? controller.internalAePower() : telemetry.internalAePower();
        return stored / LargeIntegratedWorkingStationBlockEntity.MAX_AE_STORAGE;
    }

    private HoverTooltips temperatureRichTooltip() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        if (!WorkstationThermal.temperatureEnabled(diff)) {
            return EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.large_workstation.thermal_short"),
                    Badge.info(Component.translatable("gui.neoecoae.large_workstation.coolant_mode"))
                )
                .toHoverTooltips();
        }
        boolean overheated = telemetry.overheated();
        double ratio = Math.clamp(WorkstationThermal.toPercent(telemetry.temperature(), diff) / 100.0D, 0.0D, 1.0D);
        Component bandName = temperatureBandName(true, diff);
        Badge badge = overheated
            ? Badge.danger(Component.translatable("gui.neoecoae.large_workstation.status_overheated"))
            : (temperatureBand(telemetry.temperature()) >= 6 ? Badge.warn(bandName) : Badge.info(bandName));
        int barStart = overheated ? 0xFFFF6B73 : (ratio >= 0.65D ? 0xFFFFB85C : 0xFF56C9FF);
        int barEnd = overheated ? 0xFFC42B35 : (ratio >= 0.65D ? 0xFFD96E24 : 0xFF2874DB);
        return EcoTooltip.builder()
            .header(Component.translatable("gui.neoecoae.large_workstation.thermal_short"), badge)
            .progressBar(ratio, barStart, barEnd)
            .divider()
            .kv(
                Component.translatable("gui.neoecoae.tooltip.temperature"),
                TemperatureFormat.format(telemetry.temperature(), NEClientConfig.temperatureUnit(), diff),
                overheated ? EcoTooltip.COLOR_RED : EcoTooltip.COLOR_CYAN
            )
            .kv(
                Component.translatable("gui.neoecoae.tooltip.thermal_band"),
                bandName,
                overheated ? EcoTooltip.COLOR_RED : EcoTooltip.COLOR_VALUE
            )
            .toHoverTooltips();
    }

    private HoverTooltips coolingRichTooltip() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        TemperatureUnit unit = NEClientConfig.temperatureUnit();
        boolean on = isActiveCoolingEnabled();
        return EcoTooltip.builder()
            .header(
                Component.translatable("gui.neoecoae.large_workstation.active_cooling"),
                on ? Badge.ok(Component.translatable("gui.neoecoae.common.enabled"))
                    : Badge.muted(Component.translatable("gui.neoecoae.common.disabled"))
            )
            .divider()
            .kv(
                Component.translatable("gui.neoecoae.tooltip.coolant"),
                coolantName(currentCoolantTier()),
                currentCoolantTier() > 0 ? EcoTooltip.COLOR_CYAN : EcoTooltip.COLOR_LABEL
            )
            .kv(
                Component.translatable("gui.neoecoae.tooltip.active_cooling"),
                formatCoolingRate(telemetry.coolingPerSecond(), unit, diff),
                EcoTooltip.COLOR_BLUE
            )
            .kv(
                Component.translatable("gui.neoecoae.tooltip.passive_cooling"),
                formatCoolingRate(telemetry.naturalCoolingPerSecond(), unit, diff),
                EcoTooltip.COLOR_VALUE
            )
            .toHoverTooltips();
    }

    private static String formatCoolingRate(double kelvinPerSec, TemperatureUnit unit, ThermalDifficulty diff) {
        double scaled = switch (unit) {
            case KELVIN, CELSIUS -> kelvinPerSec;
            case FAHRENHEIT -> kelvinPerSec * 9.0 / 5.0;
            case PERCENT -> kelvinPerSec * 100.0 / WorkstationThermal.temperatureSpan(diff);
        };
        return String.format(Locale.ROOT, "-%.2f %s/s", Math.max(0.0, scaled), unit.symbol());
    }

    private HoverTooltips overclockRichTooltip() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        double energyMult = WorkstationThermal.energyMultiplier(telemetry.temperature(), diff);
        int preheatTier = preheatTargetTier();
        boolean on = isOverclockEnabled();
        EcoTooltip.Builder b = EcoTooltip.builder()
            .header(
                Component.translatable("gui.neoecoae.large_workstation.overclock"),
                on ? Badge.ok(Component.translatable("gui.neoecoae.common.enabled"))
                    : Badge.muted(Component.translatable("gui.neoecoae.common.disabled"))
            )
            .divider()
            .kv(Component.translatable("gui.neoecoae.tooltip.limit"), formatCompact(telemetry.parallelMax()), EcoTooltip.COLOR_PINK)
            .kv(
                Component.translatable("gui.neoecoae.tooltip.energy_mult"),
                String.format(Locale.ROOT, "x%.2f", energyMult),
                energyMult > 1.0D ? EcoTooltip.COLOR_AMBER : EcoTooltip.COLOR_VALUE
            );
        if (preheatTier > 0) {
            b.kv(
                Component.translatable("gui.neoecoae.large_workstation.preheat"),
                "L" + preheatTier,
                EcoTooltip.COLOR_AMBER
            );
        }
        return b.divider()
            .hint(Component.translatable("gui.neoecoae.large_workstation.overclock_hint"))
            .toHoverTooltips();
    }

    private HoverTooltips energyRichTooltip() {
        PowerUnit unit = selectedPowerUnit();
        double stored = PowerUnit.AE.convertTo(unit, telemetry.internalAePower());
        double capacity = PowerUnit.AE.convertTo(unit, LargeIntegratedWorkingStationBlockEntity.MAX_AE_STORAGE);
        double ratio = Math.clamp(
            telemetry.internalAePower() / LargeIntegratedWorkingStationBlockEntity.MAX_AE_STORAGE,
            0.0D,
            1.0D
        );
        return EcoTooltip.builder()
            .header(
                Component.translatable("gui.neoecoae.crafting.ui.energy_short"),
                Badge.purple(Component.literal(EcoHostFormat.percent(ratio)))
            )
            .progressBar(ratio, 0xFFDC7BFF, 0xFF8C36D9)
            .divider()
            .kv(
                Component.translatable("gui.neoecoae.tooltip.stored_energy"),
                formatCompact(stored) + " / " + formatCompact(capacity) + " " + unit.getSymbolName(),
                EcoTooltip.COLOR_PURPLE
            )
            .toHoverTooltips();
    }

    private static PowerUnit selectedPowerUnit() {
        return AEConfig.instance().getSelectedEnergyUnit();
    }

    private String resolveModuleTitle() {
        if (controller != null) {
            WorkstationModule module = controller.installedModule();
            if (module != null) {
                return module.item().getDefaultInstance().getHoverName().getString();
            }
            return Component.translatable("gui.neoecoae.large_workstation.band_regular").getString();
        }
        if (!previewModuleStack.isEmpty()) {
            return previewModuleStack.getHoverName().getString();
        }
        return Component.translatable("gui.neoecoae.large_workstation.band_regular").getString();
    }

    private Component temperatureBandName(boolean tempOn, ThermalDifficulty diff) {
        if (!tempOn) {
            return Component.translatable("gui.neoecoae.large_workstation.coolant_mode");
        }
        if (telemetry.overheated()) {
            return Component.translatable("gui.neoecoae.large_workstation.status_overheated");
        }
        int band = temperatureBand(telemetry.temperature());
        return band == 0
            ? Component.translatable("gui.neoecoae.large_workstation.band_regular")
            : Component.literal("L" + band);
    }

    private static int temperatureBand(double kelvin) {
        if (!Double.isFinite(kelvin)) {
            return 0;
        }
        if (kelvin >= WorkstationOverclock.TIER_9.minimumTemperature()) {
            return 9;
        }
        if (kelvin >= WorkstationOverclock.TIER_6.minimumTemperature()) {
            return 6;
        }
        if (kelvin >= WorkstationOverclock.TIER_2.minimumTemperature()) {
            return 4;
        }
        return 0;
    }

    private static Component coolantName(int tier) {
        return switch (tier) {
            case 2 -> Component.translatable("gui.neoecoae.large_workstation.cooling_water");
            case 6 -> Component.translatable("gui.neoecoae.large_workstation.cooling_sodium");
            case 9 -> Component.translatable("gui.neoecoae.large_workstation.cooling_cryotheum");
            default -> Component.translatable("gui.neoecoae.large_workstation.no_coolant");
        };
    }

    private static TextElement label(String translationKey, String cssClass, int height) {
        TextElement text = new TextElement();
        text.setText(translationKey, true);
        text.addClass(cssClass);
        text.layout(l -> l.height(height));
        return text;
    }

    private static TextElement sizedLabel(String translationKey, int width, String cssClass, int height) {
        TextElement text = new TextElement();
        text.setText(translationKey, true);
        text.addClass(cssClass);
        text.layout(l -> l.width(width).height(height));
        return text;
    }

    private static UIElement statusDivider() {
        return new UIElement()
            .addClass("eco-status-divider")
            .layout(l -> l.width(68).height(1));
    }

    private static boolean isAllowedModule(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(WorkstationContent.BLANK_UPGRADE_MODULE.get())) {
            return true;
        }
        for (WorkstationModule module : NERegistries.WORKSTATION_MODULE) {
            if (module.matches(stack)) {
                return true;
            }
        }
        return false;
    }

    private static String formatEnergyCompact(double value) {
        if (value >= 1_000_000_000_000.0) {
            return String.format(Locale.ROOT, "%.2fT", value / 1_000_000_000_000.0);
        }
        if (value >= 1_000_000_000.0) {
            return String.format(Locale.ROOT, "%.2fG", value / 1_000_000_000.0);
        }
        if (value >= 1_000_000.0) {
            return String.format(Locale.ROOT, "%.2fM", value / 1_000_000.0);
        }
        if (value >= 1_000.0) {
            return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
        }
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static String formatCompact(double value) {
        if (value >= 1_000_000_000.0) {
            return String.format(Locale.ROOT, "%.1fG", value / 1_000_000_000.0);
        }
        if (value >= 1_000_000.0) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 1_000.0) {
            return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
        }
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private record IndexedJob(int index, ActiveJob job) {
    }

    private static final class TaskCardView {
        final UIElement slotContainer;
        final UIElement card;
        final ItemSlot iconSlot;
        final TextElement title;
        final TextElement count;
        final TextElement percent;
        @org.jspecify.annotations.Nullable AEKey renderedKey;
        @org.jspecify.annotations.Nullable IndexedJob boundEntry;

        TaskCardView(
            UIElement slotContainer,
            UIElement card,
            ItemSlot iconSlot,
            TextElement title,
            TextElement count,
            TextElement percent
        ) {
            this.slotContainer = slotContainer;
            this.card = card;
            this.iconSlot = iconSlot;
            this.title = title;
            this.count = count;
            this.percent = percent;
        }

        void show(IndexedJob entry) {
            this.boundEntry = entry;
            ActiveJob job = entry.job();
            card.layout(l -> l.display(TaffyDisplay.FLEX));
            AEKey primaryKey = job.outputs().isEmpty() ? null : job.outputs().getFirst().what();
            if (!java.util.Objects.equals(renderedKey, primaryKey)) {
                renderedKey = primaryKey;
                iconSlot.setItem(
                    primaryKey == null ? ItemStack.EMPTY : EcoFilterSlot.toDisplayStack(primaryKey),
                    false
                );
            }
            String name = primaryKey == null ? "-" : primaryKey.getDisplayName().getString();
            title.setText(Component.literal(name));
            count.setText(Component.literal("×" + formatCompact(job.craftCount())));
            int pct = (int) Math.round(Math.clamp(job.progress(), 0.0, 1.0) * 100.0);
            percent.setText(Component.literal(pct + "%"));
            percent.removeClass(pct > 0 ? "eco-label-xxs-muted" : "eco-label-xxs-ok");
            percent.addClass(pct > 0 ? "eco-label-xxs-ok" : "eco-label-xxs-muted");
        }

        void clear() {
            this.boundEntry = null;
            card.layout(l -> l.display(TaffyDisplay.NONE));
        }
    }

    private TaskCardView createTaskCardView(RPCEmitter cancelJobRpc) {
        ItemSlot iconSlot = new ItemSlot(new LocalSlot());
        iconSlot.addClass("eco-task-icon-slot");
        iconSlot.layout(l -> l.width(18).height(18).flexShrink(0));

        TextElement rTitle = new TextElement();
        rTitle.addClass("eco-label-xxs");
        rTitle.layout(l -> l.width(42).height(6));
        rTitle.setOverflowVisible(false);

        TextElement rCount = new TextElement();
        rCount.addClass("eco-label-xxs-muted");
        rCount.layout(l -> l.width(29).height(5));
        rCount.setOverflowVisible(false);

        TextElement rPercent = new TextElement();
        rPercent.addClass("eco-label-xxs-muted");
        rPercent.layout(l -> l.width(29).height(5));
        rPercent.setOverflowVisible(false);

        TaskCardView[] viewRef = new TaskCardView[1];

        Button cancelBtn = new Button().noText();
        cancelBtn.addClass("eco-clear-fluid-btn");
        cancelBtn.layout(l -> l.width(12).height(11).flexShrink(0).paddingAll(0));
        cancelBtn.setOnClick(e -> {
            if (e.button == 0 && viewRef[0] != null && viewRef[0].boundEntry != null) {
                cancelJobRpc.send(viewRef[0].boundEntry.index());
            }
        });
        cancelBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.large_workstation.return_task").withStyle(ChatFormatting.WHITE)
        ));

        UIElement metaCol = EcoLayout.column(rCount, rPercent)
            .layout(l -> l.width(29).height(11).gapAll(1).justifyContent(AlignContent.CENTER));
        UIElement bottomRow = EcoLayout.row(metaCol, cancelBtn)
            .layout(l -> l.width(42).height(11).gapColumn(1).alignItems(AlignItems.CENTER));
        UIElement rightCol = EcoLayout.column(rTitle, bottomRow)
            .layout(l -> l.width(42).height(18).gapAll(1));

        UIElement card = EcoLayout.row(iconSlot, rightCol)
            .addClass("eco-task-card")
            .layout(l -> l.width(69).height(24).paddingHorizontal(3).paddingVertical(3)
                .gapColumn(3).alignItems(AlignItems.CENTER).display(TaffyDisplay.NONE));
        card.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            IndexedJob entry = viewRef[0] == null ? null : viewRef[0].boundEntry;
            if (entry != null) {
                ActiveJob job = entry.job();
                Component name = job.outputs().isEmpty()
                    ? Component.literal("-")
                    : job.outputs().getFirst().what().getDisplayName();
                double ratio = Math.clamp(job.progress(), 0.0, 1.0);
                PowerUnit powerUnit = selectedPowerUnit();
                double displayPower = PowerUnit.AE.convertTo(powerUnit, job.lockedAeCost());
                event.hoverTooltips = EcoTooltip.builder()
                    .header(name, Badge.info(Component.literal(EcoHostFormat.percent(ratio))))
                    .progressBar(ratio, 0xFF5EE39A, 0xFF289E68)
                    .divider()
                    .kv(
                        Component.translatable("gui.neoecoae.tooltip.count"),
                        "×" + EcoHostFormat.fullNumber(job.craftCount()),
                        EcoTooltip.COLOR_CYAN
                    )
                    .kv(
                        Component.translatable("gui.neoecoae.crafting.ui.energy_short"),
                        formatEnergyCompact(displayPower) + " " + powerUnit.getSymbolName(),
                        EcoTooltip.COLOR_PURPLE
                    )
                    .toHoverTooltips();
            }
        });

        UIElement slotContainer = EcoLayout.column(card)
            .layout(l -> l.width(71).height(26).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));

        TaskCardView view = new TaskCardView(slotContainer, card, iconSlot, rTitle, rCount, rPercent);
        viewRef[0] = view;
        return view;
    }
}
