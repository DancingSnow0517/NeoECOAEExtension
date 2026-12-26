package cn.dancingsnow.neoecoae.util;

import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import java.util.Locale;

/**
 * Pure formatting and unit conversion helper for workstation temperatures (internal unit is always Kelvin).
 */
public final class TemperatureFormat {
    private TemperatureFormat() {
    }

    public static double fromKelvin(double kelvin, TemperatureUnit unit, ThermalDifficulty difficulty) {
        return switch (unit) {
            case KELVIN -> kelvin;
            case CELSIUS -> kelvin - WorkstationThermal.ZERO_CELSIUS;
            case FAHRENHEIT -> (kelvin - WorkstationThermal.ZERO_CELSIUS) * 9.0 / 5.0 + 32.0;
            case PERCENT -> WorkstationThermal.toPercent(kelvin, difficulty);
        };
    }

    public static double toKelvin(double value, TemperatureUnit unit, ThermalDifficulty difficulty) {
        return switch (unit) {
            case KELVIN -> value;
            case CELSIUS -> value + WorkstationThermal.ZERO_CELSIUS;
            case FAHRENHEIT -> (value - 32.0) * 5.0 / 9.0 + WorkstationThermal.ZERO_CELSIUS;
            case PERCENT -> WorkstationThermal.fromPercent(value, difficulty);
        };
    }

    public static String format(double kelvin, TemperatureUnit unit, ThermalDifficulty difficulty) {
        double v = fromKelvin(kelvin, unit, difficulty);
        return switch (unit) {
            case KELVIN -> String.format(Locale.ROOT, "%.1f K", v);
            case CELSIUS -> String.format(Locale.ROOT, "%.1f °C", v);
            case FAHRENHEIT -> String.format(Locale.ROOT, "%.1f °F", v);
            case PERCENT -> String.format(Locale.ROOT, "%.1f%%", v);
        };
    }
}
