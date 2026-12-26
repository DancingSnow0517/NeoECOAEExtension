package cn.dancingsnow.neoecoae.ui.workstation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.FluidSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorkstationLayoutTest {

    @Test
    void rootAutoSizesWithExactPaddingSpacingAndAlignment() throws Exception {
        String lss;
        try (var in = WorkstationLayoutTest.class.getResourceAsStream("/assets/neoecoae/lss/eco.lss")) {
            lss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Stylesheet sheet = Stylesheet.parse(lss);

        UIElement root = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        root.getLayout().flexDirection(FlexDirection.COLUMN);

        UIElement title = new TextElement().setText("Integrated Working Station");
        title.addClass("eco-title");
        title.getLayout().marginLeft(1).height(10);

        FluidSlot inFluid = new FluidSlot();
        inFluid.getLayout().width(18).height(56).paddingAll(1);
        UIElement inTank = new UIElement().addClass("eco-tank-frame")
            .addChild(new UIElement().addClass("panel_border").addChild(inFluid));

        UIElement innerGrid = new UIElement().addClass("panel_border");
        innerGrid.getLayout().flexDirection(FlexDirection.COLUMN);
        for (int r = 0; r < 3; r++) {
            UIElement row = new UIElement();
            row.getLayout().flexDirection(FlexDirection.ROW);
            for (int c = 0; c < 3; c++) {
                ItemSlot s = new ItemSlot();
                s.getLayout().width(18).height(18);
                row.addChild(s);
            }
            innerGrid.addChild(row);
        }
        UIElement gridFrame = new UIElement().addClass("eco-input-group-frame").addChild(innerGrid);
        UIElement arrow = new UIElement().addClass("eco-craft-arrow");
        arrow.getLayout().width(25).height(10);
        UIElement inputWithArrow = new UIElement().addChild(gridFrame).addChild(arrow);
        inputWithArrow.getLayout().flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER);

        UIElement outBox = new UIElement().addClass("eco-output-slot");
        outBox.getLayout().width(26).height(26).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER);
        ItemSlot outSlot = new ItemSlot();
        outSlot.getLayout().width(18).height(18);
        outBox.addChild(outSlot);
        UIElement progress = new UIElement().addClass("eco-progress-track");
        progress.getLayout().width(18).height(6);
        UIElement outputCol = new UIElement().addChild(outBox).addChild(progress);
        outputCol.getLayout().flexDirection(FlexDirection.COLUMN).alignItems(AlignItems.CENTER).gapAll(3).paddingTop(9);

        UIElement craftFlow = new UIElement().addChild(inputWithArrow).addChild(outputCol);
        craftFlow.getLayout().flexDirection(FlexDirection.ROW).gapColumn(1).alignItems(AlignItems.CENTER);

        FluidSlot outFluid = new FluidSlot();
        outFluid.getLayout().width(18).height(56).paddingAll(1);
        UIElement outTank = new UIElement().addClass("eco-tank-frame")
            .addChild(new UIElement().addClass("panel_border").addChild(outFluid));

        UIElement workingRow = new UIElement().addChild(inTank).addChild(craftFlow).addChild(outTank);
        workingRow.getLayout().flexDirection(FlexDirection.ROW).gapColumn(6)
            .justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER);

        Button clearIn = new Button().noText();
        clearIn.addClass("eco-clear-fluid-btn");
        clearIn.getLayout().width(12).height(11).paddingAll(0);
        UIElement clearInWrap = new UIElement().addChild(clearIn);
        clearInWrap.getLayout().flexDirection(FlexDirection.ROW).width(20).justifyContent(AlignContent.CENTER);

        Button clearOut = new Button().noText();
        clearOut.addClass("eco-clear-fluid-btn");
        clearOut.getLayout().width(12).height(11).paddingAll(0);
        UIElement clearOutWrap = new UIElement().addChild(clearOut);
        clearOutWrap.getLayout().flexDirection(FlexDirection.ROW).width(20).justifyContent(AlignContent.CENTER);

        UIElement clearRow = new UIElement().addChild(clearInWrap).addChild(clearOutWrap);
        clearRow.getLayout().flexDirection(FlexDirection.ROW).justifyContent(AlignContent.SPACE_BETWEEN);

        UIElement workingSection = new UIElement().addChild(workingRow).addChild(clearRow);
        workingSection.getLayout().flexDirection(FlexDirection.COLUMN).gapAll(3).marginTop(2);

        UIElement invTitle = new TextElement().setText("Inventory");
        invTitle.addClass("eco-title");
        invTitle.getLayout().marginLeft(1).height(10);

        InventorySlots inv = new InventorySlots();
        inv.hotbar.getLayout().marginTop(4);

        UIElement invSection = new UIElement().addChild(invTitle).addChild(inv);
        invSection.getLayout().flexDirection(FlexDirection.COLUMN).gapAll(2).alignSelf(AlignItems.CENTER);

        UIElement toolboxGrid = new UIElement().addClass("panel_border");
        toolboxGrid.getLayout().flexDirection(FlexDirection.COLUMN);
        for (int r = 0; r < 3; r++) {
            UIElement row = new UIElement();
            row.getLayout().flexDirection(FlexDirection.ROW);
            for (int c = 0; c < 3; c++) {
                ItemSlot s = new ItemSlot();
                s.getLayout().width(18).height(18);
                row.addChild(s);
            }
            toolboxGrid.addChild(row);
        }
        UIElement toolboxPanel = new UIElement().addClass("eco-toolbox-panel").addChild(toolboxGrid);
        toolboxPanel.getLayout().positionType(TaffyPosition.ABSOLUTE).right(-57).bottom(25);

        root.addChild(title);
        root.addChild(workingSection);
        root.addChild(invSection);
        root.addChild(toolboxPanel);

        ModularUI mui = ModularUI.of(UI.of(root, List.of(sheet)));
        mui.init(854, 480);

        float rootBottom = root.getPositionY() + root.getSizeHeight();
        float hotbarBottom = inv.hotbar.getPositionY() + inv.hotbar.getSizeHeight();
        assertEquals(10.0F, rootBottom - hotbarBottom, 0.5F, "Root bottom padding matches 6px visible inner margin");

        float rootRight = root.getPositionX() + root.getSizeWidth();
        float invRight = inv.getPositionX() + inv.getSizeWidth();
        float visibleBottomGray = (rootBottom - hotbarBottom) - 4.0F; // 4px bottom frame border
        float visibleRightGray = (rootRight - invRight) - 2.0F; // 2px right frame border
        assertEquals(visibleRightGray, visibleBottomGray, 0.5F, "Visible bottom gray band equals right gray band (6px)");

        assertEquals(inv.getPositionX(), inTank.getPositionX(), 0.5F, "Left tank aligns flush with inventory left edge");
        assertEquals(invRight, outTank.getPositionX() + outTank.getSizeWidth(), 0.5F, "Right tank aligns flush with inventory right edge");
        assertEquals(1.0F, outputCol.getPositionX() - (arrow.getPositionX() + arrow.getSizeWidth()), 0.5F, "Output slot sits 1px after arrow");

        assertEquals(rootRight - 2.0F, toolboxGrid.getPositionX(), 0.5F, "Toolbox left rim aligns with panel white border");
        assertEquals(inv.getPositionY(), toolboxGrid.getPositionY(), 0.5F, "Toolbox 3x3 top aligns with main inventory");
        assertEquals(54.0F, toolboxGrid.getSizeHeight(), 0.5F, "Toolbox 3x3 height matches 3x9 main inventory");

        float tankToGridGap = gridFrame.getPositionX() - (inTank.getPositionX() + inTank.getSizeWidth());
        assertTrue(tankToGridGap >= 6.0F, "Gap between left tank and input grid must be >= 6px, was " + tankToGridGap);

        assertEquals(inTank.getPositionY(), gridFrame.getPositionY(), 0.5F, "Tanks and input grid must align at top");
        assertEquals(inTank.getSizeHeight(), gridFrame.getSizeHeight(), 0.5F, "Tanks and input grid must match height");
        assertEquals(gridFrame.getPositionX() + gridFrame.getSizeWidth(), arrow.getPositionX(), 0.5F, "Arrow joins input grid");
    }

    @Test
    void largeWorkstationAndPatternBusPanelsMatch162pxInventoryWidth() throws Exception {
        String lss;
        try (var in = WorkstationLayoutTest.class.getResourceAsStream("/assets/neoecoae/lss/eco.lss")) {
            lss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Stylesheet sheet = Stylesheet.parse(lss);

        // 1. Large Workstation 253px two-column layout (7 + 162 + 5 + 72 + 7 = 253px)
        // Top of queueBox == parallelCard == moduleCard at y=9; bottom of queueBox == controlsCard at y=89
        // Left upper (99) + 7 gap + 76 inv = 182px == Right (41 module + 4 margin + 61 gauges + 76 status = 182px)
        UIElement largeRoot = new UIElement().addClass("panel_bg").addClass("eco-large-panel-root");
        largeRoot.getLayout().flexDirection(FlexDirection.COLUMN);

        UIElement header = new UIElement();
        header.getLayout().flexDirection(FlexDirection.ROW).width(239).height(16);

        UIElement queueHeading = new UIElement();
        queueHeading.getLayout().width(82).height(8);
        UIElement queueBox = new UIElement().addClass("eco-tank-frame");
        queueBox.getLayout().width(82).height(80).marginTop(1);
        UIElement queueCaption = new UIElement();
        queueCaption.getLayout().width(82).height(8).marginTop(2);
        UIElement queueCol = new UIElement().addChild(queueHeading).addChild(queueBox).addChild(queueCaption);
        queueCol.getLayout().flexDirection(FlexDirection.COLUMN).width(82).height(99);

        UIElement parallelCard = new UIElement().addClass("eco-group-frame-compact");
        parallelCard.getLayout().width(65).height(32).marginTop(9);
        UIElement controlsHeading = new UIElement();
        controlsHeading.getLayout().width(65).height(7).marginTop(2);
        UIElement controlsCard = new UIElement().addClass("eco-group-frame-compact");
        controlsCard.getLayout().width(65).height(38).marginTop(1);
        UIElement bandCaption = new UIElement();
        bandCaption.getLayout().width(65).height(8).marginTop(2);
        UIElement centerCol = new UIElement()
            .addChild(parallelCard).addChild(controlsHeading).addChild(controlsCard).addChild(bandCaption);
        centerCol.getLayout().flexDirection(FlexDirection.COLUMN).width(65).height(99);

        UIElement leftUpper = new UIElement().addChild(queueCol).addChild(centerCol);
        leftUpper.getLayout().flexDirection(FlexDirection.ROW).width(162).height(99).gapColumn(10);

        InventorySlots largeInv = new InventorySlots();
        largeInv.hotbar.getLayout().marginTop(4);
        UIElement leftCol = new UIElement().addChild(leftUpper).addChild(largeInv);
        leftCol.getLayout().flexDirection(FlexDirection.COLUMN).width(162).gapAll(3);

        UIElement moduleHeading = new UIElement();
        moduleHeading.getLayout().width(70).height(8);
        UIElement moduleCard = new UIElement();
        moduleCard.getLayout().width(70).height(32);
        UIElement moduleSection = new UIElement().addChild(moduleHeading).addChild(moduleCard);
        moduleSection.getLayout().flexDirection(FlexDirection.COLUMN).width(70).gapAll(1);

        UIElement gaugesSection = new UIElement();
        gaugesSection.getLayout().flexDirection(FlexDirection.COLUMN).width(72).height(58).marginTop(3);
        UIElement statusPanel = new UIElement().addClass("eco-status-panel");
        statusPanel.getLayout().flexDirection(FlexDirection.COLUMN).width(70).height(76);
        UIElement rightCol = new UIElement().addChild(moduleSection).addChild(gaugesSection).addChild(statusPanel);
        rightCol.getLayout().flexDirection(FlexDirection.COLUMN).width(72).alignItems(AlignItems.FLEX_END);

        UIElement bodyRow = new UIElement().addChild(leftCol).addChild(rightCol);
        bodyRow.getLayout().flexDirection(FlexDirection.ROW).width(239).gapColumn(5).alignItems(AlignItems.FLEX_START);
        largeRoot.addChild(header).addChild(bodyRow);

        ModularUI largeMui = ModularUI.of(UI.of(largeRoot, List.of(sheet)));
        largeMui.init(854, 480);

        assertEquals(253.0F, largeRoot.getSizeWidth(), 0.5F, "Large Workstation matches original 253px width");
        assertEquals(queueBox.getPositionY(), parallelCard.getPositionY(), 0.5F, "Queue box and parallel card align at top");
        assertEquals(queueBox.getPositionY(), moduleCard.getPositionY(), 0.5F, "Queue box and module card align at top");
        assertEquals(
            queueBox.getPositionY() + queueBox.getSizeHeight(),
            controlsCard.getPositionY() + controlsCard.getSizeHeight(),
            0.5F,
            "Queue box and controls card align at bottom"
        );
        assertEquals(largeInv.getPositionY(), statusPanel.getPositionY(), 0.5F, "Status panel top aligns flush with player inventory");
        assertEquals(
            largeInv.hotbar.getPositionY() + largeInv.hotbar.getSizeHeight(),
            statusPanel.getPositionY() + statusPanel.getSizeHeight(),
            0.5F,
            "Status panel bottom aligns flush with hotbar bottom"
        );
        assertEquals(10.0F, (largeRoot.getPositionY() + largeRoot.getSizeHeight()) - (largeInv.hotbar.getPositionY() + largeInv.hotbar.getSizeHeight()), 0.5F);

        // 2. Smart Pattern Bus 4x9 grid = 162x72
        UIElement busRoot = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        busRoot.getLayout().flexDirection(FlexDirection.COLUMN);
        UIElement grid = new UIElement().addClass("panel_border");
        grid.getLayout().flexDirection(FlexDirection.COLUMN);
        for (int r = 0; r < 4; r++) {
            UIElement row = new UIElement();
            row.getLayout().flexDirection(FlexDirection.ROW);
            for (int c = 0; c < 9; c++) {
                ItemSlot slot = new ItemSlot();
                slot.addClass("eco-pattern-slot");
                slot.getLayout().width(18).height(18);
                row.addChild(slot);
            }
            grid.addChild(row);
        }
        InventorySlots busInv = new InventorySlots();
        busInv.hotbar.getLayout().marginTop(4);
        busRoot.addChild(grid);
        busRoot.addChild(busInv);

        ModularUI busMui = ModularUI.of(UI.of(busRoot, List.of(sheet)));
        busMui.init(854, 480);

        assertEquals(162.0F, grid.getSizeWidth(), 0.5F, "Pattern Bus 4x9 grid is 162px wide");
        assertEquals(72.0F, grid.getSizeHeight(), 0.5F, "Pattern Bus 4x9 grid is 72px tall");
        assertEquals(busInv.getPositionX(), grid.getPositionX(), 0.5F, "Pattern grid left aligns with inventory");
        assertEquals(busInv.getPositionX() + busInv.getSizeWidth(), grid.getPositionX() + grid.getSizeWidth(), 0.5F, "Pattern grid right aligns with inventory");

        // 3. Smart Cooling dual cards (79 + 4 + 79 = 162px)
        UIElement coolRoot = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        coolRoot.getLayout().flexDirection(FlexDirection.COLUMN);
        UIElement tempCard = new UIElement().addClass("eco-group-frame");
        tempCard.getLayout().flexDirection(FlexDirection.ROW).width(79).height(58);
        UIElement coolantCard = new UIElement().addClass("eco-group-frame");
        coolantCard.getLayout().flexDirection(FlexDirection.ROW).width(79).height(58);
        UIElement coolRow = new UIElement().addChild(tempCard).addChild(coolantCard);
        coolRow.getLayout().flexDirection(FlexDirection.ROW).width(162).gapColumn(4)
            .justifyContent(AlignContent.SPACE_BETWEEN);
        InventorySlots coolInv = new InventorySlots();
        coolInv.hotbar.getLayout().marginTop(4);
        coolRoot.addChild(coolRow);
        coolRoot.addChild(coolInv);

        ModularUI coolMui = ModularUI.of(UI.of(coolRoot, List.of(sheet)));
        coolMui.init(854, 480);

        assertEquals(162.0F, coolRow.getSizeWidth(), 0.5F, "Smart Cooling dual cards match 162px width");
        assertEquals(coolInv.getPositionX(), tempCard.getPositionX(), 0.5F, "Temperature card flush with inventory left");
        assertEquals(coolInv.getPositionX() + coolInv.getSizeWidth(), coolantCard.getPositionX() + coolantCard.getSizeWidth(), 0.5F, "Coolant card flush with inventory right");
    }

    @Test
    void ecoScrollBarAndContainerClampRangeAndNotifyListeners() {
        var container = cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer.framed(71, 78);
        var bar = container.scrollBar();
        int[] observed = {-1};
        bar.onScroll(v -> observed[0] = v);

        bar.setRange(3, 3);
        assertEquals(0, bar.maxOffset());
        assertEquals(0, bar.offset());

        bar.setRange(10, 3);
        assertEquals(7, bar.maxOffset());
        bar.scrollBy(3);
        assertEquals(3, bar.offset());
        assertEquals(3, observed[0]);

        bar.setOffset(99);
        assertEquals(7, bar.offset());
        assertEquals(7, observed[0]);

        // Shrinking total items clamps offset cleanly
        bar.setRange(5, 3);
        assertEquals(2, bar.maxOffset());
        assertEquals(2, bar.offset());
        assertEquals(2, observed[0]);
    }

    private static UIElement framedTank() {
        FluidSlot fluid = new FluidSlot();
        fluid.getLayout().width(18).height(56).paddingAll(1);
        return new UIElement().addClass("eco-tank-frame")
            .addChild(new UIElement().addClass("panel_border").addChild(fluid));
    }

    private static UIElement framedGauge(int innerWidth, int innerHeight) {
        UIElement track = new UIElement().addClass("eco-gauge-track");
        track.getLayout().flexDirection(FlexDirection.COLUMN).width(innerWidth).height(innerHeight);
        return new UIElement().addClass("eco-tank-frame")
            .addChild(new UIElement().addClass("panel_border").addChild(track));
    }
}
