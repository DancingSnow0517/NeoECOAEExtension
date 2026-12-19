package cn.dancingsnow.neoecoae.gui.workstation;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermal;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.gui.common.AE2TextButton;
import cn.dancingsnow.neoecoae.gui.common.AE2TextField;
import cn.dancingsnow.neoecoae.gui.common.ECOModularUI;
import cn.dancingsnow.neoecoae.gui.common.FluidHatchInterfaceConfig;
import cn.dancingsnow.neoecoae.gui.common.RealSlotQuickMove;
import cn.dancingsnow.neoecoae.gui.common.HostElements;
import cn.dancingsnow.neoecoae.gui.theme.AETextures;
import cn.dancingsnow.neoecoae.gui.theme.ECOIcon;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import cn.dancingsnow.neoecoae.platform.JdkCompat;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.bindings.impl.DataBindingBuilder;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.rpc.RPCEmitter;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.rpc.RPCEventBuilder;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.texture.IGuiTexture;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.texture.SpriteTexture;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.ModularUI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.UIElement;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.data.Horizontal;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.data.TextWrap;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.BindableValue;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.FluidSlot;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.TextElement;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.TextField;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.inventory.InventorySlots;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.HoverTooltips;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.UIEvent;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.UIEvents;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.rendering.GUIContext;
import cn.dancingsnow.neoecoae.platform.ui.runtime.layout.TaffyPosition;
import com.lowdragmc.lowdraglib.gui.widget.PhantomFluidWidget;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** The panel and all movable sprites share the 256 x 256 cooling atlas. */
public final class SmartCoolingModuleUI {
    static final int WIDTH = 176;
    static final int HEIGHT = 178;
    private static final ResourceLocation ATLAS =
            NeoECOAE.id("textures/guis/workstation/temperature_coolant.png");
    private static final String PREFIX = "gui.neoecoae.smart_cooling.";
    private static final int TEXT = 0xFF413F54;
    private static final int MUTED = 0xFF5E6278;
    private static final int ACCENT = 0xFF2F5E8E;

    enum Phase {
        OFFLINE(0xFF8A5A12),
        DISABLED(0xFF8A5A12),
        ACTIVE(0xFF226B58),
        ALERT(0xFF9B4438);

        final int color;

        Phase(int color) {
            this.color = color;
        }

        MutableComponent badge() {
            return Component.translatable(PREFIX + "badge." + name().toLowerCase(Locale.ROOT));
        }
    }

    private SmartCoolingModuleUI() {}

    private static SpriteTexture sprite(int u, int v, int width, int height) {
        return SpriteTexture.of(ATLAS).setSprite(u, v, width, height);
    }

    public static ModularUI create(
            BlockUIMenuType.BlockUIHolder holder,
            ECOLargeIntegratedWorkingStationInputHatchBlockEntity host
    ) {
        return RealSlotQuickMove.install(ECOModularUI.create(createRoot(host, holder.player), holder.player));
    }

    static UIElement createRoot(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host) {
        return createRoot(host, null);
    }

    static UIElement createRoot(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host, Player player) {
        View view = new View();
        Tag initial = snapshot(host);
        view.read(initial);
        UIElement root = new UIElement();
        root.setId("smart-cooling-root");
        root.layout(layout -> layout.width(WIDTH).height(HEIGHT).paddingAll(0));
        root.style(style -> style.backgroundTexture(sprite(0, 0, WIDTH, HEIGHT)));
        root.addChild(text("temperature-title", tr("temperature_info"), 8, 9, 76, 9, 9, TEXT, Horizontal.LEFT));
        root.addChild(text("coolant-title", tr("coolant_info"), 91, 9, 77, 9, 9, TEXT, Horizontal.LEFT));

        var unit = NEClientConfig.temperatureUnit();
        RPCEmitter adjust = root.addRPCEvent(RPCEventBuilder.simple(Double.class, delta -> {
            if (delta != null && !host.isRemoved()) {
                host.setTargetTemperature(host.getTargetTemperatureKelvin() + JdkCompat.clamp(delta, -10, 10));
            }
        }));
        RPCEmitter assign = root.addRPCEvent(RPCEventBuilder.simple(Double.class, kelvin -> {
            if (kelvin != null && !host.isRemoved()) {
                host.setTargetTemperature(kelvin);
            }
        }));

        root.addChild(text("current-label", tr("current_label"), 37, 24, 45, 8, 8, TEXT, Horizontal.LEFT));
        var current = text("current-value", Component.literal(unit.format(view.temperature, 1)),
                37, 34, 45, 8, 7, ACCENT, Horizontal.LEFT);
        root.addChild(current);
        root.addChild(text("target-label", tr("target_short"), 37, 44, 45, 8, 8, TEXT, Horizontal.LEFT));
        TextField target = new AE2TextField();
        target.setId("target");
        target.setTextValidator("-?\\d{0,4}(\\.\\d{0,2})?");
        target.setValue(targetText(unit, view.target));
        target.setTextResponder(value -> {
            try {
                assign.send(unit.toKelvin(Double.parseDouble(value)));
            } catch (NumberFormatException ignored) {
                // Partial edits stay local.
            }
        });
        target.textFieldStyle(style -> style.textColor(0xFFF2F2F2).textShadow(false).focusOverlay(IGuiTexture.EMPTY));
        tooltip(target, () -> List.of(
                tr("target_value", unit.format(view.target, 2)).withStyle(ChatFormatting.YELLOW),
                tr("target_range", unit.format(LargeWorkstationThermal.MIN_TEMPERATURE, 0),
                        unit.format(LargeWorkstationThermal.maxTargetTemperature(), 0)).withStyle(ChatFormatting.GRAY)
        ));
        target.layout(layout -> layout.paddingAll(1));
        root.addChild(HostElements.absolute(target, 37, 53, 45, 12));
        root.addChild(stepButton("target-decrease", "-", -1, adjust, unit, 37, 66));
        root.addChild(stepButton("target-increase", "+", 1, adjust, unit, 60, 66));
        var control = new TemperatureControl(view, unit, assign, target);
        root.addChild(place(control, 10, 26, 24, 48));
        target.addEventListener(UIEvents.TICK, event -> {
            if (control.editing && !target.isFocused()) {
                control.refreshTarget();
            }
            control.editing = target.isFocused();
        });

        root.addChild(HostElements.absolute(new MarkedCoolantSlot(host, player), 93, 26, 18, 18));
        var arrow = new UIElement();
        arrow.setAllowHitTest(false);
        arrow.style(style -> style.backgroundTexture(sprite(200, 46, 6, 7)));
        root.addChild(place(arrow, 99, 46, 6, 7));
        root.addChild(text("buffer-label", tr("buffer_label"), 116, 26, 50, 8, 8, TEXT, Horizontal.LEFT));
        var amount = text("buffer-amount", Component.empty(), 116, 36, 50, 8, 7, ACCENT, Horizontal.LEFT);
        int capacity = host.tank.getCapacity();
        FluidSlot coolant = new FluidSlot() {
            private int shownAmount = -1;

            @Override
            public void drawBackgroundAdditional(GUIContext context) {
                super.drawBackgroundAdditional(context);
                // The tank widget synchronizes silently; refresh the label only when the amount changes.
                int stored = getValue().getAmount();
                if (stored != shownAmount) {
                    shownAmount = stored;
                    amount.setText(tr("buffer_amount", number(stored)));
                }
            }
        }.bind(host.tank, 0)
            .setAllowClickFilled(false).setAllowClickDrained(true);
        coolant.setId("coolant");
        coolant.amountLabel.setDisplay(false);
        coolant.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        amount.setText(tr("buffer_amount", number(coolant.getValue().getAmount())));
        tooltip(amount, () -> List.of(
                tr("buffer_amount", DisplayNumbers.grouped(coolant.getValue().getAmount()))
                        .withStyle(ChatFormatting.YELLOW),
                tr("buffer_target", DisplayNumbers.grouped(capacity)),
                tr("buffer_hint", DisplayNumbers.grouped(capacity)).withStyle(ChatFormatting.GRAY)
        ));
        coolant.layout(layout -> layout.paddingAll(1));
        root.addChild(HostElements.absolute(coolant, 93, 56, 18, 18));
        root.addChild(amount);
        root.addChild(text("coolant-use-label", tr("use_label"), 116, 56, 50, 8, 8, TEXT, Horizontal.LEFT));
        var usage = text("coolant-use-value", tr("coolant_value", number(view.coolantPerTick)),
                116, 66, 50, 8, 7, ACCENT, Horizontal.LEFT);
        tooltip(usage, () -> List.of(
                tr("coolant_use"), tr("coolant_value", DisplayNumbers.grouped(view.coolantPerTick))
        ));
        root.addChild(usage);

        var status = text("status", status(host), 8, 82, 102, 9, 7, view.phase.color, Horizontal.LEFT);
        var energy = text("energy-value", tr("energy_value", number(Math.round(view.power))),
                111, 82, 57, 9, 7, MUTED, Horizontal.RIGHT);
        view.hint = statusHint(host);
        tooltip(status, () -> List.of(
                view.phase.badge().withStyle(ChatFormatting.YELLOW),
                status.getValue()
        ));
        tooltip(energy, () -> List.of(
                tr("energy"), tr("energy_value", DisplayNumbers.grouped(Math.round(view.power)))
        ));
        root.addChild(status);
        root.addChild(energy);
        root.addChild(syncedComponent("status-sync", () -> status(host), status::setText));
        root.addChild(syncedComponent("status-hint-sync", () -> statusHint(host), hint -> view.hint = hint));

        var inventory = new InventorySlots();
        inventory.hotbar.layout(layout -> layout.marginTop(4));
        inventory.apply(slot -> slot.style(style -> style.backgroundTexture(IGuiTexture.EMPTY)));
        inventory.getChildren().forEach(child -> child.style(style -> style.backgroundTexture(IGuiTexture.EMPTY)));
        root.addChild(place(inventory, 7, 93, 162, 76));

        BindableValue<Tag> state = new BindableValue<>(initial);
        state.setId("state-sync");
        state.setDisplay(false);
        state.registerValueListener(value -> {
            view.read(value);
            current.setText(Component.literal(unit.format(view.temperature, 1)));
            if (!target.isFocused() && !control.dragging()) {
                control.refreshTarget();
            }
            status.textStyle(style -> style.textColor(view.phase.color));
            usage.setText(tr("coolant_value", number(view.coolantPerTick)));
            energy.setText(tr("energy_value", number(Math.round(view.power))));
        });
        state.bind(DataBindingBuilder.tagS2C(() -> snapshot(host)).build());
        root.addChild(state);
        return root;
    }

    /** Marked coolant filter: a phantom slot synchronized as a tag, edited only through the server RPC. */
    private static final class MarkedCoolantSlot extends UIElement {
        private final RPCEmitter click;
        private final BindableValue<CompoundTag> marked = new BindableValue<>(new CompoundTag());

        private MarkedCoolantSlot(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host, Player player) {
            setId("coolant-filter");
            style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
            marked.bind(DataBindingBuilder.tagS2C(() -> host.getMarkedCoolant().writeToNBT(new CompoundTag())).build());
            marked.setDisplay(false);
            addChild(marked);
            click = addRPCEvent(RPCEventBuilder.simple(Integer.class, button -> {
                if (button == null || button < 0 || button > 1 || !canEdit(host, player, this)) {
                    return;
                }
                markCoolant(host, player, button);
            }));
            addEventListener(UIEvents.MOUSE_DOWN, event -> {
                if (event.button != 0 && event.button != 1) {
                    return;
                }
                click.send(event.button);
                event.stopImmediatePropagation();
            });
            // Use the same JEI/EMI fluid target and packet as the fluid input hatch.
            addWidget(new PhantomFluidWidget(null, 0, 0, 0, 18, 18, () -> {
                FluidStack fluid = value();
                return com.lowdragmc.lowdraglib.side.fluid.FluidStack.create(
                    fluid.getFluid(), fluid.getAmount(), fluid.getTag());
            }, fluid -> {
                if (!canEdit(host, player, this)) {
                    return;
                }
                host.setMarkedCoolant(fluid == null || fluid.isEmpty() ? FluidStack.EMPTY
                    : new FluidStack(fluid.getFluid(), 1, fluid.getTag()));
            }) {
                @Override
                public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float ticks) {}

                @Override
                public void handleClientAction(int id, FriendlyByteBuf buffer) {
                    if (id == 2 && canEdit(host, player, MarkedCoolantSlot.this)) {
                        super.handleClientAction(id, buffer);
                    }
                }
            });
            addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                var lines = new java.util.ArrayList<Component>();
                lines.add(tr("marked_coolant").withStyle(ChatFormatting.YELLOW));
                FluidStack value = value();
                if (!value.isEmpty()) {
                    lines.add(ECOKeyFactory.fluid(value).getDisplayName());
                }
                event.hoverTooltips = new HoverTooltips(lines, null, null, null);
            });
        }

        private FluidStack value() {
            CompoundTag tag = marked.getValue();
            return tag == null || tag.isEmpty() ? FluidStack.EMPTY : FluidStack.loadFluidStackFromNBT(tag);
        }

        @Override
        public void drawBackgroundAdditional(GUIContext context) {
            int x = Math.round(getPositionX()) + 1, y = Math.round(getPositionY()) + 1;
            FluidStack value = value();
            if (value.isEmpty()) {
                context.drawTexture(AETextures.icon(ECOIcon.FLUID_CELL), x, y, 16, 16);
            } else {
                appeng.api.client.AEKeyRendering.drawInGui(net.minecraft.client.Minecraft.getInstance(),
                    context.graphics, x, y, ECOKeyFactory.fluid(value));
            }
        }
    }

    static void markCoolant(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host, Player player, int button) {
        FluidStack marked = host.getMarkedCoolant();
        GenericStack current = marked.isEmpty() ? null : new GenericStack(ECOKeyFactory.fluid(marked), 1);
        ItemStack carried = player.containerMenu.getCarried();
        // A right-click can also use the container held before the panel was opened.
        if (carried.isEmpty() && button == 1) {
            carried = player.getMainHandItem();
        }
        var updated = FluidHatchInterfaceConfig.click(current, carried, button);
        host.setMarkedCoolant(updated == null ? FluidStack.EMPTY : ((AEFluidKey) updated.what()).toStack(1));
    }

    private static boolean canEdit(
            ECOLargeIntegratedWorkingStationInputHatchBlockEntity host, Player player, UIElement element
    ) {
        var ui = element.getModularUI();
        return player != null && host.getLevel() != null && !host.getLevel().isClientSide && !host.isRemoved()
            && player.level() == host.getLevel() && host.getLevel().getBlockEntity(host.getBlockPos()) == host
            && player.blockPosition().distSqr(host.getBlockPos()) <= 64 && ui != null
            && ui.getMenu() == player.containerMenu && player.containerMenu.stillValid(player);
    }

    private static UIElement stepButton(
            String id, String label, int sign, RPCEmitter adjust, WorkstationTemperatureUnit unit, int x, int y
    ) {
        AE2TextButton button = new AE2TextButton(label);
        button.setId(id);
        button.setOnClick(event -> adjust.send(unit.differenceToKelvin(sign * (event.isShiftDown() ? 10 : 1))));
        tooltip(button, () -> List.of(
            tr(sign < 0 ? "decrease" : "increase").withStyle(ChatFormatting.YELLOW),
            tr("step_hint").withStyle(ChatFormatting.GRAY)));
        return place(button, x, y, 22, 11);
    }

    private static BindableValue<Component> syncedComponent(String id, Supplier<Component> source,
        java.util.function.Consumer<Component> target) {
        BindableValue<Component> value = new BindableValue<>(source.get());
        value.setId(id);
        value.setDisplay(false);
        value.registerValueListener(target);
        value.bind(DataBindingBuilder.componentS2C(source).build());
        return value;
    }

    private static TextElement text(
            String id, Component value, int x, int y, int width, int height,
            float fontSize, int color, Horizontal align
    ) {
        TextElement text = new TextElement();
        text.setId(id);
        text.textStyle(style -> style.adaptiveWidth(false).adaptiveHeight(false)
            .textWrap(TextWrap.HOVER_ROLL).fontSize(fontSize).lineSpacing(1)
            .textAlignHorizontal(align).textColor(color).textShadow(false));
        place(text, x, y, width, height);
        text.setText(value);
        return text;
    }

    private static void tooltip(UIElement element, Supplier<List<Component>> lines) {
        element.addEventListener(UIEvents.HOVER_TOOLTIPS, event ->
            event.hoverTooltips = new HoverTooltips(lines.get(), null, null, null));
    }

    private static <T extends UIElement> T place(T element, int x, int y, int width, int height) {
        element.layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE)
            .left(x).top(y).width(width).height(height).paddingAll(0));
        return element;
    }

    private static ECOLargeIntegratedWorkingStationBlockEntity controller(
        ECOLargeIntegratedWorkingStationInputHatchBlockEntity host) {
        var cluster = host.getCluster();
        return cluster == null ? null : cluster.getController();
    }

    static Phase phase(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host) {
        var controller = controller(host);
        if (controller == null) {
            return Phase.OFFLINE;
        }
        if (host.getMarkedCoolant().isEmpty() && host.tank.isEmpty()) {
            return Phase.ALERT;
        }
        if (!controller.isTemperatureEnabled()) {
            return Phase.DISABLED;
        }
        return controller.hasSmartCoolingProblem() ? Phase.ALERT : Phase.ACTIVE;
    }

    private static Tag snapshot(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host) {
        var controller = controller(host);
        CompoundTag tag = new CompoundTag();
        tag.putByte("phase", (byte) phase(host).ordinal());
        tag.putDouble("target", host.getTargetTemperatureKelvin());
        tag.putDouble("temperature", controller == null
                ? LargeWorkstationThermal.MIN_TEMPERATURE : controller.getTemperatureKelvin());
        tag.putInt("coolant", controller == null
            ? LargeWorkstationThermal.COOLANT_PER_TICK * ECOLargeIntegratedWorkingStationBlockEntity.SMART_COOLING_COOLANT_MULTIPLIER
            : controller.getCoolantPerTick());
        tag.putDouble("power", controller == null
            ? ECOLargeIntegratedWorkingStationBlockEntity.SMART_COOLING_AE_PER_TICK : controller.getSmartCoolingPower());
        return tag;
    }

    static Component status(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host) {
        var controller = controller(host);
        if (controller == null) {
            return tr("unformed");
        }
        if (host.getMarkedCoolant().isEmpty() && host.tank.isEmpty()) {
            return tr("unmarked");
        }
        if (!controller.isTemperatureEnabled()) {
            return tr("disabled");
        }
        return controller.getSmartCoolingStatusText();
    }

    /** Server-side hint; empty while the client should show the current temperature in its own unit. */
    static Component statusHint(ECOLargeIntegratedWorkingStationInputHatchBlockEntity host) {
        var controller = controller(host);
        if (controller == null) {
            return tr("unformed_hint");
        }
        if (!controller.isTemperatureEnabled()) {
            return tr("coolant_mode");
        }
        return Component.empty();
    }

    private static Component hintText(Component serverHint, WorkstationTemperatureUnit unit, View view) {
        return serverHint.getString().isEmpty() ? tr("current", unit.format(view.temperature, 2)) : serverHint;
    }

    /** A 9-pixel handle has 39 pixels of travel on the 48-pixel track. */
    private static final class TemperatureControl extends UIElement {
        private static final int HANDLE_HEIGHT = 9;
        private static final int TRAVEL = 48 - HANDLE_HEIGHT;
        private final View view;
        private final WorkstationTemperatureUnit unit;
        private final RPCEmitter assign;
        private final TextField target;
        private boolean editing;
        private double grabOffset;
        private double selection;

        TemperatureControl(View view, WorkstationTemperatureUnit unit, RPCEmitter assign, TextField target) {
            this.view = view;
            this.unit = unit;
            this.assign = assign;
            this.target = target;
            setId("temperature-bar");
            tooltip(this, () -> List.of(
                    tr("current", unit.format(view.temperature, 2)).withStyle(ChatFormatting.YELLOW),
                    tr("target_value", unit.format(selectedTarget(), 2)).withStyle(ChatFormatting.AQUA),
                    tr("bar_hint").withStyle(ChatFormatting.DARK_GRAY)
            ));
            addEventListener(UIEvents.MOUSE_DOWN, this::startDrag);
            addEventListener(UIEvents.DRAG_SOURCE_UPDATE, event -> {
                var mouse = getLocalMouse(event.x, event.y);
                select(mouse.y - getPositionY() - grabOffset);
                event.stopImmediatePropagation();
            });
        }

        private void startDrag(UIEvent event) {
            if (event.button != 0 || getModularUI() == null) {
                return;
            }
            selection = view.target;
            var mouse = getLocalMouse(event.x, event.y);
            double y = mouse.y - getPositionY();
            double offset = y - handleTop(selection);
            float x = mouse.x - getPositionX();
            if (x >= 12 && offset >= 0 && offset < HANDLE_HEIGHT) {
                grabOffset = offset;
            } else {
                grabOffset = HANDLE_HEIGHT / 2.0;
                select(y - grabOffset);
            }
            getModularUI().getDragHandler().startDrag(this, null, this);
            event.hasHandler = true;
            event.stopImmediatePropagation();
        }

        private boolean dragging() {
            return isMouseDown(0) && getModularUI().getDragHandler().draggingObject == this;
        }

        private double selectedTarget() {
            return dragging() ? selection : view.target;
        }

        private void refreshTarget() {
            double kelvin = selectedTarget();
            target.setValue(targetText(unit, kelvin));
        }

        private void select(double top) {
            long position = Math.round(top);
            if (position == handleTop(selection) && top >= 0 && top <= TRAVEL) {
                return;
            }
            double kelvin = targetAt(position, unit);
            if (kelvin == selection) {
                return;
            }
            selection = kelvin;
            view.target = kelvin;
            refreshTarget();
            assign.send(kelvin);
        }

        private static int handleTop(double kelvin) {
            double minimum = LargeWorkstationThermal.MIN_TEMPERATURE;
            double maximum = LargeWorkstationThermal.maxTargetTemperature();
            double fraction = JdkCompat.clamp((maximum - kelvin) / (maximum - minimum), 0, 1);
            return (int) Math.round(TRAVEL * fraction);
        }

        private static double targetAt(double top, WorkstationTemperatureUnit unit) {
            double minimum = LargeWorkstationThermal.MIN_TEMPERATURE;
            double maximum = LargeWorkstationThermal.maxTargetTemperature();
            if (top <= 0) {
                return maximum;
            }
            if (top >= TRAVEL) {
                return minimum;
            }
            double raw = maximum - top / TRAVEL * (maximum - minimum);
            double snapped = unit.toKelvin(Math.round(unit.fromKelvin(raw)));
            return JdkCompat.clamp(snapped, minimum, maximum);
        }

        @Override
        public void drawBackgroundAdditional(GUIContext context) {
            float x = getPositionX();
            float y = getPositionY();
            // The fill follows actual heat. The handle follows the requested target.
            double percent = LargeWorkstationThermal.toPercent(view.temperature);
            int height = 7 + (int) Math.round(39 * JdkCompat.clamp(percent / 100, 0, 1));
            context.drawTexture(sprite(184, 73 - height, 10, height), x + 1, y + 47 - height, 10, height);
            int u = 200;
            if (dragging()) {
                u = 232;
            } else if (isHover()) {
                u = 216;
            }
            context.drawTexture(sprite(u, 26, 12, HANDLE_HEIGHT),
                    x + 12, y + handleTop(selectedTarget()), 12, HANDLE_HEIGHT);
        }
    }

    private static String targetText(WorkstationTemperatureUnit unit, double kelvin) {
        return DisplayNumbers.decimal(unit.fromKelvin(kelvin), 2);
    }

    private static MutableComponent tr(String key, Object... args) {
        return Component.translatable(PREFIX + key, args);
    }

    private static String number(long value) {
        return DisplayNumbers.compact(value);
    }

    /** Client-side copy of the synchronized numeric state. */
    private static final class View {
        Phase phase = Phase.OFFLINE;
        Component hint = Component.empty();
        double target = ECOLargeIntegratedWorkingStationInputHatchBlockEntity.DEFAULT_TARGET_TEMPERATURE;
        double temperature = LargeWorkstationThermal.MIN_TEMPERATURE;
        int coolantPerTick;
        double power = ECOLargeIntegratedWorkingStationBlockEntity.SMART_COOLING_AE_PER_TICK;

        void read(Tag value) {
            if (!(value instanceof CompoundTag tag)) {
                return;
            }
            Phase[] phases = Phase.values();
            phase = phases[JdkCompat.clamp(tag.getByte("phase"), 0, phases.length - 1)];
            target = tag.getDouble("target");
            temperature = tag.getDouble("temperature");
            coolantPerTick = Math.max(0, tag.getInt("coolant"));
            power = Math.max(0, tag.getDouble("power"));
        }
    }
}
