package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.config.PowerUnit;
import appeng.core.AEConfig;
import appeng.core.localization.ButtonToolTips;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import cn.dancingsnow.neoecoae.block.entity.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.LargeIntegratedWorkingStationBlockEntity.ActiveJob;
import cn.dancingsnow.neoecoae.block.entity.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.LargeWorkstationOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoFluidTank;
import cn.dancingsnow.neoecoae.ui.kit.EcoGauge;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.util.TemperatureFormat;
import cn.dancingsnow.neoecoae.util.WorkstationOverclock;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.IBinding;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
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
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;

/**
 * Component-composed LDLib2 panel for the formed 3x2x2 Large Integrated Working Station,
 * faithfully matching the original 253px two-column ECO layout using pure Flexbox and {@code eco.lss}.
 */
public final class LargeWorkstationPanel {
    private static final int VISIBLE_TASK_ROWS = 3;

    private final LargeIntegratedWorkingStationBlockEntity controller;
    private final AtomicReference<TemperatureUnit> clientUnit = new AtomicReference<>(NEClientConfig.temperatureUnit());

    private double syncedKelvin;
    private boolean syncedOverheated;
    private int syncedParallelMax;
    private long syncedParallelUsed;
    private int syncedJobCount;
    private double syncedAe;
    private boolean syncedOverclock;
    private boolean syncedCooling;
    private int syncedPreheatTier;
    private int syncedCoolantTier;
    private double syncedCoolingPerSec;
    private double syncedNaturalCoolingPerSec;
    private boolean syncedModuleInstalled;
    private String syncedModuleTitle;

    private LargeWorkstationPanel(LargeIntegratedWorkingStationBlockEntity controller) {
        this.controller = controller;
        this.syncedKelvin = controller.thermalState().temperature();
        this.syncedOverheated = controller.thermalState().overheated();
        this.syncedParallelMax = controller.currentMaxParallelism();
        this.syncedParallelUsed = controller.currentParallelUsed();
        this.syncedJobCount = controller.activeJobs().size();
        this.syncedAe = controller.internalAePower();
        this.syncedOverclock = controller.isOverclockEnabled();
        this.syncedCooling = controller.isActiveCoolingEnabled();
        this.syncedPreheatTier = controller.preheatTargetTier();
        this.syncedCoolantTier = controller.currentCoolantTier();
        this.syncedCoolingPerSec = controller.lastCoolingPerSecond();
        this.syncedNaturalCoolingPerSec = controller.lastNaturalCoolingPerSecond();
        this.syncedModuleInstalled = !controller.moduleInventory().getStackInSlot(0).isEmpty();
        this.syncedModuleTitle = resolveModuleTitle();
    }

    public static ModularUI create(LargeIntegratedWorkingStationBlockEntity controller, Player player) {
        return EcoModularUI.create(new LargeWorkstationPanel(controller).buildRoot(player), player);
    }

    private UIElement buildRoot(Player player) {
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
        emptyHint.addClass("eco-label-xs-center");
        emptyHint.layout(l -> l.width(69).height(8));

        UIElement emptyOverlay = EcoLayout.column(emptyTitle, emptyHint)
            .layout(l -> l.widthPercent(100).heightPercent(100).gapAll(2)
                .justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));

        List<UIElement> rowContainers = new ArrayList<>(VISIBLE_TASK_ROWS);
        List<TextElement> rowTitles = new ArrayList<>(VISIBLE_TASK_ROWS);
        List<TextElement> rowDetails = new ArrayList<>(VISIBLE_TASK_ROWS);
        List<Button> rowCancelBtns = new ArrayList<>(VISIBLE_TASK_ROWS);

        EcoScrollContainer queueScroll = EcoScrollContainer.framed(71, 78);
        UIElement viewport = queueScroll.viewport();
        viewport.layout(l -> l.justifyContent(AlignContent.SPACE_BETWEEN));

        for (int r = 0; r < VISIBLE_TASK_ROWS; r++) {
            final int rowIdx = r;
            TextElement rTitle = new TextElement();
            rTitle.addClass("eco-label-xs");
            rTitle.layout(l -> l.width(50).height(8));

            TextElement rDetail = new TextElement();
            rDetail.addClass("eco-label-xs");
            rDetail.layout(l -> l.width(50).height(8));

            Button cancelBtn = new Button().noText();
            cancelBtn.addClass("eco-clear-fluid-btn");
            cancelBtn.layout(l -> l.width(12).height(11).paddingAll(0));
            cancelBtn.setOnServerClick(e -> controller.cancelJob(queueScroll.scrollBar().offset() + rowIdx));
            cancelBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
                Component.translatable("gui.neoecoae.large_workstation.return_task").withStyle(ChatFormatting.WHITE)
            ));

            UIElement card = EcoLayout.row(EcoLayout.column(rTitle, rDetail).layout(l -> l.gapAll(1)), cancelBtn)
                .addClass("eco-task-card")
                .layout(l -> l.width(69).height(24).paddingHorizontal(3).paddingVertical(2)
                    .justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
            card.layout(l -> l.display(TaffyDisplay.NONE));

            UIElement rowSlot = EcoLayout.column(card)
                .layout(l -> l.width(69).height(24).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
            if (r == 1) {
                rowSlot.addChild(emptyOverlay);
            }
            rowContainers.add(card);
            rowTitles.add(rTitle);
            rowDetails.add(rDetail);
            rowCancelBtns.add(cancelBtn);
            viewport.addChild(rowSlot);

            if (r < VISIBLE_TASK_ROWS - 1) {
                UIElement divider = new UIElement()
                    .addClass("eco-task-row-divider")
                    .layout(l -> l.width(69).height(1));
                viewport.addChild(divider);
            }
        }

        UIElement queueBox = queueScroll.root();
        queueBox.layout(l -> l.marginTop(1));

        queueCountText.layout(l -> l.width(82).height(8).marginTop(2));

        // 8 (heading) + 1 + 80 (box) + 2 + 8 (caption) = 99px; box spans y=9..89
        UIElement queueCol = EcoLayout.column(queueHeading, queueBox, queueCountText)
            .layout(l -> l.width(82).height(99));

        // 2b. Middle Controls Column (65px wide = 3px pad + 59px parallelBar + 3px pad, symmetric margins!)
        TextElement parallelTitle = label("gui.neoecoae.large_workstation.parallel_title", "eco-label-sm", 8);
        TextElement parallelCounter = new TextElement();
        parallelCounter.addClass("eco-label-md");
        parallelCounter.layout(l -> l.height(9));

        UIElement parallelBar = EcoGauge.parallelBar(
            () -> syncedParallelMax > 0 ? syncedParallelUsed / (double) syncedParallelMax : 0.0,
            this::parallelTooltip
        );

        // 2 + 8 + 1 + 9 + 1 + 9 + 2 = 32px -> spans y=9..41
        UIElement parallelCard = EcoLayout.column(parallelTitle, parallelCounter, parallelBar)
            .addClass("eco-group-frame-compact")
            .layout(l -> l.width(65).height(32).marginTop(9).gapAll(1));

        TextElement controlsTitle = label("gui.neoecoae.large_workstation.controls_heading", "eco-label-sm", 7);
        controlsTitle.layout(l -> l.marginTop(2));

        TextElement ocLabel = sizedLabel("gui.neoecoae.large_workstation.overclock_short", 15, "eco-label-xs-center", 7);
        Button ocSwitch = new Button().noText();
        ocSwitch.addClass(syncedOverclock ? "eco-toggle-on" : "eco-toggle-off");
        ocSwitch.layout(l -> l.width(15).height(26).paddingAll(0));
        ocSwitch.setOnServerClick(e -> {
            if (e.button == 1) {
                controller.togglePreheat();
            } else {
                controller.setOverclockEnabled(!controller.isOverclockEnabled());
            }
        });
        ocSwitch.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.large_workstation.overclock").withStyle(ChatFormatting.WHITE),
            Component.translatable(syncedOverclock
                ? "gui.neoecoae.common.enabled"
                : "gui.neoecoae.common.disabled").withStyle(ChatFormatting.GRAY),
            Component.translatable("gui.neoecoae.large_workstation.overclock_hint").withStyle(ChatFormatting.GRAY)
        ));
        UIElement ocCol = EcoLayout.column(ocLabel, ocSwitch)
            .layout(l -> l.width(15).gapAll(1).alignItems(AlignItems.CENTER));

        TextElement coolLabel = sizedLabel("gui.neoecoae.large_workstation.cooling_short", 15, "eco-label-xs-center", 7);
        Button coolSwitch = new Button().noText();
        coolSwitch.addClass(syncedCooling ? "eco-toggle-on" : "eco-toggle-off");
        coolSwitch.layout(l -> l.width(15).height(26).paddingAll(0));
        coolSwitch.setOnServerClick(e -> controller.setActiveCoolingEnabled(!controller.isActiveCoolingEnabled()));
        coolSwitch.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.large_workstation.active_cooling").withStyle(ChatFormatting.WHITE),
            Component.translatable(syncedCooling
                ? "gui.neoecoae.common.enabled"
                : "gui.neoecoae.common.disabled").withStyle(ChatFormatting.GRAY)
        ));
        UIElement coolCol = EcoLayout.column(coolLabel, coolSwitch)
            .layout(l -> l.width(15).gapAll(1).alignItems(AlignItems.CENTER));

        // 2 + 7 + 1 + 26 + 2 = 38px -> spans y=51..89 (bottom aligns flush with queueBox!)
        UIElement controlsCard = EcoLayout.row(ocCol, coolCol)
            .addClass("eco-group-frame-compact")
            .layout(l -> l.width(65).height(38).marginTop(1).gapColumn(10)
                .justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));

        TextElement bandCaption = new TextElement();
        bandCaption.addClass("eco-label-xs-center");
        bandCaption.layout(l -> l.width(65).height(8).marginTop(2));

        UIElement centerCol = EcoLayout.column(parallelCard, controlsTitle, controlsCard, bandCaption)
            .layout(l -> l.width(65).height(99));

        // 82 (queue) + 10 (gap) + 65 (center) = 157px inside 162px -> 10px gap to thermometer on the right too!
        UIElement leftUpper = EcoLayout.row(queueCol, centerCol)
            .layout(l -> l.width(162).height(99).gapColumn(10));

        var playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));

        // 99 + 3 gap + 76 playerInv = 178px exact (matches right column 41 + 3 + 6 + 52 + 76 = 178px!)
        UIElement leftColumn = EcoLayout.column(leftUpper, playerInv)
            .layout(l -> l.width(162).gapAll(3));

        // ---- RIGHT COLUMN (72px wide, right-aligned to 70px module & status cards) ----
        // 2c. Module Dark Tech Card (70x32) — starts at y=9 flush with queueBox & parallelCard!
        TextElement moduleHeading = label("gui.neoecoae.large_workstation.module_slot", "eco-label-sm", 8);

        TextElement moduleNameText = new TextElement();
        moduleNameText.addClass("eco-label-light");
        moduleNameText.layout(l -> l.width(40).height(9));

        TextElement moduleStateText = new TextElement();
        moduleStateText.addClass("eco-label-light-muted");
        moduleStateText.layout(l -> l.width(40).height(8));

        UIElement moduleTextCol = EcoLayout.column(moduleNameText, moduleStateText)
            .layout(l -> l.width(44).paddingLeft(5).paddingTop(5).gapAll(2));

        UIElement circuitOverlay = new UIElement()
            .addClass("eco-module-circuit-1")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(41).top(3).width(28).height(28));
        circuitOverlay.setAllowHitTest(false);
        circuitOverlay.layout(l -> l.display(syncedModuleInstalled ? TaffyDisplay.FLEX : TaffyDisplay.NONE));

        ItemSlot moduleSlot = new ItemSlot(new ItemResourceHandlerSlot(
            controller.moduleInventory().toResourceHandler(), 0
        ).setCanPlace(LargeWorkstationPanel::isAllowedModule));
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

        LargeWorkstationInputHatchBlockEntity inHatch = controller.findInputHatch();
        LargeWorkstationOutputHatchBlockEntity outHatch = controller.findOutputHatch();
        FluidStacksResourceHandler inTankHandler = inHatch != null
            ? inHatch.internalTank()
            : new FluidStacksResourceHandler(1, LargeWorkstationInputHatchBlockEntity.CAPACITY);
        FluidStacksResourceHandler outTankHandler = outHatch != null
            ? outHatch.internalTank()
            : new FluidStacksResourceHandler(1, LargeWorkstationOutputHatchBlockEntity.CAPACITY);

        UIElement thermometer = EcoGauge.thermometer(this::temperatureRatio, this::temperatureTooltip);
        UIElement energyBar = EcoGauge.energyBar(this::energyRatio, this::energyTooltip);
        energyBar.layout(l -> l.marginLeft(5));
        UIElement inTank = EcoFluidTank.createBordered(inTankHandler, 0, true, true, 20, 48, 5);
        inTank.layout(l -> l.marginLeft(2));
        UIElement outTank = EcoFluidTank.createBordered(outTankHandler, 0, true, false, 20, 48, 5);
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
        tempRowTitle.addClass("eco-label-sm");
        tempRowTitle.layout(l -> l.width(45).height(8));
        TextElement tempRowSub = new TextElement();
        tempRowSub.addClass("eco-label-xs");
        tempRowSub.layout(l -> l.width(45).height(8));
        UIElement tempStatusRow = EcoLayout.row(tempSocket, EcoLayout.column(tempRowTitle, tempRowSub).layout(l -> l.gapAll(1)))
            .layout(l -> l.width(68).height(24).gapColumn(2).alignItems(AlignItems.CENTER));
        tempStatusRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e ->
            e.hoverTooltips = HoverTooltips.create(temperatureTooltip().toArray(Object[]::new)));

        UIElement coolChip = new UIElement()
            .addClass("eco-cool-icon-2")
            .layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement coolSocket = EcoLayout.row(coolChip)
            .addClass("eco-status-icon-coolant-idle")
            .layout(l -> l.width(18).height(16).paddingLeft(2).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement coolRowTitle = new TextElement();
        coolRowTitle.addClass("eco-label-sm");
        coolRowTitle.layout(l -> l.width(45).height(8));
        TextElement coolRowSub = new TextElement();
        coolRowSub.addClass("eco-label-xs");
        coolRowSub.layout(l -> l.width(45).height(8));
        UIElement coolStatusRow = EcoLayout.row(coolSocket, EcoLayout.column(coolRowTitle, coolRowSub).layout(l -> l.gapAll(1)))
            .layout(l -> l.width(68).height(24).gapColumn(2).alignItems(AlignItems.CENTER));
        coolStatusRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e ->
            e.hoverTooltips = HoverTooltips.create(coolingTooltip().toArray(Object[]::new)));

        UIElement ocChip = new UIElement()
            .addClass("eco-overclock-icon-active")
            .layout(l -> l.width(12).height(12).display(TaffyDisplay.NONE));
        UIElement ocSocket = EcoLayout.row(ocChip)
            .addClass("eco-status-icon-overclock-idle")
            .layout(l -> l.width(18).height(16).paddingLeft(2).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        TextElement ocRowTitle = new TextElement();
        ocRowTitle.addClass("eco-label-sm");
        ocRowTitle.layout(l -> l.width(45).height(8));
        TextElement ocRowSub = new TextElement();
        ocRowSub.addClass("eco-label-xs");
        ocRowSub.layout(l -> l.width(45).height(8));
        UIElement ocStatusRow = EcoLayout.row(ocSocket, EcoLayout.column(ocRowTitle, ocRowSub).layout(l -> l.gapAll(1)))
            .layout(l -> l.width(68).height(24).gapColumn(2).alignItems(AlignItems.CENTER));
        ocStatusRow.addEventListener(UIEvents.HOVER_TOOLTIPS, e ->
            e.hoverTooltips = HoverTooltips.create(overclockTooltip().toArray(Object[]::new)));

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

        // ---- Live refresh callback ----
        Runnable refreshAll = () -> {
            ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
            boolean tempOn = WorkstationThermal.temperatureEnabled(diff);
            TemperatureUnit unit = clientUnit.get();

            // Parallel & queue
            parallelCounter.setText(Component.literal(formatCompact(syncedParallelUsed) + " / " + formatCompact(syncedParallelMax)));
            queueCountText.setText(Component.translatable("gui.neoecoae.large_workstation.task_count", syncedJobCount));

            List<ActiveJob> jobs = controller.activeJobs();
            queueScroll.scrollBar().setRange(jobs.size(), VISIBLE_TASK_ROWS);
            int baseOffset = queueScroll.scrollBar().offset();
            emptyOverlay.layout(l -> l.display(jobs.isEmpty() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            for (int r = 0; r < VISIBLE_TASK_ROWS; r++) {
                int idx = baseOffset + r;
                UIElement card = rowContainers.get(r);
                if (idx < jobs.size()) {
                    ActiveJob job = jobs.get(idx);
                    card.layout(l -> l.display(TaffyDisplay.FLEX));
                    String name = job.outputs().isEmpty()
                        ? "-"
                        : job.outputs().getFirst().what().getDisplayName().getString();
                    rowTitles.get(r).setText(Component.literal(name));
                    int pct = (int) Math.round(Math.clamp(job.progress(), 0.0, 1.0) * 100.0);
                    rowDetails.get(r).setText(Component.literal("x" + formatCompact(job.craftCount()) + "  " + pct + "%"));
                } else {
                    card.layout(l -> l.display(TaffyDisplay.NONE));
                }
            }

            // Controls switches
            ocSwitch.removeClass(syncedOverclock ? "eco-toggle-off" : "eco-toggle-on");
            ocSwitch.addClass(syncedOverclock ? "eco-toggle-on" : "eco-toggle-off");
            coolSwitch.removeClass(syncedCooling ? "eco-toggle-off" : "eco-toggle-on");
            coolSwitch.addClass(syncedCooling ? "eco-toggle-on" : "eco-toggle-off");

            Component bandName = temperatureBandName(tempOn, diff);
            bandCaption.setText(tempOn
                ? Component.translatable("gui.neoecoae.large_workstation.current_band", bandName)
                : Component.translatable("gui.neoecoae.large_workstation.coolant_mode"));

            // Module card
            moduleNameText.setText(Component.literal(syncedModuleTitle));
            moduleStateText.setText(Component.translatable(syncedModuleInstalled
                ? "gui.neoecoae.large_workstation.module_installed"
                : "gui.neoecoae.large_workstation.module_empty"));
            circuitOverlay.layout(l -> l.display(syncedModuleInstalled ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            moduleBadge.removeClass(syncedModuleInstalled ? "eco-module-badge-0" : "eco-module-badge-1");
            moduleBadge.addClass(syncedModuleInstalled ? "eco-module-badge-1" : "eco-module-badge-0");

            // Status row 1: temperature
            int band = temperatureBand(syncedKelvin);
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
            tempRowTitle.removeClass(syncedOverheated ? "eco-label-sm" : "eco-label-danger");
            tempRowTitle.addClass(syncedOverheated ? "eco-label-danger" : "eco-label-sm");
            tempRowSub.setText(tempOn
                ? Component.translatable("gui.neoecoae.large_workstation.temp_short",
                    TemperatureFormat.format(syncedKelvin, unit, diff))
                : Component.translatable("gui.neoecoae.large_workstation.coolant_mode"));

            // Status row 2: coolant
            coolChip.removeClass("eco-cool-icon-2");
            coolChip.removeClass("eco-cool-icon-6");
            coolChip.removeClass("eco-cool-icon-9");
            if (syncedCoolantTier > 0) {
                coolChip.addClass(switch (syncedCoolantTier) {
                    case 6 -> "eco-cool-icon-6";
                    case 9 -> "eco-cool-icon-9";
                    default -> "eco-cool-icon-2";
                });
                coolChip.layout(l -> l.display(TaffyDisplay.FLEX));
            } else {
                coolChip.layout(l -> l.display(TaffyDisplay.NONE));
            }
            coolRowTitle.setText(coolantName(syncedCoolantTier));
            coolRowSub.setText(Component.literal(formatCoolingRate(
                syncedCoolingPerSec + syncedNaturalCoolingPerSec, unit, diff)));

            // Status row 3: overclock
            ocChip.layout(l -> l.display(syncedOverclock ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            ocRowTitle.setText(Component.translatable(syncedOverclock
                ? "gui.neoecoae.large_workstation.overclock_on"
                : "gui.neoecoae.large_workstation.overclock_off"));
            ocRowTitle.removeClass(syncedOverclock ? "eco-label-sm" : "eco-label-ok");
            ocRowTitle.addClass(syncedOverclock ? "eco-label-ok" : "eco-label-sm");
            ocRowSub.setText(Component.translatable("gui.neoecoae.large_workstation.parallel_cap_short",
                formatCompact(syncedParallelMax)));
        };
        refreshAll.run();
        queueScroll.scrollBar().onScroll(ignored -> refreshAll.run());

        // S2C bindings
        addHiddenSync(root, DataBindingBuilder.floatValS2C(() -> (float) controller.thermalState().temperature()).build(), v -> {
            if (v != null) {
                syncedKelvin = v;
                refreshAll.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.boolS2C(() -> controller.thermalState().overheated()).build(), v -> {
            syncedOverheated = Boolean.TRUE.equals(v);
            refreshAll.run();
        });
        addHiddenSync(root, DataBindingBuilder.intValS2C(controller::currentMaxParallelism).build(), v -> {
            if (v != null) {
                syncedParallelMax = v;
                refreshAll.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.intValS2C(() -> (int) Math.min(Integer.MAX_VALUE, controller.currentParallelUsed())).build(), v -> {
            if (v != null) {
                syncedParallelUsed = v;
                refreshAll.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.intValS2C(() -> controller.activeJobs().size()).build(), v -> {
            if (v != null) {
                syncedJobCount = v;
                refreshAll.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.floatValS2C(() -> (float) controller.internalAePower()).build(), v -> {
            if (v != null) {
                syncedAe = v;
            }
        });
        addHiddenSync(root, DataBindingBuilder.boolS2C(controller::isOverclockEnabled).build(), v -> {
            syncedOverclock = Boolean.TRUE.equals(v);
            refreshAll.run();
        });
        addHiddenSync(root, DataBindingBuilder.boolS2C(controller::isActiveCoolingEnabled).build(), v -> {
            syncedCooling = Boolean.TRUE.equals(v);
            refreshAll.run();
        });
        addHiddenSync(root, DataBindingBuilder.intValS2C(controller::preheatTargetTier).build(), v -> {
            if (v != null) {
                syncedPreheatTier = v;
            }
        });
        addHiddenSync(root, DataBindingBuilder.intValS2C(controller::currentCoolantTier).build(), v -> {
            if (v != null) {
                syncedCoolantTier = v;
                refreshAll.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.floatValS2C(() -> (float) controller.lastCoolingPerSecond()).build(), v -> {
            if (v != null) {
                syncedCoolingPerSec = v;
                refreshAll.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.floatValS2C(() -> (float) controller.lastNaturalCoolingPerSecond()).build(), v -> {
            if (v != null) {
                syncedNaturalCoolingPerSec = v;
                refreshAll.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.boolS2C(() -> !controller.moduleInventory().getStackInSlot(0).isEmpty()).build(), v -> {
            syncedModuleInstalled = Boolean.TRUE.equals(v);
            refreshAll.run();
        });
        addHiddenSync(root, DataBindingBuilder.stringS2C(this::resolveModuleTitle).build(), v -> {
            if (v != null) {
                syncedModuleTitle = v;
                refreshAll.run();
            }
        });

        // 3. Out-of-flow Left 3-button rail (?, AE/FE display unit, K/°C/°F/%) + Right-top blue info tab
        root.addChild(EcoSideBar.leftButtons(List.of(
            EcoSideBar.createGuideButton(),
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
        Button button = EcoSideBar.createIconButton(tempUnitIconClass(clientUnit.get()));
        UIElement icon = EcoSideBar.iconChild(button);
        button.setOnClick(e -> {
            TemperatureUnit prev = clientUnit.get();
            TemperatureUnit next = prev.next();
            clientUnit.set(next);
            icon.removeClass(tempUnitIconClass(prev));
            icon.addClass(tempUnitIconClass(next));
            refreshAll.run();
        });
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.large_workstation.temp_unit").withStyle(ChatFormatting.WHITE),
            Component.literal(unitSymbol(clientUnit.get())).withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private static String tempUnitIconClass(TemperatureUnit unit) {
        return switch (unit) {
            case KELVIN -> "eco-icon-temp-k";
            case CELSIUS -> "eco-icon-temp-c";
            case FAHRENHEIT -> "eco-icon-temp-f";
            case PERCENT -> "eco-icon-temp-pct";
        };
    }

    private List<Component> statusInfoTooltip() {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.neoecoae.large_workstation.machine_status").withStyle(ChatFormatting.WHITE));
        if (syncedOverheated) {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.status_overheated").withStyle(ChatFormatting.RED));
        } else if (syncedPreheatTier > 0) {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.preheat_active", syncedPreheatTier)
                .withStyle(ChatFormatting.GRAY));
        } else if (syncedJobCount > 0) {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.status_running").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("gui.neoecoae.large_workstation.status_idle").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("gui.neoecoae.large_workstation.task_count", syncedJobCount)
            .withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private List<Component> parallelTooltip() {
        return List.of(
            Component.translatable("gui.neoecoae.large_workstation.parallel_title").withStyle(ChatFormatting.WHITE),
            Component.literal(formatCompact(syncedParallelUsed) + " / " + formatCompact(syncedParallelMax))
                .withStyle(ChatFormatting.GRAY)
        );
    }

    private double temperatureRatio() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        if (!WorkstationThermal.temperatureEnabled(diff)) {
            return 0.0;
        }
        return WorkstationThermal.toPercent(controller.thermalState().temperature(), diff) / 100.0;
    }

    private double energyRatio() {
        return controller.internalAePower() / LargeIntegratedWorkingStationBlockEntity.MAX_AE_STORAGE;
    }

    private List<Component> temperatureTooltip() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        if (!WorkstationThermal.temperatureEnabled(diff)) {
            return List.of(Component.translatable("gui.neoecoae.large_workstation.coolant_mode").withStyle(ChatFormatting.WHITE));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(
            "gui.neoecoae.large_workstation.temp_tooltip",
            TemperatureFormat.format(syncedKelvin, clientUnit.get(), diff)
        ).withStyle(syncedOverheated ? ChatFormatting.RED : ChatFormatting.WHITE));
        lines.add(Component.translatable(
            "gui.neoecoae.large_workstation.current_band",
            temperatureBandName(true, diff)
        ).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private List<Component> coolingTooltip() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        TemperatureUnit unit = clientUnit.get();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.neoecoae.large_workstation.active_cooling").withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(syncedCooling
            ? "gui.neoecoae.common.enabled"
            : "gui.neoecoae.common.disabled").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(
            "gui.neoecoae.large_workstation.coolant_tooltip",
            coolantName(syncedCoolantTier)
        ).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(
            "gui.neoecoae.large_workstation.cooling_rate_tooltip",
            formatCoolingRate(syncedCoolingPerSec, unit, diff)
        ).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(
            "gui.neoecoae.large_workstation.passive_cooling_tooltip",
            formatCoolingRate(syncedNaturalCoolingPerSec, unit, diff)
        ).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private static String formatCoolingRate(double kelvinPerSec, TemperatureUnit unit, ThermalDifficulty diff) {
        double scaled = switch (unit) {
            case KELVIN, CELSIUS -> kelvinPerSec;
            case FAHRENHEIT -> kelvinPerSec * 9.0 / 5.0;
            case PERCENT -> kelvinPerSec * 100.0 / WorkstationThermal.temperatureSpan(diff);
        };
        return String.format(Locale.ROOT, "-%.2f %s/s", Math.max(0.0, scaled), unitSymbol(unit));
    }

    private List<Component> overclockTooltip() {
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        double energyMult = WorkstationThermal.energyMultiplier(syncedKelvin, diff);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.neoecoae.large_workstation.overclock").withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(syncedOverclock
            ? "gui.neoecoae.common.enabled"
            : "gui.neoecoae.common.disabled").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(
            "gui.neoecoae.large_workstation.parallel_limit_tooltip",
            formatCompact(syncedParallelMax)
        ).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(
            "gui.neoecoae.large_workstation.energy_mult_tooltip",
            String.format(Locale.ROOT, "%.2f", energyMult)
        ).withStyle(ChatFormatting.GRAY));
        if (syncedPreheatTier > 0) {
            lines.add(Component.translatable(
                "gui.neoecoae.large_workstation.preheat_active",
                syncedPreheatTier
            ).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    private List<Component> energyTooltip() {
        PowerUnit unit = selectedPowerUnit();
        double stored = PowerUnit.AE.convertTo(unit, syncedAe);
        double capacity = PowerUnit.AE.convertTo(unit, LargeIntegratedWorkingStationBlockEntity.MAX_AE_STORAGE);
        return List.of(
            Component.translatable(
                "gui.neoecoae.large_workstation.energy_tooltip",
                formatCompact(stored),
                formatCompact(capacity),
                unit.getSymbolName()
            ).withStyle(ChatFormatting.WHITE)
        );
    }

    private static PowerUnit selectedPowerUnit() {
        return AEConfig.instance().getSelectedEnergyUnit();
    }

    private String resolveModuleTitle() {
        WorkstationModule module = controller.installedModule();
        if (module != null) {
            return module.item().getDefaultInstance().getHoverName().getString();
        }
        return Component.translatable("gui.neoecoae.large_workstation.band_regular").getString();
    }

    private Component temperatureBandName(boolean tempOn, ThermalDifficulty diff) {
        if (!tempOn) {
            return Component.translatable("gui.neoecoae.large_workstation.coolant_mode");
        }
        if (syncedOverheated) {
            return Component.translatable("gui.neoecoae.large_workstation.status_overheated");
        }
        int band = temperatureBand(syncedKelvin);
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

    private static String unitSymbol(TemperatureUnit unit) {
        return switch (unit) {
            case KELVIN -> "K";
            case CELSIUS -> "°C";
            case FAHRENHEIT -> "°F";
            case PERCENT -> "%";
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

    private static <T> void addHiddenSync(
        UIElement parent,
        IBinding<T> binding,
        Consumer<T> listener
    ) {
        BindableValue<T> node = new BindableValue<>(null);
        node.bind(binding);
        node.registerValueListener(listener);
        node.setDisplay(false);
        parent.addChild(node);
    }

    private static String formatCompact(double value) {
        if (value >= 1_000_000.0) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 1_000.0) {
            return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
        }
        return String.format(Locale.ROOT, "%.0f", value);
    }
}
