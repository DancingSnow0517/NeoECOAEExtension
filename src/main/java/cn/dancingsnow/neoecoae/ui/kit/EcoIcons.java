package cn.dancingsnow.neoecoae.ui.kit;

import cn.dancingsnow.neoecoae.NeoECOAE;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.resources.Identifier;

/**
 * Sprite coordinates inside {@code neoecoae:textures/gui/vendor/ae2/states.png}.
 */
public enum EcoIcons {
    CLEAR(96, 0),
    HELP(176, 0),
    AUTO_EXPORT_OFF(112, 96),
    AUTO_EXPORT_ON(128, 96),
    TOOLBAR_BUTTON_BACKGROUND(176, 128, 18, 20),
    TOOLBAR_BUTTON_BACKGROUND_FOCUS(194, 128, 18, 20),
    TOOLBAR_BUTTON_BACKGROUND_HOVER(212, 128, 18, 20),
    SLOT_BACKGROUND(192, 192, 18, 18),
    BACKGROUND_UPGRADE(240, 208);

    public static final Identifier ATLAS = NeoECOAE.id("textures/gui/vendor/ae2/states.png");
    private static final Map<EcoIcons, SpriteTexture> CACHE = new EnumMap<>(EcoIcons.class);

    public final int x;
    public final int y;
    public final int width;
    public final int height;

    EcoIcons(int x, int y) {
        this(x, y, 16, 16);
    }

    EcoIcons(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public IGuiTexture texture() {
        return CACHE.computeIfAbsent(this, icon ->
            SpriteTexture.of(ATLAS).setSprite(icon.x, icon.y, icon.width, icon.height)
        );
    }
}
