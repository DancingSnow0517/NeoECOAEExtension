package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.FluidSlot;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * Reusable framed vertical fluid tank component with always-visible graduated tick marks.
 * Uses composition around a real {@link FluidSlot} so {@code eco.lss} {@code fluid-slot} rules always match.
 */
public final class EcoFluidTank {
    private static final ColorRectTexture TICK_MARK = new ColorRectTexture(0xFFF2F2F2);

    private EcoFluidTank() {
    }

    public static UIElement create(
        ResourceHandler<FluidResource> handler,
        int tankIndex,
        boolean allowFill,
        boolean allowDrain,
        int width,
        int height,
        int firstTickOffset
    ) {
        UIElement border = createBordered(handler, tankIndex, allowFill, allowDrain, width, height, firstTickOffset);
        UIElement frame = new UIElement().addClass("eco-tank-frame");
        frame.addChild(border);
        return frame;
    }

    /**
     * White-bordered vertical fluid tank (no outer gray group frame), matching the Large Workstation
     * and Smart Cooling tank style where the {@code width x height} includes the 1px white rim.
     */
    public static UIElement createBordered(
        ResourceHandler<FluidResource> handler,
        int tankIndex,
        boolean allowFill,
        boolean allowDrain,
        int width,
        int height,
        int firstTickOffset
    ) {
        FluidSlot slot = new FluidSlot();
        slot.bind(handler, tankIndex);
        FluidResource initialRes = handler.getResource(tankIndex);
        long initialCap = handler.getCapacityAsLong(tankIndex, initialRes);
        if (initialCap > 0L) {
            slot.setCapacity((int) Math.min(Integer.MAX_VALUE, initialCap));
        }
        long initialAmt = handler.getAmountAsLong(tankIndex);
        if (!initialRes.isEmpty() && initialAmt > 0L) {
            slot.setFluid(initialRes.toStack((int) Math.min(Integer.MAX_VALUE, initialAmt)), false);
        }
        slot.amountLabel.setAllowHitTest(false);
        slot.amountLabel.layout(l -> l.paddingBottom(1).paddingRight(1));
        slot.amountLabel.textStyle(t -> t.fontSize(5.0f));
        slot.setAllowClickFilled(allowFill);
        slot.setAllowClickDrained(allowDrain);
        slot.layout(l -> l.width(width).height(height).paddingAll(1));

        UIElement ticks = new UIElement() {
            @Override
            protected void drawBackgroundAdditional(IGUIContext context) {
                float right = getPositionX() + getSizeWidth() - 1;
                float top = getPositionY() + 1;
                int innerHeight = Math.round(getSizeHeight()) - 2;
                for (int y = firstTickOffset; y < innerHeight; y += 5) {
                    int tickWidth = (y - firstTickOffset) % 10 == 0 ? 5 : 3;
                    context.drawTexture(TICK_MARK, right - tickWidth, top + y, tickWidth, 1);
                }
            }
        };
        ticks.setAllowHitTest(false);
        ticks.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
        slot.addChild(ticks);

        UIElement border = new UIElement().addClass("panel_border");
        border.addChild(slot);
        return border;
    }

    public static Button clearButton(Runnable onClear) {
        Button clearBtn = new Button().noText().setOnServerClick(e -> onClear.run());
        clearBtn.addClass("eco-clear-fluid-btn");
        clearBtn.layout(l -> l.width(12).height(11).paddingAll(0));
        return clearBtn;
    }

    public static UIElement withClearButton(
        ResourceHandler<FluidResource> handler,
        int tankIndex,
        boolean allowFill,
        boolean allowDrain,
        int width,
        int height,
        int firstTickOffset,
        Runnable onClear
    ) {
        UIElement tank = create(handler, tankIndex, allowFill, allowDrain, width, height, firstTickOffset);
        Button clearBtn = clearButton(onClear);
        clearBtn.layout(l -> l.marginTop(3));
        return EcoLayout.column(tank, clearBtn).layout(l -> l.alignItems(AlignItems.CENTER));
    }
}
