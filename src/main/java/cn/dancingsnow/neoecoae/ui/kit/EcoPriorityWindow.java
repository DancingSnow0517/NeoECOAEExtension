package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.SyncStrategy;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Reusable AE2-style floating Priority editor window matching AE2's {@code PriorityScreen} geometry:
 * top-right border-docked back button, proportional {@code +1/+10/+100/+1000} and {@code -1/-10/-100/-1000}
 * buttons, centered {@link TextField} with AE2 {@code inset.png} chrome, and left-aligned AE2 help hints.
 */
public final class EcoPriorityWindow {
    public static final int WIDTH = 176;
    public static final int INNER_WIDTH = 160;
    public static final int HEIGHT = 132;

    private static final int[] POSITIVE_STEPS = {1, 10, 100, 1000};
    private static final int[] NEGATIVE_STEPS = {-1, -10, -100, -1000};
    private static final int[] STEP_WIDTHS = {24, 28, 34, 40};
    private static final int STEP_HEIGHT = 20;
    private static final int STEP_GAP = 6;

    private final UIElement window;
    private final TextElement titleLabel;
    private final TextField field;
    private final IntSupplier priorityGetter;
    private boolean syncingField = false;
    private boolean open = false;

    private EcoPriorityWindow(
        UIElement window,
        TextElement titleLabel,
        TextField field,
        IntSupplier priorityGetter
    ) {
        this.window = window;
        this.titleLabel = titleLabel;
        this.field = field;
        this.priorityGetter = priorityGetter;
    }

    public static EcoPriorityWindow create(
        Component initialTitle,
        IntSupplier priorityGetter,
        IntConsumer setPriorityServer,
        IntConsumer changePriorityServer
    ) {
        UIElement window = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-priority-window")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(38)
                .top(46)
                .width(WIDTH)
                .height(HEIGHT)
                .display(TaffyDisplay.NONE));
        window.setOverflowVisible(true);

        RPCEmitter setRpc = window.addRPCEvent(RPCEventBuilder.simple(Integer.class, value -> {
            if (value != null) {
                setPriorityServer.accept(value);
            }
        }));
        RPCEmitter changeRpc = window.addRPCEvent(RPCEventBuilder.simple(Integer.class, delta -> {
            if (delta != null) {
                changePriorityServer.accept(delta);
            }
        }));

        // Title bar (draggable, stops short of the border-docked back button)
        TextElement titleLabel = new TextElement();
        titleLabel.setText(initialTitle);
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.width(142).height(10));

        UIElement headerBar = EcoLayout.row(titleLabel)
            .layout(l -> l.width(142).height(10).alignItems(AlignItems.CENTER));
        window.addChild(headerBar);
        WindowDragHelper.setDragMove(headerBar, window, null, null);

        // Back button docked across the top-right panel border (matching EcoBuildPanel)
        Button closeBtn = EcoSideBar.createIconButton("eco-icon-back");
        closeBtn.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .right(5)
            .top(-7)
            .width(18)
            .height(20)
            .paddingAll(0));
        closeBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.storage_priority.close").withStyle(ChatFormatting.WHITE)
        ));
        window.addChild(closeBtn);

        // AE2 priority calculator block: proportional +row, 7px gap, centered TextField, 7px gap, proportional -row
        TextField field = new TextField();
        field.addClass("eco-text-field");
        field.setNumbersOnlyInt(Integer.MIN_VALUE, Integer.MAX_VALUE);
        field.layout(l -> l.width(76).height(14));

        UIElement fieldRow = EcoLayout.row(field)
            .layout(l -> l
                .width(INNER_WIDTH)
                .height(14)
                .marginTop(7)
                .marginBottom(7)
                .alignItems(AlignItems.CENTER)
                .justifyContent(AlignContent.CENTER));

        UIElement stepperBlock = EcoLayout.column(
            stepRow(POSITIVE_STEPS, changeRpc),
            fieldRow,
            stepRow(NEGATIVE_STEPS, changeRpc)
        ).layout(l -> l.width(INNER_WIDTH).marginTop(10));
        window.addChild(stepperBlock);

        // Left-aligned AE2 insertion / extraction hints
        TextElement insertHint = new TextElement();
        insertHint.setText(Component.translatable("gui.ae2.PriorityInsertionHint"));
        insertHint.addClass("eco-label-muted");
        insertHint.layout(l -> l.width(INNER_WIDTH).height(9));

        TextElement extractHint = new TextElement();
        extractHint.setText(Component.translatable("gui.ae2.PriorityExtractionHint"));
        extractHint.addClass("eco-label-muted");
        extractHint.layout(l -> l.width(INNER_WIDTH).height(9).marginTop(2));

        UIElement helpCol = EcoLayout.column(insertHint, extractHint)
            .layout(l -> l.width(INNER_WIDTH).marginTop(8));
        window.addChild(helpCol);

        EcoPriorityWindow handle = new EcoPriorityWindow(window, titleLabel, field, priorityGetter);

        closeBtn.setOnClick(e -> {
            if (e.button == 0) {
                handle.close();
            }
        });

        field.setTextResponder(text -> {
            if (handle.syncingField) {
                return;
            }
            Integer parsed = parseIntOrNull(text);
            if (parsed != null) {
                setRpc.send(parsed);
            }
        });

        BindableValue<Integer> prioritySync = new BindableValue<>(0);
        prioritySync.bind(DataBindingBuilder.intVal(priorityGetter::getAsInt, v -> {})
            .c2sStrategy(SyncStrategy.NONE)
            .build());
        prioritySync.registerValueListener(synced -> {
            int val = synced == null ? 0 : synced;
            handle.syncFieldText(val, false);
        });
        prioritySync.setDisplay(false);
        window.addChild(prioritySync);

        // Block clicks from passing through the floating window to slots underneath.
        window.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            e.hasHandler = true;
            e.stopPropagation();
        });

        return handle;
    }

    private static UIElement stepRow(int[] steps, RPCEmitter changeRpc) {
        UIElement row = new UIElement().layout(l -> l
            .flexDirection(FlexDirection.ROW)
            .width(INNER_WIDTH)
            .height(STEP_HEIGHT)
            .justifyContent(AlignContent.CENTER)
            .gapColumn(STEP_GAP));
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            String text = step > 0 ? "+" + step : Integer.toString(step);
            Button btn = EcoSideBar.createTextButton(Component.literal(text), STEP_WIDTHS[i], STEP_HEIGHT);
            btn.setOnClick(e -> {
                if (e.button == 0) {
                    changeRpc.send(step);
                }
            });
            row.addChild(btn);
        }
        return row;
    }

    private void syncFieldText(int value, boolean force) {
        String text = Integer.toString(value);
        if ((force || !field.isFocused()) && !text.equals(field.getText())) {
            syncingField = true;
            try {
                field.setText(text, false);
            } finally {
                syncingField = false;
            }
        }
    }

    public static @Nullable Integer parseIntOrNull(@Nullable String text) {
        if (text == null || text.isEmpty() || "-".equals(text) || "+".equals(text)) {
            return null;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public UIElement element() {
        return window;
    }

    public void setTitle(Component title) {
        titleLabel.setText(title);
    }

    public void open() {
        open = true;
        syncFieldText(priorityGetter.getAsInt(), true);
        window.layout(l -> l.display(TaffyDisplay.FLEX));
    }

    public void close() {
        open = false;
        window.layout(l -> l.display(TaffyDisplay.NONE));
    }

    public boolean isOpen() {
        return open;
    }
}
