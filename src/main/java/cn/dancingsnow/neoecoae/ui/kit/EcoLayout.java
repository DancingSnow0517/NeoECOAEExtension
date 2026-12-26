package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import dev.vfyjxf.taffy.style.FlexDirection;

/**
 * Lightweight declarative Flexbox row/column builders for ECO panels.
 */
public final class EcoLayout {
    private EcoLayout() {
    }

    public static UIElement row(UIElement... children) {
        UIElement el = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW));
        for (UIElement child : children) {
            el.addChild(child);
        }
        return el;
    }

    public static UIElement column(UIElement... children) {
        UIElement el = new UIElement().layout(l -> l.flexDirection(FlexDirection.COLUMN));
        for (UIElement child : children) {
            el.addChild(child);
        }
        return el;
    }
}
