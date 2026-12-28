package cn.dancingsnow.neoecoae.client.gui;

import appeng.client.gui.widgets.IconButton;
import cn.dancingsnow.neoecoae.NeoECOAE;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Toolbar button placed beside AE2's Pattern Encoding Terminal mode tabs to upload the currently
 * encoded crafting pattern directly into an available ECO Crafting System on the ME network.
 */
public final class UploadButton extends IconButton {
    public static final Identifier ICON_SPRITE = NeoECOAE.id("widget/upload");

    public UploadButton(int x, int y, OnPress onPress) {
        super(onPress);
        setPosition(x, y);
    }

    @Override
    protected Identifier getIcon() {
        return ICON_SPRITE;
    }

    @Override
    public List<Component> getTooltipMessage() {
        return List.of(Component.translatable("tooltip.neoecoae.upload_pattern"));
    }
}
