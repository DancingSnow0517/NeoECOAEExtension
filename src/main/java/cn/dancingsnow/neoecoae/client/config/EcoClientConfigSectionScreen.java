package cn.dancingsnow.neoecoae.client.config;

import cn.dancingsnow.neoecoae.config.NEClientConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jspecify.annotations.Nullable;

/**
 * Custom {@link ConfigurationScreen.ConfigurationSectionScreen} for {@code neoeco/client.toml}
 * replacing the default plain-text list editor for {@code uiFontFamilies} with a searchable
 * system-font picker and live SDF preview screen.
 */
public final class EcoClientConfigSectionScreen extends ConfigurationScreen.ConfigurationSectionScreen {
    private static final String UI_FONT_FAMILIES_KEY = "uiFontFamilies";

    public EcoClientConfigSectionScreen(
        Screen parent,
        ModConfig.Type type,
        ModConfig modConfig,
        Component title
    ) {
        super(parent, type, modConfig, title);
    }

    @Override
    @SuppressWarnings("unchecked")
    protected <T> @Nullable Element createList(
        String key,
        ModConfigSpec.ListValueSpec spec,
        ModConfigSpec.ConfigValue<List<T>> valueList
    ) {
        if (!UI_FONT_FAMILIES_KEY.equals(key)) {
            return super.createList(key, spec, valueList);
        }
        ModConfigSpec.ConfigValue<List<String>> stringListValue =
            (ModConfigSpec.ConfigValue<List<String>>) (ModConfigSpec.ConfigValue<?>) valueList;

        Button[] buttonHolder = new Button[1];
        Button editButton = Button.builder(
                buttonLabel(readStringList(stringListValue)),
                btn -> openFontPicker(key, stringListValue, buttonHolder[0])
            )
            .tooltip(Tooltip.create(getTooltipComponent(key, null)))
            .build();
        buttonHolder[0] = editButton;

        return new Element(
            getTranslationComponent(key),
            getTooltipComponent(key, null),
            editButton,
            false
        );
    }

    private void openFontPicker(
        String key,
        ModConfigSpec.ConfigValue<List<String>> valueList,
        Button editButton
    ) {
        List<String> previous = readStringList(valueList);
        this.minecraft.gui.setScreen(new EcoFontFamilyListScreen(
            this,
            getTranslationComponent(key),
            previous,
            updated -> {
                List<String> sanitized = NEClientConfig.sanitizeFontFamilies(updated);
                if (!sanitized.equals(previous)) {
                    undoManager.add(
                        val -> applyListValue(key, valueList, editButton, val),
                        sanitized,
                        val -> applyListValue(key, valueList, editButton, val),
                        previous
                    );
                }
            }
        ));
    }

    private void applyListValue(
        String key,
        ModConfigSpec.ConfigValue<List<String>> valueList,
        Button editButton,
        List<String> families
    ) {
        valueList.set(new ArrayList<>(families));
        editButton.setMessage(buttonLabel(families));
        onChanged(key);
    }

    private static List<String> readStringList(ModConfigSpec.ConfigValue<List<String>> valueList) {
        List<? extends String> raw = valueList.get();
        return NEClientConfig.sanitizeFontFamilies(raw);
    }

    private static Component buttonLabel(List<String> families) {
        if (families.isEmpty()) {
            return Component.translatable("gui.neoecoae.config.font.button_default");
        }
        return Component.translatable("gui.neoecoae.config.font.button_count", families.size());
    }
}
