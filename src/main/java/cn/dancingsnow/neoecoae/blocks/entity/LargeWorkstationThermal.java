package cn.dancingsnow.neoecoae.blocks.entity;

import cn.dancingsnow.neoecoae.platform.JdkCompat;

import cn.dancingsnow.neoecoae.config.NEConfig;
import net.minecraft.nbt.CompoundTag;

/**
 * Kelvin thermal rules. Every step represents one loaded server tick, never offline time.
 * Heat accumulates from {@link #MIN_TEMPERATURE} (0 °C) and latches at {@link #overheatTemperature()}, which
 * depends on the server's {@link LargeWorkstationThermalDifficulty}.
 */
public final class LargeWorkstationThermal {
    public static final int TICKS_PER_SECOND = 20;
    public static final int RECOVERY_TICKS = 15 * TICKS_PER_SECOND;
    public static final int COOLANT_PER_TICK = 100;
    public static final double ZERO_CELSIUS = 273.15;
    /** Idle floor: work accumulates heat from 0 °C and cooling never goes below it. */
    public static final double MIN_TEMPERATURE = ZERO_CELSIUS;
    /** Reference point of the processing-heat curve and the EASY overheat latch. */
    public static final double BOILING_POINT = ZERO_CELSIUS + 100;
    /** MEDIUM: overheat penalties start above the 85 °C industrial-grade rating. */
    public static final double PENALTY_START_TEMPERATURE = ZERO_CELSIUS + 85;
    public static final double PREHEAT_HEAT_MULTIPLIER = 2;
    public static final double PREHEAT_AE_PER_TICK = 1_000;
    /** Kelvin per second. */
    public static final double IDLE_COOLING_PER_SECOND = 0.1;
    /** MEDIUM: kelvin above the idle floor at which Newton cooling matches the fixed EASY rate. */
    private static final double NEWTON_REFERENCE_DELTA = 85;
    /** MEDIUM energy curve: Arrhenius ratio, exactly ×8 at the 125 °C latch. */
    private static final double ENERGY_ACTIVATION = 7413;
    private static final double MIN_SPEED = 0.4;
    /** MEDIUM: crafts worked in one tick that would count as full processing heat; a full 9-tier batch heats at 90%. */
    private static final double FULL_HEAT_CRAFTS = 262_144 / 0.9;
    /**
     * MEDIUM parallel curve: the energy multiplier raised to {@code -2/3}, the same Arrhenius form with the opposite
     * sign. It falls fastest just above 85 °C and flattens out, while energy climbs fastest near the latch; at 125 °C
     * it is exactly 25%, the 6-tier capacity of a 9-tier machine.
     */
    private static final double PARALLEL_EXPONENT = 2.0 / 3;
    private static final double MIN_PARALLEL = 0.25;
    /** The AE2-visible cap moves in 5% steps of the full capacity. */
    private static final double PARALLEL_STEP = 0.05;
    private static final int MAX_PARALLEL_STEP = 15;
    /** Kelvin beyond a 5% parallel-step boundary before the step changes. */
    private static final double PARALLEL_HYSTERESIS = 0.5;
    private static final double INVERSE_GOLDEN_RATIO = 2 / (1 + Math.sqrt(5));

    private LargeWorkstationThermal() {}

    /** The only reader of the difficulty config; everything else asks the two questions below. */
    public static LargeWorkstationThermalDifficulty difficulty() {
        return NEConfig.largeWorkstationThermalDifficulty;
    }

    /** False on NONE: the workstation runs in coolant mode without temperature. */
    public static boolean temperatureEnabled() {
        return difficulty().hasTemperature();
    }

    /** MEDIUM rules: overheat penalties, Newton cooling and heat-proportional smart cooling. */
    public static boolean mediumRules() {
        return difficulty().hasMediumRules();
    }

    /** Latched shutdown temperature of the active difficulty. */
    public static double overheatTemperature() {
        return difficulty().overheatTemperature();
    }

    public static double temperatureSpan() {
        return overheatTemperature() - MIN_TEMPERATURE;
    }

    /** Highest smart-cooling target; one kelvin below the overheat latch. */
    public static double maxTargetTemperature() {
        return overheatTemperature() - 1;
    }

    public record State(double temperature, boolean overheated, int recoveryTicks) {
        public State {
            double latch = overheatTemperature();
            temperature = Double.isFinite(temperature) ? cn.dancingsnow.neoecoae.platform.JdkCompat.clamp(temperature, MIN_TEMPERATURE, latch) : latch;
            overheated = overheated || temperature >= latch;
            recoveryTicks = overheated ? cn.dancingsnow.neoecoae.platform.JdkCompat.clamp(recoveryTicks, 0, RECOVERY_TICKS - 1) : 0;
            // A saved low temperature is never sufficient to bypass a latched overheat.
            if (overheated) temperature = MIN_TEMPERATURE + (latch - MIN_TEMPERATURE) * (RECOVERY_TICKS - recoveryTicks) / RECOVERY_TICKS;
        }
    }

    /** Display scale: share of the span between the idle floor and the active overheat latch. */
    public static double toPercent(double kelvin) {
        return (kelvin - MIN_TEMPERATURE) * 100 / temperatureSpan();
    }

    public static double fromPercent(double percent) {
        return MIN_TEMPERATURE + percent * temperatureSpan() / 100;
    }

    /** Saves before the kelvin scale stored 0–100, where 100 was the 100 °C latch. */
    public static double fromLegacyPercent(double percent) {
        return MIN_TEMPERATURE + percent;
    }

    /** MEDIUM penalty progress: 0 at or below 85 °C, 1 at the latch. Always 0 on EASY. */
    public static double penaltyProgress(double temperature) {
        if (!mediumRules() || !(temperature > PENALTY_START_TEMPERATURE)) return 0;
        return Math.min(1, (temperature - PENALTY_START_TEMPERATURE) / (overheatTemperature() - PENALTY_START_TEMPERATURE));
    }

    /** Recipe energy multiplier (AE and FE). */
    public static double energyMultiplier(double temperature) {
        if (penaltyProgress(temperature) <= 0) return 1;
        double bounded = Math.min(temperature, overheatTemperature());
        return Math.exp(ENERGY_ACTIVATION * (1 / PENALTY_START_TEMPERATURE - 1 / bounded));
    }

    /** Share of server ticks on which a batch advances. */
    public static double speedMultiplier(double temperature) {
        return 1 - (1 - MIN_SPEED) * penaltyProgress(temperature);
    }

    /** Continuous parallel share before stepping: 1 up to 85 °C, 25% at the 125 °C latch. */
    public static double parallelCurve(double temperature) {
        return Math.max(MIN_PARALLEL, Math.pow(energyMultiplier(temperature), -PARALLEL_EXPONENT));
    }

    /** Whole 5% steps lost at this temperature; the epsilon keeps 25% at the latch on step 15 despite rounding. */
    private static int rawParallelStep(double temperature) {
        return Math.min(MAX_PARALLEL_STEP, (int) Math.floor((1 - parallelCurve(temperature)) / PARALLEL_STEP + 1e-9));
    }

    /**
     * Parallel penalty step (0 to 15, 5% each). Moving one step requires the temperature to pass its boundary by
     * {@link #PARALLEL_HYSTERESIS} kelvin, so the tick-to-tick sawtooth of an equilibrium sitting on a boundary cannot
     * flip the AE2-visible cap every tick; jumps of several steps follow immediately.
     */
    public static int parallelStep(int current, double temperature) {
        int candidate = rawParallelStep(temperature);
        if (candidate == current) return current;
        if (Math.abs(candidate - current) > 1) return candidate;
        return candidate > current
            ? rawParallelStep(temperature - PARALLEL_HYSTERESIS) >= candidate ? candidate : current
            : rawParallelStep(temperature + PARALLEL_HYSTERESIS) <= candidate ? candidate : current;
    }

    public static double parallelMultiplier(int step) {
        return 1 - PARALLEL_STEP * step;
    }

    /** MEDIUM: irregular heat factor in the penalty zone; affects temperature only, never the energy bill. */
    static double heatRipple(double temperature) {
        double x = penaltyProgress(temperature);
        if (x <= 0) return 1;
        double oscillation = 0.6 * Math.sin(3 / (1.08 - x)) + 0.4 * Math.sin(temperature * INVERSE_GOLDEN_RATIO);
        return (1 + 2.5 * x * x) * (1 + 0.15 * Math.sqrt(x) * oscillation);
    }

    /**
     * Heat load of one thermal tick from the crafts worked since the previous one. MEDIUM scales linearly with the
     * work, so small batches barely heat and a full 9-tier batch heats at 90%; EASY keeps any work at full load.
     */
    public static double processingLoad(long crafts) {
        if (crafts <= 0) return 0;
        if (!mediumRules()) return 1;
        return Math.min(1, crafts / FULL_HEAT_CRAFTS);
    }

    /** Kelvin per second of fully loaded processing; heating slows as the machine approaches boiling. */
    public static double heatingPerSecond(double temperature) {
        double remaining = Math.max(0, (BOILING_POINT - Math.max(MIN_TEMPERATURE, temperature)) / 100);
        return (0.65 + 3.35 * remaining * remaining) * heatRipple(temperature);
    }

    public static double preheatPerSecond(double temperature) {
        return PREHEAT_HEAT_MULTIPLIER * heatingPerSecond(temperature);
    }

    /** Fixed EASY rate of one standard coolant circulation, in kelvin per second. */
    public static double coolingPerSecond(int tier) {
        return switch (tier) { case 2 -> 0.1; case 6 -> 0.3; case 9 -> 0.6; default -> 0; };
    }

    /** Kelvin per second removed by one standard coolant circulation at the given temperature. */
    public static double coolingPerSecond(int tier, double temperature) {
        double rate = coolingPerSecond(tier);
        if (!mediumRules()) return rate;
        return rate * Math.max(0, temperature - MIN_TEMPERATURE) / NEWTON_REFERENCE_DELTA;
    }

    /** Load represents paid overclocked working time, independent of batch size or parallel capacity. */
    public static State process(State state, double load) {
        if (state.overheated || !Double.isFinite(load) || load <= 0) return state;
        return new State(state.temperature + heatingPerSecond(state.temperature) * load / TICKS_PER_SECOND, false, 0);
    }

    /** Recovery credits only a successfully consumed cryotheum tick. An interruption resets all credit. */
    public static State tick(State state, double preheatFraction, int coolantTier, boolean consumedCoolant) {
        return tick(state, 0, preheatFraction, coolantTier, consumedCoolant);
    }

    /** Settle processing heat and cooling together, so only the net change can trigger overheating. */
    public static State tick(State state, double processingLoad, double preheatFraction, int coolantTier, boolean consumedCoolant) {
        return step(state, processingLoad, preheatFraction, coolantTier, consumedCoolant).state;
    }

    /** Applied heat and cooling in kelvin for one server tick, before averaging for the UI. */
    public record TickResult(State state, double processingHeat, double preheatHeat, double cooling, double naturalCooling) {}

    /** A fully paid thermostat tick circulates coolant even when holding or heating its target. */
    record RegulationPlan(int coolantAmount, TickResult result) {}

    static RegulationPlan regulate(State state, double processingLoad, double target, int coolantTier, int minimumCoolant) {
        if (mediumRules()) {
            return regulateNewton(state, processingLoad, target, coolantTier, minimumCoolant);
        }
        double coolingPerTick = coolingPerSecond(coolantTier) / TICKS_PER_SECOND;
        if (coolingPerTick <= 0 || minimumCoolant <= 0) {
            throw new IllegalArgumentException("Regulation requires a supported coolant and positive circulation");
        }
        if (state.overheated) {
            return new RegulationPlan(minimumCoolant, step(state, 0, 0, coolantTier, true));
        }
        double load = Double.isFinite(processingLoad) ? Math.max(0, processingLoad) : 0;
        double processing = heatingPerSecond(state.temperature) * load / TICKS_PER_SECOND;
        double natural = load == 0
            ? Math.min(state.temperature - MIN_TEMPERATURE, IDLE_COOLING_PER_SECOND / TICKS_PER_SECOND) : 0;
        double baseline = state.temperature + processing - natural;
        double boundedTarget = cn.dancingsnow.neoecoae.platform.JdkCompat.clamp(target, MIN_TEMPERATURE, maxTargetTemperature());
        double heating = 0;
        double cooling = 0;
        double next;
        if (baseline <= boundedTarget) {
            heating = Math.min(boundedTarget - baseline, preheatPerSecond(state.temperature) / TICKS_PER_SECOND);
            next = Math.min(boundedTarget, baseline + heating);
        } else {
            // Remove paid processing heat as well as lowering the temperature at the circulation rate.
            cooling = Math.min(baseline - boundedTarget,
                processing + coolingPerTick * minimumCoolant / COOLANT_PER_TICK);
            next = Math.max(boundedTarget, baseline - cooling);
        }
        double needed = Math.ceil(cooling / coolingPerTick * COOLANT_PER_TICK);
        int coolant = (int) Math.min(Integer.MAX_VALUE, Math.max(minimumCoolant, needed));
        return new RegulationPlan(coolant, new TickResult(new State(next, false, 0), processing, heating, cooling, natural));
    }

    /**
     * MEDIUM thermostat. Coolant is billed only for heat actually removed, at the Newton rate of the current
     * temperature and with the circulation overhead of {@code circulation / 100 mB}: the closer the target sits to the
     * idle floor, the more coolant every kelvin costs. Holding or heating needs no coolant at all.
     */
    private static RegulationPlan regulateNewton(State state, double processingLoad, double target, int coolantTier, int circulation) {
        if (coolingPerSecond(coolantTier) <= 0 || circulation <= 0) {
            throw new IllegalArgumentException("Regulation requires a supported coolant and positive circulation");
        }
        if (state.overheated) {
            return new RegulationPlan(circulation, step(state, 0, 0, coolantTier, true));
        }
        double coolingPerTick = coolingPerSecond(coolantTier, state.temperature) / TICKS_PER_SECOND;
        double overhead = (double) circulation / COOLANT_PER_TICK;
        double load = Double.isFinite(processingLoad) ? Math.max(0, processingLoad) : 0;
        double processing = heatingPerSecond(state.temperature) * load / TICKS_PER_SECOND;
        double natural = load == 0
            ? Math.min(state.temperature - MIN_TEMPERATURE, IDLE_COOLING_PER_SECOND / TICKS_PER_SECOND) : 0;
        double baseline = state.temperature + processing - natural;
        double boundedTarget = cn.dancingsnow.neoecoae.platform.JdkCompat.clamp(target, MIN_TEMPERATURE, maxTargetTemperature());
        double heating = 0;
        double cooling = 0;
        double next;
        if (baseline <= boundedTarget) {
            heating = Math.min(boundedTarget - baseline, preheatPerSecond(state.temperature) / TICKS_PER_SECOND);
            next = Math.min(boundedTarget, baseline + heating);
        } else if (coolingPerTick > 0) {
            cooling = Math.min(baseline - boundedTarget, processing + coolingPerTick * overhead);
            next = Math.max(boundedTarget, baseline - cooling);
        } else {
            next = baseline;
        }
        double needed = cooling > 0 ? Math.ceil(overhead * cooling / coolingPerTick * COOLANT_PER_TICK) : 0;
        int coolant = (int) Math.min(Integer.MAX_VALUE, needed);
        return new RegulationPlan(coolant, new TickResult(new State(next, false, 0), processing, heating, cooling, natural));
    }

    public static TickResult step(State state, double processingLoad, double preheatFraction, int coolantTier, boolean consumedCoolant) {
        if (state.overheated) {
            if (!consumedCoolant || coolantTier != 9) return new TickResult(new State(overheatTemperature(), true, 0), 0, 0, 0, 0);
            int next = state.recoveryTicks + 1;
            State recovered = next >= RECOVERY_TICKS ? new State(MIN_TEMPERATURE, false, 0)
                : new State(0, true, next);
            return new TickResult(recovered, 0, 0, state.temperature - recovered.temperature, 0);
        }
        double preheat = Double.isFinite(preheatFraction)
            ? preheatPerSecond(state.temperature) * JdkCompat.clamp(preheatFraction, 0, 1) / TICKS_PER_SECOND : 0;
        double load = Double.isFinite(processingLoad) ? Math.max(0, processingLoad) : 0;
        double processing = heatingPerSecond(state.temperature) * load / TICKS_PER_SECOND;
        double availableHeat = state.temperature + processing + preheat - MIN_TEMPERATURE;
        double cooling = consumedCoolant
            ? Math.min(availableHeat, coolingPerSecond(coolantTier, state.temperature) / TICKS_PER_SECOND) : 0;
        double naturalCooling = load == 0 && preheat == 0
            ? Math.min(availableHeat - cooling, IDLE_COOLING_PER_SECOND / TICKS_PER_SECOND) : 0;
        State next = new State(MIN_TEMPERATURE + availableHeat - cooling - naturalCooling, false, 0);
        return new TickResult(next, processing, preheat, cooling, naturalCooling);
    }

    public static void save(State state, CompoundTag tag) {
        tag.putDouble("kelvin", state.temperature);
        tag.putBoolean("overheated", state.overheated);
        tag.putInt("recoveryTicks", state.recoveryTicks);
    }

    public static State load(CompoundTag tag) {
        // Saves before the kelvin scale stored a 0–100 percentage under "temperature".
        double temperature = tag.contains("kelvin") ? tag.getDouble("kelvin") : fromLegacyPercent(tag.getDouble("temperature"));
        // Reloading interrupts continuous coolant delivery; retain the latch but restart the 15-second run.
        boolean locked = tag.getBoolean("overheated") || temperature >= overheatTemperature();
        return new State(temperature, locked, 0);
    }
}
