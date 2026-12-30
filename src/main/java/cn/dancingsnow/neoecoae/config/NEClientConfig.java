package cn.dancingsnow.neoecoae.config;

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

    public static final ModConfigSpec SPEC = BUILDER.build();
    private static volatile TemperatureUnit fallbackUnit = TemperatureUnit.KELVIN;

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
}
