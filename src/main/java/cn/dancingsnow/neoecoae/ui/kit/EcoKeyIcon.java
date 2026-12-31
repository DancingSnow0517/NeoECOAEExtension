package cn.dancingsnow.neoecoae.ui.kit;

import appeng.api.stacks.AEKey;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Reusable cached {@link AEKey} icon wrapper around a non-hit-tested {@link UIElement}.
 * Avoids reallocating {@link ItemStackTexture} on repeated virtualized pool rebinds and always
 * renders non-item keys via {@link EcoFilterSlot#toDisplayStack(AEKey)} so fluid/chemical overlays
 * stay clean.
 */
public final class EcoKeyIcon {
    private final UIElement element;
    private @Nullable AEKey cachedKey;

    private EcoKeyIcon(UIElement element) {
        this.element = element;
    }

    public static EcoKeyIcon create(int size) {
        UIElement el = new UIElement().layout(l -> l.width(size).height(size).display(TaffyDisplay.NONE));
        el.setAllowHitTest(false);
        return new EcoKeyIcon(el);
    }

    public UIElement element() {
        return element;
    }

    public void setKey(@Nullable AEKey key) {
        if (!Objects.equals(cachedKey, key)) {
            cachedKey = key;
            element.getStyle().backgroundTexture(
                key != null ? new ItemStackTexture(EcoFilterSlot.toDisplayStack(key)) : IGuiTexture.EMPTY
            );
        }
        element.layout(l -> l.display(key != null ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
    }

    public void clear() {
        setKey(null);
    }
}
