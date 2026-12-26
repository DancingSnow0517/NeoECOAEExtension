package cn.dancingsnow.neoecoae.ui.kit;

import appeng.api.upgrades.Upgrades;
import appeng.core.localization.GuiText;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ItemLike;

/**
 * Reusable AE2-style left button bar and right upgrade slot column styled entirely via {@code eco.lss}.
 */
public final class EcoSideBar {
    private static final int BAR_WIDTH = 23;
    private static final int BUTTON_WIDTH = 18;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ICON_SIZE = 16;
    private static final int BUTTON_LEFT = 3;
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_PAD_TOP = 5;
    private static final int SLOT_PAD_BOTTOM = 7;
    private static final int TOP_HEIGHT = 30;
    private static final int MIDDLE_HEIGHT = 24;
    private static final int BOTTOM_HEIGHT = 27;
    private static final int FIRST_STEP = 23;
    private static final int MIDDLE_STEP = 22;

    private EcoSideBar() {
    }

    public static Button createIconButton(String iconClass) {
        Button button = new Button().noText();
        button.addClass("eco-toolbar-btn");
        UIElement icon = new UIElement()
            .addClass("eco-icon-layer")
            .addClass(iconClass)
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(1)
                .top(1)
                .width(ICON_SIZE)
                .height(ICON_SIZE));
        icon.setAllowHitTest(false);
        button.addChild(icon);
        button.addEventListener(UIEvents.MOUSE_ENTER, e -> icon.layout(l -> l.top(2)));
        button.addEventListener(UIEvents.MOUSE_LEAVE, e -> icon.layout(l -> l.top(1)));
        return button;
    }

    public static UIElement iconChild(Button button) {
        return button.getChildren().getLast();
    }

    public static UIElement leftButtons(List<? extends Button> buttons) {
        if (buttons.isEmpty()) {
            throw new IllegalArgumentException("EcoSideBar requires at least one button");
        }
        int count = buttons.size();
        int totalHeight = count == 1 ? TOP_HEIGHT : FIRST_STEP + (count - 2) * MIDDLE_STEP + BOTTOM_HEIGHT;
        UIElement bar = new UIElement().layout(layout -> layout
            .positionType(TaffyPosition.ABSOLUTE)
            .top(0)
            .left(-21)
            .width(BAR_WIDTH)
            .height(totalHeight));

        for (int i = 0; i < count; i++) {
            int segTop = i == 0 ? 0 : FIRST_STEP + (i - 1) * MIDDLE_STEP;
            int segHeight = i == 0 ? TOP_HEIGHT : (i == count - 1 ? BOTTOM_HEIGHT : MIDDLE_HEIGHT);
            String segClass = i == 0
                ? "eco-side-bar-seg-top"
                : (i == count - 1 ? "eco-side-bar-seg-bot" : "eco-side-bar-seg-mid");

            UIElement segment = new UIElement()
                .addClass(segClass)
                .layout(layout -> layout
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(0)
                    .top(segTop)
                    .width(BAR_WIDTH)
                    .height(segHeight));

            Button button = buttons.get(i);
            int buttonTop = i == 0 ? 3 : 2;
            button.layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(BUTTON_LEFT)
                .top(buttonTop)
                .width(BUTTON_WIDTH)
                .height(BUTTON_HEIGHT)
                .paddingAll(0));
            button.setOverflowVisible(true);

            segment.addChild(button);
            bar.addChild(segment);
        }
        return bar;
    }

    public static UIElement rightUpgradeSlots(List<? extends UIElement> slots) {
        if (slots.isEmpty()) {
            throw new IllegalArgumentException("EcoSideBar requires at least one upgrade slot");
        }
        int slotsHeight = slots.size() * SLOT_SIZE;
        UIElement bar = new UIElement()
            .addClass("eco-side-bar-right")
            .layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .top(0)
                .right(-21)
                .width(BAR_WIDTH)
                .height(SLOT_PAD_TOP + slotsHeight + SLOT_PAD_BOTTOM));

        UIElement column = EcoLayout.column()
            .addClass("eco-side-bar-column")
            .layout(layout -> layout
                .marginTop(SLOT_PAD_TOP)
                .width(SLOT_SIZE)
                .height(slotsHeight));

        for (UIElement slot : slots) {
            slot.addClass("eco-upgrade-slot");
            slot.layout(layout -> layout.width(SLOT_SIZE).height(SLOT_SIZE));
            column.addChild(slot);
        }
        return bar.addChild(column);
    }

    public static UIElement rightUpgradeSlots(List<? extends UIElement> slots, ItemLike upgradableMachine) {
        UIElement bar = rightUpgradeSlots(slots);
        // Matches AE2's UpgradesPanel: shown on empty upgrade slots and rail padding; filled slots show item tooltip.
        bar.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            List<Component> compatible = Upgrades.getTooltipLinesForMachine(upgradableMachine);
            if (compatible.isEmpty()) {
                return;
            }
            List<Object> lines = new ArrayList<>(compatible.size() + 1);
            lines.add(GuiText.CompatibleUpgrades.text());
            lines.addAll(compatible);
            event.hoverTooltips = HoverTooltips.create(lines.toArray());
        });
        return bar;
    }
}
