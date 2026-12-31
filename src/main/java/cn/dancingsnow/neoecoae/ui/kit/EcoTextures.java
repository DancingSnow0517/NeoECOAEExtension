package cn.dancingsnow.neoecoae.ui.kit;

import appeng.api.util.AEColor;
import cn.dancingsnow.neoecoae.NeoECOAE;
import com.lowdragmc.lowdraglib2.editor.resource.BuiltinResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.EditorResourceEvent;
import com.lowdragmc.lowdraglib2.editor.resource.ResourceInstance;
import com.lowdragmc.lowdraglib2.editor.resource.TexturesResource;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.math.Size;
import net.minecraft.resources.Identifier;

/**
 * Shared LDLib2 textures registered into the {@code ui-eco} builtin provider for {@code lss/eco.lss}.
 * Every texture is an independent single-file sprite under {@code textures/gui/} with zero monolithic atlases.
 */
public final class EcoTextures {
    public static final IGuiTexture PANEL_BG = SpriteTexture.of(NeoECOAE.id("textures/gui/common/background.png"))
        .setSpriteSize(Size.of(16, 16))
        .setBorder(2, 2, 2, 4);

    public static final IGuiTexture INVENTORY_BORDER =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/inventory_border.png"))
            .setSpriteSize(Size.of(16, 16))
            .setBorder(1, 1, 1, 1);

    public static final IGuiTexture CARD_BACKGROUND =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/card_background.png"))
            .setSpriteSize(Size.of(16, 16))
            .setBorder(2, 3, 2, 2);

    public static final IGuiTexture BUTTON = SpriteTexture.of(NeoECOAE.id("textures/gui/common/button.png"))
        .setSpriteSize(Size.of(20, 20))
        .setBorder(2, 2, 2, 4);

    public static final IGuiTexture BUTTON_HOVER = SpriteTexture.of(NeoECOAE.id("textures/gui/common/button_hover.png"))
        .setSpriteSize(Size.of(20, 20))
        .setBorder(2, 3, 2, 3);

    public static final IGuiTexture BUTTON_HIGHLIGHTED_IDLE =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/button_highlighted_idle.png"))
            .setSpriteSize(Size.of(20, 20))
            .setBorder(2, 2, 2, 4);

    public static final IGuiTexture BUTTON_HIGHLIGHTED =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/button_highlighted.png"))
            .setSpriteSize(Size.of(20, 20))
            .setBorder(2, 3, 2, 3);

    public static final IGuiTexture ITEM_SLOT = SpriteTexture.of(NeoECOAE.id("textures/gui/common/slot.png"))
        .setSpriteSize(Size.of(18, 18))
        .setBorder(1, 2, 1, 1);

    /** Matches AE2's 20% opacity disabled slot wash (Export/Import Bus locked slots). */
    public static final IGuiTexture ITEM_SLOT_DISABLED = SpriteTexture.of(NeoECOAE.id("textures/gui/common/slot.png"))
        .setSpriteSize(Size.of(18, 18))
        .setBorder(1, 2, 1, 1)
        .setColor(0x33FFFFFF);

    public static final IGuiTexture CRAFT_ARROW =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/craft_arrow.png"));
    public static final IGuiTexture COOLING_PROGRESS_EMPTY =
        SpriteTexture.of(NeoECOAE.id("textures/gui/recipe/cooling_progress_empty.png"));
    public static final IGuiTexture COOLING_PROGRESS =
        SpriteTexture.of(NeoECOAE.id("textures/gui/recipe/cooling_progress.png"));

    public static final IGuiTexture PROGRESS_TRACK =
        tiledTrack("textures/gui/common/bar/horizontal_track.png", 4, 6);
    public static final IGuiTexture PROGRESS_FILL =
        tiledFill("textures/gui/common/bar/horizontal_fill.png", 2, 4);
    public static final IGuiTexture ENERGY_TRACK =
        tiledTrack("textures/gui/common/bar/vertical_track.png", 10, 4);
    public static final IGuiTexture ENERGY_FILL =
        tiledFill("textures/gui/common/bar/vertical_fill.png", 8, 2);
    public static final IGuiTexture PARALLEL_TRACK =
        tiledTrack("textures/gui/common/bar/chevron_track.png", 6, 9);
    public static final IGuiTexture PARALLEL_FILL =
        tiledFill("textures/gui/common/bar/chevron_fill.png", 4, 7);

    public static final IGuiTexture GROUP_FRAME = new ColorBorderTexture(-1, 0xFF878FA5);

    public static final IGuiTexture MINI_BTN = IGuiTexture.group(
        new ColorRectTexture(0xFFCBCCD4),
        new ColorBorderTexture(-1, 0xFF878FA5)
    );

    public static final IGuiTexture MINI_BTN_HOVER = IGuiTexture.group(
        new ColorRectTexture(0xFFF2F2F2),
        new ColorBorderTexture(-1, 0xFF878FA5)
    );

    public static final IGuiTexture MINI_BTN_ACTIVE = IGuiTexture.group(
        new ColorRectTexture(0xFFB9D4C4),
        new ColorBorderTexture(-1, 0xFF878FA5)
    );

    public static final IGuiTexture INFO_BOX_BG = IGuiTexture.group(
        new ColorRectTexture(0xFFB5B8C6),
        new ColorBorderTexture(-1, 0xFF878FA5)
    );

    public static final IGuiTexture PREVIEW_VIEWPORT_BG = IGuiTexture.group(
        new ColorRectTexture(0xFFADB0C4),
        INVENTORY_BORDER
    );

    public static final IGuiTexture BUILDER_CARD_BG = IGuiTexture.group(
        new ColorRectTexture(0xFFC3C5D0),
        INVENTORY_BORDER
    );

    public static final IGuiTexture AE2_SWITCH_ON =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/checkbox/checked.png"));
    public static final IGuiTexture AE2_SWITCH_ON_HOVER =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/checkbox/checked_focus.png"));
    public static final IGuiTexture AE2_SWITCH_OFF =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/checkbox/unchecked.png"));
    public static final IGuiTexture AE2_SWITCH_OFF_HOVER =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/checkbox/unchecked_focus.png"));

    public static final IGuiTexture STATUS_PANEL_BG = IGuiTexture.group(
        new ColorRectTexture(0xFF9EA2B4),
        INVENTORY_BORDER
    );

    public static final IGuiTexture STATUS_DIVIDER = new ColorRectTexture(0xFF696D88);

    public static final IGuiTexture TEXT_FIELD_BG =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/inset.png"))
            .setSpriteSize(Size.of(16, 16))
            .setBorder(1, 3, 1, 1);

    public static final IGuiTexture TASK_VIEWPORT_BG = IGuiTexture.group(
        new ColorRectTexture(0xFF9B9EB0),
        INVENTORY_BORDER
    );

    public static final IGuiTexture TASK_ROW_DIVIDER = new ColorRectTexture(0xFF6B6F85);

    // Reusable AE2-aligned card grid surfaces (#9a9fb4 fill, #696d88 1px overlapping border, white outer frame)
    public static final IGuiTexture CARD_GRID_FRAME = IGuiTexture.group(
        new ColorRectTexture(0xFF9A9FB4),
        INVENTORY_BORDER
    );
    public static final IGuiTexture PLAN_CELL_NORMAL = IGuiTexture.group(
        new ColorRectTexture(0xFF9A9FB4),
        new ColorBorderTexture(-1, 0xFF696D88)
    );
    public static final IGuiTexture PLAN_CELL_MISSING = IGuiTexture.group(
        new ColorRectTexture(0xFFBC7D82),
        new ColorBorderTexture(-1, 0xFF696D88)
    );
    public static final IGuiTexture PLAN_CELL_CYCLE = IGuiTexture.group(
        new ColorRectTexture(0xFF9990BF),
        new ColorBorderTexture(-1, 0xFF696D88)
    );
    public static final IGuiTexture PLAN_CELL_BORROWED = IGuiTexture.group(
        new ColorRectTexture(0xFFBCA886),
        new ColorBorderTexture(-1, 0xFF696D88)
    );
    public static final IGuiTexture CPU_DRAWER_CARD_ACTIVE = IGuiTexture.group(
        new ColorRectTexture(0xFFB5BACD),
        new ColorBorderTexture(-1, 0xFF696D88)
    );
    /** Exact vanilla AE2 CraftingStatusTableRenderer status overlays. */
    private static final int AE2_STATUS_ACTIVE_ARGB = (AEColor.GREEN.blackVariant & 0x00FFFFFF) | 0x5A000000;
    private static final int AE2_STATUS_PENDING_ARGB = (AEColor.YELLOW.blackVariant & 0x00FFFFFF) | 0x5A000000;

    public static final IGuiTexture STATUS_CELL_ACTIVE = IGuiTexture.group(
        PLAN_CELL_NORMAL,
        new ColorRectTexture(AE2_STATUS_ACTIVE_ARGB),
        new ColorBorderTexture(-1, 0xFF696D88)
    );
    public static final IGuiTexture STATUS_CELL_PENDING = IGuiTexture.group(
        PLAN_CELL_NORMAL,
        new ColorRectTexture(AE2_STATUS_PENDING_ARGB),
        new ColorBorderTexture(-1, 0xFF696D88)
    );
    public static final IGuiTexture STATUS_CELL_SELECTED = IGuiTexture.group(
        PLAN_CELL_NORMAL,
        new ColorRectTexture(0x559CD3FF),
        new ColorBorderTexture(-1, 0xCCDAFFFF)
    );
    public static final IGuiTexture STATUS_MINI_PROG_FILL = new ColorRectTexture(0xCC2E9643);
    public static final IGuiTexture STATUS_DISPATCH_TRACK = IGuiTexture.group(
        new ColorRectTexture(0xFF6E738D),
        new ColorBorderTexture(-1, 0xFF4F5368)
    );
    public static final IGuiTexture STATUS_DISPATCH_COMPLETED = new ColorRectTexture(0x6E2E9E63);
    public static final IGuiTexture STATUS_DISPATCH_RUNNING = new ColorRectTexture(0x524E9CE6);
    public static final IGuiTexture STATUS_DISPATCH_QUEUED = new ColorRectTexture(AE2_STATUS_PENDING_ARGB);
    public static final IGuiTexture STATUS_DISPATCH_WAITING = new ColorRectTexture(0x66E69A3C);
    public static final IGuiTexture STATUS_DISPATCH_STALLED = new ColorRectTexture(0x6CE0525C);
    public static final IGuiTexture STATUS_DISPATCH_UNKNOWN = new ColorRectTexture(0x524E9CE6);
    public static final IGuiTexture STATUS_DISPATCH_PENDING = new ColorRectTexture(0x32C8A94B);
    public static final IGuiTexture AE2_SCROLLBAR_TRACK = IGuiTexture.group(
        new ColorRectTexture(0xFF9A9FB4),
        INVENTORY_BORDER
    );
    public static final IGuiTexture AE2_BIG_SCROLLER =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/big_scroller.png"));
    public static final IGuiTexture AE2_BIG_SCROLLER_DISABLED =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/big_scroller_disabled.png"));

    public static final IGuiTexture GAUGE_TEMP_FILL = new ColorRectTexture(0xFFE07A35);
    public static final IGuiTexture GAUGE_OVERHEAT_FILL = new ColorRectTexture(0xFFD93838);
    public static final IGuiTexture GAUGE_ENERGY_FILL = new ColorRectTexture(0xFF3CABFF);

    public static final IGuiTexture OUTPUT_SLOT_BG = IGuiTexture.group(ITEM_SLOT, INVENTORY_BORDER);

    public static final IGuiTexture OUTPUTS_ICON = sprite("textures/gui/widget/outputs.png");
    public static final IGuiTexture INFORMATION_ICON =
        SpriteTexture.of(NeoECOAE.id("textures/gui/widget/information.png")).setSprite(1, 0, 16, 18);
    public static final IGuiTexture INFORMATION_HIGHLIGHT =
        SpriteTexture.of(NeoECOAE.id("textures/gui/widget/information_highlight.png")).setSprite(1, 0, 16, 18);
    public static final IGuiTexture MULTIBLOCK_ICON = sprite("textures/gui/widget/multiblock.png");
    public static final IGuiTexture TEMP_UNIT_K_ICON = sprite("textures/gui/widget/temp_unit_k.png");
    public static final IGuiTexture TEMP_UNIT_C_ICON = sprite("textures/gui/widget/temp_unit_c.png");
    public static final IGuiTexture TEMP_UNIT_F_ICON = sprite("textures/gui/widget/temp_unit_f.png");
    public static final IGuiTexture TEMP_UNIT_PCT_ICON = sprite("textures/gui/widget/temp_unit_pct.png");

    // Workstation structural micro-sprites
    public static final IGuiTexture HEADER_DIVIDER = sprite("textures/gui/workstation/header_divider.png");
    public static final IGuiTexture MODULE_CARD_BG = sprite("textures/gui/workstation/module_card_bg.png");
    public static final IGuiTexture GAUGE_CONDUITS = sprite("textures/gui/workstation/gauge_conduits.png");
    public static final IGuiTexture TASK_CARD_BG = new ColorRectTexture(0xFF8C92A8);
    public static final IGuiTexture TASK_ICON_SLOT = IGuiTexture.group(ITEM_SLOT, INVENTORY_BORDER);

    // Workstation buttons & switches
    public static final IGuiTexture WORKSTATION_CLEAR = sprite("textures/gui/workstation/buttons/clear.png");
    public static final IGuiTexture WORKSTATION_CLEAR_HOVER = sprite("textures/gui/workstation/buttons/clear_hover.png");
    public static final IGuiTexture WORKSTATION_CLEAR_PRESSED = sprite("textures/gui/workstation/buttons/clear_pressed.png");
    public static final IGuiTexture SCROLL_THUMB_ACTIVE =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/scrollbar/thumb_active.png"))
            .setSpriteSize(Size.of(6, 15))
            .setBorder(2, 2, 2, 4);
    public static final IGuiTexture SCROLL_THUMB_IDLE =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/scrollbar/thumb_idle.png"))
            .setSpriteSize(Size.of(6, 15))
            .setBorder(2, 3, 2, 3);
    public static final IGuiTexture TOGGLE_ON = sprite("textures/gui/workstation/buttons/toggle_on.png");
    public static final IGuiTexture TOGGLE_ON_HOVER = sprite("textures/gui/workstation/buttons/toggle_on_hover.png");
    public static final IGuiTexture TOGGLE_OFF = sprite("textures/gui/workstation/buttons/toggle_off.png");
    public static final IGuiTexture TOGGLE_OFF_HOVER = sprite("textures/gui/workstation/buttons/toggle_off_hover.png");

    // Workstation gauges & sliders
    public static final IGuiTexture THERMOMETER_TRACK = sprite("textures/gui/workstation/gauges/thermometer_track.png");
    public static final IGuiTexture THERMOMETER_FILL = sprite("textures/gui/workstation/gauges/thermometer_fill.png");
    public static final IGuiTexture SLIDER_TRACK = sprite("textures/gui/workstation/gauges/slider_track.png");
    public static final IGuiTexture SLIDER_HANDLE_NORMAL = sprite("textures/gui/workstation/gauges/slider_handle_normal.png");
    public static final IGuiTexture SLIDER_HANDLE_HOVER = sprite("textures/gui/workstation/gauges/slider_handle_hover.png");
    public static final IGuiTexture SLIDER_HANDLE_DRAG = sprite("textures/gui/workstation/gauges/slider_handle_drag.png");
    public static final IGuiTexture COOLANT_FILTER_ARROW = sprite("textures/gui/workstation/gauges/coolant_filter_arrow.png");

    // Workstation status panel sockets & tier chips
    public static final IGuiTexture STATUS_ICON_TEMP_IDLE = sprite("textures/gui/workstation/status/socket_temp_idle.png");
    public static final IGuiTexture STATUS_ICON_COOLANT_IDLE = sprite("textures/gui/workstation/status/socket_coolant_idle.png");
    public static final IGuiTexture STATUS_ICON_OVERCLOCK_IDLE = sprite("textures/gui/workstation/status/socket_overclock_idle.png");
    public static final IGuiTexture TEMP_ICON_BASE = sprite("textures/gui/workstation/status/temp_base.png");
    public static final IGuiTexture TEMP_ICON_4 = sprite("textures/gui/workstation/status/temp_l4.png");
    public static final IGuiTexture TEMP_ICON_6 = sprite("textures/gui/workstation/status/temp_l6.png");
    public static final IGuiTexture TEMP_ICON_9 = sprite("textures/gui/workstation/status/temp_l9.png");
    public static final IGuiTexture COOL_ICON_2 = sprite("textures/gui/workstation/status/coolant_l2.png");
    public static final IGuiTexture COOL_ICON_6 = sprite("textures/gui/workstation/status/coolant_l6.png");
    public static final IGuiTexture COOL_ICON_9 = sprite("textures/gui/workstation/status/coolant_l9.png");
    public static final IGuiTexture OVERCLOCK_ICON_ACTIVE = sprite("textures/gui/workstation/status/overclock_active.png");

    // Storage interface sprites
    public static final IGuiTexture EMPTY_FILTER = sprite("textures/gui/storage/empty_filter.png");
    public static final IGuiTexture IGNORE_CREATIVE_ON = sprite("textures/gui/storage/ignore_creative_on.png");
    public static final IGuiTexture IGNORE_CREATIVE_OFF = sprite("textures/gui/storage/ignore_creative_off.png");
    public static final IGuiTexture EXCLUDE_STORAGE_BUS_ON = sprite("textures/gui/storage/exclude_storage_bus_on.png");
    public static final IGuiTexture EXCLUDE_STORAGE_BUS_OFF = sprite("textures/gui/storage/exclude_storage_bus_off.png");
    public static final IGuiTexture MODE_STORAGE_IDLE = sprite("textures/gui/storage/mode_storage_idle.png");
    public static final IGuiTexture MODE_STORAGE_HOVER = sprite("textures/gui/storage/mode_storage_hover.png");
    public static final IGuiTexture MODE_STORAGE_SELECTED = sprite("textures/gui/storage/mode_storage_selected.png");
    public static final IGuiTexture MODE_STORAGE_SELECTED_HOVER = sprite("textures/gui/storage/mode_storage_selected_hover.png");
    public static final IGuiTexture MODE_INPUT_IDLE = sprite("textures/gui/storage/mode_input_idle.png");
    public static final IGuiTexture MODE_INPUT_HOVER = sprite("textures/gui/storage/mode_input_hover.png");
    public static final IGuiTexture MODE_INPUT_SELECTED = sprite("textures/gui/storage/mode_input_selected.png");
    public static final IGuiTexture MODE_INPUT_SELECTED_HOVER = sprite("textures/gui/storage/mode_input_selected_hover.png");
    public static final IGuiTexture MODE_OUTPUT_IDLE = sprite("textures/gui/storage/mode_output_idle.png");
    public static final IGuiTexture MODE_OUTPUT_HOVER = sprite("textures/gui/storage/mode_output_hover.png");
    public static final IGuiTexture MODE_OUTPUT_SELECTED = sprite("textures/gui/storage/mode_output_selected.png");
    public static final IGuiTexture MODE_OUTPUT_SELECTED_HOVER = sprite("textures/gui/storage/mode_output_selected_hover.png");

    // Storage host sprites
    public static final IGuiTexture HOST_TIER_L = sprite("textures/gui/storage/host/tier_letter_l.png");
    public static final IGuiTexture HOST_TIER_4 = sprite("textures/gui/storage/host/tier_4.png");
    public static final IGuiTexture HOST_TIER_6 = sprite("textures/gui/storage/host/tier_6.png");
    public static final IGuiTexture HOST_TIER_9 = sprite("textures/gui/storage/host/tier_9.png");
    public static final IGuiTexture HOST_ICON_BG = sprite("textures/gui/storage/host/host_icon_bg.png");
    public static final IGuiTexture HOST_MARKER_L4_TOP = sprite("textures/gui/storage/host/marker_l4_top.png");
    public static final IGuiTexture HOST_MARKER_L4_BOT = sprite("textures/gui/storage/host/marker_l4_bot.png");
    public static final IGuiTexture HOST_MARKER_L6_TOP = sprite("textures/gui/storage/host/marker_l6_top.png");
    public static final IGuiTexture HOST_MARKER_L6_BOT = sprite("textures/gui/storage/host/marker_l6_bot.png");
    public static final IGuiTexture HOST_MARKER_L9_TOP = sprite("textures/gui/storage/host/marker_l9_top.png");
    public static final IGuiTexture HOST_MARKER_L9_BOT = sprite("textures/gui/storage/host/marker_l9_bot.png");
    public static final IGuiTexture HOST_DRIVE_SLOT_BG = sprite("textures/gui/storage/host/drive_slot_bg.png");
    public static final IGuiTexture HOST_DRIVE_SLOT_ABSENT = sprite("textures/gui/storage/host/drive_slot_absent.png");
    public static final IGuiTexture HOST_HEADER_DIVIDER = sprite("textures/gui/storage/host/header_divider.png");
    public static final IGuiTexture HOST_CONDUITS = sprite("textures/gui/storage/host/host_conduits.png");
    public static final IGuiTexture HOST_TYPE_CARD = sprite("textures/gui/storage/host/type_card.png");
    public static final IGuiTexture HOST_TYPE_CARD_HEADER =
        SpriteTexture.of(NeoECOAE.id("textures/gui/storage/host/type_card_header.png"))
            .setSpriteSize(Size.of(16, 11))
            .setBorder(2, 1, 5, 5);
    public static final IGuiTexture HOST_TYPE_WELL_BG = sprite("textures/gui/storage/host/type_well_bg.png");
    public static final IGuiTexture HOST_TYPE_SCROLLBAR_BG = sprite("textures/gui/storage/host/type_scrollbar_bg.png");
    public static final IGuiTexture HOST_TYPE_BAR_TRACK =
        SpriteTexture.of(NeoECOAE.id("textures/gui/storage/host/type_bar_track.png"))
            .setSpriteSize(Size.of(29, 4))
            .setBorder(1, 1, 1, 1);
    public static final IGuiTexture HOST_TYPE_BAR_BLUE = sprite("textures/gui/storage/host/type_bar_blue.png");
    public static final IGuiTexture HOST_TYPE_BAR_PINK = sprite("textures/gui/storage/host/type_bar_pink.png");
    public static final IGuiTexture HOST_ENERGY_SCALE_TILE = tiledFill("textures/gui/storage/host/energy_scale_tile.png", 2, 7);
    public static final IGuiTexture HOST_ENERGY_TRACK = sprite("textures/gui/storage/host/energy_track_empty.png");
    public static final IGuiTexture HOST_BAR_TRACK =
        SpriteTexture.of(NeoECOAE.id("textures/gui/storage/host/bar_track.png"))
            .setSpriteSize(Size.of(16, 10))
            .setBorder(2, 2, 2, 2);
    public static final IGuiTexture HOST_INFINITE_CONDUITS = sprite("textures/gui/storage/host/infinite_conduits.png");
    public static final IGuiTexture HOST_INFINITE_WELL_BG = sprite("textures/gui/storage/host/infinite_well_bg.png");
    public static final IGuiTexture HOST_INFINITE_SLOT_FRAME = sprite("textures/gui/storage/host/infinite_slot_frame.png");
    public static final SpriteTexture HOST_BAR_SWATCH_BODY =
        SpriteTexture.of(NeoECOAE.id("textures/gui/storage/host/bar_swatch_body.png"))
            .setSprite(0, 0, 8, 8)
            .setBorder(1, 0, 1, 0);
    public static final SpriteTexture HOST_BAR_SWATCH_TOP =
        SpriteTexture.of(NeoECOAE.id("textures/gui/storage/host/bar_swatch_top.png"))
            .setSprite(0, 0, 8, 8)
            .setBorder(1, 0, 1, 0);
    public static final SpriteTexture HOST_BAR_SWATCH_HIGHLIGHT =
        SpriteTexture.of(NeoECOAE.id("textures/gui/storage/host/bar_swatch_highlight.png"))
            .setSprite(0, 0, 8, 8)
            .setBorder(1, 0, 1, 0);
    public static final IGuiTexture HOST_ICON_ITEM = sprite("textures/gui/storage/host/icon_item.png");
    public static final IGuiTexture HOST_ICON_FLUID = sprite("textures/gui/storage/host/icon_fluid.png");
    public static final IGuiTexture HOST_ICON_CHEMICAL = sprite("textures/gui/storage/host/icon_chemical.png");
    public static final IGuiTexture HOST_ICON_INFINITE = sprite("textures/gui/storage/host/icon_infinite.png");
    public static final IGuiTexture HOST_RESOURCE_HOVER = sprite("textures/gui/storage/host/resource_hover.png");
    public static final IGuiTexture HOST_INFINITY_IDLE = sprite("textures/gui/storage/host/infinity_badge_idle.png");
    public static final IGuiTexture HOST_INFINITY_ACTIVE = sprite("textures/gui/storage/host/infinity_badge_active.png");
    public static final IGuiTexture HOST_INFINITE_ANIM_IDLE = sprite("textures/gui/storage/host/infinite_anim_idle.png");
    public static final IGuiTexture HOST_INFINITE_ANIM_ACTIVE = VanillaSpriteTexture.of(NeoECOAE.id("storage/infinity"));
    public static final IGuiTexture HOST_INFINITE_SLOT_OVERLAY = sprite("textures/gui/storage/host/infinite_slot_overlay.png");
    public static final IGuiTexture HOST_INFINITE_BAR_SYMBOL = sprite("textures/gui/storage/host/infinite_bar_symbol.png");
    public static final IGuiTexture HOST_INFINITE_BAR_FILL =
        SpriteTexture.of(NeoECOAE.id("textures/gui/storage/host/infinite_bar_fill.png"))
            .setSprite(0, 0, 8, 8)
            .setBorder(1, 0, 1, 0)
            .setWrapMode(SpriteTexture.WrapMode.REPEAT);
    public static final IGuiTexture HOST_DRIVE_BAY_WELL = IGuiTexture.group(
        new ColorRectTexture(0xFFCBCCD4),
        INVENTORY_BORDER
    );

    // Computation host sprites
    public static final IGuiTexture COMPUTATION_TIER_C = sprite("textures/gui/computation/host/tier_letter_c.png");
    public static final IGuiTexture COMPUTATION_CONDUITS = sprite("textures/gui/computation/host/computation_conduits.png");
    public static final IGuiTexture COMPUTATION_COLUMN_ABSENT = sprite("textures/gui/computation/host/column_absent.png");
    public static final IGuiTexture COMPUTATION_COLUMN_ACTIVE = sprite("textures/gui/computation/host/column_active.png");
    public static final IGuiTexture COMPUTATION_CONTROLS_BG = sprite("textures/gui/computation/host/controls_traces.png");
    public static final IGuiTexture COMPUTATION_HOST_MARKER_L4_TOP = sprite("textures/gui/computation/host/host_marker_l4_top.png");
    public static final IGuiTexture COMPUTATION_HOST_MARKER_L6_TOP = sprite("textures/gui/computation/host/host_marker_l6_top.png");
    public static final IGuiTexture COMPUTATION_HOST_MARKER_L9_TOP = sprite("textures/gui/computation/host/host_marker_l9_top.png");
    public static final IGuiTexture COMPUTATION_HOST_MARKER_L4_BOT = sprite("textures/gui/computation/host/host_marker_l4_bot.png");
    public static final IGuiTexture COMPUTATION_HOST_MARKER_L6_BOT = sprite("textures/gui/computation/host/host_marker_l6_bot.png");
    public static final IGuiTexture COMPUTATION_HOST_MARKER_L9_BOT = sprite("textures/gui/computation/host/host_marker_l9_bot.png");
    public static final IGuiTexture COMPUTATION_GLYPH_UPPER_L4 = sprite("textures/gui/computation/host/glyph_upper_l4.png");
    public static final IGuiTexture COMPUTATION_GLYPH_UPPER_L6 = sprite("textures/gui/computation/host/glyph_upper_l6.png");
    public static final IGuiTexture COMPUTATION_GLYPH_UPPER_L9 = sprite("textures/gui/computation/host/glyph_upper_l9.png");
    public static final IGuiTexture COMPUTATION_GLYPH_CORE_L4 = sprite("textures/gui/computation/host/glyph_core_l4.png");
    public static final IGuiTexture COMPUTATION_GLYPH_CORE_L6 = sprite("textures/gui/computation/host/glyph_core_l6.png");
    public static final IGuiTexture COMPUTATION_GLYPH_CORE_L9 = sprite("textures/gui/computation/host/glyph_core_l9.png");
    public static final IGuiTexture COMPUTATION_GLYPH_LOWER_L4 = sprite("textures/gui/computation/host/glyph_lower_l4.png");
    public static final IGuiTexture COMPUTATION_GLYPH_LOWER_L6 = sprite("textures/gui/computation/host/glyph_lower_l6.png");
    public static final IGuiTexture COMPUTATION_GLYPH_LOWER_L9 = sprite("textures/gui/computation/host/glyph_lower_l9.png");
    public static final IGuiTexture COMPUTATION_BAR_CHEVRON_PURPLE =
        tiledFill("textures/gui/computation/host/bar_chevron_purple_fill.png", 8, 7);
    public static final IGuiTexture COMPUTATION_SOCKET_CONN_IDLE = sprite("textures/gui/computation/host/status_socket_conn_idle.png");
    public static final IGuiTexture COMPUTATION_SOCKET_DEPTH_IDLE = sprite("textures/gui/computation/host/status_socket_depth_idle.png");
    public static final IGuiTexture COMPUTATION_SOCKET_CYCLE_IDLE = sprite("textures/gui/computation/host/status_socket_cycle_idle.png");
    public static final IGuiTexture COMPUTATION_SOCKET_FAST_IDLE = sprite("textures/gui/computation/host/status_socket_fast_idle.png");
    public static final IGuiTexture COMPUTATION_SOCKET_SWITCH_IDLE = sprite("textures/gui/computation/host/status_socket_switch_idle.png");
    public static final IGuiTexture COMPUTATION_STATUS_CONN_ON = sprite("textures/gui/computation/host/status_conn_on.png");
    public static final IGuiTexture COMPUTATION_STATUS_DEPTH_ON = sprite("textures/gui/computation/host/status_depth_on.png");
    public static final IGuiTexture COMPUTATION_STATUS_CYCLE_ON = sprite("textures/gui/computation/host/status_cycle_on.png");
    public static final IGuiTexture COMPUTATION_STATUS_FAST_ON = sprite("textures/gui/computation/host/status_fast_on.png");
    public static final IGuiTexture COMPUTATION_STATUS_SWITCH_NORMAL = sprite("textures/gui/computation/host/status_switch_normal.png");
    public static final IGuiTexture COMPUTATION_STATUS_SWITCH_HE = sprite("textures/gui/computation/host/status_switch_he.png");
    public static final IGuiTexture COMPUTATION_STATUS_CONN_ENDGAME = sprite("textures/gui/computation/host/status_conn_endgame.png");
    public static final IGuiTexture COMPUTATION_STATUS_DEPTH_ENDGAME = sprite("textures/gui/computation/host/status_depth_endgame.png");
    public static final IGuiTexture COMPUTATION_STATUS_CYCLE_ENDGAME = sprite("textures/gui/computation/host/status_cycle_endgame.png");
    public static final IGuiTexture COMPUTATION_STATUS_FAST_ENDGAME = sprite("textures/gui/computation/host/status_fast_endgame.png");
    public static final IGuiTexture COMPUTATION_STATUS_SWITCH_ENDGAME = sprite("textures/gui/computation/host/status_switch_endgame.png");
    public static final IGuiTexture CPU_SELECTOR_OPEN = sprite("textures/gui/widget/cpu_selector.png");
    public static final IGuiTexture CPU_SELECTOR_CLOSED = sprite("textures/gui/widget/cpu_selector_closed.png");
    public static final IGuiTexture AE2_CRAFT_HAMMER =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/icon/craft_hammer.png"));

    // Crafting host sprites
    public static final IGuiTexture CRAFTING_TIER_F = sprite("textures/gui/crafting/host/tier_letter_f.png");
    public static final IGuiTexture CRAFTING_CONDUITS = sprite("textures/gui/crafting/host/crafting_conduits.png");
    public static final IGuiTexture CRAFTING_CONTROLS_TRACES = sprite("textures/gui/crafting/host/controls_traces.png");
    public static final IGuiTexture CRAFTING_GAUGE_PIPES = sprite("textures/gui/crafting/host/gauge_pipes.png");
    public static final IGuiTexture CRAFTING_STAT_CARD = IGuiTexture.group(
        new ColorRectTexture(0xFFBFC2D0),
        GROUP_FRAME
    );
    public static final IGuiTexture CRAFTING_STATUS_SOCKET = IGuiTexture.group(
        new ColorRectTexture(0xFF7B8098),
        new ColorBorderTexture(-1, 0xFF5A5D76)
    );
    public static final IGuiTexture CRAFTING_CELL_BG = sprite("textures/gui/crafting/host/worker_cell_bg.png");
    public static final IGuiTexture CRAFTING_CELL_ABSENT = sprite("textures/gui/crafting/host/worker_cell_absent.png");
    public static final IGuiTexture CRAFTING_FT_L4_TOP = sprite("textures/gui/crafting/host/ft_plus_l4_top.png");
    public static final IGuiTexture CRAFTING_FT_L6_TOP = sprite("textures/gui/crafting/host/ft_plus_l6_top.png");
    public static final IGuiTexture CRAFTING_FT_L9_TOP = sprite("textures/gui/crafting/host/ft_plus_l9_top.png");
    public static final IGuiTexture CRAFTING_FT_L4_BOT = sprite("textures/gui/crafting/host/ft_plus_l4_bot.png");
    public static final IGuiTexture CRAFTING_FT_L6_BOT = sprite("textures/gui/crafting/host/ft_plus_l6_bot.png");
    public static final IGuiTexture CRAFTING_FT_L9_BOT = sprite("textures/gui/crafting/host/ft_plus_l9_bot.png");
    public static final IGuiTexture CRAFTING_STATUS_OC_IDLE = sprite("textures/gui/crafting/host/status_oc_idle.png");
    public static final IGuiTexture CRAFTING_STATUS_OC_ON = sprite("textures/gui/crafting/host/status_oc_on.png");
    public static final IGuiTexture CRAFTING_STATUS_OC_VIRTUAL = sprite("textures/gui/crafting/host/status_oc_virtual.png");
    public static final IGuiTexture CRAFTING_STATUS_COOL_IDLE = sprite("textures/gui/crafting/host/status_cool_idle.png");
    public static final IGuiTexture CRAFTING_STATUS_COOL_ON = sprite("textures/gui/crafting/host/status_cool_on.png");
    public static final IGuiTexture CRAFTING_STATUS_COOL_VIRTUAL = sprite("textures/gui/crafting/host/status_cool_virtual.png");
    public static final IGuiTexture CRAFTING_STATUS_SW_IDLE = sprite("textures/gui/crafting/host/status_switch_idle.png");
    public static final IGuiTexture CRAFTING_STATUS_SW_NORMAL = sprite("textures/gui/crafting/host/status_switch_normal.png");
    public static final IGuiTexture CRAFTING_STATUS_SW_HE = sprite("textures/gui/crafting/host/status_switch_he.png");
    public static final IGuiTexture CRAFTING_STATUS_SW_VIRTUAL = sprite("textures/gui/crafting/host/status_switch_virtual.png");
    public static final IGuiTexture CRAFTING_BAR_CHEVRON_TRACK =
        tiledFill("textures/gui/crafting/host/bar_chevron_track.png", 8, 7);
    public static final IGuiTexture CRAFTING_BAR_CHEVRON_BLUE =
        tiledFill("textures/gui/crafting/host/bar_chevron_blue_fill.png", 8, 7);
    public static final IGuiTexture CRAFTING_BAR_CHEVRON_PINK =
        tiledFill("textures/gui/crafting/host/bar_chevron_pink_fill.png", 8, 7);
    public static final IGuiTexture CRAFTING_ENERGY_TRACK =
        tiledFill("textures/gui/crafting/host/energy_bar_track.png", 8, 8);
    public static final IGuiTexture CRAFTING_ENERGY_FILL =
        tiledFill("textures/gui/crafting/host/energy_bar_fill.png", 8, 8);

    // Side bar chrome
    public static final IGuiTexture SIDE_BAR_TOP = sprite("textures/gui/common/side_bar/button_slot_up.png");
    public static final IGuiTexture SIDE_BAR_MID = sprite("textures/gui/common/side_bar/button_slot_middle.png");
    public static final IGuiTexture SIDE_BAR_BOT = sprite("textures/gui/common/side_bar/button_slot_down.png");
    public static final IGuiTexture SIDE_BAR_LEFT_DRAWER =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/side_bar/button_slot_up.png"))
            .setSprite(0, 0, 23, 30)
            .setBorder(3, 5, 2, 7);
    public static final IGuiTexture SIDE_BAR_RIGHT_SLOTS =
        SpriteTexture.of(NeoECOAE.id("textures/gui/common/side_bar/mirrored_button_slot_up.png"))
            .setSprite(0, 0, 23, 30)
            .setBorder(2, 5, 3, 7);

    public static final IGuiTexture AE2_ICON_STORAGE =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/icon/s_storage.png"));
    public static final IGuiTexture AE2_ICON_PROCESSOR =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/icon/s_processor.png"));
    public static final IGuiTexture AE2_ICON_SUSPENDED =
        SpriteTexture.of(Identifier.fromNamespaceAndPath("ae2", "textures/gui/sprites/icon/s_suspended.png"));
    public static final IGuiTexture CPU_OVERLAY_L4 = sprite("textures/gui/computation/cpu_overlay/l4.png");
    public static final IGuiTexture CPU_OVERLAY_L6 = sprite("textures/gui/computation/cpu_overlay/l6.png");
    public static final IGuiTexture CPU_OVERLAY_L9 = sprite("textures/gui/computation/cpu_overlay/l9.png");
    public static final IGuiTexture SIDE_BAR_SLOT_FRAME = new ColorBorderTexture(-1, 0xFFF2F2F2);

    public static final IGuiTexture AE2_SLOT_HIGHLIGHT = IGuiTexture.group(
        new ColorRectTexture(0x669CD3FF),
        new ColorBorderTexture(1, 0xFFDAFFFF)
    );

    private EcoTextures() {
    }

    /**
     * Returns the 3-layer storage bar swatch tinted by a channel's ARGB accent color:
     * <ol>
     *   <li>Body multiplied by {@code C}</li>
     *   <li>Top shadow bar multiplied by {@code C * C} (per-channel squared for saturated dark shading)</li>
     *   <li>Untinted semi-transparent white highlight stripes</li>
     * </ol>
     */
    public static IGuiTexture barSwatch(int argbColor) {
        int baseColor = (argbColor >>> 24) == 0 ? (0xFF000000 | argbColor) : argbColor;
        int a = (baseColor >>> 24) & 0xFF;
        int r = (baseColor >>> 16) & 0xFF;
        int g = (baseColor >>> 8) & 0xFF;
        int b = baseColor & 0xFF;
        int topColor = (a << 24)
            | ((r * r / 255) << 16)
            | ((g * g / 255) << 8)
            | (b * b / 255);
        return IGuiTexture.group(
            HOST_BAR_SWATCH_BODY.copy().setColor(baseColor),
            HOST_BAR_SWATCH_TOP.copy().setColor(topColor),
            HOST_BAR_SWATCH_HIGHLIGHT
        );
    }

    private static SpriteTexture sprite(String path) {
        return SpriteTexture.of(NeoECOAE.id(path));
    }

    private static SpriteTexture tiledTrack(String path, int width, int height) {
        return SpriteTexture.of(NeoECOAE.id(path))
            .setSpriteSize(Size.of(width, height))
            .setBorder(1)
            .setWrapMode(SpriteTexture.WrapMode.REPEAT);
    }

    private static SpriteTexture tiledFill(String path, int width, int height) {
        return SpriteTexture.of(NeoECOAE.id(path))
            .setSpriteSize(Size.of(width, height))
            .setWrapMode(SpriteTexture.WrapMode.REPEAT);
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
        provider.addResource("CARD_BACKGROUND", CARD_BACKGROUND);
        provider.addResource("BUTTON", BUTTON);
        provider.addResource("BUTTON_HOVER", BUTTON_HOVER);
        provider.addResource("BUTTON_HIGHLIGHTED_IDLE", BUTTON_HIGHLIGHTED_IDLE);
        provider.addResource("BUTTON_HIGHLIGHTED", BUTTON_HIGHLIGHTED);
        provider.addResource("ITEM_SLOT", ITEM_SLOT);
        provider.addResource("ITEM_SLOT_DISABLED", ITEM_SLOT_DISABLED);
        provider.addResource("AE2_SLOT_HIGHLIGHT", AE2_SLOT_HIGHLIGHT);
        provider.addResource("CRAFT_ARROW", CRAFT_ARROW);
        provider.addResource("COOLING_PROGRESS_EMPTY", COOLING_PROGRESS_EMPTY);
        provider.addResource("COOLING_PROGRESS", COOLING_PROGRESS);
        provider.addResource("PROGRESS_TRACK", PROGRESS_TRACK);
        provider.addResource("PROGRESS_FILL", PROGRESS_FILL);
        provider.addResource("GROUP_FRAME", GROUP_FRAME);
        provider.addResource("MINI_BTN", MINI_BTN);
        provider.addResource("MINI_BTN_HOVER", MINI_BTN_HOVER);
        provider.addResource("MINI_BTN_ACTIVE", MINI_BTN_ACTIVE);
        provider.addResource("INFO_BOX_BG", INFO_BOX_BG);
        provider.addResource("PREVIEW_VIEWPORT_BG", PREVIEW_VIEWPORT_BG);
        provider.addResource("BUILDER_CARD_BG", BUILDER_CARD_BG);
        provider.addResource("AE2_SWITCH_ON", AE2_SWITCH_ON);
        provider.addResource("AE2_SWITCH_ON_HOVER", AE2_SWITCH_ON_HOVER);
        provider.addResource("AE2_SWITCH_OFF", AE2_SWITCH_OFF);
        provider.addResource("AE2_SWITCH_OFF_HOVER", AE2_SWITCH_OFF_HOVER);
        provider.addResource("STATUS_PANEL_BG", STATUS_PANEL_BG);
        provider.addResource("STATUS_DIVIDER", STATUS_DIVIDER);
        provider.addResource("TEXT_FIELD_BG", TEXT_FIELD_BG);
        provider.addResource("TASK_VIEWPORT_BG", TASK_VIEWPORT_BG);
        provider.addResource("TASK_ROW_DIVIDER", TASK_ROW_DIVIDER);
        provider.addResource("GAUGE_TEMP_FILL", GAUGE_TEMP_FILL);
        provider.addResource("GAUGE_OVERHEAT_FILL", GAUGE_OVERHEAT_FILL);
        provider.addResource("GAUGE_ENERGY_FILL", GAUGE_ENERGY_FILL);
        provider.addResource("OUTPUT_SLOT_BG", OUTPUT_SLOT_BG);

        provider.addResource("SIDE_BAR_TOP", SIDE_BAR_TOP);
        provider.addResource("SIDE_BAR_MID", SIDE_BAR_MID);
        provider.addResource("SIDE_BAR_BOT", SIDE_BAR_BOT);
        provider.addResource("SIDE_BAR_LEFT_DRAWER", SIDE_BAR_LEFT_DRAWER);
        provider.addResource("SIDE_BAR_RIGHT_SLOTS", SIDE_BAR_RIGHT_SLOTS);
        provider.addResource("AE2_ICON_STORAGE", AE2_ICON_STORAGE);
        provider.addResource("AE2_ICON_PROCESSOR", AE2_ICON_PROCESSOR);
        provider.addResource("AE2_ICON_SUSPENDED", AE2_ICON_SUSPENDED);
        provider.addResource("CPU_OVERLAY_L4", CPU_OVERLAY_L4);
        provider.addResource("CPU_OVERLAY_L6", CPU_OVERLAY_L6);
        provider.addResource("CPU_OVERLAY_L9", CPU_OVERLAY_L9);
        provider.addResource("SIDE_BAR_SLOT_FRAME", SIDE_BAR_SLOT_FRAME);

        provider.addResource("TOOLBAR_BUTTON", EcoIcons.TOOLBAR_BUTTON_BACKGROUND.texture());
        provider.addResource("TOOLBAR_BUTTON_HOVER", EcoIcons.TOOLBAR_BUTTON_BACKGROUND_HOVER.texture());
        provider.addResource("SLOT_BACKGROUND", EcoIcons.SLOT_BACKGROUND.texture());
        provider.addResource("UPGRADE_OVERLAY", EcoIcons.BACKGROUND_UPGRADE.texture());
        provider.addResource("BLANK_PATTERN_OVERLAY", EcoIcons.BACKGROUND_BLANK_PATTERN.texture());
        provider.addResource("ENCODED_PATTERN_OVERLAY", EcoIcons.BACKGROUND_ENCODED_PATTERN.texture());
        provider.addResource("BLOCKING_MODE_YES_ICON", EcoIcons.BLOCKING_MODE_YES.texture());
        provider.addResource("BLOCKING_MODE_NO_ICON", EcoIcons.BLOCKING_MODE_NO.texture());
        provider.addResource("UNLOCKED_ICON", EcoIcons.UNLOCKED.texture());
        provider.addResource("REDSTONE_ON_ICON", EcoIcons.REDSTONE_ON.texture());
        provider.addResource("REDSTONE_OFF_ICON", EcoIcons.REDSTONE_OFF.texture());
        provider.addResource("REDSTONE_PULSE_ICON", EcoIcons.REDSTONE_PULSE.texture());
        provider.addResource("ENTER_ICON", EcoIcons.ENTER.texture());
        provider.addResource("PATTERN_ACCESS_SHOW_ICON", EcoIcons.PATTERN_ACCESS_SHOW.texture());
        provider.addResource("PATTERN_ACCESS_HIDE_ICON", EcoIcons.PATTERN_ACCESS_HIDE.texture());
        provider.addResource("LOCKED_OVERLAY", EcoIcons.LOCKED.texture());
        provider.addResource("AUTO_EXPORT_OFF", EcoIcons.AUTO_EXPORT_OFF.texture());
        provider.addResource("AUTO_EXPORT_ON", EcoIcons.AUTO_EXPORT_ON.texture());
        provider.addResource("CLEAR_ICON", EcoIcons.CLEAR.texture());
        provider.addResource("BACK_ICON", EcoIcons.BACK.texture());
        provider.addResource("HELP_ICON", EcoIcons.HELP.texture());
        provider.addResource("COG_ICON", EcoIcons.COG.texture());
        provider.addResource("COG_DISABLED_ICON", EcoIcons.COG_DISABLED.texture());
        provider.addResource("CRAFT_HAMMER_ICON", EcoIcons.CRAFT_HAMMER.texture());
        provider.addResource("LEVEL_ENERGY_ICON", EcoIcons.LEVEL_ENERGY.texture());
        provider.addResource("FLUID_FILTER_ICON", EcoIcons.TYPE_FILTER_FLUIDS.texture());
        provider.addResource("POWER_AE_ICON", EcoIcons.POWER_UNIT_AE.texture());
        provider.addResource("POWER_FE_ICON", EcoIcons.POWER_UNIT_FE.texture());
        provider.addResource("PRIORITY_ICON", EcoIcons.PRIORITY.texture());
        provider.addResource("VALID_ICON", EcoIcons.VALID.texture());
        provider.addResource("INVALID_ICON", EcoIcons.INVALID.texture());
        provider.addResource("OUTPUTS_ICON", OUTPUTS_ICON);
        provider.addResource("STATUS_CELL_ACTIVE", STATUS_CELL_ACTIVE);
        provider.addResource("STATUS_CELL_PENDING", STATUS_CELL_PENDING);
        provider.addResource("STATUS_CELL_SELECTED", STATUS_CELL_SELECTED);
        provider.addResource("STATUS_MINI_PROG_FILL", STATUS_MINI_PROG_FILL);
        provider.addResource("STATUS_DISPATCH_TRACK", STATUS_DISPATCH_TRACK);
        provider.addResource("STATUS_DISPATCH_COMPLETED", STATUS_DISPATCH_COMPLETED);
        provider.addResource("STATUS_DISPATCH_RUNNING", STATUS_DISPATCH_RUNNING);
        provider.addResource("STATUS_DISPATCH_QUEUED", STATUS_DISPATCH_QUEUED);
        provider.addResource("STATUS_DISPATCH_WAITING", STATUS_DISPATCH_WAITING);
        provider.addResource("STATUS_DISPATCH_STALLED", STATUS_DISPATCH_STALLED);
        provider.addResource("STATUS_DISPATCH_UNKNOWN", STATUS_DISPATCH_UNKNOWN);
        provider.addResource("STATUS_DISPATCH_PENDING", STATUS_DISPATCH_PENDING);
        provider.addResource("INFORMATION_ICON", INFORMATION_ICON);
        provider.addResource("INFORMATION_HIGHLIGHT", INFORMATION_HIGHLIGHT);
        provider.addResource("MULTIBLOCK_ICON", MULTIBLOCK_ICON);
        provider.addResource("TEMP_UNIT_K_ICON", TEMP_UNIT_K_ICON);
        provider.addResource("TEMP_UNIT_C_ICON", TEMP_UNIT_C_ICON);
        provider.addResource("TEMP_UNIT_F_ICON", TEMP_UNIT_F_ICON);
        provider.addResource("TEMP_UNIT_PCT_ICON", TEMP_UNIT_PCT_ICON);

        provider.addResource("HEADER_DIVIDER", HEADER_DIVIDER);
        provider.addResource("PARALLEL_TRACK", PARALLEL_TRACK);
        provider.addResource("PARALLEL_FILL", PARALLEL_FILL);
        provider.addResource("MODULE_CARD_BG", MODULE_CARD_BG);
        provider.addResource("THERMOMETER_TRACK", THERMOMETER_TRACK);
        provider.addResource("THERMOMETER_FILL", THERMOMETER_FILL);
        provider.addResource("ENERGY_TRACK", ENERGY_TRACK);
        provider.addResource("ENERGY_FILL", ENERGY_FILL);
        provider.addResource("GAUGE_CONDUITS", GAUGE_CONDUITS);
        provider.addResource("STATUS_ICON_TEMP_IDLE", STATUS_ICON_TEMP_IDLE);
        provider.addResource("STATUS_ICON_COOLANT_IDLE", STATUS_ICON_COOLANT_IDLE);
        provider.addResource("STATUS_ICON_OVERCLOCK_IDLE", STATUS_ICON_OVERCLOCK_IDLE);
        provider.addResource("SLIDER_TRACK", SLIDER_TRACK);
        provider.addResource("SLIDER_HANDLE_NORMAL", SLIDER_HANDLE_NORMAL);
        provider.addResource("SLIDER_HANDLE_HOVER", SLIDER_HANDLE_HOVER);
        provider.addResource("SLIDER_HANDLE_DRAG", SLIDER_HANDLE_DRAG);
        provider.addResource("COOLANT_FILTER_ARROW", COOLANT_FILTER_ARROW);

        provider.addResource("WORKSTATION_CLEAR", WORKSTATION_CLEAR);
        provider.addResource("WORKSTATION_CLEAR_HOVER", WORKSTATION_CLEAR_HOVER);
        provider.addResource("WORKSTATION_CLEAR_PRESSED", WORKSTATION_CLEAR_PRESSED);
        provider.addResource("TASK_CARD_BG", TASK_CARD_BG);
        provider.addResource("TASK_ICON_SLOT", TASK_ICON_SLOT);
        provider.addResource("SCROLL_THUMB_ACTIVE", SCROLL_THUMB_ACTIVE);
        provider.addResource("SCROLL_THUMB_IDLE", SCROLL_THUMB_IDLE);
        provider.addResource("TOGGLE_ON", TOGGLE_ON);
        provider.addResource("TOGGLE_ON_HOVER", TOGGLE_ON_HOVER);
        provider.addResource("TOGGLE_OFF", TOGGLE_OFF);
        provider.addResource("TOGGLE_OFF_HOVER", TOGGLE_OFF_HOVER);

        provider.addResource("TEMP_ICON_BASE", TEMP_ICON_BASE);
        provider.addResource("TEMP_ICON_4", TEMP_ICON_4);
        provider.addResource("TEMP_ICON_6", TEMP_ICON_6);
        provider.addResource("TEMP_ICON_9", TEMP_ICON_9);
        provider.addResource("COOL_ICON_2", COOL_ICON_2);
        provider.addResource("COOL_ICON_6", COOL_ICON_6);
        provider.addResource("COOL_ICON_9", COOL_ICON_9);
        provider.addResource("OVERCLOCK_ICON_ACTIVE", OVERCLOCK_ICON_ACTIVE);

        provider.addResource("EMPTY_FILTER", EMPTY_FILTER);
        provider.addResource("IGNORE_CREATIVE_ON", IGNORE_CREATIVE_ON);
        provider.addResource("IGNORE_CREATIVE_OFF", IGNORE_CREATIVE_OFF);
        provider.addResource("EXCLUDE_STORAGE_BUS_ON", EXCLUDE_STORAGE_BUS_ON);
        provider.addResource("EXCLUDE_STORAGE_BUS_OFF", EXCLUDE_STORAGE_BUS_OFF);
        provider.addResource("MODE_STORAGE_IDLE", MODE_STORAGE_IDLE);
        provider.addResource("MODE_STORAGE_HOVER", MODE_STORAGE_HOVER);
        provider.addResource("MODE_STORAGE_SELECTED", MODE_STORAGE_SELECTED);
        provider.addResource("MODE_STORAGE_SELECTED_HOVER", MODE_STORAGE_SELECTED_HOVER);
        provider.addResource("MODE_INPUT_IDLE", MODE_INPUT_IDLE);
        provider.addResource("MODE_INPUT_HOVER", MODE_INPUT_HOVER);
        provider.addResource("MODE_INPUT_SELECTED", MODE_INPUT_SELECTED);
        provider.addResource("MODE_INPUT_SELECTED_HOVER", MODE_INPUT_SELECTED_HOVER);
        provider.addResource("MODE_OUTPUT_IDLE", MODE_OUTPUT_IDLE);
        provider.addResource("MODE_OUTPUT_HOVER", MODE_OUTPUT_HOVER);
        provider.addResource("MODE_OUTPUT_SELECTED", MODE_OUTPUT_SELECTED);
        provider.addResource("MODE_OUTPUT_SELECTED_HOVER", MODE_OUTPUT_SELECTED_HOVER);

        provider.addResource("HOST_TIER_L", HOST_TIER_L);
        provider.addResource("HOST_TIER_4", HOST_TIER_4);
        provider.addResource("HOST_TIER_6", HOST_TIER_6);
        provider.addResource("HOST_TIER_9", HOST_TIER_9);
        provider.addResource("HOST_ICON_BG", HOST_ICON_BG);
        provider.addResource("HOST_MARKER_L4_TOP", HOST_MARKER_L4_TOP);
        provider.addResource("HOST_MARKER_L4_BOT", HOST_MARKER_L4_BOT);
        provider.addResource("HOST_MARKER_L6_TOP", HOST_MARKER_L6_TOP);
        provider.addResource("HOST_MARKER_L6_BOT", HOST_MARKER_L6_BOT);
        provider.addResource("HOST_MARKER_L9_TOP", HOST_MARKER_L9_TOP);
        provider.addResource("HOST_MARKER_L9_BOT", HOST_MARKER_L9_BOT);
        provider.addResource("HOST_DRIVE_SLOT_BG", HOST_DRIVE_SLOT_BG);
        provider.addResource("HOST_DRIVE_SLOT_ABSENT", HOST_DRIVE_SLOT_ABSENT);
        provider.addResource("HOST_HEADER_DIVIDER", HOST_HEADER_DIVIDER);
        provider.addResource("HOST_CONDUITS", HOST_CONDUITS);
        provider.addResource("HOST_TYPE_CARD", HOST_TYPE_CARD);
        provider.addResource("HOST_TYPE_CARD_HEADER", HOST_TYPE_CARD_HEADER);
        provider.addResource("HOST_TYPE_WELL_BG", HOST_TYPE_WELL_BG);
        provider.addResource("HOST_TYPE_SCROLLBAR_BG", HOST_TYPE_SCROLLBAR_BG);
        provider.addResource("HOST_TYPE_BAR_TRACK", HOST_TYPE_BAR_TRACK);
        provider.addResource("HOST_TYPE_BAR_BLUE", HOST_TYPE_BAR_BLUE);
        provider.addResource("HOST_TYPE_BAR_PINK", HOST_TYPE_BAR_PINK);
        provider.addResource("HOST_ENERGY_SCALE_TILE", HOST_ENERGY_SCALE_TILE);
        provider.addResource("HOST_ENERGY_TRACK", HOST_ENERGY_TRACK);
        provider.addResource("HOST_BAR_TRACK", HOST_BAR_TRACK);
        provider.addResource("HOST_INFINITE_CONDUITS", HOST_INFINITE_CONDUITS);
        provider.addResource("HOST_INFINITE_WELL_BG", HOST_INFINITE_WELL_BG);
        provider.addResource("HOST_INFINITE_SLOT_FRAME", HOST_INFINITE_SLOT_FRAME);
        provider.addResource("HOST_BAR_SWATCH_BODY", HOST_BAR_SWATCH_BODY);
        provider.addResource("HOST_BAR_SWATCH_TOP", HOST_BAR_SWATCH_TOP);
        provider.addResource("HOST_BAR_SWATCH_HIGHLIGHT", HOST_BAR_SWATCH_HIGHLIGHT);
        provider.addResource("HOST_ICON_ITEM", HOST_ICON_ITEM);
        provider.addResource("HOST_ICON_FLUID", HOST_ICON_FLUID);
        provider.addResource("HOST_ICON_CHEMICAL", HOST_ICON_CHEMICAL);
        provider.addResource("HOST_ICON_INFINITE", HOST_ICON_INFINITE);
        provider.addResource("HOST_RESOURCE_HOVER", HOST_RESOURCE_HOVER);
        provider.addResource("HOST_INFINITY_IDLE", HOST_INFINITY_IDLE);
        provider.addResource("HOST_INFINITY_ACTIVE", HOST_INFINITY_ACTIVE);
        provider.addResource("HOST_INFINITE_ANIM_IDLE", HOST_INFINITE_ANIM_IDLE);
        provider.addResource("HOST_INFINITE_ANIM_ACTIVE", HOST_INFINITE_ANIM_ACTIVE);
        provider.addResource("HOST_INFINITE_SLOT_OVERLAY", HOST_INFINITE_SLOT_OVERLAY);
        provider.addResource("HOST_INFINITE_BAR_SYMBOL", HOST_INFINITE_BAR_SYMBOL);
        provider.addResource("HOST_INFINITE_BAR_FILL", HOST_INFINITE_BAR_FILL);
        provider.addResource("HOST_DRIVE_BAY_WELL", HOST_DRIVE_BAY_WELL);

        provider.addResource("COMPUTATION_TIER_C", COMPUTATION_TIER_C);
        provider.addResource("COMPUTATION_CONDUITS", COMPUTATION_CONDUITS);
        provider.addResource("COMPUTATION_COLUMN_ABSENT", COMPUTATION_COLUMN_ABSENT);
        provider.addResource("COMPUTATION_COLUMN_ACTIVE", COMPUTATION_COLUMN_ACTIVE);
        provider.addResource("COMPUTATION_CONTROLS_BG", COMPUTATION_CONTROLS_BG);
        provider.addResource("COMPUTATION_HOST_MARKER_L4_TOP", COMPUTATION_HOST_MARKER_L4_TOP);
        provider.addResource("COMPUTATION_HOST_MARKER_L6_TOP", COMPUTATION_HOST_MARKER_L6_TOP);
        provider.addResource("COMPUTATION_HOST_MARKER_L9_TOP", COMPUTATION_HOST_MARKER_L9_TOP);
        provider.addResource("COMPUTATION_HOST_MARKER_L4_BOT", COMPUTATION_HOST_MARKER_L4_BOT);
        provider.addResource("COMPUTATION_HOST_MARKER_L6_BOT", COMPUTATION_HOST_MARKER_L6_BOT);
        provider.addResource("COMPUTATION_HOST_MARKER_L9_BOT", COMPUTATION_HOST_MARKER_L9_BOT);
        provider.addResource("COMPUTATION_GLYPH_UPPER_L4", COMPUTATION_GLYPH_UPPER_L4);
        provider.addResource("COMPUTATION_GLYPH_UPPER_L6", COMPUTATION_GLYPH_UPPER_L6);
        provider.addResource("COMPUTATION_GLYPH_UPPER_L9", COMPUTATION_GLYPH_UPPER_L9);
        provider.addResource("COMPUTATION_GLYPH_CORE_L4", COMPUTATION_GLYPH_CORE_L4);
        provider.addResource("COMPUTATION_GLYPH_CORE_L6", COMPUTATION_GLYPH_CORE_L6);
        provider.addResource("COMPUTATION_GLYPH_CORE_L9", COMPUTATION_GLYPH_CORE_L9);
        provider.addResource("COMPUTATION_GLYPH_LOWER_L4", COMPUTATION_GLYPH_LOWER_L4);
        provider.addResource("COMPUTATION_GLYPH_LOWER_L6", COMPUTATION_GLYPH_LOWER_L6);
        provider.addResource("COMPUTATION_GLYPH_LOWER_L9", COMPUTATION_GLYPH_LOWER_L9);
        provider.addResource("COMPUTATION_BAR_CHEVRON_PURPLE", COMPUTATION_BAR_CHEVRON_PURPLE);
        provider.addResource("COMPUTATION_SOCKET_CONN_IDLE", COMPUTATION_SOCKET_CONN_IDLE);
        provider.addResource("COMPUTATION_SOCKET_DEPTH_IDLE", COMPUTATION_SOCKET_DEPTH_IDLE);
        provider.addResource("COMPUTATION_SOCKET_CYCLE_IDLE", COMPUTATION_SOCKET_CYCLE_IDLE);
        provider.addResource("COMPUTATION_SOCKET_FAST_IDLE", COMPUTATION_SOCKET_FAST_IDLE);
        provider.addResource("COMPUTATION_SOCKET_SWITCH_IDLE", COMPUTATION_SOCKET_SWITCH_IDLE);
        provider.addResource("COMPUTATION_STATUS_CONN_ON", COMPUTATION_STATUS_CONN_ON);
        provider.addResource("COMPUTATION_STATUS_DEPTH_ON", COMPUTATION_STATUS_DEPTH_ON);
        provider.addResource("COMPUTATION_STATUS_CYCLE_ON", COMPUTATION_STATUS_CYCLE_ON);
        provider.addResource("COMPUTATION_STATUS_FAST_ON", COMPUTATION_STATUS_FAST_ON);
        provider.addResource("COMPUTATION_STATUS_SWITCH_NORMAL", COMPUTATION_STATUS_SWITCH_NORMAL);
        provider.addResource("COMPUTATION_STATUS_SWITCH_HE", COMPUTATION_STATUS_SWITCH_HE);
        provider.addResource("COMPUTATION_STATUS_CONN_ENDGAME", COMPUTATION_STATUS_CONN_ENDGAME);
        provider.addResource("COMPUTATION_STATUS_DEPTH_ENDGAME", COMPUTATION_STATUS_DEPTH_ENDGAME);
        provider.addResource("COMPUTATION_STATUS_CYCLE_ENDGAME", COMPUTATION_STATUS_CYCLE_ENDGAME);
        provider.addResource("COMPUTATION_STATUS_FAST_ENDGAME", COMPUTATION_STATUS_FAST_ENDGAME);
        provider.addResource("COMPUTATION_STATUS_SWITCH_ENDGAME", COMPUTATION_STATUS_SWITCH_ENDGAME);
        provider.addResource("CPU_SELECTOR_OPEN", CPU_SELECTOR_OPEN);
        provider.addResource("CPU_SELECTOR_CLOSED", CPU_SELECTOR_CLOSED);
        provider.addResource("AE2_CRAFT_HAMMER", AE2_CRAFT_HAMMER);
        provider.addResource("CARD_GRID_FRAME", CARD_GRID_FRAME);
        provider.addResource("PLAN_CELL_NORMAL", PLAN_CELL_NORMAL);
        provider.addResource("PLAN_CELL_MISSING", PLAN_CELL_MISSING);
        provider.addResource("PLAN_CELL_CYCLE", PLAN_CELL_CYCLE);
        provider.addResource("PLAN_CELL_BORROWED", PLAN_CELL_BORROWED);
        provider.addResource("CPU_DRAWER_CARD_ACTIVE", CPU_DRAWER_CARD_ACTIVE);
        provider.addResource("AE2_SCROLLBAR_TRACK", AE2_SCROLLBAR_TRACK);
        provider.addResource("AE2_BIG_SCROLLER", AE2_BIG_SCROLLER);
        provider.addResource("AE2_BIG_SCROLLER_DISABLED", AE2_BIG_SCROLLER_DISABLED);

        provider.addResource("CRAFTING_TIER_F", CRAFTING_TIER_F);
        provider.addResource("CRAFTING_CONDUITS", CRAFTING_CONDUITS);
        provider.addResource("CRAFTING_CONTROLS_TRACES", CRAFTING_CONTROLS_TRACES);
        provider.addResource("CRAFTING_GAUGE_PIPES", CRAFTING_GAUGE_PIPES);
        provider.addResource("CRAFTING_STAT_CARD", CRAFTING_STAT_CARD);
        provider.addResource("CRAFTING_STATUS_SOCKET", CRAFTING_STATUS_SOCKET);
        provider.addResource("CRAFTING_CELL_BG", CRAFTING_CELL_BG);
        provider.addResource("CRAFTING_CELL_ABSENT", CRAFTING_CELL_ABSENT);
        provider.addResource("CRAFTING_FT_L4_TOP", CRAFTING_FT_L4_TOP);
        provider.addResource("CRAFTING_FT_L6_TOP", CRAFTING_FT_L6_TOP);
        provider.addResource("CRAFTING_FT_L9_TOP", CRAFTING_FT_L9_TOP);
        provider.addResource("CRAFTING_FT_L4_BOT", CRAFTING_FT_L4_BOT);
        provider.addResource("CRAFTING_FT_L6_BOT", CRAFTING_FT_L6_BOT);
        provider.addResource("CRAFTING_FT_L9_BOT", CRAFTING_FT_L9_BOT);
        provider.addResource("CRAFTING_STATUS_OC_IDLE", CRAFTING_STATUS_OC_IDLE);
        provider.addResource("CRAFTING_STATUS_OC_ON", CRAFTING_STATUS_OC_ON);
        provider.addResource("CRAFTING_STATUS_OC_VIRTUAL", CRAFTING_STATUS_OC_VIRTUAL);
        provider.addResource("CRAFTING_STATUS_COOL_IDLE", CRAFTING_STATUS_COOL_IDLE);
        provider.addResource("CRAFTING_STATUS_COOL_ON", CRAFTING_STATUS_COOL_ON);
        provider.addResource("CRAFTING_STATUS_COOL_VIRTUAL", CRAFTING_STATUS_COOL_VIRTUAL);
        provider.addResource("CRAFTING_STATUS_SW_IDLE", CRAFTING_STATUS_SW_IDLE);
        provider.addResource("CRAFTING_STATUS_SW_NORMAL", CRAFTING_STATUS_SW_NORMAL);
        provider.addResource("CRAFTING_STATUS_SW_HE", CRAFTING_STATUS_SW_HE);
        provider.addResource("CRAFTING_STATUS_SW_VIRTUAL", CRAFTING_STATUS_SW_VIRTUAL);
        provider.addResource("CRAFTING_BAR_CHEVRON_TRACK", CRAFTING_BAR_CHEVRON_TRACK);
        provider.addResource("CRAFTING_BAR_CHEVRON_BLUE", CRAFTING_BAR_CHEVRON_BLUE);
        provider.addResource("CRAFTING_BAR_CHEVRON_PINK", CRAFTING_BAR_CHEVRON_PINK);
        provider.addResource("CRAFTING_ENERGY_TRACK", CRAFTING_ENERGY_TRACK);
        provider.addResource("CRAFTING_ENERGY_FILL", CRAFTING_ENERGY_FILL);

        provider.addResource("MODULE_BADGE_0", sprite("textures/gui/workstation/modules/regular_badge.png"));
        provider.addResource("MODULE_CIRCUIT_0", sprite("textures/gui/workstation/modules/regular_circuit.png"));
        for (int i = 1; i < 8; i++) {
            provider.addResource(
                "MODULE_BADGE_" + i,
                sprite("textures/gui/workstation/modules/reserved/variant_" + i + "_badge.png")
            );
            provider.addResource(
                "MODULE_CIRCUIT_" + i,
                sprite("textures/gui/workstation/modules/reserved/variant_" + i + "_circuit.png")
            );
        }

        instance.addBuiltinProvider(provider);
    }
}
