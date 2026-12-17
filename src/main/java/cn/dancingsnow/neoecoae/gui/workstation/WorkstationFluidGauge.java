package cn.dancingsnow.neoecoae.gui.workstation;

import cn.dancingsnow.neoecoae.gui.common.ElementRenderHooks;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.data.FillDirection;
import com.lowdragmc.lowdraglib2.gui.ui.elements.FluidSlot;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import java.util.ArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/** Tank contents stay inside the frame; ticks are rendered over the fluid and hover highlight. */
final class WorkstationFluidGauge extends FluidSlot implements ElementRenderHooks.Background {
    static {
        ElementRenderHooks.register(WorkstationFluidGauge.class);
    }

    private final int firstTick;
    private String tooltipRole;

    WorkstationFluidGauge(ResourceHandler<FluidResource> fluids, int tank, boolean allowFill, boolean allowDrain) {
        this(fluids, tank, allowFill, allowDrain, 6);
    }

    WorkstationFluidGauge(ResourceHandler<FluidResource> fluids, int tank, boolean allowFill, boolean allowDrain, int firstTick) {
        this.firstTick = firstTick;
        bind(fluids, tank);
        // The full-size amount label is decorative; hover belongs to the tank itself.
        amountLabel.setAllowHitTest(false);
        setAllowClickFilled(allowFill);
        setAllowClickDrained(allowDrain);
        style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        slotStyle(style -> style.fillDirection(FillDirection.DOWN_TO_UP));
    }

    WorkstationFluidGauge withTooltipRole(String role) {
        tooltipRole = role;
        return this;
    }

    @Override
    protected void onHoverTooltips(UIEvent event) {
        if (tooltipRole == null) {
            super.onHoverTooltips(event);
            return;
        }
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable("gui.neoecoae.large_integrated_working_station." + tooltipRole + "_fluid")
            .withStyle(ChatFormatting.YELLOW));
        lines.addAll(getFullTooltipTexts());
        lines.add(Component.translatable("gui.neoecoae.workstation." + tooltipRole + "_fluid_hint")
            .withStyle(ChatFormatting.GRAY));
        event.hoverTooltips = new HoverTooltips(new java.util.ArrayList<Object>(lines), null, null, null, null);
    }

    @Override
    public void drawBackgroundAdditional(IGUIContext ctx, Runnable drawParent) {
        drawParent.run();
        if (!(ctx instanceof GUIContext context)) return;
        if (getValue().isEmpty() && !isHover() && !isSelfOrChildHover()) return;
        int right = Math.round(getPositionX() + getSizeWidth());
        int top = Math.round(getPositionY());
        int height = Math.round(getSizeHeight());
        for (int y = firstTick; y < height; y += 5) {
            int tickWidth = (y - firstTick) % 10 == 0 ? 5 : 3;
            context.graphics.fill(right - tickWidth, top + y, right, top + y + 1, 0xFFF2F2F2);
        }
    }
}
