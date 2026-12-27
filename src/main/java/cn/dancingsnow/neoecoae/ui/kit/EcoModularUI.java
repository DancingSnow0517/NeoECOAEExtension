package cn.dancingsnow.neoecoae.ui.kit;

import cn.dancingsnow.neoecoae.NeoECOAE;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Shared ModularUI factory bound to {@code neoecoae:lss/eco.lss}.
 */
public final class EcoModularUI {
    public static final Identifier ECO_STYLESHEET = NeoECOAE.id(StylesheetManager.PATH + "/eco.lss");
    private static final String ECO_SCREEN_CLASS = "eco-screen";

    private EcoModularUI() {
    }

    public static ModularUI create(UIElement root, Player player) {
        root.addClass(ECO_SCREEN_CLASS);
        var sheet = StylesheetManager.INSTANCE.getStylesheetSafe(ECO_STYLESHEET);
        return ModularUI.of(UI.of(root, List.of(sheet)), player)
            .screenBackground(ScreenBackground.DIMMED);
    }

    /**
     * Builds a headless/embedded preview {@link ModularUI} without a player or container menu
     * (e.g. for GuideME interactive pages).
     */
    public static ModularUI createPreview(UIElement root) {
        root.addClass(ECO_SCREEN_CLASS);
        var sheet = StylesheetManager.INSTANCE.getStylesheetSafe(ECO_STYLESHEET);
        ModularUI mui = ModularUI.of(UI.of(root, List.of(sheet)))
            .screenBackground(ScreenBackground.NONE);
        mui.setTickWhileRending(true);
        mui.setDrawTooltips(false);
        return mui;
    }

    public static boolean isEcoUI(@Nullable ModularUI mui) {
        return mui != null && mui.ui.rootElement.hasClass(ECO_SCREEN_CLASS);
    }
}
