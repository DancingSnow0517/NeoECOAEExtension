package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.resources.Identifier;

/**
 * Direct references to AE2 26.4's split individual icon textures under {@code ae2:textures/gui/sprites/icon/}.
 * Zero vendored AE2 sprite atlases are duplicated in NeoECOAE's resources.
 */
public enum EcoIcons {
    CLEAR("clear"),
    BACK("back"),
    HELP("help"),
    AUTO_EXPORT_OFF("auto_export_off"),
    AUTO_EXPORT_ON("auto_export_on"),
    TOOLBAR_BUTTON_BACKGROUND("toolbar_button_background"),
    TOOLBAR_BUTTON_BACKGROUND_FOCUS("toolbar_button_background_focus"),
    TOOLBAR_BUTTON_BACKGROUND_HOVER("toolbar_button_background_hover"),
    SLOT_BACKGROUND("slot_background"),
    BACKGROUND_UPGRADE("background_upgrade"),
    BACKGROUND_BLANK_PATTERN("background_blank_pattern"),
    BACKGROUND_ENCODED_PATTERN("background_encoded_pattern"),
    BLOCKING_MODE_YES("blocking_mode_yes"),
    BLOCKING_MODE_NO("blocking_mode_no"),
    UNLOCKED("unlocked"),
    REDSTONE_ON("redstone_on"),
    REDSTONE_OFF("redstone_off"),
    REDSTONE_PULSE("redstone_pulse"),
    ENTER("enter"),
    PATTERN_ACCESS_SHOW("pattern_access_show"),
    PATTERN_ACCESS_HIDE("pattern_access_hide"),
    COG("cog"),
    COG_DISABLED("cog_disabled"),
    CRAFT_HAMMER("craft_hammer"),
    LEVEL_ENERGY("level_energy"),
    TYPE_FILTER_FLUIDS("type_filter_fluids"),
    POWER_UNIT_AE("power_unit_ae"),
    POWER_UNIT_FE("power_unit_rf"),
    PRIORITY("priority"),
    VALID("valid"),
    INVALID("invalid"),
    LOCKED("locked");

    private static final Map<EcoIcons, SpriteTexture> CACHE = new EnumMap<>(EcoIcons.class);

    public final Identifier textureId;

    EcoIcons(String spriteName) {
        this.textureId = Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/icon/" + spriteName + ".png");
    }

    public IGuiTexture texture() {
        return CACHE.computeIfAbsent(this, icon -> SpriteTexture.of(icon.textureId));
    }
}
