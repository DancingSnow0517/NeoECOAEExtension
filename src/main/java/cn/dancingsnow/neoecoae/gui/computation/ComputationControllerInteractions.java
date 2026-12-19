package cn.dancingsnow.neoecoae.gui.computation;

import appeng.api.config.CpuSelectionMode;
import appeng.core.definitions.AEParts;
import appeng.core.localization.ButtonToolTips;
import cn.dancingsnow.neoecoae.gui.common.HostElements;
import cn.dancingsnow.neoecoae.gui.common.HostSideButtonBar;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingListCard;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingTooltipCard;
import cn.dancingsnow.neoecoae.gui.theme.AETextures;
import cn.dancingsnow.neoecoae.gui.theme.ECOIcon;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.bindings.impl.DataBindingBuilder;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.texture.IGuiTexture;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.texture.ItemStackTexture;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.texture.SpriteTexture;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.UIElement;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.BindableValue;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.Button;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.HoverTooltips;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.UIEvents;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** CPU selection and network-frequency controls for the computation controller. */
final class ComputationControllerInteractions {
    private static final int CPU_MODE_BUTTON_SIZE = 18;

    private ComputationControllerInteractions() {}
    public static Button createCpuSelectionButton(ComputationControllerUI.Config config) {
        Button button = HostSideButtonBar.createButton().noText();
        button.addClass("eco-host-cpu-mode-button");
        button.layout(layout -> layout.width(CPU_MODE_BUTTON_SIZE).height(CPU_MODE_BUTTON_SIZE));

        UIElement icon = new UIElement().style(style ->
            style.backgroundTexture(cpuSelectionModeIcon(config.cpuSelectionMode().get())));
        button.addChild(icon);
        button.setOnServerClick(event -> {
            if (event.button == 0) config.adjustCpuSelectionMode().accept(1);
            else if (event.button == 1) config.adjustCpuSelectionMode().accept(-1);
        });

        BindableValue<Integer> syncedMode = new BindableValue<>(config.cpuSelectionMode().get().ordinal());
        syncedMode.bind(DataBindingBuilder.intValS2C(() -> config.cpuSelectionMode().get().ordinal()).build());
        syncedMode.registerValueListener(value -> icon.style(style ->
            style.backgroundTexture(cpuSelectionModeIcon(cpuSelectionModeFromOrdinal(value)))));
        syncedMode.setDisplay(false);
        button.addChild(syncedMode);
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            CpuSelectionMode mode = cpuSelectionModeFromOrdinal(syncedMode.getValue());
            event.hoverTooltips = new HoverTooltips(List.of(
                    ButtonToolTips.CpuSelectionMode.text(),
                    cpuSelectionModeTooltip(mode)), null, null, null);
        });
        return button;
    }

    public static Button createNetworkFrequencyButton(ComputationControllerUI.Config config) {
        Button button = HostSideButtonBar.createButton()
                .noText()
                .addPreIcon(AETextures.icon(ECOIcon.SCHEDULING_ROUND_ROBIN))
                .setOnServerClick(event -> {
                    if (event.button == 0) config.adjustNetworkFrequency().accept(1);
                    else if (event.button == 1) config.adjustNetworkFrequency().accept(-1);
                });
        button.addClass("eco-host-network-frequency-button");
        button.layout(layout -> layout.width(CPU_MODE_BUTTON_SIZE).height(CPU_MODE_BUTTON_SIZE));

        BindableValue<Component> syncedTooltip = new BindableValue<>(HostElements.networkFrequencyTooltip(config.networkFrequency().getAsInt()));
        syncedTooltip.bind(DataBindingBuilder.componentS2C(() -> HostElements.networkFrequencyTooltip(config.networkFrequency().getAsInt())).build());
        syncedTooltip.setDisplay(false);
        button.addChild(syncedTooltip);
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event ->
                event.hoverTooltips = HoverTooltips.empty().append(syncedTooltip.getValue()));
        return button;
    }

    private static IGuiTexture cpuSelectionModeIcon(CpuSelectionMode mode) {
        return switch (mode) {
            case ANY -> AETextures.icon(ECOIcon.CRAFT_HAMMER);
            case PLAYER_ONLY -> new ItemStackTexture(new ItemStack(AEParts.TERMINAL));
            case MACHINE_ONLY -> new ItemStackTexture(new ItemStack(AEParts.EXPORT_BUS));
        };
    }

    static Button createSmartDoublingButton(ComputationControllerUI.Config config) {
        Button button = HostSideButtonBar.createButton().noText();
        button.setId("computation-smart-doubling");
        UIElement icon = new UIElement().style(style ->
            style.backgroundTexture(smartDoublingIcon(config.smartDoublingEnabled().getAsBoolean())));
        icon.setId("computation-smart-doubling-icon");
        button.addChild(icon);
        BindableValue<Boolean> synced = new BindableValue<>(config.smartDoublingEnabled().getAsBoolean());
        synced.bind(DataBindingBuilder.boolS2C(config.smartDoublingEnabled()::getAsBoolean).build());
        synced.registerValueListener(value -> icon.style(style ->
            style.backgroundTexture(smartDoublingIcon(Boolean.TRUE.equals(value)))));
        synced.setDisplay(false);
        button.addChild(synced);

        var parallel = new BindableValue<Integer>(config.parallelCount().getAsInt());
        parallel.bind(DataBindingBuilder.intValS2C(config.parallelCount()::getAsInt).build());
        parallel.setDisplay(false);
        button.addChild(parallel);
        button.setOnServerClick(event -> config.toggleSmartDoubling().run());
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            var card = smartDoublingCard(Boolean.TRUE.equals(synced.getValue()), Math.max(1, parallel.getValue()));
            event.hoverTooltips = CraftingListCard.hover(card.build());
        });
        return button;
    }

    private static CraftingListCard.Builder smartDoublingCard(boolean enabled, int parallelism) {
        String key = "gui.neoecoae.computation.ui.switch.smart_doubling.";
        return CraftingListCard.builder()
            .header(CraftingListCard.Glyph.BOLT, Component.translatable("gui.neoecoae.crafting.smart_doubling"),
                Component.translatable("gui.neoecoae.computation.ui.switch." + (enabled ? "on" : "off")),
                enabled ? CraftingTooltipCard.OK : CraftingTooltipCard.MUTED)
            .row(null, CraftingTooltipCard.MUTED, Component.translatable(key + "limit"),
                Component.translatable(key + "limit_value", CraftingTooltipCard.group(parallelism)),
                CraftingTooltipCard.PRIMARY)
            .hint(null, Component.translatable(key + "limit_note"))
            .divider()
            .banner(CraftingListCard.Glyph.WARNING, Component.translatable(key + "blocking"),
                Component.translatable(key + "blocking_note"), CraftingTooltipCard.WARN, CraftingListCard.WARN_BACKGROUND);
    }

    private static IGuiTexture smartDoublingIcon(boolean enabled) {
        return SpriteTexture.of(new ResourceLocation("neoecoae",
            "textures/gui/computation/eco_batching" + (enabled ? "" : "_off") + ".png"));
    }

    static Component cpuSelectionModeTooltip(CpuSelectionMode mode) {
        return switch (mode) {
            case ANY -> ButtonToolTips.CpuSelectionModeAny.text();
            case PLAYER_ONLY -> ButtonToolTips.CpuSelectionModePlayersOnly.text();
            case MACHINE_ONLY -> ButtonToolTips.CpuSelectionModeAutomationOnly.text();
        };
    }

    private static CpuSelectionMode cpuSelectionModeFromOrdinal(Integer ordinal) {
        CpuSelectionMode[] values = CpuSelectionMode.values();
        int index = ordinal == null ? CpuSelectionMode.ANY.ordinal() : ordinal;
        return index < 0 || index >= values.length ? CpuSelectionMode.ANY : values[index];
    }

}
