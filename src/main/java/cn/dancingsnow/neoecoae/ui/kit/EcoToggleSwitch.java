package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;

/**
 * Reusable vertical {@code 15x26} ECO toggle switch ({@code .eco-toggle-on} / {@code .eco-toggle-off}).
 */
public final class EcoToggleSwitch {
    public static final int WIDTH = 15;
    public static final int HEIGHT = 26;

    private final Button button;

    private EcoToggleSwitch(Button button) {
        this.button = button;
    }

    public static EcoToggleSwitch vertical(Runnable onToggle) {
        Button btn = new Button().noText();
        btn.addClass("eco-toggle-off");
        btn.layout(l -> l.width(WIDTH).height(HEIGHT).paddingAll(0));
        btn.setOnClick(e -> {
            if (e.button == 0) {
                onToggle.run();
            }
        });
        return new EcoToggleSwitch(btn);
    }

    public Button button() {
        return button;
    }

    public void setEnabled(boolean enabled) {
        EcoLayout.toggleClass(button, enabled, "eco-toggle-on", "eco-toggle-off");
    }
}
