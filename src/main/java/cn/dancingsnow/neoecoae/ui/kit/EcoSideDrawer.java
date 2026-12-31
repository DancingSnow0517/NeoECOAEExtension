package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Reusable AE2-style left- or right-docked side drawer that overlaps its host panel border by 2px
 * (matching {@code SIDE_BAR_LEFT_DRAWER} and {@code SIDE_BAR_RIGHT_SLOTS} chrome in {@code eco.lss}).
 */
public final class EcoSideDrawer {
    public enum Side {
        LEFT,
        RIGHT
    }

    private final UIElement root;
    private @Nullable Button toggleButton;
    private @Nullable Consumer<Boolean> onToggle;
    private boolean open;

    private EcoSideDrawer(UIElement root, boolean initiallyOpen) {
        this.root = root;
        this.open = initiallyOpen;
    }

    /**
     * Creates a left-docked side drawer positioned flush at {@code left = -(width - 2)}.
     */
    public static EcoSideDrawer left(
        String drawerClass,
        int width,
        int height,
        boolean initiallyOpen,
        boolean overflowVisible,
        UIElement... children
    ) {
        UIElement root = EcoLayout.column(children)
            .addClass(drawerClass)
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(-(width - 2))
                .top(0)
                .width(width)
                .height(height)
                .display(initiallyOpen ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
        root.setOverflowVisible(overflowVisible);
        return new EcoSideDrawer(root, initiallyOpen);
    }

    /**
     * Creates a right-docked side drawer positioned flush at {@code left = hostPanelWidth - 2}.
     */
    public static EcoSideDrawer right(
        String drawerClass,
        int hostPanelWidth,
        int width,
        int height,
        boolean initiallyOpen,
        UIElement... children
    ) {
        UIElement root = EcoLayout.column(children)
            .addClass(drawerClass)
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(hostPanelWidth - 2)
                .top(0)
                .width(width)
                .height(height)
                .display(initiallyOpen ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
        return new EcoSideDrawer(root, initiallyOpen);
    }

    public UIElement element() {
        return root;
    }

    public boolean isOpen() {
        return open;
    }

    public EcoSideDrawer onToggle(@Nullable Consumer<Boolean> listener) {
        this.onToggle = listener;
        return this;
    }

    /**
     * Binds a sidebar toggle button created via {@link EcoSideBar#createDrawerToggleButton()} so
     * clicking it toggles this drawer and automatically keeps its open/closed icon class in sync.
     */
    public EcoSideDrawer bindToggleButton(Button button) {
        this.toggleButton = button;
        EcoSideBar.setDrawerToggleOpen(button, open);
        button.setOnClick(e -> {
            if (e.button == 0) {
                toggle();
            }
        });
        return this;
    }

    public void setOpen(boolean nextOpen) {
        if (this.open == nextOpen) {
            return;
        }
        this.open = nextOpen;
        root.layout(l -> l.display(nextOpen ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
        if (toggleButton != null) {
            EcoSideBar.setDrawerToggleOpen(toggleButton, nextOpen);
        }
        if (onToggle != null) {
            onToggle.accept(nextOpen);
        }
    }

    public void open() {
        setOpen(true);
    }

    public void close() {
        setOpen(false);
    }

    public void toggle() {
        setOpen(!open);
    }
}
