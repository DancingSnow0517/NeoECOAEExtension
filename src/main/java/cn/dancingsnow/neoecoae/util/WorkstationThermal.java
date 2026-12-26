package cn.dancingsnow.neoecoae.util;

import cn.dancingsnow.neoecoae.config.NEServerConfig;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Pure Kelvin thermal model for the Large Integrated Working Station.
 *
 * <p>All calculations operate strictly in Kelvin per loaded server tick (never wall-clock offline time).
 * Every pure method accepts {@link ThermalDifficulty} explicitly for deterministic unit testing.
 */
public final class WorkstationThermal {
    public static final int TICKS_PER_SECOND = 20;
    public static final int RECOVERY_TICKS = 15 * TICKS_PER_SECOND;
    public static final int COOLANT_PER_TICK = 100;
    public static final double ZERO_CELSIUS = 273.15;
    public static final double MIN_TEMPERATURE = ZERO_CELSIUS;
    public static final double BOILING_POINT = ZERO_CELSIUS + 100.0;
    public static final double MEDIUM_OVERHEAT_POINT = ZERO_CELSIUS + 125.0;
    public static final double PENALTY_START_TEMPERATURE = ZERO_CELSIUS + 85.0;
    public static final double PREHEAT_HEAT_MULTIPLIER = 2.0;
    public static final double PREHEAT_AE_PER_TICK = 1_000.0;
    public static final double IDLE_COOLING_PER_SECOND = 0.1;

    private static final double NEWTON_REFERENCE_DELTA = 85.0;
    /** Arrhenius activation yielding exactly x8 energy cost at the 125 °C MEDIUM latch. */
    private static final double ENERGY_ACTIVATION = 7413.0;
    private static final double MIN_SPEED = 0.4;
    private static final double FULL_HEAT_CRAFTS = 262_144.0 / 0.9;
    private static final double PARALLEL_EXPONENT = 2.0 / 3.0;
    private static final double MIN_PARALLEL = 0.25;
    private static final double PARALLEL_STEP = 0.05;
    private static final int MAX_PARALLEL_STEP = 15;
    private static final double PARALLEL_HYSTERESIS = 0.5;
    private static final double INVERSE_GOLDEN_RATIO = 2.0 / (1.0 + Math.sqrt(5.0));

    private WorkstationThermal() {
    }

    public static ThermalDifficulty activeDifficulty() {
        return NEServerConfig.workstationThermalDifficulty();
    }

    public static boolean temperatureEnabled(ThermalDifficulty difficulty) {
        return difficulty != ThermalDifficulty.NONE;
    }

    public static boolean mediumRules(ThermalDifficulty difficulty) {
        return difficulty == ThermalDifficulty.MEDIUM;
    }

    public static double overheatTemperature(ThermalDifficulty difficulty) {
        return difficulty == ThermalDifficulty.EASY ? BOILING_POINT : MEDIUM_OVERHEAT_POINT;
    }

    public static double temperatureSpan(ThermalDifficulty difficulty) {
        return overheatTemperature(difficulty) - MIN_TEMPERATURE;
    }

    public static double maxTargetTemperature(ThermalDifficulty difficulty) {
        return overheatTemperature(difficulty) - 1.0;
    }

    public static double toPercent(double kelvin, ThermalDifficulty difficulty) {
        return (kelvin - MIN_TEMPERATURE) * 100.0 / temperatureSpan(difficulty);
    }

    public static double fromPercent(double percent, ThermalDifficulty difficulty) {
        return MIN_TEMPERATURE + percent * temperatureSpan(difficulty) / 100.0;
    }

    public record ThermalState(double temperature, boolean overheated, int recoveryTicks) {
        public static final ThermalState IDLE = new ThermalState(MIN_TEMPERATURE, false, 0);

        public static final Codec<ThermalState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("kelvin").forGetter(ThermalState::temperature),
            Codec.BOOL.fieldOf("overheated").forGetter(ThermalState::overheated),
            Codec.INT.optionalFieldOf("recovery_ticks", 0).forGetter(ThermalState::recoveryTicks)
        ).apply(instance, (kelvin, overheated, recoveryTicks) ->
            normalized(kelvin, overheated, recoveryTicks, activeDifficulty())));

        public static ThermalState normalized(
            double temperature,
            boolean overheated,
            int recoveryTicks,
            ThermalDifficulty difficulty
        ) {
            double latch = overheatTemperature(difficulty);
            double clampedTemp = Double.isFinite(temperature)
                ? Math.clamp(temperature, MIN_TEMPERATURE, latch)
                : latch;
            boolean latched = overheated || clampedTemp >= latch;
            int clampedRecovery = latched ? Math.clamp(recoveryTicks, 0, RECOVERY_TICKS - 1) : 0;
            if (latched) {
                clampedTemp = MIN_TEMPERATURE
                    + (latch - MIN_TEMPERATURE) * (RECOVERY_TICKS - clampedRecovery) / RECOVERY_TICKS;
            }
            return new ThermalState(clampedTemp, latched, clampedRecovery);
        }

        /** On world reload, continuous coolant delivery is interrupted: keep overheat latch, reset recovery timer. */
        public ThermalState afterReload(ThermalDifficulty difficulty) {
            return normalized(temperature, overheated, 0, difficulty);
        }
    }

    public record TickResult(
        ThermalState state,
        double processingHeat,
        double preheatHeat,
        double cooling,
        double naturalCooling
    ) {
    }

    public record RegulationPlan(int coolantAmount, TickResult result) {
    }

    public static double penaltyProgress(double temperature, ThermalDifficulty difficulty) {
        if (!mediumRules(difficulty) || !(temperature > PENALTY_START_TEMPERATURE)) {
            return 0.0;
        }
        double span = overheatTemperature(difficulty) - PENALTY_START_TEMPERATURE;
        return Math.min(1.0, (temperature - PENALTY_START_TEMPERATURE) / span);
    }

    public static double energyMultiplier(double temperature, ThermalDifficulty difficulty) {
        if (penaltyProgress(temperature, difficulty) <= 0.0) {
            return 1.0;
        }
        double bounded = Math.min(temperature, overheatTemperature(difficulty));
        return Math.exp(ENERGY_ACTIVATION * (1.0 / PENALTY_START_TEMPERATURE - 1.0 / bounded));
    }

    public static double speedMultiplier(double temperature, ThermalDifficulty difficulty) {
        return 1.0 - (1.0 - MIN_SPEED) * penaltyProgress(temperature, difficulty);
    }

    public static double parallelCurve(double temperature, ThermalDifficulty difficulty) {
        return Math.max(MIN_PARALLEL, Math.pow(energyMultiplier(temperature, difficulty), -PARALLEL_EXPONENT));
    }

    private static int rawParallelStep(double temperature, ThermalDifficulty difficulty) {
        double lost = 1.0 - parallelCurve(temperature, difficulty);
        return Math.min(MAX_PARALLEL_STEP, (int) Math.floor(lost / PARALLEL_STEP + 1e-9));
    }

    public static int parallelStep(int currentStep, double temperature, ThermalDifficulty difficulty) {
        int candidate = rawParallelStep(temperature, difficulty);
        if (candidate == currentStep) {
            return currentStep;
        }
        if (Math.abs(candidate - currentStep) > 1) {
            return candidate;
        }
        if (candidate > currentStep) {
            return rawParallelStep(temperature - PARALLEL_HYSTERESIS, difficulty) >= candidate
                ? candidate
                : currentStep;
        }
        return rawParallelStep(temperature + PARALLEL_HYSTERESIS, difficulty) <= candidate
            ? candidate
            : currentStep;
    }

    public static double parallelMultiplier(int step) {
        return 1.0 - PARALLEL_STEP * Math.clamp(step, 0, MAX_PARALLEL_STEP);
    }

    static double heatRipple(double temperature, ThermalDifficulty difficulty) {
        double x = penaltyProgress(temperature, difficulty);
        if (x <= 0.0) {
            return 1.0;
        }
        double oscillation = 0.6 * Math.sin(3.0 / (1.08 - x)) + 0.4 * Math.sin(temperature * INVERSE_GOLDEN_RATIO);
        return (1.0 + 2.5 * x * x) * (1.0 + 0.15 * Math.sqrt(x) * oscillation);
    }

    public static double processingLoad(long crafts, ThermalDifficulty difficulty) {
        if (crafts <= 0L) {
            return 0.0;
        }
        if (!mediumRules(difficulty)) {
            return 1.0;
        }
        return Math.min(1.0, crafts / FULL_HEAT_CRAFTS);
    }

    public static double heatingPerSecond(double temperature, ThermalDifficulty difficulty) {
        double remaining = Math.max(0.0, (BOILING_POINT - Math.max(MIN_TEMPERATURE, temperature)) / 100.0);
        return (0.65 + 3.35 * remaining * remaining) * heatRipple(temperature, difficulty);
    }

    public static double preheatPerSecond(double temperature, ThermalDifficulty difficulty) {
        return PREHEAT_HEAT_MULTIPLIER * heatingPerSecond(temperature, difficulty);
    }

    public static double baseCoolingPerSecond(int tier) {
        return switch (tier) {
            case 2 -> 0.1;
            case 6 -> 0.3;
            case 9 -> 0.6;
            default -> 0.0;
        };
    }

    public static double coolingPerSecond(int tier, double temperature, ThermalDifficulty difficulty) {
        double rate = baseCoolingPerSecond(tier);
        if (!mediumRules(difficulty)) {
            return rate;
        }
        return rate * Math.max(0.0, temperature - MIN_TEMPERATURE) / NEWTON_REFERENCE_DELTA;
    }

    public static TickResult step(
        ThermalState state,
        double processingLoad,
        double preheatFraction,
        int coolantTier,
        boolean consumedCoolant,
        ThermalDifficulty difficulty
    ) {
        if (!temperatureEnabled(difficulty)) {
            return new TickResult(state, 0.0, 0.0, 0.0, 0.0);
        }
        if (state.overheated()) {
            if (!consumedCoolant || coolantTier != 9) {
                ThermalState reset = ThermalState.normalized(overheatTemperature(difficulty), true, 0, difficulty);
                return new TickResult(reset, 0.0, 0.0, 0.0, 0.0);
            }
            int nextTicks = state.recoveryTicks() + 1;
            ThermalState recovered = nextTicks >= RECOVERY_TICKS
                ? ThermalState.IDLE
                : ThermalState.normalized(0.0, true, nextTicks, difficulty);
            return new TickResult(recovered, 0.0, 0.0, state.temperature() - recovered.temperature(), 0.0);
        }

        double preheat = Double.isFinite(preheatFraction)
            ? preheatPerSecond(state.temperature(), difficulty) * Math.clamp(preheatFraction, 0.0, 1.0) / TICKS_PER_SECOND
            : 0.0;
        double load = Double.isFinite(processingLoad) ? Math.max(0.0, processingLoad) : 0.0;
        double processing = heatingPerSecond(state.temperature(), difficulty) * load / TICKS_PER_SECOND;
        double availableHeat = state.temperature() + processing + preheat - MIN_TEMPERATURE;
        double cooling = consumedCoolant
            ? Math.min(availableHeat, coolingPerSecond(coolantTier, state.temperature(), difficulty) / TICKS_PER_SECOND)
            : 0.0;
        double naturalCooling = load == 0.0 && preheat == 0.0
            ? Math.min(availableHeat - cooling, IDLE_COOLING_PER_SECOND / TICKS_PER_SECOND)
            : 0.0;

        ThermalState next = ThermalState.normalized(
            MIN_TEMPERATURE + availableHeat - cooling - naturalCooling,
            false,
            0,
            difficulty
        );
        return new TickResult(next, processing, preheat, cooling, naturalCooling);
    }

    public static RegulationPlan regulate(
        ThermalState state,
        double processingLoad,
        double targetKelvin,
        int coolantTier,
        int circulation,
        ThermalDifficulty difficulty
    ) {
        if (baseCoolingPerSecond(coolantTier) <= 0.0 || circulation <= 0) {
            throw new IllegalArgumentException("Regulation requires a supported coolant tier and positive circulation");
        }
        if (!temperatureEnabled(difficulty)) {
            return new RegulationPlan(0, new TickResult(state, 0.0, 0.0, 0.0, 0.0));
        }
        if (state.overheated()) {
            return new RegulationPlan(circulation, step(state, 0.0, 0.0, coolantTier, true, difficulty));
        }

        boolean medium = mediumRules(difficulty);
        double coolingPerTick = coolingPerSecond(coolantTier, state.temperature(), difficulty) / TICKS_PER_SECOND;
        double load = Double.isFinite(processingLoad) ? Math.max(0.0, processingLoad) : 0.0;
        double processing = heatingPerSecond(state.temperature(), difficulty) * load / TICKS_PER_SECOND;
        double natural = load == 0.0
            ? Math.min(state.temperature() - MIN_TEMPERATURE, IDLE_COOLING_PER_SECOND / TICKS_PER_SECOND)
            : 0.0;
        double baseline = state.temperature() + processing - natural;
        double boundedTarget = Math.clamp(targetKelvin, MIN_TEMPERATURE, maxTargetTemperature(difficulty));

        double heating = 0.0;
        double cooling = 0.0;
        double next = baseline;
        double overhead = (double) circulation / COOLANT_PER_TICK;

        if (baseline <= boundedTarget) {
            heating = Math.min(
                boundedTarget - baseline,
                preheatPerSecond(state.temperature(), difficulty) / TICKS_PER_SECOND
            );
            next = Math.min(boundedTarget, baseline + heating);
        } else if (coolingPerTick > 0.0) {
            double capacity = medium
                ? coolingPerTick * overhead
                : coolingPerTick * circulation / COOLANT_PER_TICK;
            cooling = Math.min(baseline - boundedTarget, processing + capacity);
            next = Math.max(boundedTarget, baseline - cooling);
        }

        double needed = medium
            ? (cooling > 0.0 ? Math.ceil(overhead * cooling / coolingPerTick * COOLANT_PER_TICK) : 0.0)
            : Math.max(circulation, Math.ceil(cooling / coolingPerTick * COOLANT_PER_TICK));
        int coolant = (int) Math.min(Integer.MAX_VALUE, needed);
        TickResult result = new TickResult(
            ThermalState.normalized(next, false, 0, difficulty),
            processing,
            heating,
            cooling,
            natural
        );
        return new RegulationPlan(coolant, result);
    }
}
