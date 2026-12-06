package cn.dancingsnow.neoecoae.blocks.entity;

/** Server-wide thermal rule set for the large integrated workstation; fixed for the lifetime of a world. */
public enum LargeWorkstationThermalDifficulty {
    /**
     * No temperature mechanic: coolant mode, where the coolant tier alone selects the parallel limit. The saved
     * temperature is frozen; the widest latch keeps loading from clamping or latching it before rules return.
     */
    NONE(LargeWorkstationThermal.ZERO_CELSIUS + 125),
    /** Original rules: 100 °C latch, fixed coolant rates and no overheat penalty. */
    EASY(LargeWorkstationThermal.BOILING_POINT),
    /** Overheat penalties from 85 °C, Newton cooling and a 125 °C latch. */
    MEDIUM(LargeWorkstationThermal.ZERO_CELSIUS + 125);

    private final double overheatTemperature;

    LargeWorkstationThermalDifficulty(double overheatTemperature) {
        this.overheatTemperature = overheatTemperature;
    }

    public double overheatTemperature() {
        return overheatTemperature;
    }

    public boolean hasTemperature() {
        return this != NONE;
    }

    public boolean hasMediumRules() {
        return this == MEDIUM;
    }
}
