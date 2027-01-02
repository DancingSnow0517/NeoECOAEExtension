package cn.dancingsnow.neoecoae.ui.kit;

import appeng.api.upgrades.Upgrades;
import appeng.core.AppEng;
import appeng.core.localization.ButtonToolTips;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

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

    /**
     * AE2-style toolbar button displaying a crisp centered symbol (e.g. {@code K}, {@code °C}, {@code °F})
     * styled exclusively via {@code .eco-toolbar-text} in {@code eco.lss}.
     */
    public static Button createTextButton(Component initialText) {
        Button button = new Button().noText();
        button.addClass("eco-toolbar-btn");
        TextElement label = new TextElement();
        label.setText(initialText);
        label.addClass("eco-icon-layer");
        label.addClass("eco-toolbar-text");
        label.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .left(1)
            .top(1)
            .width(ICON_SIZE)
            .height(ICON_SIZE));
        label.setAllowHitTest(false);
        button.addChild(label);
        button.addEventListener(UIEvents.MOUSE_ENTER, e -> label.layout(l -> l.top(2)));
        button.addEventListener(UIEvents.MOUSE_LEAVE, e -> label.layout(l -> l.top(1)));
        return button;
    }

    /**
     * Compact inline AE2-style button using the same {@code eco-toolbar-btn} chrome and 1px hover depression
     * as the side toolbar buttons, sized for inline controls such as {@code +} / {@code -} steppers.
     */
    public static Button createTextButton(Component initialText, int width, int height) {
        Button button = new Button().noText();
        button.addClass("eco-toolbar-btn");
        button.layout(l -> l.width(width).height(height).paddingAll(0));
        int faceHeight = Math.max(1, height - 2);
        TextElement label = new TextElement();
        label.setText(initialText);
        label.addClass("eco-icon-layer");
        label.addClass("eco-toolbar-text-sm");
        label.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .left(0)
            .top(0)
            .width(width)
            .height(faceHeight));
        label.setAllowHitTest(false);
        button.addChild(label);
        button.addEventListener(UIEvents.MOUSE_ENTER, e -> label.layout(l -> l.top(1)));
        button.addEventListener(UIEvents.MOUSE_LEAVE, e -> label.layout(l -> l.top(0)));
        return button;
    }

    public static UIElement iconChild(Button button) {
        return button.getChildren().getLast();
    }

    /**
     * AE2-style {@code 18x20} Priority button docked half-protruding across the top-right border
     * ({@code right: 5, top: -7}) of a panel, matching AE2's Pattern Provider / Interface header.
     */
    public static Button createTopRightPriorityButton(IntSupplier prioritySupplier, Runnable onClick) {
        Button button = createIconButton("eco-icon-priority");
        button.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .right(5)
            .top(-7)
            .width(BUTTON_WIDTH)
            .height(BUTTON_HEIGHT)
            .paddingAll(0));
        button.setOnClick(e -> {
            if (e.button == 0) {
                onClick.run();
            }
        });
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.ae2.Priority").withStyle(ChatFormatting.WHITE),
            Component.translatable("tooltip.neoecoae.cell.priority", prioritySupplier.getAsInt())
                .withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    /**
     * AE2-style {@code 18x20} Back button docked half-protruding across the top-right border
     * ({@code right: 5, top: -7}) of a panel or floating modal window.
     */
    public static Button createBackButton(Component tooltip, Runnable onClick) {
        Button button = createIconButton("eco-icon-back");
        button.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .right(5)
            .top(-7)
            .width(BUTTON_WIDTH)
            .height(BUTTON_HEIGHT)
            .paddingAll(0));
        button.setOnClick(e -> {
            if (e.button == 0) {
                onClick.run();
            }
        });
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(tooltip));
        return button;
    }

    /**
     * Sidebar toggle button for collapsible side drawers, starting in the closed icon state.
     * Pair with {@link #setDrawerToggleOpen(Button, boolean)} or {@link EcoSideDrawer}.
     */
    public static Button createDrawerToggleButton() {
        return createIconButton("eco-icon-cpu-selector-closed");
    }

    public static void setDrawerToggleOpen(Button button, boolean open) {
        EcoLayout.toggleClass(iconChild(button), open, "eco-icon-cpu-selector-open", "eco-icon-cpu-selector-closed");
    }

    /**
     * Sidebar button toggling a floating {@link EcoBuildPanel} window.
     */
    public static Button createBuilderButton(@Nullable EcoFloatingWindow builderWindow, Component hint) {
        Button button = createIconButton("eco-icon-builder");
        button.setOnClick(e -> {
            if (builderWindow != null && e.button == 0) {
                builderWindow.toggle();
            }
        });
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.builder.title").withStyle(ChatFormatting.WHITE),
            hint.copy().withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    /**
     * Sidebar button cycling ECO logical network frequency (LMB +1, RMB -1).
     */
    public static Button createFrequencyButton(IntSupplier frequencySupplier, IntConsumer onAdjust) {
        Button button = createIconButton("eco-icon-priority");
        button.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            if (e.button == 0) {
                onAdjust.accept(1);
                e.hasHandler = true;
                e.stopImmediatePropagation();
            } else if (e.button == 1) {
                onAdjust.accept(-1);
                e.hasHandler = true;
                e.stopImmediatePropagation();
            }
        });
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.crafting.frequency", frequencySupplier.getAsInt())
                .withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.crafting.frequency_hint").withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    /**
     * Sidebar button cycling the client-side {@link NEClientConfig#temperatureUnit()} display unit
     * ({@code K}, {@code °C}, {@code °F}) and keeping its icon synced across open screens.
     */
    public static Button createTempUnitButton(Runnable onUnitChanged) {
        TemperatureUnit initial = NEClientConfig.temperatureUnit();
        Button button = createIconButton(initial.iconClass());
        UIElement icon = iconChild(button);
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
            if (e.button == 0) {
                NEClientConfig.setTemperatureUnit(NEClientConfig.temperatureUnit().next());
                syncIcon.run();
                onUnitChanged.run();
            }
        });
        button.addEventListener(UIEvents.TICK, e -> syncIcon.run());
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.large_workstation.temp_unit").withStyle(ChatFormatting.WHITE),
            Component.literal(NEClientConfig.temperatureUnit().symbol()).withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    /**
     * AE2-aligned Open Guide {@code ?} toolbar button using AE2's exact {@link ButtonToolTips#OpenGuide}
     * and {@link ButtonToolTips#OpenGuideDetail} localization keys.
     */
    public static Button createGuideButton() {
        return createGuideButton(() -> {});
    }

    /**
     * Opens the specified GuideME page in AE2's guide when clicked on the server.
     */
    public static Button createGuideButton(Player player, String page) {
        Button button = createIconButton("eco-icon-help");
        button.setOnServerClick(ignored -> GuidesCommon.openGuide(
            player,
            AppEng.makeId("guide"),
            PageAnchor.parse(page)
        ));
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            ButtonToolTips.OpenGuide.text().withStyle(ChatFormatting.WHITE),
            ButtonToolTips.OpenGuideDetail.text().withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    public static Button createGuideButton(Runnable onOpenGuide) {
        Button button = createIconButton("eco-icon-help");
        button.setOnClick(e -> {
            if (e.button == 0) {
                onOpenGuide.run();
            }
        });
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            ButtonToolTips.OpenGuide.text().withStyle(ChatFormatting.WHITE),
            ButtonToolTips.OpenGuideDetail.text().withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    /**
     * Right-top docked {@code 23x30} status info tab carrying the blue {@code i} button
     * ({@code information.png} / {@code information_highlight.png} on hover).
     */
    public static UIElement rightInfoTab(Supplier<List<Component>> tooltipSupplier) {
        UIElement tab = new UIElement()
            .addClass("eco-side-bar-right")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .right(-21)
                .top(0)
                .width(BAR_WIDTH)
                .height(TOP_HEIGHT));
        tab.setAllowHitTest(false);

        Button infoBtn = new Button().noText();
        infoBtn.addClass("eco-info-btn");
        infoBtn.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .left(2)
            .top(3)
            .width(BUTTON_WIDTH)
            .height(BUTTON_HEIGHT)
            .paddingAll(0));
        infoBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            List<Component> lines = tooltipSupplier.get();
            if (!lines.isEmpty()) {
                event.hoverTooltips = HoverTooltips.create(lines.toArray(Object[]::new));
            }
        });
        return tab.addChild(infoBtn);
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
