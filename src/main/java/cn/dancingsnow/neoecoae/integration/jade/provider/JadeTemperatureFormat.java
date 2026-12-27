package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import java.util.Locale;

/**
 * Formats Kelvin temperatures for Jade tooltips according to the client's {@link NEClientConfig#temperatureUnit()}.
 */
final class JadeTemperatureFormat {
    private JadeTemperatureFormat() {
    }

    static String format(double kelvin) {
        TemperatureUnit unit = NEClientConfig.temperatureUnit();
        return switch (unit) {
            case KELVIN -> String.format(Locale.ROOT, "%.1f K", kelvin);
            case CELSIUS -> String.format(Locale.ROOT, "%.1f °C", kelvin - WorkstationThermal.ZERO_CELSIUS);
            case FAHRENHEIT -> String.format(
                Locale.ROOT,
                "%.1f °F",
                (kelvin - WorkstationThermal.ZERO_CELSIUS) * 9.0D / 5.0D + 32.0D
            );
            case PERCENT -> String.format(
                Locale.ROOT,
                "%.1f%%",
                WorkstationThermal.toPercent(kelvin, WorkstationThermal.activeDifficulty())
            );
        };
    }
}
