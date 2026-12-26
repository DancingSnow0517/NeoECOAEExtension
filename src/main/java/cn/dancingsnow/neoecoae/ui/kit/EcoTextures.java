package cn.dancingsnow.neoecoae.ui.kit;

import cn.dancingsnow.neoecoae.NeoECOAE;
import com.lowdragmc.lowdraglib2.editor.resource.BuiltinResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.EditorResourceEvent;
import com.lowdragmc.lowdraglib2.editor.resource.ResourceInstance;
import com.lowdragmc.lowdraglib2.editor.resource.TexturesResource;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.math.Size;
import net.minecraft.resources.Identifier;

/**
 * Shared LDLib2 textures registered into the {@code ui-eco} builtin provider for {@code lss/eco.lss}.
 */
public final class EcoTextures {
    public static final Identifier WORKSTATION_WIDGETS_ATLAS =
        NeoECOAE.id("textures/guis/workstation/integrated_working_station_widget.png");

    public static final IGuiTexture PANEL_BG = SpriteTexture.of(NeoECOAE.id("textures/gui/common/background.png"))
        .setSpriteSize(Size.of(16, 16))
        .setBorder(2, 2, 2, 4);

    public static final IGuiTexture INVENTORY_BORDER =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/inventory_border.png"))
            .setSpriteSize(Size.of(16, 16))
            .setBorder(1, 1, 1, 1);

    public static final IGuiTexture BUTTON = SpriteTexture.of(NeoECOAE.id("textures/gui/common/button.png"))
        .setSpriteSize(Size.of(20, 20))
        .setBorder(2, 2, 2, 5);

    public static final IGuiTexture BUTTON_HOVER = SpriteTexture.of(NeoECOAE.id("textures/gui/common/button_hover.png"))
        .setSpriteSize(Size.of(20, 20))
        .setBorder(2, 3, 2, 5);

    public static final IGuiTexture BUTTON_HIGHLIGHTED =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/button_highlighted.png"))
            .setSpriteSize(Size.of(20, 20))
            .setBorder(2, 3, 2, 5);

    public static final IGuiTexture ITEM_SLOT = SpriteTexture.of(NeoECOAE.id("textures/gui/common/slot.png"))
        .setSpriteSize(Size.of(18, 18))
        .setBorder(1, 2, 1, 1);

    public static final IGuiTexture CRAFT_ARROW =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/craft_arrow.png"));

    public static final IGuiTexture PROGRESS_TRACK =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/progress_track.png"));

    public static final IGuiTexture GROUP_FRAME = new ColorBorderTexture(-1, 0xFF878FA5);

    public static final IGuiTexture OUTPUT_SLOT_BG = IGuiTexture.group(ITEM_SLOT, INVENTORY_BORDER);

    public static final IGuiTexture OUTPUTS_ICON = SpriteTexture.of(NeoECOAE.id("textures/gui/widget/outputs.png"));

    public static final IGuiTexture SIDE_BAR_TOP =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/side_bar/button_slot_up.png"));
    public static final IGuiTexture SIDE_BAR_MID =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/side_bar/button_slot_middle.png"));
    public static final IGuiTexture SIDE_BAR_BOT =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/side_bar/button_slot_down.png"));
    public static final IGuiTexture SIDE_BAR_RIGHT_SLOTS =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/side_bar/mirrored_button_slot_up.png"))
            .setSprite(0, 0, 23, 30)
            .setBorder(2, 5, 3, 7);
    public static final IGuiTexture SIDE_BAR_SLOT_FRAME = new ColorBorderTexture(-1, 0xFFF2F2F2);

    public static final IGuiTexture AE2_SLOT_HIGHLIGHT = IGuiTexture.group(
        new ColorRectTexture(0x669CD3FF),
        new ColorBorderTexture(1, 0xFFDAFFFF)
    );

    private EcoTextures() {
    }

    public static SpriteTexture workstationWidget(int x, int y, int width, int height) {
        return SpriteTexture.of(WORKSTATION_WIDGETS_ATLAS).setSprite(x, y, width, height);
    }

    @SuppressWarnings("unchecked")
    public static void onLoadBuiltinResource(EditorResourceEvent.LoadBuiltin event) {
        if (event.resourceInstance.resource == TexturesResource.INSTANCE) {
            registerBuiltin((ResourceInstance<IGuiTexture>) event.resourceInstance);
        }
    }

    private static void registerBuiltin(ResourceInstance<IGuiTexture> instance) {
        BuiltinResourceProvider<IGuiTexture> provider = new BuiltinResourceProvider<>("ui-eco", instance);
        provider.addResource("BACKGROUND", PANEL_BG);
        provider.addResource("INVENTORY_BORDER", INVENTORY_BORDER);
        provider.addResource("BUTTON", BUTTON);
        provider.addResource("BUTTON_HOVER", BUTTON_HOVER);
        provider.addResource("BUTTON_HIGHLIGHTED", BUTTON_HIGHLIGHTED);
        provider.addResource("ITEM_SLOT", ITEM_SLOT);
        provider.addResource("AE2_SLOT_HIGHLIGHT", AE2_SLOT_HIGHLIGHT);
        provider.addResource("CRAFT_ARROW", CRAFT_ARROW);
        provider.addResource("PROGRESS_TRACK", PROGRESS_TRACK);
        provider.addResource("GROUP_FRAME", GROUP_FRAME);
        provider.addResource("OUTPUT_SLOT_BG", OUTPUT_SLOT_BG);

        provider.addResource("SIDE_BAR_TOP", SIDE_BAR_TOP);
        provider.addResource("SIDE_BAR_MID", SIDE_BAR_MID);
        provider.addResource("SIDE_BAR_BOT", SIDE_BAR_BOT);
        provider.addResource("SIDE_BAR_RIGHT_SLOTS", SIDE_BAR_RIGHT_SLOTS);
        provider.addResource("SIDE_BAR_SLOT_FRAME", SIDE_BAR_SLOT_FRAME);

        provider.addResource("TOOLBAR_BUTTON", EcoIcons.TOOLBAR_BUTTON_BACKGROUND.texture());
        provider.addResource("TOOLBAR_BUTTON_HOVER", EcoIcons.TOOLBAR_BUTTON_BACKGROUND_HOVER.texture());
        provider.addResource("SLOT_BACKGROUND", EcoIcons.SLOT_BACKGROUND.texture());
        provider.addResource("UPGRADE_OVERLAY", EcoIcons.BACKGROUND_UPGRADE.texture());
        provider.addResource("AUTO_EXPORT_OFF", EcoIcons.AUTO_EXPORT_OFF.texture());
        provider.addResource("AUTO_EXPORT_ON", EcoIcons.AUTO_EXPORT_ON.texture());
        provider.addResource("CLEAR_ICON", EcoIcons.CLEAR.texture());
        provider.addResource("OUTPUTS_ICON", OUTPUTS_ICON);

        provider.addResource("WORKSTATION_CLEAR", workstationWidget(0, 6, 12, 11));
        provider.addResource("WORKSTATION_CLEAR_HOVER", workstationWidget(12, 6, 12, 11));
        provider.addResource("WORKSTATION_CLEAR_PRESSED", workstationWidget(24, 6, 12, 11));
        instance.addBuiltinProvider(provider);
    }
}
