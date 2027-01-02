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
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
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

    private final EcoFloatingWindow window;
    private final TextField field;
    private boolean syncingField = false;

    private EcoPriorityWindow(EcoFloatingWindow window, TextField field) {
        this.window = window;
        this.field = field;
    }

    public static EcoPriorityWindow create(
        Component initialTitle,
        IntSupplier priorityGetter,
        IntConsumer setPriorityServer,
        IntConsumer changePriorityServer
    ) {
        return create(initialTitle, 38, 46, priorityGetter, setPriorityServer, changePriorityServer);
    }

    public static EcoPriorityWindow create(
        Component initialTitle,
        int left,
        int top,
        IntSupplier priorityGetter,
        IntConsumer setPriorityServer,
        IntConsumer changePriorityServer
    ) {
        EcoFloatingWindow window = EcoFloatingWindow.builder(initialTitle)
            .windowClass("eco-priority-window")
            .position(left, top)
            .size(WIDTH, HEIGHT)
            .titleLayout(142, 0)
            .headerSize(142, 10)
            .closeTooltip(Component.translatable("gui.neoecoae.storage_priority.close").withStyle(ChatFormatting.WHITE))
            .build();
        UIElement root = window.element();

        RPCEmitter setRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, value -> {
            if (value != null) {
                setPriorityServer.accept(value);
            }
        }));
        RPCEmitter changeRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, delta -> {
            if (delta != null) {
                changePriorityServer.accept(delta);
            }
        }));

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

        EcoPriorityWindow handle = new EcoPriorityWindow(window, field);
        window.onOpen(() -> handle.syncFieldText(priorityGetter.getAsInt(), true));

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

    public EcoFloatingWindow window() {
        return window;
    }

    public UIElement element() {
        return window.element();
    }

    public void setTitle(Component title) {
        window.setTitle(title);
    }

    public void open() {
        window.open();
    }

    public void close() {
        window.close();
    }

    public boolean isOpen() {
        return window.isOpen();
    }
}
