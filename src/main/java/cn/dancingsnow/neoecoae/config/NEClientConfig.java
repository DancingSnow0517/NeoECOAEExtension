package cn.dancingsnow.neoecoae.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Pure client-side display preferences; never read by server gameplay logic.
 */
public final class NEClientConfig {
    public enum TemperatureUnit {
        KELVIN,
        CELSIUS,
        FAHRENHEIT,
        PERCENT;

        public TemperatureUnit next() {
            TemperatureUnit[] values = values();
            return values[(ordinal() + 1) % values.length];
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

    private NEClientConfig() {
    }

    public static TemperatureUnit temperatureUnit() {
        return SPEC.isLoaded() ? WORKSTATION_TEMPERATURE_UNIT.get() : WORKSTATION_TEMPERATURE_UNIT.getDefault();
    }

    public static boolean craftingGraphDarkTheme() {
        return SPEC.isLoaded() ? CRAFTING_GRAPH_DARK_THEME.get() : CRAFTING_GRAPH_DARK_THEME.getDefault();
    }
}
