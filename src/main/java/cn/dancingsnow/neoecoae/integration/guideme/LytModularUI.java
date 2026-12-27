package cn.dancingsnow.neoecoae.integration.guideme;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIWidget;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.interaction.GuideTooltip;
import guideme.document.interaction.InteractiveElement;
import guideme.layout.LayoutContext;
import guideme.render.RenderContext;
import guideme.siteexport.ResourceExporter;
import guideme.ui.GuideUiHost;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.jspecify.annotations.Nullable;

/**
 * GuideME {@link LytBlock} that renders a live, optionally interactive LDLib2 {@link ModularUI}
 * directly inside a guidebook page — with auto-fit scaling, optional region cropping, scissor
 * isolation, mouse forwarding, and GuideME tooltip bridging.
 */
public final class LytModularUI extends LytBlock implements InteractiveElement {
    private final Supplier<ModularUI> uiFactory;
    private final int canvasWidth;
    private final int canvasHeight;
    private final int viewX;
    private final int viewY;
    private final int viewWidth;
    private final int viewHeight;
    private final float maxScale;
    private final boolean interactive;

    private @Nullable ModularUI modularUI;
    private float effectiveScale = 1.0F;
    private @Nullable MouseButtonInfo activeDragButton;
    private double lastDragLocalX;
    private double lastDragLocalY;

    public LytModularUI(
        Supplier<ModularUI> uiFactory,
        int canvasWidth,
        int canvasHeight,
        int viewX,
        int viewY,
        int viewWidth,
        int viewHeight,
        float maxScale,
        boolean interactive
    ) {
        this.uiFactory = uiFactory;
        this.canvasWidth = Math.max(1, canvasWidth);
        this.canvasHeight = Math.max(1, canvasHeight);
        this.viewX = Math.max(0, viewX);
        this.viewY = Math.max(0, viewY);
        this.viewWidth = Math.max(1, Math.min(viewWidth, this.canvasWidth - this.viewX));
        this.viewHeight = Math.max(1, Math.min(viewHeight, this.canvasHeight - this.viewY));
        this.maxScale = Math.clamp(maxScale, 0.25F, 2.0F);
        this.interactive = interactive;
    }

    private ModularUI ensureUi() {
        ModularUI mui = this.modularUI;
        if (mui == null) {
            mui = uiFactory.get();
            mui.setTickWhileRending(true);
            mui.setDrawTooltips(false);
            mui.init(canvasWidth, canvasHeight);
            this.modularUI = mui;
        }
        return mui;
    }

    @Override
    protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
        int safeAvail = Math.max(16, availableWidth);
        this.effectiveScale = Math.min(maxScale, safeAvail / (float) viewWidth);
        int drawW = Math.max(1, Math.round(viewWidth * effectiveScale));
        int drawH = Math.max(1, Math.round(viewHeight * effectiveScale));
        return new LytRect(x, y, drawW, drawH);
    }

    @Override
    protected void onLayoutMoved(int deltaX, int deltaY) {
        // Bounds are already shifted by LytBlock.setLayoutPos.
    }

    @Override
    public void render(RenderContext context) {
        if (!context.intersectsViewport(bounds)) {
            return;
        }
        ModularUI mui = ensureUi();
        ModularUIWidget widget = ModularUIClientAccess.getWidget(mui);
        GuiGraphicsExtractor graphics = context.guiGraphics();

        // Compute screen-space rect of our clipped bounds so cropped-out elements never receive phantom hover.
        Matrix3x2f docToScreen = new Matrix3x2f(graphics.pose());
        Vector2f topLeft = docToScreen.transformPosition(bounds.x(), bounds.y(), new Vector2f());
        Vector2f bottomRight = docToScreen.transformPosition(bounds.right(), bounds.bottom(), new Vector2f());
        int rawMouseX = graphics.mouseX();
        int rawMouseY = graphics.mouseY();
        boolean mouseInBounds = interactive
            && rawMouseX >= topLeft.x && rawMouseX < bottomRight.x
            && rawMouseY >= topLeft.y && rawMouseY < bottomRight.y;
        int passMouseX = mouseInBounds ? rawMouseX : Integer.MAX_VALUE;
        int passMouseY = mouseInBounds ? rawMouseY : Integer.MAX_VALUE;

        context.pushScissor(bounds);
        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.x() - viewX * effectiveScale, bounds.y() - viewY * effectiveScale);
        graphics.pose().scale(effectiveScale, effectiveScale);
        try {
            widget.extractRenderState(graphics, passMouseX, passMouseY, graphics.partialTicks());
        } finally {
            graphics.pose().popMatrix();
            context.popScissor();
        }
    }

    private double toLocalX(int docX) {
        return viewX + (docX - bounds.x()) / (double) effectiveScale;
    }

    private double toLocalY(int docY) {
        return viewY + (docY - bounds.y()) / (double) effectiveScale;
    }

    @Override
    public boolean mouseMoved(GuideUiHost screen, int x, int y) {
        if (!interactive || modularUI == null) {
            return false;
        }
        ModularUIWidget widget = ModularUIClientAccess.getWidget(modularUI);
        double localX = toLocalX(x);
        double localY = toLocalY(y);
        if (activeDragButton != null && modularUI.getDragHandler().isDragging()) {
            double dx = localX - lastDragLocalX;
            double dy = localY - lastDragLocalY;
            lastDragLocalX = localX;
            lastDragLocalY = localY;
            widget.mouseDragged(new MouseButtonEvent(localX, localY, activeDragButton), dx, dy);
            return true;
        }
        widget.mouseMoved(localX, localY);
        return true;
    }

    @Override
    public boolean mouseClicked(GuideUiHost screen, int x, int y, MouseButtonInfo button, boolean doubleClick) {
        if (!interactive || modularUI == null) {
            return false;
        }
        ModularUIWidget widget = ModularUIClientAccess.getWidget(modularUI);
        double localX = toLocalX(x);
        double localY = toLocalY(y);
        modularUI.refreshHoveredElement((float) localX, (float) localY);
        boolean handled = widget.mouseClicked(new MouseButtonEvent(localX, localY, button), doubleClick);
        if (modularUI.getDragHandler().isDragging()) {
            activeDragButton = button;
            lastDragLocalX = localX;
            lastDragLocalY = localY;
            screen.captureMouse(this);
            return true;
        }
        return handled;
    }

    @Override
    public boolean mouseReleased(GuideUiHost screen, int x, int y, MouseButtonInfo button) {
        if (!interactive || modularUI == null) {
            return false;
        }
        ModularUIWidget widget = ModularUIClientAccess.getWidget(modularUI);
        double localX = toLocalX(x);
        double localY = toLocalY(y);
        boolean wasDragging = activeDragButton != null;
        activeDragButton = null;
        if (wasDragging) {
            screen.releaseMouseCapture(this);
        }
        return widget.mouseReleased(new MouseButtonEvent(localX, localY, button)) || wasDragging;
    }

    @Override
    public void mouseCaptureLost() {
        activeDragButton = null;
    }

    @Override
    public Optional<GuideTooltip> getTooltip(float x, float y) {
        if (!interactive || modularUI == null) {
            return Optional.empty();
        }
        HoverTooltips hover = ModularUIClientAccess.getHoverTooltips(modularUI);
        if (hover == null || hover.tooltips().isEmpty()) {
            return Optional.empty();
        }
        List<ClientTooltipComponent> lines = new ArrayList<>(hover.tooltips().size());
        for (Object entry : hover.tooltips()) {
            if (entry instanceof ClientTooltipComponent clientComp) {
                lines.add(clientComp);
            } else if (entry instanceof Component comp) {
                lines.add(ClientTooltipComponent.create(comp.getVisualOrderText()));
            } else if (entry instanceof TooltipComponent tooltipComp) {
                lines.add(ClientTooltipComponent.create(tooltipComp));
            } else if (entry instanceof String str) {
                lines.add(ClientTooltipComponent.create(Component.literal(str).getVisualOrderText()));
            }
        }
        if (lines.isEmpty()) {
            return Optional.empty();
        }
        ItemStack icon = hover.tooltipStack() != null ? hover.tooltipStack() : ItemStack.EMPTY;
        return Optional.of(new BridgedTooltip(List.copyOf(lines), icon));
    }

    private record BridgedTooltip(List<ClientTooltipComponent> lines, ItemStack icon) implements GuideTooltip {
        @Override
        public ItemStack getIcon() {
            return icon;
        }

        @Override
        public List<ClientTooltipComponent> getLines() {
            return lines;
        }

        @Override
        public void exportResources(ResourceExporter exporter) {
            // Live client-only preview tooltip.
        }
    }
}
