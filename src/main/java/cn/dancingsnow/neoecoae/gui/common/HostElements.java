package cn.dancingsnow.neoecoae.gui.common;

import cn.dancingsnow.neoecoae.multiblock.network.NEFrequencyAllocator;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.bindings.IBindable;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.bindings.IDataSource;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.bindings.impl.DataBindingBuilder;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.UIElement;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.data.Horizontal;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.data.TextWrap;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.Label;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.TextElement;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.HoverTooltips;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.UIEvents;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.utils.ModularUITooltipComponent;
import cn.dancingsnow.neoecoae.platform.ui.runtime.layout.AlignItems;
import cn.dancingsnow.neoecoae.platform.ui.runtime.layout.FlexDirection;
import cn.dancingsnow.neoecoae.platform.ui.runtime.layout.TaffyPosition;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public final class HostElements {
    private HostElements() {
    }

    public static UIElement syncedDisplay(BooleanSupplier display) {
        SyncedDisplayElement element = new SyncedDisplayElement(display.getAsBoolean());
        element.bind(DataBindingBuilder.boolS2C(display::getAsBoolean).build());
        return element;
    }

    public static Label sectionLabel(Supplier<Component> text, IntSupplier color) {
        Label label = textSegment(text, color);
        label.textStyle(HostElements::sectionTextStyle);
        return label;
    }

    public static Label panelTitle(Supplier<Component> text) {
        Label label = new Label();
        Supplier<Component> styledText = () -> text.get().copy().withStyle(neColor -> neColor.withColor(HostText.PRIMARY));
        label.setText(styledText.get());
        label.bind(DataBindingBuilder.componentS2C(styledText).build());
        label.textStyle(HostElements::panelTitleTextStyle);
        return label;
    }

    public static Label textSegment(Supplier<Component> text, IntSupplier color) {
        Label label = new Label();
        Supplier<Component> styledText = () -> text.get().copy().withStyle(neColor -> neColor.withColor(color.getAsInt()));
        label.setText(styledText.get());
        label.bind(DataBindingBuilder.componentS2C(styledText).build());
        label.textStyle(HostElements::lineTextStyle);
        return label;
    }

    public static Component networkFrequencyTooltip(int frequency) {
        return frequency == NEFrequencyAllocator.UNASSIGNED
            ? Component.translatable("gui.neoecoae.host.network_frequency.cycle.unassigned")
            : Component.translatable("gui.neoecoae.host.network_frequency.cycle", frequency);
    }

    public static <T extends UIElement> T tooltips(T element, Component... lines) {
        element.addEventListener(UIEvents.HOVER_TOOLTIPS, event ->
            event.hoverTooltips = HoverTooltips.empty().append(lines));
        return element;
    }

    public static UIElement tooltipRegion(
            int x, int y, int width, int height,
            Supplier<List<Component>> lines
    ) {
        return absolute(new UIElement(), x, y, width, height)
                .addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                    event.hoverTooltips = new HoverTooltips(lines.get(), null, null, null);
                });
    }

    public static UIElement cardTooltipRegion(
            int x, int y, int width, int height,
            Supplier<ModularUITooltipComponent> content
    ) {
        return absolute(new UIElement(), x, y, width, height)
                .addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                    event.hoverTooltips = new HoverTooltips(List.of(), content.get(), null, null);
                });
    }

    public static UIElement horizontalRow(int height, int gap) {
        return new UIElement().layout(layout -> {
            layout.height(height);
            layout.flexDirection(FlexDirection.ROW);
            layout.alignItems(AlignItems.CENTER);
            layout.gapAll(gap);
        });
    }

    public static <T extends UIElement> T absolute(T element, int left, int top, int width, int height) {
        element.layout(layout -> {
            layout.positionType(TaffyPosition.ABSOLUTE);
            layout.left(left);
            layout.top(top);
            layout.width(width);
            layout.height(height);
        });
        return element;
    }

    private static void lineTextStyle(TextElement.TextStyle style) {
        style.adaptiveHeight(true).adaptiveWidth(true).textWrap(TextWrap.HOVER_ROLL).textShadow(false);
    }

    private static void sectionTextStyle(TextElement.TextStyle style) {
        lineTextStyle(style);
    }

    private static void panelTitleTextStyle(TextElement.TextStyle style) {
        style.adaptiveHeight(true)
            .adaptiveWidth(false)
            .textAlignHorizontal(Horizontal.CENTER)
            .textWrap(TextWrap.HOVER_ROLL)
            .textShadow(false);
    }

    private static final class SyncedDisplayElement extends UIElement implements IBindable<Boolean> {
        private boolean display;

        private SyncedDisplayElement(boolean display) {
            setValue(display);
        }

        @Override
        public Boolean getValue() {
            return display;
        }

        @Override
        public IDataSource<Boolean> setValue(@Nullable Boolean value) {
            display = Boolean.TRUE.equals(value);
            setDisplay(display);
            return this;
        }
    }
}
