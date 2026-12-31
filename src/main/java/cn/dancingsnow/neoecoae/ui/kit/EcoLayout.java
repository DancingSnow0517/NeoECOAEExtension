package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import dev.vfyjxf.taffy.style.FlexDirection;

/**
 * Lightweight declarative Flexbox row/column builders and LSS class-switching helpers for ECO panels.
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

    public static void toggleClass(UIElement el, boolean active, String onClass, String offClass) {
        el.removeClass(active ? offClass : onClass);
        el.addClass(active ? onClass : offClass);
    }

    public static void setClassGroup(UIElement el, String active, String... all) {
        for (String cls : all) {
            if (!cls.equals(active)) {
                el.removeClass(cls);
            }
        }
        el.addClass(active);
    }
}
