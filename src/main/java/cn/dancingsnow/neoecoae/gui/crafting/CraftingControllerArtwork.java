package cn.dancingsnow.neoecoae.gui.crafting;

import cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers;
import static cn.dancingsnow.neoecoae.gui.crafting.CraftingHostPanelUI.UI_HEIGHT;
import static cn.dancingsnow.neoecoae.gui.crafting.CraftingHostPanelUI.UI_WIDTH;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.gui.common.HostPanelTier;
import cn.dancingsnow.neoecoae.gui.common.HostPanelTextureState;
import cn.dancingsnow.neoecoae.gui.common.HostPanelElements;
import cn.dancingsnow.neoecoae.gui.common.HostProgressAnimation;
import cn.dancingsnow.neoecoae.gui.common.HostText;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingHostPanelUI.Config;
import cn.dancingsnow.neoecoae.gui.theme.NETextures;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelperClient;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import cn.dancingsnow.neoecoae.gui.common.GuiDraw;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

final class CraftingControllerArtwork extends UIElement {
    private static final int[] PLUS_X = {1, 13, 25};
    private static final int[] STATUS_CORNER_X = {19, 35, 51};
    private static final int INK = 0xFF19182D;
    private static final int PRIMARY = 0xFFF4F4FC;
    private static final int SECONDARY = 0xFFD7DAED;
    private static final int QUEUE_VALUE_COLOR = 0x07365E;
    private static final int NORMAL_SWITCH_COLOR = 0xFFB4E2FF;
    private static final int HIGH_ENERGY_SWITCH_COLOR = 0xFFFFC1B9;
    private static final int PARALLEL_VALUE_COLOR = 0x570C48;
    private static final int OVERFLOW_VALUE_COLOR = 0x542700;
    private static final int GAUGE_INTERIOR_HEIGHT = 46;
    private static final int STAT_TEXT_Y = 81;
    private static final int STAT_LINE_SPACING = 8;
    private static final int QUEUE_COLUMN_X = 65;
    private static final int PARALLEL_COLUMN_X = 118;
    private static final int STAT_COLUMN_WIDTH = 49;
    private static final int PROGRESS_BAR_WIDTH = 44;
    private static final int PROGRESS_BAR_HEIGHT = 7;
    private final Config config;
    private final Supplier<IECOTier> panelTier;
    private final Supplier<HostPanelTextureState> textures;
    private final ItemStack hostItem;
    private final CraftingOutputSlot[] workerSlots = new CraftingOutputSlot[CraftingControllerPanelState.SLOT_COUNT];
    private final CraftingControllerViewState view = new CraftingControllerViewState();
    private final CraftingControllerTooltips tooltips = new CraftingControllerTooltips(view);
    private final HostProgressAnimation opening = new HostProgressAnimation();

    CraftingControllerArtwork(Config config, Supplier<IECOTier> panelTier) {
        this(config, panelTier, () -> HostPanelTextureState.EMPTY);
    }

    CraftingControllerArtwork(Config config, Supplier<IECOTier> panelTier, Supplier<HostPanelTextureState> textures) {
        this.config = config;
        this.textures = textures;
        this.panelTier = panelTier;
        hostItem = config.hostItem().get().copyWithCount(1);
        for (int cell = 0; cell < workerSlots.length; cell++) {
            workerSlots[cell] = new CraftingOutputSlot();
            int x = 49 + cell * 18;
            workerSlots[cell].layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE)
                .left(x).top(38).width(16).height(16).paddingAll(0));
        }
        CraftingControllerSync.attach(this, config, view, this::updateWorkerSlots);
        layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(UI_WIDTH).height(UI_HEIGHT));

        addChild(tooltipRegion(9, 29, 16, 34,
            () -> hostItem.isEmpty() ? List.of() : DrawerHelperClient.getItemToolTip(hostItem)));
        addChild(tooltipRegion(64, 79, 51, 45, tooltips::queueTooltip));
        addChild(tooltipRegion(117, 79, 51, 45, tooltips::parallelTooltip));
        addChild(tooltipRegion(176, 78, 8, 46, tooltips::energyTooltip));
        addChild(tooltipRegion(195, 78, 20, 46, tooltips::coolantTooltip));
        addChild(tooltipRegion(226, 78, 20, 46, tooltips::outputTooltip));
        addChild(tooltipRegion(196, 130, 48, 22, tooltips::fxTooltip));
        addChild(tooltipRegion(196, 155, 48, 23, tooltips::coolantRowTooltip));
        addChild(tooltipRegion(196, 180, 48, 24, tooltips::switchTooltip));
        for (CraftingOutputSlot slot : workerSlots) addChild(slot);
    }

    @Override
    protected void onRemoved() {
        super.onRemoved();
        opening.reset();
    }

    private UIElement tooltipRegion(int x, int y, int width, int height, Supplier<? extends List<?>> lines) {
        return new UIElement().layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE)
            .left(x).top(y).width(width).height(height))
            .addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = hoverTooltips(lines.get()));
    }

    /** Text lines go to the vanilla list; a card is passed as the tooltip component inside the same frame. */
    private static HoverTooltips hoverTooltips(List<?> entries) {
        return CraftingListCard.hover(entries);
    }

    private void updateWorkerSlots() {
        for (int cell = 0; cell < workerSlots.length; cell++) {
            workerSlots[cell].setOutput(view.workerOutputs.get(cell));
            workerSlots[cell].setDisplay(view.state.formed() && view.state.hasFx(cell));
        }
    }

    @Override
    public void drawBackgroundAdditional(IGUIContext ctx) {
        if (!(ctx instanceof GUIContext context)) return;
        context.drawTexture(NETextures.Crafting.controller(panelTier), getPositionX(), getPositionY(), UI_WIDTH, UI_HEIGHT);
        drawHeader(context);
        if (!hostItem.isEmpty()) {
            context.graphics.item(hostItem, Math.round(getPositionX()) + 9,
                Math.round(getPositionY()) + 38);
        }
        if (!view.state.formed()) return;
        drawTier(context, view.state.hostTier());
        drawStatusIcons(context);
        drawCoreCells(context);
        drawBars(context);
        drawInfoRows(context);
    }

    private void drawHeader(GUIContext context) {
        GuiDraw.hostText(
                context.graphics, config.title().get(),
                getPositionX() + HostText.TITLE_X, getPositionY() + HostText.TITLE_Y,
                HostText.TITLE_WIDTH, INK, Horizontal.LEFT
        );
        var time = Component.literal(HostPanelElements.formatPerformanceCornerValue(view.performanceAverageNanos));
        GuiDraw.hostText(
                context.graphics, time,
                getPositionX() + 205, getPositionY() + HostText.TITLE_Y, 44, INK, Horizontal.CENTER
        );
        drawSectionHeadings(context);
    }

    private void drawSectionHeadings(GUIContext context) {
        drawSectionHeading(context, "control_heading", 9, 68, 43);
        drawSectionHeading(context, "cooling_short", 7, 84, 21);
        drawSectionHeading(context, "overclock_short", 34, 84, 21);
        drawSectionHeading(context, "queue_heading", QUEUE_COLUMN_X, 68, STAT_COLUMN_WIDTH);
        drawSectionHeading(context, "parallel_heading", PARALLEL_COLUMN_X, 68, STAT_COLUMN_WIDTH);
        drawSectionHeading(context, "energy_heading", 169, 68, 22);
        drawSectionHeading(context, "coolant_heading", 192, 68, 26);
        drawSectionHeading(context, "output_heading", 223, 68, 26);
    }

    private void drawSectionHeading(GUIContext context, String key, int x, int y, int width) {
        var heading = Component.translatable("gui.neoecoae.crafting.ui." + key);
        GuiDraw.hostText(context.graphics, heading, getPositionX() + x, getPositionY() + y, width, INK, Horizontal.CENTER);
    }

    private void drawInfoRows(GUIContext context) {
        drawInfoRow(context,
            statisticNumbers(HostText.INFO_WIDTH, values -> Component.translatable(
                "gui.neoecoae.crafting.ui.fx_short", values[0], values[1]), view.activeWorkerCores, view.workerCores),
            statisticNumbers(HostText.INFO_WIDTH, values -> Component.translatable(
                "gui.neoecoae.crafting.ui.ft_short", values[0]), view.ftParallelCapacity), 130);
        Component coolantName = tooltips.coolantVisible()
            ? Component.literal(view.coolantFluid.getHoverName().getString()) : Component.translatable("ldlib.fluid.empty");
        drawInfoRow(context, coolantName,
            Component.translatable("gui.neoecoae.crafting.ui.coolant_overclock", Math.max(0, view.coolantMaxOverclock)), 155);
        if (view.normalSwitchCount == 0 && view.highEnergySwitchCount == 0) {
            drawInfoRow(context,
                Component.translatable("gui.neoecoae.crafting.ui.switch_none"),
                Component.translatable("gui.neoecoae.crafting.ui.network_multiplier", view.networkMultiplier), 180);
        } else {
            drawInfoRow(context,
                Component.translatable("gui.neoecoae.crafting.ui.switch_normal", view.normalSwitchCount),
                NORMAL_SWITCH_COLOR,
                Component.translatable("gui.neoecoae.crafting.ui.switch_high_energy", view.highEnergySwitchCount),
                HIGH_ENERGY_SWITCH_COLOR, 180);
        }
    }

    private void drawInfoRow(GUIContext context, Component first, Component second, int y) {
        drawInfoRow(context, first, PRIMARY, second, SECONDARY, y);
    }

    private void drawInfoRow(
            GUIContext context, Component first, int firstColor, Component second, int secondColor, int y
    ) {
        GuiDraw.hostInfoRow(
                context.graphics, getPositionX() + 196, getPositionY() + y,
                first, firstColor, second, secondColor
        );
    }

    private void drawTier(GUIContext context, int tier) {
        var custom = textures.get().tier();
        if (custom != null) {
            context.drawTexture(SpriteTexture.of(custom).setSprite(0, 0, 13, 18),
                getPositionX() + 23, getPositionY() + 5, 13, 18);
            return;
        }
        if (HostPanelTier.drawName(context, panelTier.get(), getPositionX() + 23,
            getPositionY() + 5, 13, 18, 0xFF3F3D52,
            NETextures.panelSprite(NETextures.Crafting.CONTROLLER_ATLAS, panelTier).setSprite(36, 5, 1, 18))) return;
        int sourceX = switch (tier) { case 1 -> 0; case 2 -> 13; case 3 -> 26; default -> -1; };
        if (sourceX >= 0) sprite(context, sourceX, 0, 13, 18, 23, 5, 13, 18);
    }

    private void drawStatusIcons(GUIContext context) {
        drawStatusLamp(context);
        if (view.state.fxCells() != 0 && view.overclocked) {
            sprite(context, 0, view.virtualMode ? 77 : 65, 12, 12, 180, 136, 12, 12);
        }
        if (view.activeCooling) {
            sprite(context, 12, view.virtualMode ? 77 : 65, 12, 12, 180, 161, 12, 12);
        }
        if (view.state.switchOverlay()) {
            if (view.virtualMode) {
                sprite(context, 24, 77, 12, 12, 180, 186, 12, 12);
            } else if (view.highEnergySwitchCount > 0) {
                sprite(context, 36, 65, 12, 12, 180, 186, 12, 12);
            } else {
                sprite(context, 24, 65, 12, 12, 180, 186, 12, 12);
            }
        }
    }

    /** Draw the host-tier markers in the two dark bands of the left status lamp. */
    private void drawStatusLamp(GUIContext context) {
        int tier = view.state.hostTier();
        drawHostMarker(context, tier, false, 31);
        drawHostMarker(context, tier, true, 54);
    }

    private void drawHostMarker(GUIContext context, int tier, boolean bottom, int y) {
        var custom = textures.get().marker();
        if (custom != null) {
            context.drawTexture(SpriteTexture.of(custom).setSprite(0, bottom ? 8 : 0, 13, 8),
                getPositionX() + 12, getPositionY() + y, 10, 7);
        } else if (!HostPanelTier.drawMarker(context, panelTier.get(), bottom,
            getPositionX() + 12, getPositionY() + y, 10, 7) && tier >= 1 && tier <= STATUS_CORNER_X.length) {
            sprite(context, STATUS_CORNER_X[tier - 1], bottom ? 44 : 19, 10, 7, 12, y, 10, 7);
        }
    }

    private void drawCoreCells(GUIContext context) {
        for (int cell = 0; cell < CraftingControllerPanelState.SLOT_COUNT; cell++) {
            if (!view.state.hasFx(cell)) continue;
            int x = 49 + cell * 18;
            sprite(context, 0, 18, 16, 34, x, 29, 16, 34);
            drawPlus(context, view.state.upperTier(cell), x + 3, 32, true);
            drawPlus(context, view.state.lowerTier(cell), x + 3, 55, false);
        }
    }

    private void drawPlus(GUIContext context, int tier, int x, int y, boolean upper) {
        if (tier < 1 || tier > 3) return;
        int sourceY = upper ? 53 : 59;
        sprite(context, PLUS_X[tier - 1], sourceY, 10, upper ? 6 : 5, x, y, 10, upper ? 6 : 5);
    }

    private void drawBars(GUIContext context) {
        drawStatistics(context);
        drawHorizontalProgress(context, 66, 114, PROGRESS_BAR_WIDTH,
            view.state.queuePermille(), 8, 115);
        drawHorizontalProgress(context, 121, 114, PROGRESS_BAR_WIDTH,
            CraftingControllerPanelState.permille(1, view.executionTicks), 8, 122);
        int height = Math.round(GAUGE_INTERIOR_HEIGHT * opening.value(
            view.creativeEnergy ? 1.0D : view.state.energyPermille() / (double) CraftingControllerPanelState.FULL));
        if (height > 0) sprite(context, 0, 115 + 46 - height, 8, height, 176, 78 + 46 - height, 8, height);
        drawFluidGauge(context, 195, view.coolantFluid, view.coolantAmount, view.coolantCapacity, 209);
        drawFluidGauge(context, 226, view.outputFluid, view.outputFluid.getAmount(), view.outputCapacity, 240);
    }

    private void drawStatistics(GUIContext context) {
        // Every row uses the same scale and spacing; compact numbers instead of shrinking text.
        drawStatisticLines(context, QUEUE_COLUMN_X, List.of(
            statisticNumbers(STAT_COLUMN_WIDTH,
                values -> Component.translatable("gui.neoecoae.crafting.ui.queue_count_short", values[0]),
                view.queuedCraftCount),
            statisticNumbers(STAT_COLUMN_WIDTH,
                values -> Component.translatable("gui.neoecoae.crafting.ui.queue_capacity_short",
                    view.batchCapacity == Long.MAX_VALUE ? "∞" : values[0]), view.batchCapacity),
            Component.translatable("gui.neoecoae.crafting.ui.queue_used_short",
                Component.literal(tooltips.percent(view.state.queuePermille())).withColor(QUEUE_VALUE_COLOR))));
        if (view.virtualMode) {
            drawStatisticLines(context, PARALLEL_COLUMN_X, List.of(
                Component.translatable("gui.neoecoae.crafting.ui.parallel_count_short",
                    Component.literal("∞").withColor(PARALLEL_VALUE_COLOR)),
                Component.translatable("gui.neoecoae.crafting.ui.parallel_limit_short", "∞"),
                Component.translatable("gui.neoecoae.crafting.ui.virtual_crafting_short"),
                Component.translatable("gui.neoecoae.crafting.ui.runtime_ticks_short", view.executionTicks)));
            return;
        }
        drawStatisticLines(context, PARALLEL_COLUMN_X, List.of(
            statisticNumbers(STAT_COLUMN_WIDTH,
                values -> Component.translatable("gui.neoecoae.crafting.ui.parallel_count_short",
                    Component.literal(values[0]).withColor(PARALLEL_VALUE_COLOR)),
                view.ftParallelCapacity),
            statisticNumbers(STAT_COLUMN_WIDTH,
                values -> Component.translatable("gui.neoecoae.crafting.ui.parallel_limit_short", values[0]),
                tooltips.parallelLimit()),
            statisticNumbers(STAT_COLUMN_WIDTH,
                values -> Component.translatable("gui.neoecoae.crafting.ui.parallel_overflow_short", values[0]),
                view.overflowCapacity),
            Component.translatable("gui.neoecoae.crafting.ui.parallel_overflow_percent_short",
                view.overflowCapacity > 0
                    ? Component.literal(tooltips.overflowPercent()).withColor(OVERFLOW_VALUE_COLOR)
                    : Component.literal(tooltips.overflowPercent()))));
    }

    private void drawStatisticLines(GUIContext context, int x, List<Component> lines) {
        for (int row = 0; row < lines.size(); row++) {
            GuiDraw.hostText(
                    context.graphics, lines.get(row),
                    getPositionX() + x, getPositionY() + STAT_TEXT_Y + row * STAT_LINE_SPACING,
                    STAT_COLUMN_WIDTH, INK, Horizontal.LEFT
            );
        }
    }

    private Component statisticNumbers(int width, Function<String[], Component> formatter, long... numbers) {
        Font font = Minecraft.getInstance().font;
        int limit = (int) (width / GuiDraw.hostTextScale());
        String[] values = new String[numbers.length];
        for (int i = 0; i < numbers.length; i++) {
            values[i] = DisplayNumbers.grouped(numbers[i]);
        }
        var text = formatter.apply(values);
        for (int decimals = 2; decimals >= 0 && font.width(text) > limit; decimals--) {
            for (int i = 0; i < numbers.length; i++) {
                values[i] = DisplayNumbers.compact(Math.max(0L, numbers[i]), decimals);
            }
            text = formatter.apply(values);
        }
        return text;
    }

    private void drawFluidGauge(GUIContext context, int x, FluidStack fluid, int amount, int capacity, int tickX) {
        int safeCapacity = Math.max(0, capacity);
        int safeAmount = Math.clamp(amount, 0, safeCapacity);
        int height = safeCapacity <= 0 ? 0 : Math.round(GAUGE_INTERIOR_HEIGHT
            * opening.value(safeAmount / (double) safeCapacity));
        if (height > 0 && fluid != null && !fluid.isEmpty()) {
            FluidStack renderStack = fluid.copyWithAmount(Math.max(1, safeAmount));
            DrawerHelperClient.drawFluidForGui(context, renderStack,
                Math.round(getPositionX()) + x + 1, Math.round(getPositionY()) + 124 - height,
                18, height, -1);
        }
        drawGaugeTicks(context, tickX);
    }

    private void drawGaugeTicks(GUIContext context, int tickX) {
        for (int y = 84; y <= 114; y += 10) {
            drawGaugeTick(context, tickX, y, 5);
        }
        for (int y = 89; y <= 119; y += 10) {
            drawGaugeTick(context, tickX + 2, y, 3);
        }
    }

    private void drawGaugeTick(GUIContext context, int x, int y, int width) {
        // Tick marks remain part of the controller artwork, above the rendered fluid.
        context.drawTexture(NETextures.panelSprite(NETextures.Crafting.CONTROLLER_ATLAS, panelTier).setSprite(x, y, width, 1),
            getPositionX() + x, getPositionY() + y, width, 1);
    }

    private void sprite(GUIContext context, int u, int v, int sourceWidth, int sourceHeight,
                        int x, int y, int width, int height) {
        context.drawTexture(NETextures.Crafting.widget(u, v, sourceWidth, sourceHeight, panelTier),
            getPositionX() + x, getPositionY() + y, width, height);
    }

    private void drawHorizontalProgress(GUIContext context, int x, int y, int width, int permille,
                                        int sourceX, int sourceY) {
        int fill = Math.round(width * opening.value(permille / (double) CraftingControllerPanelState.FULL));
        if (fill > 0) sprite(context, sourceX, sourceY, fill, PROGRESS_BAR_HEIGHT, x, y, fill, PROGRESS_BAR_HEIGHT);
    }

}
