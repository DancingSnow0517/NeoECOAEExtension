package cn.dancingsnow.neoecoae.config;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/**
 * Pure client-side display preferences; never read by server gameplay logic.
 */
public final class NEClientConfig {
    public enum TemperatureUnit implements TranslatableEnum {
        KELVIN,
        CELSIUS,
        FAHRENHEIT,
        PERCENT;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("neoecoae.configuration.temperature_unit." + name().toLowerCase(Locale.ROOT));
        }

        public TemperatureUnit next() {
            TemperatureUnit[] values = values();
            return values[(ordinal() + 1) % values.length];
        }

        public String symbol() {
            return switch (this) {
                case KELVIN -> "K";
                case CELSIUS -> "°C";
                case FAHRENHEIT -> "°F";
                case PERCENT -> "%";
            };
        }

        public String iconClass() {
            return switch (this) {
                case KELVIN -> "eco-icon-temp-k";
                case CELSIUS -> "eco-icon-temp-c";
                case FAHRENHEIT -> "eco-icon-temp-f";
                case PERCENT -> "eco-icon-temp-pct";
            };
        }
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.EnumValue<TemperatureUnit> WORKSTATION_TEMPERATURE_UNIT = BUILDER
        .comment("Display unit for large workstation and smart cooling temperatures.")
        .defineEnum("workstationTemperatureUnit", TemperatureUnit.KELVIN);

    public static final ModConfigSpec.BooleanValue CRAFTING_GRAPH_DARK_THEME = BUILDER
        .comment("Use dark theme for the ECO crafting graph screen.")
        .define("craftingGraphDarkTheme", true);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> UI_FONT_FAMILIES = BUILDER
        .comment(
            "Ordered list of system font families used by ECO's AnvilLib SDF font pipeline.",
            "Leave empty to follow AnvilLib Font's global font setting."
        )
        .defineListAllowEmpty(
            "uiFontFamilies",
            List::of,
            () -> "",
            value -> value instanceof String s && !s.isBlank()
        );

    public static final ModConfigSpec SPEC = BUILDER.build();
    private static volatile TemperatureUnit fallbackUnit = TemperatureUnit.KELVIN;
    private static volatile List<String> fallbackFontFamilies = List.of();

    private NEClientConfig() {
    }

    public static TemperatureUnit temperatureUnit() {
        return SPEC.isLoaded() ? WORKSTATION_TEMPERATURE_UNIT.get() : fallbackUnit;
    }

    public static void setTemperatureUnit(TemperatureUnit unit) {
        fallbackUnit = unit;
        if (SPEC.isLoaded()) {
            WORKSTATION_TEMPERATURE_UNIT.set(unit);
            SPEC.save();
        }
    }

    public static boolean craftingGraphDarkTheme() {
        return SPEC.isLoaded() ? CRAFTING_GRAPH_DARK_THEME.get() : CRAFTING_GRAPH_DARK_THEME.getDefault();
    }

    public static List<String> uiFontFamilies() {
        List<? extends String> raw = SPEC.isLoaded() ? UI_FONT_FAMILIES.get() : fallbackFontFamilies;
        return sanitizeFontFamilies(raw);
    }

    public static void setUiFontFamilies(List<String> families) {
        List<String> sanitized = sanitizeFontFamilies(families);
        fallbackFontFamilies = sanitized;
        if (SPEC.isLoaded()) {
            UI_FONT_FAMILIES.set(new ArrayList<>(sanitized));
            SPEC.save();
        }
    }

    public static List<String> sanitizeFontFamilies(List<? extends String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (String entry : raw) {
            if (entry != null) {
                String trimmed = entry.trim();
                if (!trimmed.isEmpty()) {
                    seen.add(trimmed);
                }
            }
        }
        return seen.isEmpty() ? List.of() : List.copyOf(seen);
    }
}
