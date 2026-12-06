package cn.dancingsnow.neoecoae.config;

import cn.dancingsnow.neoecoae.gui.workstation.WorkstationTemperatureUnit;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-player display preferences; never read by server gameplay. */
public final class NEClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.EnumValue<WorkstationTemperatureUnit> TEMPERATURE_UNIT = BUILDER
        .comment("大型集成工作站与智能冷却控制器的温度显示单位，可在工作站界面左侧按钮切换。",
            "Temperature display unit for the large workstation and smart cooling controller; cycle it from the workstation side button.")
        .translation("neoecoae.configuration.workstationTemperatureUnit")
        .defineEnum("workstationTemperatureUnit", WorkstationTemperatureUnit.KELVIN);
    public static final ModConfigSpec SPEC = BUILDER.build();

    private NEClientConfig() {}

    public static WorkstationTemperatureUnit temperatureUnit() {
        return SPEC.isLoaded() ? TEMPERATURE_UNIT.get() : WorkstationTemperatureUnit.KELVIN;
    }

    public static void cycleTemperatureUnit() {
        TEMPERATURE_UNIT.set(temperatureUnit().next());
        TEMPERATURE_UNIT.save();
    }
}
