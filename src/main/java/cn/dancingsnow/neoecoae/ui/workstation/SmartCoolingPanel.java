package cn.dancingsnow.neoecoae.ui.workstation;

import cn.dancingsnow.neoecoae.block.entity.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.LargeWorkstationSmartCoolingBlockEntity;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import cn.dancingsnow.neoecoae.ui.kit.EcoFluidTank;
import cn.dancingsnow.neoecoae.ui.kit.EcoGauge;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.util.TemperatureFormat;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.IBinding;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.FluidSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;

/**
 * Component-composed LDLib2 panel for the Large Workstation Smart Cooling Controller,
 * matching the 176px dual-card layout (Heat + Coolant with real LDLib2 phantom {@link FluidSlot} + Status + Inventory).
 */
public final class SmartCoolingPanel {
    private static final int HANDLE_HEIGHT = 9;
    private static final int SLIDER_TRAVEL = 48 - HANDLE_HEIGHT;

    private final LargeWorkstationSmartCoolingBlockEntity host;
    private boolean syncedEnabled;
    private double syncedCurrentKelvin;
    private double syncedTargetKelvin;
    private int syncedCirculation;
    private boolean draggingSlider;

    private SmartCoolingPanel(LargeWorkstationSmartCoolingBlockEntity host) {
        this.host = host;
        this.syncedEnabled = host.isEnabled();
        this.syncedCurrentKelvin = readCurrentKelvin();
        this.syncedTargetKelvin = host.targetKelvin();
        this.syncedCirculation = host.circulation();
    }

    public static ModularUI create(LargeWorkstationSmartCoolingBlockEntity host, Player player) {
        return EcoModularUI.create(new SmartCoolingPanel(host).buildRoot(player), player);
    }

    private UIElement buildRoot(Player player) {
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.gapAll(3));
        root.setOverflowVisible(true);

        TemperatureUnit unit = NEClientConfig.temperatureUnit();
        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();

        RPCEmitter assignTarget = root.addRPCEvent(RPCEventBuilder.simple(Double.class, kelvin -> {
            if (kelvin != null && !host.isRemoved()) {
                host.setTargetKelvin(kelvin);
            }
        }));
        RPCEmitter adjustTarget = root.addRPCEvent(RPCEventBuilder.simple(Double.class, delta -> {
            if (delta != null && !host.isRemoved()) {
                host.setTargetKelvin(host.targetKelvin() + Math.clamp(delta, -10.0, 10.0));
            }
        }));

        // 1. Left Card: Heat (79px wide) with tight 1px header-to-card spacing
        UIElement thermometer = EcoGauge.thermometer(
            () -> WorkstationThermal.temperatureEnabled(diff)
                ? WorkstationThermal.toPercent(readCurrentKelvin(), diff) / 100.0
                : 0.0,
            () -> List.of(Component.literal(TemperatureFormat.format(syncedCurrentKelvin, unit, diff)))
        );

        UIElement sliderHandle = new UIElement()
            .addClass("eco-slider-handle-normal")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(handleTop(syncedTargetKelvin, diff))
                .width(12)
                .height(HANDLE_HEIGHT));
        sliderHandle.setAllowHitTest(false);

        UIElement sliderRail = new UIElement()
            .addClass("eco-slider-track")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(6).top(0).width(4).height(48));
        sliderRail.setAllowHitTest(false);

        UIElement sliderControl = new UIElement()
            .addChild(sliderRail)
            .addChild(sliderHandle)
            .layout(l -> l.width(12).height(48).marginLeft(2));
        sliderControl.addEventListener(UIEvents.MOUSE_ENTER, e -> {
            if (!draggingSlider) {
                sliderHandle.removeClass("eco-slider-handle-normal");
                sliderHandle.addClass("eco-slider-handle-hover");
            }
        });
        sliderControl.addEventListener(UIEvents.MOUSE_LEAVE, e -> {
            if (!draggingSlider) {
                sliderHandle.removeClass("eco-slider-handle-hover");
                sliderHandle.addClass("eco-slider-handle-normal");
            }
        });

        TextElement currentLabel = sizedLabel("gui.neoecoae.smart_cooling.current_label", "eco-label-sm", 44, 7);
        TextElement currentValue = new TextElement();
        currentValue.addClass("eco-label-accent");
        currentValue.layout(l -> l.width(44).height(8));

        TextElement targetLabel = sizedLabel("gui.neoecoae.smart_cooling.target_label", "eco-label-sm", 44, 7);
        TextField targetField = new TextField();
        targetField.addClass("eco-text-field");
        targetField.setTextRegexValidator("-?\\d{0,4}(\\.\\d{0,2})?");
        targetField.setText(formatNumber(syncedTargetKelvin, unit, diff), false);
        targetField.layout(l -> l.width(44).height(12));
        targetField.setTextResponder(raw -> {
            try {
                double parsed = Double.parseDouble(raw);
                double kelvin = toKelvin(parsed, unit, diff);
                syncedTargetKelvin = kelvin;
                sliderHandle.layout(l -> l.top(handleTop(kelvin, diff)));
                assignTarget.send(kelvin);
            } catch (NumberFormatException ignored) {
                // Keep partial edits local.
            }
        });

        Button decBtn = stepButton("-", -1, adjustTarget);
        Button incBtn = stepButton("+", 1, adjustTarget);
        UIElement stepRow = EcoLayout.row(decBtn, incBtn).layout(l -> l.width(44).gapColumn(2));

        sliderControl.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            if (e.button != 0) {
                return;
            }
            draggingSlider = true;
            sliderHandle.removeClass("eco-slider-handle-normal");
            sliderHandle.removeClass("eco-slider-handle-hover");
            sliderHandle.addClass("eco-slider-handle-drag");
            double localY = e.y - sliderControl.getPositionY() - HANDLE_HEIGHT / 2.0;
            double kelvin = kelvinFromSliderY(localY, diff);
            syncedTargetKelvin = kelvin;
            sliderHandle.layout(l -> l.top(handleTop(kelvin, diff)));
            targetField.setText(formatNumber(kelvin, unit, diff), false);
            assignTarget.send(kelvin);
            if (sliderControl.getModularUI() != null) {
                sliderControl.getModularUI().getDragHandler().startDrag(sliderControl, null, sliderControl);
            }
            e.hasHandler = true;
            e.stopImmediatePropagation();
        });
        sliderControl.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> {
            double localY = e.y - sliderControl.getPositionY() - HANDLE_HEIGHT / 2.0;
            double kelvin = kelvinFromSliderY(localY, diff);
            syncedTargetKelvin = kelvin;
            sliderHandle.layout(l -> l.top(handleTop(kelvin, diff)));
            targetField.setText(formatNumber(kelvin, unit, diff), false);
            assignTarget.send(kelvin);
            e.stopImmediatePropagation();
        });
        sliderControl.addEventListener(UIEvents.MOUSE_UP, e -> {
            if (draggingSlider) {
                draggingSlider = false;
                sliderHandle.removeClass("eco-slider-handle-drag");
                sliderHandle.addClass("eco-slider-handle-normal");
            }
        });

        UIElement tempControlCol = EcoLayout.column(currentLabel, currentValue, targetLabel, targetField, stepRow)
            .layout(l -> l.width(44).gapAll(1).marginLeft(3));

        // 12 + 2 + 12 + 3 + 44 = 73px exact integer layout (zero .5px sub-pixel coordinates!)
        UIElement tempCard = EcoLayout.row(thermometer, sliderControl, tempControlCol)
            .addClass("eco-group-frame-compact")
            .layout(l -> l.width(79).height(56).alignItems(AlignItems.CENTER));

        UIElement heatSection = EcoLayout.column(
            headerLabel("gui.neoecoae.smart_cooling.temperature_info", 79),
            tempCard
        ).layout(l -> l.width(79).gapAll(1));

        // 2. Right Card: Coolant (79px wide) with REAL LDLib2 phantom FluidSlot
        TextElement filterLabel = sizedLabel("gui.neoecoae.smart_cooling.filter_label", "eco-label-sm-center", 48, 8);

        UIElement filterArrow = new UIElement()
            .addClass("eco-coolant-filter-arrow")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(6)
                .top(6)
                .width(6)
                .height(7));
        filterArrow.setAllowHitTest(false);

        FluidSlot phantomFilter = new FluidSlot();
        phantomFilter.setAllowClickFilled(false);
        phantomFilter.setAllowClickDrained(false);
        phantomFilter.amountLabel.setDisplay(false);
        phantomFilter.setCapacity(1000);
        phantomFilter.layout(l -> l.width(18).height(18).paddingAll(1));
        phantomFilter.addChild(filterArrow);

        phantomFilter.bind(DataBindingBuilder.fluidStack(
            () -> toDisplayStack(host.markedCoolant()),
            stack -> {
                if (!host.isRemoved()) {
                    host.setMarkedCoolant(stack == null || stack.isEmpty() ? FluidResource.EMPTY : FluidResource.of(stack));
                }
            }
        ).build());
        if (player.level().isClientSide()) {
            phantomFilter.xeiPhantom();
        }

        RPCEmitter filterClickRpc = phantomFilter.addRPCEvent(RPCEventBuilder.simple(Integer.class, button -> {
            if (button == null || host.isRemoved()) {
                return;
            }
            if (button == 1) {
                host.setMarkedCoolant(FluidResource.EMPTY);
                return;
            }
            ItemStack carried = player.containerMenu.getCarried();
            if (carried.isEmpty()) {
                host.setMarkedCoolant(FluidResource.EMPTY);
                return;
            }
            var fluidCap = ItemAccess.forPlayerCursor(player, player.containerMenu).getCapability(Capabilities.Fluid.ITEM);
            if (fluidCap != null && fluidCap.size() > 0 && !fluidCap.getResource(0).isEmpty()) {
                host.setMarkedCoolant(fluidCap.getResource(0));
            }
        }));
        phantomFilter.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            if (e.button == 0 || e.button == 1) {
                filterClickRpc.send(e.button);
                e.hasHandler = true;
                e.stopImmediatePropagation();
            }
        });

        Runnable refreshFilterArrow = () -> {
            boolean empty = phantomFilter.getValue().isEmpty();
            filterArrow.layout(l -> l.display(empty ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
        };
        phantomFilter.registerValueListener(val -> refreshFilterArrow.run());
        refreshFilterArrow.run();

        phantomFilter.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            FluidStack marked = phantomFilter.getValue();
            String name = marked.isEmpty() ? "-" : marked.getHoverName().getString();
            event.hoverTooltips = HoverTooltips.create(
                Component.translatable("gui.neoecoae.smart_cooling.marked_coolant", name)
                    .withStyle(ChatFormatting.WHITE),
                Component.translatable("gui.neoecoae.smart_cooling.marked_coolant_hint")
                    .withStyle(ChatFormatting.GRAY)
            );
        });
        UIElement filterFrame = EcoLayout.row(phantomFilter).addClass("panel_border");

        TextElement usageValue = new TextElement();
        usageValue.addClass("eco-label-accent-center");
        usageValue.layout(l -> l.width(48).height(8));

        UIElement coolantLeftCol = EcoLayout.column(filterLabel, filterFrame, usageValue)
            .layout(l -> l.width(48).gapAll(3).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));

        LargeIntegratedWorkingStationBlockEntity controller = host.findController();
        LargeWorkstationInputHatchBlockEntity inHatch = controller == null ? null : controller.findInputHatch();
        FluidStacksResourceHandler tankHandler = inHatch != null
            ? inHatch.internalTank()
            : new FluidStacksResourceHandler(1, LargeWorkstationInputHatchBlockEntity.CAPACITY);
        UIElement coolantTank = EcoFluidTank.createBordered(tankHandler, 0, true, false, 20, 48, 5);

        UIElement coolantCard = EcoLayout.row(coolantLeftCol, coolantTank)
            .addClass("eco-group-frame-compact")
            .layout(l -> l.width(79).height(56).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));

        UIElement coolantSection = EcoLayout.column(
            headerLabel("gui.neoecoae.smart_cooling.coolant_info", 79),
            coolantCard
        ).layout(l -> l.width(79).gapAll(1));

        UIElement cardsRow = EcoLayout.row(heatSection, coolantSection)
            .layout(l -> l.width(162).gapColumn(4).justifyContent(AlignContent.SPACE_BETWEEN));
        root.addChild(cardsRow);

        // 3. Status Strip (162px wide)
        TextElement statusLine = new TextElement();
        statusLine.addClass("eco-label-ok");
        statusLine.layout(l -> l.width(162).height(9));
        root.addChild(statusLine);

        // 4. Player inventory (162x76)
        var playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        root.addChild(playerInv);

        // 5. Left-top AE2 Open Guide button
        root.addChild(EcoSideBar.leftButtons(List.of(EcoSideBar.createGuideButton())));

        Runnable refresh = () -> {
            currentValue.setText(Component.literal(TemperatureFormat.format(syncedCurrentKelvin, unit, diff)));
            if (!targetField.isFocused() && !draggingSlider) {
                targetField.setText(formatNumber(syncedTargetKelvin, unit, diff), false);
                sliderHandle.layout(l -> l.top(handleTop(syncedTargetKelvin, diff)));
            }
            usageValue.setText(Component.translatable("gui.neoecoae.smart_cooling.rate", syncedCirculation));
            statusLine.setText(Component.translatable(syncedEnabled
                ? "gui.neoecoae.smart_cooling.status_active"
                : "gui.neoecoae.smart_cooling.status_disabled"));
            statusLine.removeClass(syncedEnabled ? "eco-label-warn" : "eco-label-ok");
            statusLine.addClass(syncedEnabled ? "eco-label-ok" : "eco-label-warn");
            refreshFilterArrow.run();
        };
        refresh.run();

        addHiddenSync(root, DataBindingBuilder.boolS2C(host::isEnabled).build(), v -> {
            syncedEnabled = Boolean.TRUE.equals(v);
            refresh.run();
        });
        addHiddenSync(root, DataBindingBuilder.floatValS2C(() -> (float) readCurrentKelvin()).build(), v -> {
            if (v != null) {
                syncedCurrentKelvin = v;
                refresh.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.floatValS2C(() -> (float) host.targetKelvin()).build(), v -> {
            if (v != null) {
                syncedTargetKelvin = v;
                refresh.run();
            }
        });
        addHiddenSync(root, DataBindingBuilder.intValS2C(host::circulation).build(), v -> {
            if (v != null) {
                syncedCirculation = v;
                refresh.run();
            }
        });

        return root;
    }

    private double readCurrentKelvin() {
        LargeIntegratedWorkingStationBlockEntity controller = host.findController();
        return controller == null ? WorkstationThermal.MIN_TEMPERATURE : controller.thermalState().temperature();
    }

    private static FluidStack toDisplayStack(FluidResource resource) {
        return resource.isEmpty() ? FluidStack.EMPTY : resource.toStack(1000);
    }

    private static Button stepButton(String label, int sign, RPCEmitter adjust) {
        Button btn = EcoSideBar.createTextButton(Component.literal(label), 21, 11);
        btn.setOnClick(e -> adjust.send((double) (sign * (e.isShiftDown() ? 10 : 1))));
        return btn;
    }

    private static TextElement headerLabel(String key, int width) {
        TextElement t = new TextElement();
        t.setText(key, true);
        t.addClass("eco-label-sm");
        t.layout(l -> l.width(width).height(8));
        return t;
    }

    private static TextElement sizedLabel(String key, String cssClass, int width, int height) {
        TextElement t = new TextElement();
        t.setText(key, true);
        t.addClass(cssClass);
        t.layout(l -> l.width(width).height(height));
        return t;
    }

    private static int handleTop(double kelvin, ThermalDifficulty diff) {
        double min = WorkstationThermal.MIN_TEMPERATURE;
        double max = WorkstationThermal.overheatTemperature(diff);
        double fraction = Math.clamp((max - kelvin) / Math.max(1.0, max - min), 0.0, 1.0);
        return (int) Math.round(SLIDER_TRAVEL * fraction);
    }

    private static double kelvinFromSliderY(double top, ThermalDifficulty diff) {
        double min = WorkstationThermal.MIN_TEMPERATURE;
        double max = WorkstationThermal.overheatTemperature(diff);
        double fraction = Math.clamp(top / SLIDER_TRAVEL, 0.0, 1.0);
        return Math.clamp(Math.round(max - fraction * (max - min)), min, max);
    }

    private static String formatNumber(double kelvin, TemperatureUnit unit, ThermalDifficulty diff) {
        double val = switch (unit) {
            case KELVIN -> kelvin;
            case CELSIUS -> kelvin - 273.15;
            case FAHRENHEIT -> (kelvin - 273.15) * 9.0 / 5.0 + 32.0;
            case PERCENT -> WorkstationThermal.toPercent(kelvin, diff);
        };
        return String.format(Locale.ROOT, "%.1f", val);
    }

    private static double toKelvin(double displayed, TemperatureUnit unit, ThermalDifficulty diff) {
        return switch (unit) {
            case KELVIN -> displayed;
            case CELSIUS -> displayed + 273.15;
            case FAHRENHEIT -> (displayed - 32.0) * 5.0 / 9.0 + 273.15;
            case PERCENT -> WorkstationThermal.fromPercent(displayed, diff);
        };
    }

    private static <T> void addHiddenSync(
        UIElement parent,
        IBinding<T> binding,
        Consumer<T> listener
    ) {
        BindableValue<T> node = new BindableValue<>(null);
        node.bind(binding);
        node.registerValueListener(listener);
        node.setDisplay(false);
        parent.addChild(node);
    }
}
