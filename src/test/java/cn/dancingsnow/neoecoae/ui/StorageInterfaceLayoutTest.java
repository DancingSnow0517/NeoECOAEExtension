package cn.dancingsnow.neoecoae.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import dev.vfyjxf.taffy.style.FlexDirection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/**
 * Headless LDLib2 Flexbox layout verification for {@code StorageInterfacePanel} against live {@code eco.lss}.
 */
final class StorageInterfaceLayoutTest {
    @Test
    void storageInterfaceGeometryMatches178pxSpec() throws IOException {
        String lss;
        try (var in = Objects.requireNonNull(
            StorageInterfaceLayoutTest.class.getResourceAsStream("/assets/neoecoae/lss/eco.lss"),
            "eco.lss missing from classpath"
        )) {
            lss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Stylesheet sheet = Stylesheet.parse(lss);

        UIElement root = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        root.getLayout().flexDirection(FlexDirection.COLUMN).gapAll(3);

        UIElement title = new UIElement();
        title.getLayout().width(162).height(9);
        root.addChild(title);

        UIElement modeCard = new UIElement().addClass("eco-storage-mode-card");
        modeCard.getLayout().flexDirection(FlexDirection.COLUMN).width(64).height(34).gapAll(2);
        UIElement modeCaption = new UIElement();
        modeCaption.getLayout().width(58).height(8);
        UIElement modeRow = new UIElement();
        modeRow.getLayout().flexDirection(FlexDirection.ROW).width(58).height(18).gapColumn(5);
        for (int i = 0; i < 3; i++) {
            UIElement btn = new UIElement();
            btn.getLayout().width(16).height(18);
            modeRow.addChild(btn);
        }
        modeCard.addChild(modeCaption).addChild(modeRow);

        UIElement statusCard = new UIElement().addClass("eco-storage-status-box");
        statusCard.getLayout().flexDirection(FlexDirection.COLUMN).width(94).height(34).gapAll(1);
        for (int i = 0; i < 3; i++) {
            UIElement line = new UIElement();
            line.getLayout().width(86).height(8);
            statusCard.addChild(line);
        }

        UIElement topRow = new UIElement();
        topRow.getLayout().flexDirection(FlexDirection.ROW).width(162).height(34).gapColumn(4);
        topRow.addChild(modeCard).addChild(statusCard);
        root.addChild(topRow);

        UIElement filterSection = new UIElement();
        filterSection.getLayout().flexDirection(FlexDirection.COLUMN).width(162).gapAll(1);
        UIElement filterCaption = new UIElement();
        filterCaption.getLayout().width(162).height(8);
        UIElement filterGrid = new UIElement().addClass("panel_border");
        filterGrid.getLayout().width(162).height(54);
        filterSection.addChild(filterCaption).addChild(filterGrid);
        root.addChild(filterSection);

        UIElement invSection = new UIElement();
        invSection.getLayout().flexDirection(FlexDirection.COLUMN).gapAll(2);
        UIElement invTitle = new UIElement().addClass("eco-title");
        invTitle.getLayout().marginLeft(1).height(10);
        UIElement playerInv = new UIElement();
        playerInv.getLayout().width(162).height(76);
        invSection.addChild(invTitle).addChild(playerInv);
        root.addChild(invSection);

        ModularUI mui = ModularUI.of(UI.of(root, sheet));
        mui.init(854, 480);

        assertEquals(178.0f, root.getSizeWidth(), 0.5f, "Main Storage Interface panel width must be 178px");
        assertEquals(modeCard.getSizeHeight(), statusCard.getSizeHeight(), 0.5f,
            "Mode card and status box must be equal height");
        assertEquals(162.0f, topRow.getSizeWidth(), 0.5f);
        assertEquals(modeCard.getPositionX() + 68.0f, statusCard.getPositionX(), 0.5f);
        assertEquals(filterGrid.getPositionX(), playerInv.getPositionX(), 0.5f,
            "Filter grid and player inventory must align on left edge");
        assertTrue(playerInv.getPositionY() + playerInv.getSizeHeight() <= root.getPositionY() + root.getSizeHeight() - 9.5f,
            "Player inventory must leave full 10px bottom frame + padding inside root");
    }
}
