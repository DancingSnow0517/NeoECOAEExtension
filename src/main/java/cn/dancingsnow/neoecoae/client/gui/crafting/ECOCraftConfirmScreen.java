package cn.dancingsnow.neoecoae.client.gui.crafting;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import appeng.client.gui.AEBaseScreen;
import appeng.util.Icon;
import appeng.client.gui.StackWithBounds;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.IconButton;
import appeng.client.gui.widgets.Scrollbar;
import appeng.core.localization.GuiText;
import appeng.menu.me.crafting.CraftConfirmMenu;
import cn.dancingsnow.neoecoae.api.client.ECOCraftingGraphClient;
import appeng.menu.me.crafting.CraftingPlanSummary;
import appeng.menu.me.crafting.CraftingPlanSummaryEntry;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.ECOCpuTierGlyph;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCraftConfirmMenuMode;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCycleItemList;
import cn.dancingsnow.neoecoae.client.gui.graph.ECOCraftingGraphScreen;
import cn.dancingsnow.neoecoae.crafting.display.format.NEByteFormatter;
import cn.dancingsnow.neoecoae.crafting.planner.ECOPlanningService;
import cn.dancingsnow.neoecoae.crafting.planner.result.PlanningStatus;
import cn.dancingsnow.neoecoae.crafting.planner.snapshot.CraftingGraphSnapshot;
import cn.dancingsnow.neoecoae.gui.theme.ECOIcon;
import cn.dancingsnow.neoecoae.integration.jei.JeiBookmarkAccess;
import cn.dancingsnow.neoecoae.network.ECOForceCraftStartFlagC2SPacket;
import com.mojang.datafixers.util.Either;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** ECO-owned crafting report. Server menu and job execution remain AE2-native. */
public final class ECOCraftConfirmScreen extends AEBaseScreen<CraftConfirmMenu> {
    private static net.minecraft.client.gui.components.Tooltip createPlanningDiagnosticTooltip(ECOCraftConfirmMenuMode mode) {
        String diagnostic = mode.neoecoae$getPlanningDiagnostic();
        String text = diagnostic.isBlank() ? String.valueOf(mode.neoecoae$getPlanningStatus())
            : mode.neoecoae$getPlanningStatus() + "\n" + diagnostic;
        return net.minecraft.client.gui.components.Tooltip.create(Component.literal(text));
    }

    private static final int AE2_TEXT_DARK = 0x20212B;
    private static final int CPU_TIER_TARGET_X = 38;
    private static final int CPU_TIER_TARGET_Y = 5;
    private static final int CYCLE_STATUS_X = 237;
    private static final int CYCLE_STATUS_Y = 7;
    private static final int OPTIMIZATION_INDICATOR_SIZE = 10;
    private static final int OPTIMIZATION_INDICATOR_X = 312 - OPTIMIZATION_INDICATOR_SIZE / 2;
    private static final int OPTIMIZATION_INDICATOR_Y = CYCLE_STATUS_Y
        + (ECOIcon.CYCLE_ENABLED.height - OPTIMIZATION_INDICATOR_SIZE) / 2;
    private static final int[][] OPTIMIZATION_SEGMENTS = {
        {4, 0}, {7, 1}, {8, 4}, {7, 7}, {4, 8}, {1, 7}, {0, 4}, {1, 1}
    };
    private static final long LARGE_CYCLE_INDICATOR_DELAY_NANOS = 500_000_000L;

    private final ECOCraftConfirmTableRenderer table;
    private final ECOExactMaterialTableRenderer exactTable;
    private final ECOCycleItemListRenderer cycleItems;
    private final Button start;
    private final Button selectCPU;
    private final Button graph;
    private final Button bookmarkMissing;
    private final Button exportImage;
    private final Scrollbar scrollbar;
    private final Scrollbar cycleScrollbar;
    private @Nullable Integer selectedCycleComponentId;
    private final long openedNanos = System.nanoTime();
    private boolean backgroundOptimizing;
    private boolean lastSubmissionForced;
    private String lastStartGate;
    private final ECOExactMaterialTableRenderer.MaterialData materialData =
        new ECOExactMaterialTableRenderer.MaterialData();
    private ReportSummaryState reportSummaryState;
    private ECOCraftReportHeaderRenderer.Summary reportSummary = ECOCraftReportHeaderRenderer.pending(
        Component.translatable("gui.neoecoae.crafting_report.calculating"));
    private List<Object> statisticsTooltip;
    private boolean statisticsTooltipExact;
    private ECOCraftReportTooltips.Material pendingMaterialTooltip;
    private ECOCraftReportTooltips.Material cachedMaterialTooltip;
    private List<Object> materialTooltip;
    private boolean materialTooltipExact;
    private Language materialTooltipLanguage;
    private net.minecraft.client.gui.Font materialTooltipFont;

    private record ReportSummaryState(@Nullable CraftingPlanSummary plan, boolean loadingSummary,
            long nanos, @Nullable BigInteger bytes, boolean incompleteBytes, boolean liteCrafting,
            @Nullable CraftingGraphSnapshot.Summary graphSummary, Language language,
            net.minecraft.client.gui.Font font) {}

    public ECOCraftConfirmScreen(CraftConfirmMenu menu, Inventory playerInventory, Component title,
            ScreenStyle style) {
        super(menu, playerInventory, title, style);
        table = new ECOCraftConfirmTableRenderer(this, 9, 27, this::isCycleParticipant, this::isCycleSeed,
            this::isFuzzyPlanningItem);
        exactTable = new ECOExactMaterialTableRenderer(this, 9, 27, this::isCycleParticipant, this::isCycleSeed,
            this::isMissingStartupSeed, this::isEstimatedStartupSeed, this::isFuzzyPlanningItem);
        cycleItems = new ECOCycleItemListRenderer(this, 237, 27, this::isCycleSeed, this::isMissingStartupSeed);
        scrollbar = widgets.addScrollBar("scrollbar", Scrollbar.BIG);
        cycleScrollbar = widgets.addScrollBar("cycleScrollbar", Scrollbar.BIG);
        start = widgets.addButton("start", GuiText.Start.text(), this::start);
        start.active = false;
        selectCPU = widgets.addButton("selectCpu", getNextCpuButtonLabel(), this::selectNextCpu);
        selectCPU.active = false;
        widgets.addButton("cancel", GuiText.Cancel.text(), menu::goBack);
        bookmarkMissing = widgets.addButton("bookmarkMissing",
            Component.translatable("gui.neoecoae.crafting_report.bookmark_missing"), this::bookmarkMissing);
        bookmarkMissing.active = false;
        graph = addToLeftToolbar(createGraphButton(this::openGraph));
        exportImage = addToLeftToolbar(new ExportImageButton(this::exportImage));
        exportImage.active = false;
    }

    @Override protected void updateBeforeRender() {
        super.updateBeforeRender();

        var errorResult = menu.submitError.result();
        if (errorResult != null && errorResult.errorCode() != null) {
            switchToScreen(new ECOCraftErrorScreen(
                this,
                errorResult.errorCode(),
                errorResult.errorDetail()));
            return;
        }

        updateMaterialData();
        selectCPU.setMessage(getNextCpuButtonLabel());
        CraftingPlanSummary plan = menu.getPlan();
        boolean unrepresentable = isUnrepresentablePlan();
        boolean forceStart = minecraft.hasShiftDown() && plan != null && plan.isSimulation();
        boolean bigOrder = usesBigOrderSubmission(forceStart);
        boolean allowed = !((Object) menu instanceof ECOCraftConfirmMenuMode mode)
            || mode.neoecoae$getPlanningStatus() == null
            || mode.neoecoae$getPlanningStatus() == PlanningStatus.SUCCESS
            || mode.neoecoae$getPlanningStatus() == PlanningStatus.MISSING_ITEMS || unrepresentable;
        boolean startable = plan != null && (!plan.isSimulation() || allowed && (forceStart || bigOrder));
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode
                && (mode.neoecoae$provenInfeasible() || unrepresentable && !mode.neoecoae$exactPlanReady()))
            startable = false;
        start.active = startable
            && (!(menu instanceof ECOCraftConfirmMenuMode mode) || mode.neoecoae$diagnosticsReady())
            && (bigOrder
            ? ((ECOCraftConfirmMenuMode) (Object) menu).neoecoae$bigOrderCpuAvailable() : !menu.hasNoCPU());
        selectCPU.active = startable || forceStart;
        start.setMessage(forceStart
            ? Component.translatable("gui.neoecoae.force_start") : GuiText.Start.text());
        start.setTooltip(bigOrder && !((ECOCraftConfirmMenuMode) (Object) menu).neoecoae$bigOrderCpuAvailable()
            ? net.minecraft.client.gui.components.Tooltip.create(
                Component.translatable("tooltip.neoecoae.big_order.requires_cpu"))
            : forceStart
                ? net.minecraft.client.gui.components.Tooltip.create(Component.translatable("tooltip.neoecoae.force_start"))
                : null);

        Component cpuDetails = Component.empty();
        boolean incompleteBytes = (Object) menu instanceof ECOCraftConfirmMenuMode byteMode
            && byteMode.neoecoae$getPlanningStatus() != null
            && !materialData.hasCompleteByteEstimate();
        if (plan != null) {
            if (plan.isSimulation()) {
                cpuDetails = GuiText.PartialPlan.text();
            } else if (menu.getCpuAvailableBytes() > 0) {
                cpuDetails = GuiText.ConfirmCraftCpuStatus.text(
                    Component.literal(NEByteFormatter.formatCpuStorage(menu.getCpuAvailableBytes())),
                    Component.literal(NEByteFormatter.formatCpuCoProcessors(menu.getCpuCoProcessors())));
            } else {
                cpuDetails = GuiText.ConfirmCraftNoCpu.text();
            }
        }
        if (unrepresentable) {
            var mode = (ECOCraftConfirmMenuMode) (Object) menu;
            cpuDetails = Component.translatable(!mode.neoecoae$exactPlanReady()
                ? "gui.neoecoae.crafting_report.exact_incomplete" : mode.neoecoae$bigOrderCpuAvailable()
                ? "gui.neoecoae.big_order.single_task" : "gui.neoecoae.big_order.requires_cpu")
                .withColor(AE2_TEXT_DARK);
        }

        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode
                && mode.neoecoae$getPlanningStatus() == PlanningStatus.CYCLE_UNRESOLVED) {
            boolean retainedMaterials = materialData.hasMaterialDetails();
            boolean seedEstimate = materialData.hasEstimatedStartupSeed();
            cpuDetails = Component.translatable(seedEstimate
                    ? "gui.neoecoae.crafting_report.seed_requirement_unknown" : retainedMaterials
                    ? "gui.neoecoae.crafting_report.search_incomplete"
                    : "gui.neoecoae.crafting_report.planning_failed")
                .withColor(0x604100);
            selectCPU.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                cpuDetails));
            if (plan != null && !retainedMaterials) {
                incompleteBytes = true;
            }
        } else if (isDiagnosticShell()) {
            var mode = (ECOCraftConfirmMenuMode) (Object) menu;
            cpuDetails = Component.translatable("gui.neoecoae.crafting_report.planning_failed")
                .withColor(0x752121);
            incompleteBytes = true;
            selectCPU.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.literal(mode.neoecoae$getPlanningStatus() + "\n" + mode.neoecoae$getPlanningDiagnostic())));
        } else {
            selectCPU.setTooltip(null);
        }
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            boolean shortage = mode.neoecoae$provenInfeasible()
                || mode.neoecoae$getPlanningStatus() == PlanningStatus.MISSING_ITEMS
                || mode.neoecoae$getPlanningStatus() == PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE;
            if (shortage && (!materialData.missing().isEmpty() || mode.neoecoae$provenInfeasible())) {
                cpuDetails = GuiText.PartialPlan.text();
            }
            if (shortage) {
                // Quantities belong to their existing material cells, not a second CPU tooltip list.
                selectCPU.setTooltip(null);
            }
        }

        setTextContent(TEXT_ID_DIALOG_TITLE, Component.empty());
        setTextContent("complex_tree_hint", (Object) menu instanceof ECOCraftConfirmMenuMode mode
                && mode.neoecoae$getPlanningStatus() == PlanningStatus.CYCLE_UNRESOLVED
                && !mode.neoecoae$provenInfeasible()
            ? Component.translatable(materialData.hasEstimatedStartupSeed()
                    ? "gui.neoecoae.crafting_report.seed_requirement_unknown"
                    : "gui.neoecoae.crafting_report.complex_tree_hint").withColor(0xFFCC66)
            : (Object) menu instanceof ECOCraftConfirmMenuMode mode
                && mode.neoecoae$getPlanningStatus() == PlanningStatus.MISSING_ITEMS
                && mode.neoecoae$getOptimizationState() == ECOPlanningService.Request.LIMITED
                ? Component.translatable("gui.neoecoae.crafting_report.alternatives_unverified").withColor(0xFFCC66)
            : Component.empty());
        setTextContent("cycle_status", Component.empty());
        backgroundOptimizing = false;
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode && mode.neoecoae$getOptimizationState() > 0
                && (mode.neoecoae$getPlanningStatus() == PlanningStatus.SUCCESS || mode.neoecoae$exactPlanReady())) {
            backgroundOptimizing = mode.neoecoae$getOptimizationState() == ECOPlanningService.Request.SEARCHING;
            setTextContent("complex_tree_hint", Component.empty());
        }
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode && mode.neoecoae$allRoutesExceedAe2Bytes()) {
            selectCPU.setTooltip(createPlanningDiagnosticTooltip(mode));
            setTextContent("complex_tree_hint", Component.translatable("gui.neoecoae.crafting_report.ae2_byte_bound")
                .withColor(0xFFCC66));
        }
        if (!bigOrder
                && (Object) menu instanceof ECOCraftConfirmMenuMode mode
                && !mode.neoecoae$cpuRejection().isEmpty()) {
            cpuDetails = Component.translatable(mode.neoecoae$cpuRejection()).withColor(0xFFCC66);
            start.active = false;
            start.setTooltip(net.minecraft.client.gui.components.Tooltip.create(cpuDetails));
        }
        setTextContent("cpu_status", cpuDetails);
        boolean exactMaterialTable = shouldUseExactMaterialTable();
        int size = exactMaterialTable ? exactMaterials().size()
            : plan != null ? plan.getEntries().size() : 0;
        scrollbar.setRange(0, table.getScrollableRows(size), 1);
        exportImage.active = size > 0 && (!((Object) menu instanceof ECOCraftConfirmMenuMode mode)
            || mode.neoecoae$diagnosticsReady());
        int cycleItemCount = (Object) menu instanceof ECOCraftConfirmMenuMode mode
            ? mode.neoecoae$getCycleItems().size() : 0;
        cycleScrollbar.setRange(0, cycleItems.getScrollableRows(cycleItemCount), 1);
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode && selectedCycleComponentId != null
                && !materialData.containsComponent(selectedCycleComponentId)) {
            selectedCycleComponentId = null;
        }
        graph.active = (Object) menu instanceof ECOCraftConfirmMenuMode mode
            && mode.neoecoae$graphReady()
            && (!mode.neoecoae$getCraftingGraphSnapshot().cycleGroups().isEmpty()
                || mode.neoecoae$getCraftingGraphSnapshot().rootNodeId() >= 0);
        bookmarkMissing.active = JeiBookmarkAccess.canBookmarkMissing() && hasMissingMaterials();
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode && !mode.neoecoae$diagnosticsReady()) {
            start.active = false;
            graph.active = false;
        }
        updateReportSummary(plan, incompleteBytes);
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode && mode.neoecoae$getReportSyncFailure() != 0) {
            setTextContent("complex_tree_hint", Component.translatable(mode.neoecoae$getReportSyncFailure() == 1
                ? "gui.neoecoae.crafting_report.material_sync_failed"
                : "gui.neoecoae.crafting_report.graph_sync_failed").withStyle(style -> style.withColor(0xFFCC66)));
        }
        String startGate = start.active ? "READY"
            : plan == null ? "WAITING_FOR_PLAN"
            : (Object) menu instanceof ECOCraftConfirmMenuMode mode && !mode.neoecoae$diagnosticsReady()
                ? "WAITING_FOR_DIAGNOSTICS"
            : !startable ? "PLAN_NOT_STARTABLE"
            : bigOrder ? "NO_ELIGIBLE_ECO_CPU" : "NO_MATCHING_CPU";
        if (!startGate.equals(lastStartGate)) {
            lastStartGate = startGate;
            org.slf4j.LoggerFactory.getLogger("neoecoae").info(
                "[craft-confirm] Client start gate: container={}, reason={}, status={}, simulation={}, "
                    + "noCPU={}, bigOrder={}, forced={}",
                menu.containerId, startGate,
                (Object) menu instanceof ECOCraftConfirmMenuMode mode ? mode.neoecoae$getPlanningStatus() : null,
                plan == null ? null : plan.isSimulation(), menu.hasNoCPU(), bigOrder, forceStart);
        }
    }

    private void updateReportSummary(@Nullable CraftingPlanSummary plan, boolean incompleteBytes) {
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode && mode.neoecoae$getReportSyncFailure() == 1) {
            reportSummaryState = null;
            statisticsTooltip = null;
            reportSummary = ECOCraftReportHeaderRenderer.pending(
                Component.translatable("gui.neoecoae.crafting_report.material_sync_failed"));
            return;
        }
        boolean loadingSummary = false;
        boolean liteCrafting = false;
        boolean hasByteEstimate = materialData.hasMaterialDetails();
        BigInteger usedBytes = BigInteger.valueOf(plan == null ? 0L : Math.max(0L, plan.getUsedBytes()));
        long nanos = 0L;
        CraftingGraphSnapshot.Summary graphSummary = null;
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            boolean diagnosticsReady = mode.neoecoae$diagnosticsReady();
            liteCrafting = mode.neoecoae$isLiteCraftingMode();
            boolean summaryReady = mode.neoecoae$isEcoReportReady();
            loadingSummary = !diagnosticsReady && !summaryReady;
            nanos = mode.neoecoae$getCalculationNanos();
            // The byte estimate describes the final plan, independently of its paged material report.
            if (summaryReady) {
                hasByteEstimate = mode.neoecoae$hasByteEstimate();
                incompleteBytes = !mode.neoecoae$hasCompleteByteEstimate();
            }
            if (diagnosticsReady) {
                var snapshot = mode.neoecoae$getCraftingGraphSnapshot();
                if (!snapshot.summary().planningStatus().equals("EMPTY")) graphSummary = snapshot.summary();
            }
            BigInteger theoreticalBytes = mode.neoecoae$getTheoreticalBytes();
            if (theoreticalBytes.signum() > 0) usedBytes = theoreticalBytes;
        }
        // Retain calculated bytes for partial reports, but never invent a total from a diagnostic shell.
        if (incompleteBytes && !hasByteEstimate) usedBytes = null;
        var state = new ReportSummaryState(plan, loadingSummary, nanos, usedBytes, incompleteBytes, liteCrafting,
            graphSummary, Language.getInstance(), font);
        if (state.equals(reportSummaryState)) return;
        reportSummaryState = state;
        statisticsTooltip = null;
        if (loadingSummary) {
            reportSummary = ECOCraftReportHeaderRenderer.pending(
                Component.translatable("gui.neoecoae.crafting_report.loading_details"));
        } else if (plan == null) {
            reportSummary = ECOCraftReportHeaderRenderer.pending(
                Component.translatable("gui.neoecoae.crafting_report.calculating"));
        } else {
            reportSummary = ECOCraftReportHeaderRenderer.completed(nanos, usedBytes, !incompleteBytes,
                text -> font.width(text));
            if (graphSummary != null) {
                var tooltip = new ArrayList<>(reportSummary.tooltip());
                tooltip.add(Component.translatable("gui.neoecoae.crafting_report.total_patterns",
                    cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers.grouped(graphSummary.patternNodes())));
                tooltip.add(Component.translatable("gui.neoecoae.crafting_report.total_cycles",
                    cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers.grouped(graphSummary.cycleGroups())));
                reportSummary = new ECOCraftReportHeaderRenderer.Summary(
                    reportSummary.elapsed(), reportSummary.bytes(), List.copyOf(tooltip));
            }
        }
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode && mode.neoecoae$isLiteCraftingMode()) {
            var tooltip = new ArrayList<>(reportSummary.tooltip());
            tooltip.removeIf(line -> line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translated
                && translated.getKey().equals("gui.neoecoae.crafting_report.bytes_partial_hint"));
            tooltip.add(Component.translatable("gui.neoecoae.crafting_report.card.lite_mode")
                .withStyle(net.minecraft.ChatFormatting.GREEN));
            reportSummary = new ECOCraftReportHeaderRenderer.Summary(reportSummary.elapsed(), reportSummary.bytes(), List.copyOf(tooltip));
        }
    }

    private Component getNextCpuButtonLabel() {
        if (menu.hasNoCPU()) return GuiText.NoCraftingCPUs.text();
        Component cpuName = menu.cpuName == null ? GuiText.Automatic.text() : menu.cpuName;
        return GuiText.SelectedCraftingCPU.text(cpuName);
    }

    @Override public void drawFG(GuiGraphicsExtractor graphics, int offsetX, int offsetY, int mouseX, int mouseY) {
        drawCpuTierGlyph(graphics);
        ECOCraftReportHeaderRenderer.render(graphics, font, reportSummary,
            menu.getPlan() == null && showLargeCycleIndicator()
                ? (System.nanoTime() - openedNanos) / 1_000_000L : null);
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            cycleItems.render(graphics, mouseX, mouseY, mode.neoecoae$getCycleItems(),
                cycleScrollbar.getCurrentScroll(), selectedCycleComponentId);
        }

        CraftingPlanSummary plan = menu.getPlan();
        if (shouldUseExactMaterialTable()) {
            exactTable.render(graphics, mouseX, mouseY, exactMaterials(), scrollbar.getCurrentScroll());
        }
        else if (plan != null) table.render(graphics, mouseX, mouseY, plan.getEntries(), scrollbar.getCurrentScroll());

        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            drawCyclePlanningStatus(graphics, mode.neoecoae$isCyclePlanningEnabled(),
                !mode.neoecoae$getCraftingGraphSnapshot().cycleGroups().isEmpty(),
                mode.neoecoae$getPlanningStatus());
        }
        drawOptimizationIndicator(graphics);

        cycleItems.renderTooltip(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        pendingMaterialTooltip = null;
        super.extractRenderState(graphics, mouseX, mouseY, partialTicks);
        renderReportTooltip(graphics, mouseX, mouseY);
    }

    void queueMaterialTooltip(ECOCraftReportTooltips.Material material) {
        pendingMaterialTooltip = material;
    }

    void renderReportTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int localMouseX = mouseX - leftPos;
        int localMouseY = mouseY - topPos;
        if (ECOCraftReportHeaderRenderer.isHovered(localMouseX, localMouseY)) {
            // Render after the foreground pose is restored, using screen coordinates.
            boolean exact = Minecraft.getInstance().hasShiftDown();
            if (statisticsTooltip == null || statisticsTooltipExact != exact) {
                var state = reportSummaryState;
                var card = state == null || state.plan() == null || state.loadingSummary()
                    ? ECOCraftReportTooltips.pending(reportSummary.elapsed(),
                        (Object) menu instanceof ECOCraftConfirmMenuMode mode && mode.neoecoae$isLiteCraftingMode())
                    : ECOCraftReportTooltips.statistics(state.nanos(), state.bytes(), !state.incompleteBytes(),
                        state.graphSummary(), exact, state.liteCrafting());
                statisticsTooltip = card.build();
                statisticsTooltipExact = exact;
            }
            drawReportCard(graphics, mouseX, mouseY, statisticsTooltip);
        } else if (pendingMaterialTooltip != null) {
            boolean exact = Minecraft.getInstance().hasShiftDown();
            Language language = Language.getInstance();
            if (materialTooltip == null || !pendingMaterialTooltip.equals(cachedMaterialTooltip)
                    || materialTooltipExact != exact || materialTooltipLanguage != language || materialTooltipFont != font) {
                materialTooltip = ECOCraftReportTooltips.material(pendingMaterialTooltip, exact).build();
                cachedMaterialTooltip = pendingMaterialTooltip;
                materialTooltipExact = exact;
                materialTooltipLanguage = language;
                materialTooltipFont = font;
            }
            drawReportCard(graphics, mouseX, mouseY, materialTooltip);
        } else if (backgroundOptimizing
                && localMouseX >= OPTIMIZATION_INDICATOR_X
                && localMouseX < OPTIMIZATION_INDICATOR_X + OPTIMIZATION_INDICATOR_SIZE
                && localMouseY >= OPTIMIZATION_INDICATOR_Y
                && localMouseY < OPTIMIZATION_INDICATOR_Y + OPTIMIZATION_INDICATOR_SIZE) {
            drawTooltipWithHeader(graphics, mouseX, mouseY,
                List.of(Component.translatable("gui.neoecoae.crafting_report.optimizing")));
        }
    }

    private void drawReportCard(GuiGraphicsExtractor graphics, int mouseX, int mouseY, List<Object> card) {
        List<Either<net.minecraft.network.chat.FormattedText, net.minecraft.world.inventory.tooltip.TooltipComponent>> elements =
            card.stream().map(value -> value instanceof Component text
                ? Either.<net.minecraft.network.chat.FormattedText, net.minecraft.world.inventory.tooltip.TooltipComponent>left(text)
                : Either.<net.minecraft.network.chat.FormattedText, net.minecraft.world.inventory.tooltip.TooltipComponent>right(
                    (net.minecraft.world.inventory.tooltip.TooltipComponent) value)).toList();
        graphics.setComponentTooltipFromElementsForNextFrame(font, elements, mouseX, mouseY, ItemStack.EMPTY);
    }

    private void drawOptimizationIndicator(GuiGraphicsExtractor graphics) {
        if (!backgroundOptimizing) return;
        int frame = (int) ((System.nanoTime() - openedNanos) / 100_000_000L % OPTIMIZATION_SEGMENTS.length);
        for (int index = 0; index < OPTIMIZATION_SEGMENTS.length; index++) {
            int shade = 255 - Math.floorMod(frame - index, OPTIMIZATION_SEGMENTS.length) * 22;
            int color = 0xFF000000 | shade << 16 | shade << 8 | shade;
            int x = OPTIMIZATION_INDICATOR_X + OPTIMIZATION_SEGMENTS[index][0];
            int y = OPTIMIZATION_INDICATOR_Y + OPTIMIZATION_SEGMENTS[index][1];
            // Step the highlight around square pixels so the ring stays aligned to the GUI grid.
            graphics.fill(x, y, x + 2, y + 2, color);
        }
    }

    private void drawCpuTierGlyph(GuiGraphicsExtractor graphics) {
        if (!((Object) menu instanceof ECOCraftConfirmMenuMode mode)) return;
        ECOCpuTierGlyph glyph = mode.neoecoae$getSelectedCpuTierGlyph();
        if (glyph == null) return;
        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, glyph.texture(),
            CPU_TIER_TARGET_X, CPU_TIER_TARGET_Y,
            glyph.u(), glyph.v(),
            ECOCpuTierGlyph.WIDTH, ECOCpuTierGlyph.HEIGHT,
            glyph.textureWidth(), glyph.textureHeight());
    }

    private boolean showLargeCycleIndicator() {
        return (Object) menu instanceof ECOCraftConfirmMenuMode mode
            && mode.neoecoae$isCyclePlanningEnabled()
            && System.nanoTime() - openedNanos >= LARGE_CYCLE_INDICATOR_DELAY_NANOS;
    }

    private void drawCyclePlanningStatus(GuiGraphicsExtractor graphics, boolean enabled, boolean cycleDetected,
                                           @Nullable PlanningStatus status) {
        var icon = cycleDetected && enabled
            ? ECOIcon.CYCLE_ENABLED
            : ECOIcon.CYCLE_DISABLED;
        icon.blit(graphics, CYCLE_STATUS_X, CYCLE_STATUS_Y);
        String labelKey = !cycleDetected
            ? status == PlanningStatus.CYCLE_UNRESOLVED
                ? enabled ? "gui.neoecoae.crafting.cycle_planning.on" : "gui.neoecoae.crafting.cycle_planning.off"
                : "gui.neoecoae.crafting_report.cycle_not_detected"
            : enabled
                ? "gui.neoecoae.crafting_report.cycle_planning_enabled"
                : "gui.neoecoae.crafting_report.cycle_planning_disabled";
        Component label = Component.translatable(labelKey)
            .withColor(AE2_TEXT_DARK);
        int labelX = CYCLE_STATUS_X + 18;
        int labelRight = backgroundOptimizing ? OPTIMIZATION_INDICATOR_X - 4 : imageWidth - 4;
        float scale = Math.min(1.0F, (float) (labelRight - labelX) / Math.max(1, font.width(label)));
        int labelY = Math.round(CYCLE_STATUS_Y + (icon.height - font.lineHeight * scale) / 2.0F);
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(labelX, labelY);
            pose.scale(scale, scale);
            cn.dancingsnow.neoecoae.gui.common.GuiDraw.text(graphics, font, label, 0, 0, AE2_TEXT_DARK, false);
        } finally {

            pose.popMatrix();
        }
    }

    @Override @Nullable public StackWithBounds getStackUnderMouse(double mouseX, double mouseY) {
        var hovered = cycleItems.getHoveredStack();
        if (hovered == null) hovered = shouldUseExactMaterialTable()
            ? exactTable.getHoveredStack() : table.getHoveredStack();
        return hovered != null ? hovered : super.getStackUnderMouse(mouseX, mouseY);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            ECOCycleItemList.Entry entry = cycleItems.entryAt(mouseX, mouseY, mode.neoecoae$getCycleItems(),
                cycleScrollbar.getCurrentScroll());
            if (entry != null) {
                int componentId = entry.componentId();
                if (componentId < 0 || selectedCycleComponentId != null && componentId == selectedCycleComponentId) {
                    selectedCycleComponentId = null;
                } else {
                    selectedCycleComponentId = componentId;
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            start();
            return true;
        }
        return super.keyPressed(event);
    }

    private void selectNextCpu() { menu.cycleSelectedCPU(!isHandlingRightClick()); }

    private void exportImage() {
        if (!exportImage.active) return;
        List<ECOCraftingListImageExport.Entry> entries = new java.util.ArrayList<>();
        if (shouldUseExactMaterialTable()) {
            for (var entry : exactMaterials()) {
                entries.add(new ECOCraftingListImageExport.Entry(entry.key(),
                    exactTable.describe(entry, AmountFormat.SLOT),
                    exactTable.getEntryOverlayColor(entry), exportType(entry.key(), entry.missingBigInteger().signum() > 0)));
            }
        } else if (menu.getPlan() != null) {
            for (var entry : menu.getPlan().getEntries()) {
                entries.add(new ECOCraftingListImageExport.Entry(entry.getWhat(),
                    table.describe(entry, AmountFormat.SLOT),
                    table.getEntryOverlayColor(entry), exportType(entry.getWhat(), entry.getMissingAmount() > 0)));
            }
        }
        Component target = Component.empty();
        Component requested = Component.empty();
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            var snapshot = mode.neoecoae$getCraftingGraphSnapshot();
            var root = snapshot.nodes().stream().filter(node -> node.nodeId() == snapshot.rootNodeId()).findFirst();
            if (root.isPresent()) {
                var node = root.get();
                target = node.key().getDisplayName();
                requested = Component.literal("× " + ECOExactMaterialTableRenderer.formatAmount(
                    node.key(), node.requestedBigInteger(), AmountFormat.FULL));
            }
        }
        var state = reportSummaryState;
        var graph = state == null ? null : state.graphSummary();
        var unknown = Component.translatable("gui.neoecoae.crafting_report.card.unknown");
        var elapsed = state == null || state.loadingSummary() ? reportSummary.elapsed()
            : Component.literal(java.math.BigDecimal.valueOf(Math.max(0L, state.nanos()), 6).toPlainString() + " ms");
        var bytes = state == null || state.bytes() == null ? unknown
            : Component.literal(cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers.grouped(state.bytes()) + " B");
        var header = new ECOCraftingListImageExport.Header(target, requested, elapsed, bytes,
            state != null && state.incompleteBytes(),
            graph == null ? unknown : Component.literal(cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers.grouped(graph.patternNodes())),
            graph == null ? unknown : Component.literal(cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers.grouped(graph.cycleGroups())));
        ECOCraftingListImageExport.save(this, entries, header);
    }

    private Component exportType(AEKey key, boolean missing) {
        if (missing) return Component.translatable("gui.neoecoae.crafting_report.card.missing");
        if (isCycleParticipant(key)) return Component.translatable("gui.neoecoae.crafting_report.export_cycle");
        if (isFuzzyPlanningItem(key)) return Component.translatable("gui.neoecoae.crafting_report.export_fuzzy");
        return Component.empty();
    }
    private void start() {
        if (!start.active) return;
        CraftingPlanSummary plan = menu.getPlan();
        boolean forceStart = minecraft.hasShiftDown() && plan != null && plan.isSimulation();
        submit(forceStart);
    }

    /** Retry the same request, including its force flag and ECO execution path. */
    void retrySubmission() {
        submit(lastSubmissionForced);
    }

    private boolean usesBigOrderSubmission(boolean forceStart) {
        // Ordinary shortages use the selected CPU and the shared force-start protocol. A missing
        // cycle has no executable phase schedule yet and must be replanned by an ECO parent order.
        return isUnrepresentablePlan() || forceStart && (Object) menu instanceof ECOCraftConfirmMenuMode mode
            && mode.neoecoae$getPlanningStatus() == PlanningStatus.MISSING_ITEMS
            && !mode.neoecoae$getCraftingGraphSnapshot().cycleGroups().isEmpty();
    }

    private void submit(boolean forceStart) {
        if (menu instanceof ECOCraftConfirmMenuMode mode && !mode.neoecoae$diagnosticsReady()) return;
        lastSubmissionForced = forceStart;
        org.slf4j.LoggerFactory.getLogger("neoecoae").info(
            "[big-order-submit] Client start: container={}, forced={}, bigOrder={}, status={}",
            menu.containerId, forceStart, usesBigOrderSubmission(forceStart),
            (Object) menu instanceof ECOCraftConfirmMenuMode mode ? mode.neoecoae$getPlanningStatus() : null);
        if (usesBigOrderSubmission(forceStart)) {
            ClientPacketDistributor.sendToServer(new cn.dancingsnow.neoecoae.network.ECOBigOrderStartC2SPacket(
                menu.containerId, forceStart, ((ECOCraftConfirmMenuMode) (Object) menu).neoecoae$getDisplayedPlanRevision()));
            return;
        }
        ClientPacketDistributor.sendToServer(new ECOForceCraftStartFlagC2SPacket(menu.containerId, forceStart,
            (Object) menu instanceof ECOCraftConfirmMenuMode mode && !mode.neoecoae$isThunderboltGraph()
                ? mode.neoecoae$getDisplayedPlanRevision() : -1L));
    }

    private void openGraph() {
        if (!((Object) menu instanceof ECOCraftConfirmMenuMode mode)) return;
        if (mode.neoecoae$isThunderboltGraph()) {
            ECOCraftingGraphClient.openThunderboltGraph(this, menu);
            return;
        }
        if (!mode.neoecoae$diagnosticsReady() || !mode.neoecoae$graphReady()) return;
        CraftingGraphSnapshot snapshot = mode.neoecoae$getCraftingGraphSnapshot();
        if (snapshot.rootNodeId() < 0 && snapshot.cycleGroups().isEmpty()) return;

        Integer initialCycle = selectedCycleComponentId;
        @Nullable appeng.api.stacks.AEKey focusedMaterial = null;
        var items = mode.neoecoae$getCycleItems();
        if (initialCycle != null) {
            Integer cycleToFocus = initialCycle;
            focusedMaterial = items.stream().filter(entry -> entry.componentId() == cycleToFocus).findFirst()
                .map(ECOCycleItemList.Entry::what).orElse(null);
        }
        minecraft.setScreen(new ECOCraftingGraphScreen(this, snapshot, initialCycle, focusedMaterial));
    }

    private boolean hasMissingMaterials() {
        if (shouldUseExactMaterialTable()) {
            return exactMaterials().stream().anyMatch(node -> node.missingBigInteger().signum() > 0);
        }
        CraftingPlanSummary plan = menu.getPlan();
        return plan != null && plan.getEntries().stream().anyMatch(entry -> entry.getMissingAmount() > 0L);
    }

    private List<AEKey> missingKeys() {
        if (shouldUseExactMaterialTable()) {
            return exactMaterials().stream()
                .filter(node -> node.missingBigInteger().signum() > 0)
                .map(CraftingGraphSnapshot.MaterialNode::key)
                .filter(Objects::nonNull)
                .toList();
        }
        CraftingPlanSummary plan = menu.getPlan();
        return plan == null ? List.of() : plan.getEntries().stream()
            .filter(entry -> entry.getMissingAmount() > 0L)
            .map(CraftingPlanSummaryEntry::getWhat)
            .filter(Objects::nonNull)
            .toList();
    }

    private void bookmarkMissing() {
        if (!bookmarkMissing.active) return;
        updateMaterialData();
        JeiBookmarkAccess.addMissingToBookmarks(missingKeys());
    }

    private void updateMaterialData() {
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            materialData.update(mode.neoecoae$getCraftingGraphSnapshot(), mode.neoecoae$getCycleItems());
        }
    }

    private List<CraftingGraphSnapshot.MaterialNode> exactMaterials() {
        if (!((Object) menu instanceof ECOCraftConfirmMenuMode mode)) return List.of();
        updateMaterialData();
        if (isDiagnosticShell()) return mode.neoecoae$getCraftingGraphSnapshot().nodes();
        return materialData.sorted();
    }

    /**
     * Returns the AE key rendered under the given absolute screen coordinates.
     *
     * <p>The report uses custom table renderers instead of vanilla slots, so EMI cannot discover these
     * stacks through its normal handled-screen fallback. The optional EMI integration calls this method
     * from its stack provider to expose the same item/ fluid entries to recipe and usage lookups.</p>
     */
    public @Nullable AEKey getECOStackAt(int mouseX, int mouseY) {
        int localX = mouseX - getGuiLeft();
        int localY = mouseY - getGuiTop();

        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode) {
            var cycleEntries = mode.neoecoae$getCycleItems();
            int cycleX = 237;
            int cycleY = 27;
            int cycleWidth = 67;
            int cycleHeight = 23;
            if (localX >= cycleX && localX < cycleX + cycleWidth && localY >= cycleY) {
                int row = (localY - cycleY) / cycleHeight;
                if (row < 7 && localY < cycleY + row * cycleHeight + cycleHeight - 1) {
                    int index = cycleScrollbar.getCurrentScroll() + row;
                    if (index >= 0 && index < cycleEntries.size()) return cycleEntries.get(index).what();
                }
            }
        }

        int tableX = 9;
        int tableY = 27;
        int cellWidth = 68;
        int cellHeight = 23;
        if (localX < tableX || localX >= tableX + 3 * cellWidth
                || localY < tableY || localY >= tableY + 7 * cellHeight) return null;
        int col = (localX - tableX) / cellWidth;
        int row = (localY - tableY) / cellHeight;
        int index = scrollbar.getCurrentScroll() * 3 + row * 3 + col;
        if (index < 0) return null;
        if (shouldUseExactMaterialTable()) {
            var entries = exactMaterials();
            return index < entries.size() ? entries.get(index).key() : null;
        }
        CraftingPlanSummary plan = menu.getPlan();
        if (plan == null || index >= plan.getEntries().size()) return null;
        return plan.getEntries().get(index).getWhat();
    }

    private boolean isDiagnosticShell() {
        var plan = menu.getPlan();
        return plan != null && (Object) menu instanceof ECOCraftConfirmMenuMode mode
            && ECOExactMaterialTableRenderer.isDiagnosticShell(mode.neoecoae$getPlanningStatus(),
                plan.isSimulation(), plan.getEntries().isEmpty());
    }

    private boolean isUnrepresentablePlan() {
        return (Object) menu instanceof ECOCraftConfirmMenuMode mode
            && mode.neoecoae$getPlanningStatus() == PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE;
    }

    /**
     * A material-shortage result has authoritative graph quantities even without cycles. Unsupported attempts
     * attached to a native fallback remain explanation-only and keep the native confirmation table.
     */
    private boolean shouldUseExactMaterialTable() {
        if (isDiagnosticShell()) return true;
        if ((Object) menu instanceof ECOCraftConfirmMenuMode mode
                && ECOExactMaterialTableRenderer.hasMissingMaterialSnapshot(
                    mode.neoecoae$getPlanningStatus(), mode.neoecoae$getCraftingGraphSnapshot())) return true;
        if (isUnrepresentablePlan()) return true;
        if (!hasEcoCycleDiagnostics()) return false;
        PlanningStatus status = ((ECOCraftConfirmMenuMode) (Object) menu).neoecoae$getPlanningStatus();
        return status != PlanningStatus.MISSING_ITEMS
            && status != PlanningStatus.PARTIAL_UNSUPPORTED
            && status != PlanningStatus.UNSUPPORTED
            && status != PlanningStatus.INTERNAL_ERROR;
    }

    private boolean hasEcoCycleDiagnostics() {
        return (Object) menu instanceof ECOCraftConfirmMenuMode mode
            && !mode.neoecoae$getCycleItems().isEmpty();
    }

    private boolean isCycleParticipant(AEKey key) {
        return materialData.isCycleParticipant(key);
    }

    private boolean isCycleSeed(AEKey key) {
        return materialData.isCycleSeed(key);
    }

    private boolean isMissingStartupSeed(AEKey key) {
        return materialData.isMissingStartupSeed(key);
    }

    private boolean isEstimatedStartupSeed(AEKey key) {
        return materialData.isEstimatedStartupSeed(key);
    }

    private boolean isFuzzyPlanningItem(AEKey key) {
        return key instanceof AEItemKey itemKey
            && materialData.isFuzzyItem(BuiltInRegistries.ITEM.getKey(itemKey.getItem()));
    }

    public static IconButton createGraphButton(Runnable onPress) { return new CraftingGraphButton(onPress); }
    private static final class CraftingGraphButton extends IconButton {
        private CraftingGraphButton(Runnable onPress) {
            super(ignored -> onPress.run());
            setMessage(Component.translatable("gui.neoecoae.crafting_graph.open"));
        }

        @Override
        protected Icon getIcon() {
            return Icon.CRAFT_HAMMER;
        }
    }

    private static final class ExportImageButton extends IconButton {
        private ExportImageButton(Runnable onPress) {
            super(ignored -> onPress.run());
            setMessage(Component.translatable("gui.neoecoae.crafting_report.export_image"));
        }

        @Override protected Icon getIcon() { return Icon.ARROW_DOWN; }
    }

    public static @Nullable Integer resolveInitialCycle(List<ECOCycleItemList.Entry> items,
            @Nullable Integer selectedComponentId) {
        if (selectedComponentId != null) return selectedComponentId;
        var componentIds = items.stream().map(ECOCycleItemList.Entry::componentId).filter(id -> id >= 0).distinct().toList();
        if (componentIds.size() == 1) return componentIds.getFirst();
        return null;
    }

}
