package cn.dancingsnow.neoecoae.gui.common;

import cn.dancingsnow.neoecoae.gui.theme.AETextures;
import cn.dancingsnow.neoecoae.gui.theme.ECOIcon;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;

public final class AE2BackButton extends Button implements ElementRenderHooks.Background, ElementRenderHooks.Contents {
    static {
        ElementRenderHooks.register(AE2BackButton.class);
    }

    public AE2BackButton() {
        noText();
    }

    @Override
    public void drawBackgroundAdditional(IGUIContext ctx, Runnable drawParent) {
        if (!(ctx instanceof GUIContext guiContext)) {
            return;
        }
        IGuiTexture texture = isFocused()
                ? AETextures.icon(ECOIcon.TAB_BUTTON_BACKGROUND_FOCUS)
                : AETextures.icon(ECOIcon.TAB_BUTTON_BACKGROUND);
        float size = isFocused() ? 22 : 20;
        guiContext.drawTexture(texture, getPositionX(), getPositionY(), size, size);
    }

    @Override
    public void drawContents(IGUIContext ctx, Runnable drawDefault) {
        if (!(ctx instanceof GUIContext guiContext)) {
            return;
        }
        drawDefault.run();
        guiContext.drawTexture(AETextures.icon(ECOIcon.BACK), getPositionX() + 2, getPositionY() + 1, 16, 16);
    }
}
