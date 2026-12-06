package cn.dancingsnow.neoecoae.gui.workstation;

import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermal;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import net.minecraft.network.chat.Component;

/** Display-only conversion of the workstation's kelvin temperatures; gameplay always runs in kelvin. */
public enum WorkstationTemperatureUnit {
    KELVIN(" K"),
    CELSIUS(" °C"),
    FAHRENHEIT(" °F"),
    PERCENT("%");

    private final String suffix;

    WorkstationTemperatureUnit(String suffix) {
        this.suffix = suffix;
    }

    public WorkstationTemperatureUnit next() {
        var units = values();
        return units[(ordinal() + 1) % units.length];
    }

    /** Converts an absolute kelvin temperature into this unit. */
    public double fromKelvin(double kelvin) {
        return switch (this) {
            case KELVIN -> kelvin;
            case CELSIUS -> kelvin - LargeWorkstationThermal.ZERO_CELSIUS;
            case FAHRENHEIT -> (kelvin - LargeWorkstationThermal.ZERO_CELSIUS) * 9 / 5 + 32;
            case PERCENT -> LargeWorkstationThermal.toPercent(kelvin);
        };
    }

    /** Converts an absolute temperature in this unit back into kelvin. */
    public double toKelvin(double value) {
        return switch (this) {
            case KELVIN -> value;
            case CELSIUS -> value + LargeWorkstationThermal.ZERO_CELSIUS;
            case FAHRENHEIT -> (value - 32) * 5 / 9 + LargeWorkstationThermal.ZERO_CELSIUS;
            case PERCENT -> LargeWorkstationThermal.fromPercent(value);
        };
    }

    /** Converts a temperature difference (for example a per-second rate) from kelvin into this unit. */
    public double differenceFromKelvin(double kelvin) {
        return switch (this) {
            case KELVIN, CELSIUS -> kelvin;
            case FAHRENHEIT -> kelvin * 9 / 5;
            case PERCENT -> kelvin * 100 / LargeWorkstationThermal.temperatureSpan();
        };
    }

    /** Converts a temperature difference in this unit into kelvin. */
    public double differenceToKelvin(double value) {
        return switch (this) {
            case KELVIN, CELSIUS -> value;
            case FAHRENHEIT -> value * 5 / 9;
            case PERCENT -> value * LargeWorkstationThermal.temperatureSpan() / 100;
        };
    }

    public String suffix() { return suffix; }

    public String symbol() { return suffix.strip(); }

    public String format(double kelvin, int decimals) {
        return DisplayNumbers.decimal(fromKelvin(kelvin), decimals) + suffix;
    }

    public String formatSigned(double kelvinDifference, int decimals) {
        return DisplayNumbers.signedDecimal(differenceFromKelvin(kelvinDifference), decimals);
    }

    public String formatDifference(double kelvinDifference, int decimals) {
        return DisplayNumbers.decimal(differenceFromKelvin(kelvinDifference), decimals);
    }

    public Component title() {
        return Component.translatable("gui.neoecoae.workstation.temperature_unit." + name().toLowerCase(java.util.Locale.ROOT));
    }
}
