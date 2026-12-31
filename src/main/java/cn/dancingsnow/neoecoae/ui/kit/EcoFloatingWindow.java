package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Reusable draggable floating modal window shell styled via {@code eco.lss}:
 * {@code panel_bg} chrome, draggable title bar, top-right border-docked AE2 back button,
 * click-through absorption on {@link UIEvents#MOUSE_DOWN}, and optional mutual-exclusion
 * grouping via {@link Group}.
 */
public final class EcoFloatingWindow {
    private final UIElement root;
    private final TextElement titleLabel;
    private final UIElement headerBar;
    private final Button closeButton;

    private @Nullable Group group;
    private @Nullable Runnable onOpen;
    private @Nullable Runnable onClose;
    private boolean open;

    private EcoFloatingWindow(
        UIElement root,
        TextElement titleLabel,
        UIElement headerBar,
        Button closeButton,
        @Nullable Runnable onOpen,
        @Nullable Runnable onClose
    ) {
        this.root = root;
        this.titleLabel = titleLabel;
        this.headerBar = headerBar;
        this.closeButton = closeButton;
        this.onOpen = onOpen;
        this.onClose = onClose;
    }

    public static Builder builder(Component title) {
        return new Builder(title);
    }

    public UIElement element() {
        return root;
    }

    public TextElement titleLabel() {
        return titleLabel;
    }

    public UIElement headerBar() {
        return headerBar;
    }

    public Button closeButton() {
        return closeButton;
    }

    public EcoFloatingWindow addChild(UIElement child) {
        root.addChild(child);
        return this;
    }

    public EcoFloatingWindow addChildren(UIElement... children) {
        root.addChildren(children);
        return this;
    }

    public void setTitle(Component title) {
        titleLabel.setText(title);
    }

    public EcoFloatingWindow onOpen(@Nullable Runnable callback) {
        this.onOpen = callback;
        return this;
    }

    public EcoFloatingWindow onClose(@Nullable Runnable callback) {
        this.onClose = callback;
        return this;
    }

    public void open() {
        if (group != null) {
            group.closeOthers(this);
        }
        open = true;
        if (onOpen != null) {
            onOpen.run();
        }
        root.layout(l -> l.display(TaffyDisplay.FLEX));
    }

    public void close() {
        boolean wasOpen = open;
        open = false;
        root.layout(l -> l.display(TaffyDisplay.NONE));
        if (wasOpen && onClose != null) {
            onClose.run();
        }
    }

    public void toggle() {
        if (open) {
            close();
        } else {
            open();
        }
    }

    public boolean isOpen() {
        return open;
    }

    /**
     * Coordinates mutually exclusive floating windows within the same host panel so opening any
     * member automatically closes all sibling windows.
     */
    public static final class Group {
        private final List<EcoFloatingWindow> windows = new ArrayList<>();

        public EcoFloatingWindow register(EcoFloatingWindow window) {
            if (!windows.contains(window)) {
                windows.add(window);
            }
            window.group = this;
            return window;
        }

        public void registerAll(EcoFloatingWindow... members) {
            for (EcoFloatingWindow member : members) {
                if (member != null) {
                    register(member);
                }
            }
        }

        public void closeAll() {
            for (EcoFloatingWindow window : windows) {
                if (window.isOpen()) {
                    window.close();
                }
            }
        }

        private void closeOthers(EcoFloatingWindow active) {
            for (EcoFloatingWindow window : windows) {
                if (window != active && window.isOpen()) {
                    window.close();
                }
            }
        }
    }

    public static final class Builder {
        private final Component title;
        private String windowClass = "eco-priority-window";
        private int left = 0;
        private int top = 0;
        private int width = 176;
        private int height = -1;
        private int titleWidth = -1;
        private int titleMarginLeft = 0;
        private int headerWidth = -1;
        private int headerHeight = 10;
        private Component closeTooltip = Component.translatable("gui.neoecoae.storage.host.infinite_window.close")
            .withStyle(ChatFormatting.WHITE);
        private @Nullable Runnable onOpen;
        private @Nullable Runnable onClose;

        private Builder(Component title) {
            this.title = title;
        }

        public Builder windowClass(String windowClass) {
            this.windowClass = windowClass;
            return this;
        }

        public Builder position(int left, int top) {
            this.left = left;
            this.top = top;
            return this;
        }

        public Builder width(int width) {
            this.width = width;
            this.height = -1;
            return this;
        }

        public Builder size(int width, int height) {
            this.width = width;
            this.height = height;
            return this;
        }

        public Builder titleLayout(int titleWidth, int titleMarginLeft) {
            this.titleWidth = titleWidth;
            this.titleMarginLeft = titleMarginLeft;
            return this;
        }

        public Builder headerSize(int headerWidth, int headerHeight) {
            this.headerWidth = headerWidth;
            this.headerHeight = headerHeight;
            return this;
        }

        public Builder closeTooltip(Component closeTooltip) {
            this.closeTooltip = closeTooltip;
            return this;
        }

        public Builder onOpen(Runnable onOpen) {
            this.onOpen = onOpen;
            return this;
        }

        public Builder onClose(Runnable onClose) {
            this.onClose = onClose;
            return this;
        }

        public EcoFloatingWindow build() {
            int resolvedTitleWidth = titleWidth > 0 ? titleWidth : Math.max(24, width - 34);
            int resolvedHeaderWidth = headerWidth > 0 ? headerWidth : resolvedTitleWidth;

            UIElement root = EcoLayout.column()
                .addClass("panel_bg")
                .addClass(windowClass)
                .layout(l -> {
                    l.positionType(TaffyPosition.ABSOLUTE)
                        .left(left)
                        .top(top)
                        .width(width)
                        .display(TaffyDisplay.NONE);
                    if (height > 0) {
                        l.height(height);
                    }
                });
            root.setOverflowVisible(true);

            TextElement titleLabel = new TextElement();
            titleLabel.setText(title);
            titleLabel.addClass("eco-title");
            titleLabel.layout(l -> {
                l.width(resolvedTitleWidth).height(10);
                if (titleMarginLeft != 0) {
                    l.marginLeft(titleMarginLeft);
                }
            });

            UIElement headerBar = EcoLayout.row(titleLabel)
                .layout(l -> l.width(resolvedHeaderWidth).height(headerHeight).alignItems(AlignItems.CENTER));
            root.addChild(headerBar);
            WindowDragHelper.setDragMove(headerBar, root, null, null);

            EcoFloatingWindow[] ref = new EcoFloatingWindow[1];
            Button closeBtn = EcoSideBar.createBackButton(closeTooltip, () -> {
                if (ref[0] != null) {
                    ref[0].close();
                }
            });
            root.addChild(closeBtn);

            // Absorb clicks so they never pass through the floating modal to slots underneath.
            root.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                e.hasHandler = true;
                e.stopPropagation();
            });

            EcoFloatingWindow handle = new EcoFloatingWindow(
                root,
                titleLabel,
                headerBar,
                closeBtn,
                onOpen,
                onClose
            );
            ref[0] = handle;
            return handle;
        }
    }
}
