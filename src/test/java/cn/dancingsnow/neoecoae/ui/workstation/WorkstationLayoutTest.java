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
}
