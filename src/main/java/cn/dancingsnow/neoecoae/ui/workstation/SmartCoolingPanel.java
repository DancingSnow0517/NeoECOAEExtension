package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.stacks.AEFluidKey;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationSmartCoolingBlockEntity;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoFluidTank;
import cn.dancingsnow.neoecoae.ui.kit.EcoGauge;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.util.TemperatureFormat;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import org.jspecify.annotations.Nullable;

/**
 * Component-composed LDLib2 panel for the Large Workstation Smart Cooling Controller,
 * matching the 176px dual-card layout (Heat + Coolant with real LDLib2 phantom {@link FluidSlot} + Status + Inventory).
 */
public final class SmartCoolingPanel {
    private static final int HANDLE_HEIGHT = 9;
    private static final int SLIDER_TRAVEL = 48 - HANDLE_HEIGHT;

    private final @Nullable LargeWorkstationSmartCoolingBlockEntity host;
    private double currentKelvin;
    private double previewTargetKelvin;
    private FluidResource previewMarkedCoolant = FluidResource.EMPTY;
    private FluidStack previewTankFluid = FluidStack.EMPTY;
    private int previewCirculation;
    private boolean previewEnabled = true;
    private boolean draggingSlider;

    private SmartCoolingPanel(LargeWorkstationSmartCoolingBlockEntity host) {
        this.host = host;
        this.currentKelvin = readCurrentKelvin();
    }

    private SmartCoolingPanel(
        double initialKelvin,
        double targetKelvin,
        FluidStack previewTankFluid,
        int circulation,
        boolean enabled
    ) {
        this.host = null;
        this.currentKelvin = initialKelvin;
        this.previewTargetKelvin = targetKelvin;
        this.previewTankFluid = previewTankFluid;
        this.previewMarkedCoolant = previewTankFluid.isEmpty() ? FluidResource.EMPTY : FluidResource.of(previewTankFluid);
        this.previewCirculation = circulation;
        this.previewEnabled = enabled;
    }

    public static ModularUI create(LargeWorkstationSmartCoolingBlockEntity host, Player player) {
        return EcoModularUI.create(new SmartCoolingPanel(host).buildRoot(player), player);
    }

    /**
     * Builds a live, interactive preview of the Smart Cooling Controller UI without a block entity
     * (used by the GuideME {@code <ModularUI>} extension).
     */
    public static UIElement createPreviewRoot(
        double initialKelvin,
        double targetKelvin,
        FluidStack previewTankFluid,
        int circulation,
        boolean enabled
    ) {
        return new SmartCoolingPanel(initialKelvin, targetKelvin, previewTankFluid, circulation, enabled).buildRoot(null);
    }

    private UIElement buildRoot(@Nullable Player player) {
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.gapAll(3));
        root.setOverflowVisible(true);

        ThermalDifficulty diff = WorkstationThermal.activeDifficulty();
        Runnable[] refreshRef = new Runnable[1];

        DoubleConsumer onAssignTarget;
        if (host != null) {
            RPCEmitter assignTarget = root.addRPCEvent(RPCEventBuilder.simple(Double.class, kelvin -> {
                if (kelvin != null && !host.isRemoved()) {
                    host.setTargetKelvin(kelvin);
                }
            }));
            onAssignTarget = assignTarget::send;
        } else {
            onAssignTarget = kelvin -> {
                previewTargetKelvin = Math.clamp(
                    kelvin,
                    WorkstationThermal.MIN_TEMPERATURE,
                    WorkstationThermal.maxTargetTemperature(diff)
                );
                if (refreshRef[0] != null) refreshRef[0].run();
            };
        }

        // 1. Left Card: Heat (79px wide) with tight 1px header-to-card spacing
        UIElement thermometer = EcoGauge.thermometerRich(
            () -> WorkstationThermal.temperatureEnabled(diff)
                ? WorkstationThermal.toPercent(readCurrentKelvin(), diff) / 100.0
                : 0.0,
            () -> {
                TemperatureUnit liveUnit = NEClientConfig.temperatureUnit();
                double ratio = WorkstationThermal.temperatureEnabled(diff)
                    ? Math.clamp(WorkstationThermal.toPercent(currentKelvin, diff) / 100.0D, 0.0D, 1.0D)
                    : 0.0D;
                return EcoTooltip.builder()
                    .header(
                        Component.translatable("gui.neoecoae.large_workstation.thermal_short"),
                        Badge.info(Component.literal(liveUnit.symbol()))
                    )
                    .progressBar(ratio, ratio >= 0.65D ? 0xFFFFB85C : 0xFF56C9FF, ratio >= 0.65D ? 0xFFD96E24 : 0xFF2874DB)
                    .divider()
                    .kv(
                        Component.translatable("gui.neoecoae.smart_cooling.current_label"),
                        TemperatureFormat.format(currentKelvin, liveUnit, diff),
                        EcoTooltip.COLOR_CYAN
                    )
                    .kv(
                        Component.translatable("gui.neoecoae.smart_cooling.target_label"),
                        TemperatureFormat.format(readTargetKelvin(), liveUnit, diff),
                        EcoTooltip.COLOR_VALUE
                    )
                    .toHoverTooltips();
            }
        );

        UIElement sliderHandle = new UIElement()
            .addClass("eco-slider-handle-normal")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(handleTop(readTargetKelvin(), diff))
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

        TextElement currentLabel = sizedLabel("gui.neoecoae.smart_cooling.current_label", "eco-label-xxs", 44, 6);
        TextElement currentValue = new TextElement();
        currentValue.addClass("eco-label-xxs-accent");
        currentValue.layout(l -> l.width(44).height(7));
        currentValue.setOverflowVisible(false);

        TextElement targetLabel = sizedLabel("gui.neoecoae.smart_cooling.target_label", "eco-label-xxs", 44, 6);
        TextField targetField = new TextField();
        targetField.addClass("eco-text-field");
        targetField.setTextRegexValidator("-?\\d{0,4}(\\.\\d{0,2})?");
        targetField.setText(formatNumber(readTargetKelvin(), NEClientConfig.temperatureUnit(), diff), false);
        targetField.layout(l -> l.width(44).height(12));
        targetField.setTextResponder(raw -> {
            try {
                double parsed = Double.parseDouble(raw);
                double kelvin = TemperatureFormat.toKelvin(parsed, NEClientConfig.temperatureUnit(), diff);
                sliderHandle.layout(l -> l.top(handleTop(kelvin, diff)));
                onAssignTarget.accept(kelvin);
            } catch (NumberFormatException ignored) {
                // Keep partial edits local.
            }
        });

        DoubleConsumer stepInDisplayUnit = step -> {
            TemperatureUnit liveUnit = NEClientConfig.temperatureUnit();
            double displayed = TemperatureFormat.fromKelvin(readTargetKelvin(), liveUnit, diff);
            double nextKelvin = Math.clamp(
                TemperatureFormat.toKelvin(displayed + step, liveUnit, diff),
                WorkstationThermal.MIN_TEMPERATURE,
                WorkstationThermal.maxTargetTemperature(diff)
            );
            sliderHandle.layout(l -> l.top(handleTop(nextKelvin, diff)));
            targetField.setText(formatNumber(nextKelvin, liveUnit, diff), false);
            onAssignTarget.accept(nextKelvin);
        };
        Button decBtn = stepButton("-", -1, stepInDisplayUnit);
        Button incBtn = stepButton("+", 1, stepInDisplayUnit);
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
            sliderHandle.layout(l -> l.top(handleTop(kelvin, diff)));
            targetField.setText(formatNumber(kelvin, NEClientConfig.temperatureUnit(), diff), false);
            onAssignTarget.accept(kelvin);
            if (sliderControl.getModularUI() != null) {
                sliderControl.getModularUI().getDragHandler().startDrag(sliderControl, null, sliderControl);
            }
            e.hasHandler = true;
            e.stopImmediatePropagation();
        });
        sliderControl.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> {
            double localY = e.y - sliderControl.getPositionY() - HANDLE_HEIGHT / 2.0;
            double kelvin = kelvinFromSliderY(localY, diff);
            sliderHandle.layout(l -> l.top(handleTop(kelvin, diff)));
            targetField.setText(formatNumber(kelvin, NEClientConfig.temperatureUnit(), diff), false);
            onAssignTarget.accept(kelvin);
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

        // 2. Right Card: Coolant (79px wide) with reusable fluid-only EcoFilterSlot
        TextElement filterLabel = sizedLabel("gui.neoecoae.smart_cooling.filter_label", "eco-label-xxs-center", 48, 6);

        UIElement filterArrow = new UIElement()
            .addClass("eco-coolant-filter-arrow")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(6)
                .top(6)
                .width(6)
                .height(7));

        EcoFilterSlot coolantFilter = EcoFilterSlot.fluidOnly(
            player,
            () -> readMarkedCoolant().isEmpty() ? null : AEFluidKey.of(readMarkedCoolant()),
            key -> {
                if (host != null) {
                    host.setMarkedCoolant(key == null ? FluidResource.EMPTY : key.toResource());
                } else {
                    previewMarkedCoolant = key == null ? FluidResource.EMPTY : key.toResource();
                }
            },
            () -> host == null || !host.isRemoved(),
            "eco-coolant-filter-slot",
            filterArrow,
            () -> {
                FluidResource marked = readMarkedCoolant();
                String name = marked.isEmpty() ? "-" : marked.toStack(1000).getHoverName().getString();
                return HoverTooltips.create(
                    Component.translatable("gui.neoecoae.smart_cooling.marked_coolant", name)
                        .withStyle(ChatFormatting.WHITE),
                    Component.translatable("gui.neoecoae.smart_cooling.marked_coolant_hint")
                        .withStyle(ChatFormatting.GRAY)
                );
            }
        );
        UIElement filterFrame = EcoLayout.row(coolantFilter.element()).addClass("panel_border");

        TextElement usageValue = new TextElement();
        usageValue.addClass("eco-label-xxs-accent-center");
        usageValue.layout(l -> l.width(48).height(7));
        usageValue.setOverflowVisible(false);

        UIElement coolantLeftCol = EcoLayout.column(filterLabel, filterFrame, usageValue)
            .layout(l -> l.width(48).gapAll(3).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));

        FluidStacksResourceHandler tankHandler;
        if (host != null) {
            LargeIntegratedWorkingStationBlockEntity controller = host.findController();
            LargeWorkstationInputHatchBlockEntity inHatch = controller == null ? null : controller.findInputHatch();
            tankHandler = inHatch != null
                ? inHatch.internalTank()
                : new FluidStacksResourceHandler(1, LargeWorkstationInputHatchBlockEntity.CAPACITY);
        } else {
            tankHandler = new FluidStacksResourceHandler(1, LargeWorkstationInputHatchBlockEntity.CAPACITY);
            if (!previewTankFluid.isEmpty()) {
                tankHandler.set(0, FluidResource.of(previewTankFluid), previewTankFluid.getAmount());
            }
        }
        UIElement coolantTank = EcoFluidTank.createBordered(tankHandler, 0, host != null, false, 20, 48, 5);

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
        statusLine.setOverflowVisible(false);
        root.addChild(statusLine);

        // 4. Player inventory (162x76)
        var playerInv = EcoPlayerInventory.createPlayerInventory(player != null ? player.getInventory() : null, null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        root.addChild(playerInv);

        Runnable refresh = () -> {
            TemperatureUnit liveUnit = NEClientConfig.temperatureUnit();
            boolean enabled = host != null ? host.isEnabled() : previewEnabled;
            double targetKelvin = readTargetKelvin();
            int circulation = host != null ? host.circulation() : previewCirculation;
            currentValue.setText(Component.literal(TemperatureFormat.format(currentKelvin, liveUnit, diff)));
            if (!targetField.isFocused() && !draggingSlider) {
                targetField.setText(formatNumber(targetKelvin, liveUnit, diff), false);
                sliderHandle.layout(l -> l.top(handleTop(targetKelvin, diff)));
            }
            usageValue.setText(Component.translatable("gui.neoecoae.smart_cooling.rate", circulation));
            statusLine.setText(Component.translatable(enabled
                ? "gui.neoecoae.smart_cooling.status_active"
                : "gui.neoecoae.smart_cooling.status_disabled"));
            statusLine.removeClass(enabled ? "eco-label-warn" : "eco-label-ok");
            statusLine.addClass(enabled ? "eco-label-ok" : "eco-label-warn");
            coolantFilter.refresh();
        };
        refreshRef[0] = refresh;

        // 5. Left-top AE2 Open Guide + Temperature Unit toggle rail
        Button guideBtn = player != null
            ? EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/large_integrated_working_station.md")
            : EcoSideBar.createGuideButton();
        Button tempUnitBtn = buildTempUnitButton(() -> {
            targetField.setText(formatNumber(readTargetKelvin(), NEClientConfig.temperatureUnit(), diff), false);
            refresh.run();
        });
        root.addChild(EcoSideBar.leftButtons(List.of(guideBtn, tempUnitBtn)));

        refresh.run();

        if (host != null && player != null) {
            // Sync high-frequency temperature only while this screen is open
            BindableValue<Double> tempSync = new BindableValue<>(currentKelvin);
            tempSync.bind(DataBindingBuilder.doubleValS2C(this::readCurrentKelvin).build());
            tempSync.registerValueListener(v -> {
                if (v != null) {
                    currentKelvin = v;
                    refresh.run();
                }
            });
            tempSync.setDisplay(false);
            root.addChild(tempSync);

            if (player.level().isClientSide()) {
                root.addEventListener(UIEvents.TICK, e -> refresh.run());
            }
        }

        return root;
    }

    private double readCurrentKelvin() {
        if (host == null) {
            return currentKelvin;
        }
        LargeIntegratedWorkingStationBlockEntity controller = host.findController();
        return controller == null ? WorkstationThermal.MIN_TEMPERATURE : controller.thermalState().temperature();
    }

    private double readTargetKelvin() {
        return host != null ? host.targetKelvin() : previewTargetKelvin;
    }

    private FluidResource readMarkedCoolant() {
        return host != null ? host.markedCoolant() : previewMarkedCoolant;
    }

    private static Button stepButton(String label, int sign, DoubleConsumer adjust) {
        Button btn = EcoSideBar.createTextButton(Component.literal(label), 21, 11);
        btn.setOnClick(e -> adjust.accept((double) (sign * (e.isShiftDown() ? 10 : 1))));
        return btn;
    }

    private static TextElement headerLabel(String key, int width) {
        TextElement t = new TextElement();
        t.setText(key, true);
        t.addClass("eco-label-xxs");
        t.layout(l -> l.width(width).height(6));
        t.setOverflowVisible(false);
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

    private static Button buildTempUnitButton(Runnable onUnitChanged) {
        TemperatureUnit initial = NEClientConfig.temperatureUnit();
        Button button = EcoSideBar.createIconButton(initial.iconClass());
        UIElement icon = EcoSideBar.iconChild(button);
        TemperatureUnit[] displayed = {initial};
        Runnable syncIcon = () -> {
            TemperatureUnit current = NEClientConfig.temperatureUnit();
            if (displayed[0] != current) {
                icon.removeClass(displayed[0].iconClass());
                icon.addClass(current.iconClass());
                displayed[0] = current;
            }
        };
        button.setOnClick(e -> {
            TemperatureUnit next = NEClientConfig.temperatureUnit().next();
            NEClientConfig.setTemperatureUnit(next);
            syncIcon.run();
            onUnitChanged.run();
        });
        button.addEventListener(UIEvents.TICK, e -> syncIcon.run());
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.large_workstation.temp_unit").withStyle(ChatFormatting.WHITE),
            Component.literal(NEClientConfig.temperatureUnit().symbol()).withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private static String formatNumber(double kelvin, TemperatureUnit unit, ThermalDifficulty diff) {
        return String.format(Locale.ROOT, "%.1f", TemperatureFormat.fromKelvin(kelvin, unit, diff));
    }
}
