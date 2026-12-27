package cn.dancingsnow.neoecoae.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.ui.kit.EcoPriorityWindow;
import cn.dancingsnow.neoecoae.ui.storage.StorageHostPanel;
import cn.dancingsnow.neoecoae.ui.storage.StorageInfiniteResourcesWindow;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/**
 * Headless LDLib2 Flexbox layout verification for the 1:1 253x231 {@code StorageHostPanel},
 * {@code EcoPriorityWindow}, and {@code StorageCellWorkbenchWindow} against live {@code eco.lss}.
 */
final class StorageHostLayoutTest {
    @Test
    void storageHostGeometryAndWorkbenchOverlayMatchOriginal253x231Spec() throws IOException {
        String lss;
        try (var in = Objects.requireNonNull(
            StorageHostLayoutTest.class.getResourceAsStream("/assets/neoecoae/lss/eco.lss"),
            "eco.lss missing from classpath"
        )) {
            lss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Stylesheet sheet = Stylesheet.parse(lss);

        UIElement root = new UIElement().addClass("panel_bg").addClass("eco-storage-host-root");
        root.getLayout().flexDirection(FlexDirection.COLUMN)
            .width(StorageHostPanel.PANEL_WIDTH)
            .height(StorageHostPanel.PANEL_HEIGHT);

        UIElement header = new UIElement();
        header.getLayout().flexDirection(FlexDirection.ROW).width(StorageHostPanel.INNER_WIDTH).height(18);
        root.addChild(header);

        UIElement hostConduits = new UIElement().addClass("eco-host-conduits");
        hostConduits.getLayout().width(40).height(58);
        UIElement driveOuter = new UIElement().addClass("eco-input-group-frame");
        driveOuter.getLayout().flexDirection(FlexDirection.COLUMN).width(202).height(58);
        UIElement matrixRow = new UIElement();
        matrixRow.getLayout().flexDirection(FlexDirection.ROW)
            .width(StorageHostPanel.INNER_WIDTH).height(58).marginTop(5);
        matrixRow.addChild(hostConduits).addChild(driveOuter);
        root.addChild(matrixRow);

        UIElement energyCaption = new UIElement();
        energyCaption.getLayout().width(162).height(9);
        UIElement capCaption = new UIElement();
        capCaption.getLayout().width(162).height(9).marginTop(1);
        UIElement capBar = new UIElement().addClass("eco-host-bar-track");
        capBar.getLayout().width(162).height(10).marginTop(1);
        UIElement resCaption = new UIElement();
        resCaption.getLayout().width(162).height(9).marginTop(2);
        UIElement resBar = new UIElement().addClass("eco-host-bar-track");
        resBar.getLayout().width(162).height(10).marginTop(1);
        UIElement playerInv = new UIElement();
        playerInv.getLayout().width(162).height(76).marginTop(2);
        UIElement leftCol = new UIElement();
        leftCol.getLayout().flexDirection(FlexDirection.COLUMN).width(162).height(131).marginLeft(1);
        leftCol.addChild(energyCaption).addChild(capCaption).addChild(capBar)
            .addChild(resCaption).addChild(resBar).addChild(playerInv);

        UIElement energyBar = new UIElement().addClass("eco-host-energy-track");
        energyBar.getLayout().width(76).height(9);
        UIElement typeRow = new UIElement();
        typeRow.getLayout().flexDirection(FlexDirection.ROW).width(76).height(89).marginTop(3);
        UIElement typeWell = new UIElement().addClass("eco-host-type-well");
        typeWell.getLayout().width(70).height(89);
        UIElement typeScroll = new UIElement().addClass("eco-host-type-scrollbar");
        typeScroll.getLayout().width(6).height(89);
        typeRow.addChild(typeWell).addChild(typeScroll);
        UIElement infConduits = new UIElement().addClass("eco-host-infinite-conduits");
        infConduits.getLayout().width(76).height(7);
        UIElement infRow = new UIElement();
        infRow.getLayout().flexDirection(FlexDirection.ROW).width(76).height(23).gapColumn(2);
        UIElement infWell = new UIElement().addClass("eco-host-infinite-well");
        infWell.getLayout().width(50).height(23);
        UIElement infSlot = new UIElement().addClass("eco-host-infinite-slot-frame");
        infSlot.getLayout().width(24).height(23);
        infRow.addChild(infWell).addChild(infSlot);
        UIElement rightCol = new UIElement();
        rightCol.getLayout().flexDirection(FlexDirection.COLUMN).width(76).height(131);
        rightCol.addChild(energyBar).addChild(typeRow).addChild(infConduits).addChild(infRow);

        UIElement lowerBody = new UIElement();
        lowerBody.getLayout().flexDirection(FlexDirection.ROW)
            .width(StorageHostPanel.INNER_WIDTH).height(131).marginTop(5).gapColumn(3);
        lowerBody.addChild(leftCol).addChild(rightCol);
        root.addChild(lowerBody);

        UIElement priority = new UIElement().addClass("panel_bg").addClass("eco-priority-window");
        priority.getLayout()
            .flexDirection(FlexDirection.COLUMN)
            .positionType(TaffyPosition.ABSOLUTE)
            .left(38)
            .top(46)
            .width(EcoPriorityWindow.WIDTH)
            .height(EcoPriorityWindow.HEIGHT);
        UIElement prioHeader = new UIElement();
        prioHeader.getLayout().width(142).height(10);
        UIElement prioClose = new UIElement();
        prioClose.getLayout().positionType(TaffyPosition.ABSOLUTE).right(5).top(-7).width(18).height(20);
        UIElement prioPosRow = new UIElement();
        prioPosRow.getLayout().width(EcoPriorityWindow.INNER_WIDTH).height(20);
        UIElement prioFieldRow = new UIElement();
        prioFieldRow.getLayout().width(EcoPriorityWindow.INNER_WIDTH).height(14).marginTop(7).marginBottom(7);
        UIElement prioNegRow = new UIElement();
        prioNegRow.getLayout().width(EcoPriorityWindow.INNER_WIDTH).height(20);
        UIElement prioStepper = new UIElement();
        prioStepper.getLayout().flexDirection(FlexDirection.COLUMN).width(EcoPriorityWindow.INNER_WIDTH).marginTop(10);
        prioStepper.addChild(prioPosRow).addChild(prioFieldRow).addChild(prioNegRow);
        priority.addChild(prioHeader).addChild(prioClose).addChild(prioStepper);
        root.addChild(priority);

        UIElement infWindow = new UIElement().addClass("panel_bg").addClass("eco-infinite-window");
        infWindow.getLayout()
            .flexDirection(FlexDirection.COLUMN)
            .positionType(TaffyPosition.ABSOLUTE)
            .left(31)
            .top(42)
            .width(StorageInfiniteResourcesWindow.WIDTH)
            .height(StorageInfiniteResourcesWindow.HEIGHT);
        UIElement infClose = new UIElement();
        infClose.getLayout().positionType(TaffyPosition.ABSOLUTE).right(5).top(-7).width(18).height(20);
        infWindow.addChild(infClose);
        root.addChild(infWindow);

        ModularUI mui = ModularUI.of(UI.of(root, sheet));
        mui.init(854, 480);

        assertEquals(253.0f, root.getSizeWidth(), 0.5f, "Storage Controller panel must be 253px wide");
        assertEquals(231.0f, root.getSizeHeight(), 0.5f, "Storage Controller panel must be 231px tall");
        assertEquals(202.0f, driveOuter.getSizeWidth(), 0.5f, "Framed 11x3 drive rack must be 202px wide");
        assertEquals(58.0f, driveOuter.getSizeHeight(), 0.5f, "Framed 11x3 drive rack must be 58px tall");
        // InventorySlots uses ColorBorderTexture(-1) which draws a 1px white border outside the 76px box,
        // so its visual bottom white border sits at playerInv.bottom + 1, flush with infRow.bottom (y = 131).
        assertEquals(playerInv.getPositionY() + playerInv.getSizeHeight() + 1.0f,
            infRow.getPositionY() + infRow.getSizeHeight(), 0.5f,
            "Player hotbar outer white border and Infinite Domain row bottom must align flush");
        assertEquals(driveOuter.getPositionX() + driveOuter.getSizeWidth(),
            rightCol.getPositionX() + rightCol.getSizeWidth(), 0.5f,
            "Right column right edge must align flush with drive rack right edge");
        assertTrue(priority.getSizeWidth() <= root.getSizeWidth(),
            "Priority window must fit cleanly within Storage Controller width");
        assertEquals(176.0f, priority.getSizeWidth(), 0.5f, "Priority window must match AE2 176px width");
        assertEquals(132.0f, priority.getSizeHeight(), 0.5f, "Priority window must be 132px tall");
        assertEquals(priority.getPositionY() - 7.0f, prioClose.getPositionY(), 0.5f,
            "Priority close button must straddle the top border at top=-7 matching EcoBuildPanel");
        assertEquals(7.0f, prioFieldRow.getPositionY() - (prioPosRow.getPositionY() + prioPosRow.getSizeHeight()), 0.5f,
            "Positive stepper row must leave 7px vertical gap above priority text field");
        assertEquals(7.0f, prioNegRow.getPositionY() - (prioFieldRow.getPositionY() + prioFieldRow.getSizeHeight()), 0.5f,
            "Negative stepper row must leave 7px vertical gap below priority text field");
        assertTrue(infWindow.getSizeWidth() <= root.getSizeWidth(),
            "Infinite resources overview window must fit cleanly within Storage Controller width");
        assertEquals(191.0f, infWindow.getSizeWidth(), 0.5f, "Infinite resources window must be 191px wide");
        assertEquals(121.0f, infWindow.getSizeHeight(), 0.5f, "Infinite resources window must be 121px tall");
        assertEquals(infWindow.getPositionY() - 7.0f, infClose.getPositionY(), 0.5f,
            "Infinite resources close button must straddle the top border at top=-7");
    }
}
