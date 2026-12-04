package cn.dancingsnow.neoecoae.blocks.entity;

import net.minecraft.nbt.CompoundTag;

/**
 * Kelvin thermal rules. Every step represents one loaded server tick, never offline time.
 * Heat accumulates from {@link #MIN_TEMPERATURE} (0 °C) and latches at {@link #OVERHEAT_TEMPERATURE} (100 °C).
 */
public final class LargeWorkstationThermal {
    public static final int TICKS_PER_SECOND = 20;
    public static final int RECOVERY_TICKS = 15 * TICKS_PER_SECOND;
    public static final int COOLANT_PER_TICK = 100;
    public static final double ZERO_CELSIUS = 273.15;
    /** Idle floor: work accumulates heat from 0 °C and cooling never goes below it. */
    public static final double MIN_TEMPERATURE = ZERO_CELSIUS;
    /** Overheat latch: the coolant boils at 100 °C. */
    public static final double OVERHEAT_TEMPERATURE = ZERO_CELSIUS + 100;
    public static final double TEMPERATURE_SPAN = OVERHEAT_TEMPERATURE - MIN_TEMPERATURE;
    /** Highest smart-cooling target; one kelvin below the overheat latch. */
    public static final double MAX_TARGET_TEMPERATURE = OVERHEAT_TEMPERATURE - 1;
    public static final double PREHEAT_HEAT_MULTIPLIER = 2;
    public static final double PREHEAT_AE_PER_TICK = 1_000;
    /** Kelvin per second. */
    public static final double IDLE_COOLING_PER_SECOND = 0.1;

    private LargeWorkstationThermal() {}

    public record State(double temperature, boolean overheated, int recoveryTicks) {
        public State {
            temperature = Double.isFinite(temperature)
                ? Math.clamp(temperature, MIN_TEMPERATURE, OVERHEAT_TEMPERATURE) : OVERHEAT_TEMPERATURE;
            overheated = overheated || temperature >= OVERHEAT_TEMPERATURE;
            recoveryTicks = overheated ? Math.clamp(recoveryTicks, 0, RECOVERY_TICKS - 1) : 0;
            // A saved low temperature is never sufficient to bypass a latched overheat.
            if (overheated) temperature = MIN_TEMPERATURE + TEMPERATURE_SPAN * (RECOVERY_TICKS - recoveryTicks) / RECOVERY_TICKS;
        }
    }

    /** Legacy 0–100 scale: share of the span between the idle floor and the overheat latch. */
    public static double toPercent(double kelvin) {
        return (kelvin - MIN_TEMPERATURE) * 100 / TEMPERATURE_SPAN;
    }

    public static double fromPercent(double percent) {
        return MIN_TEMPERATURE + percent * TEMPERATURE_SPAN / 100;
    }

    /** Kelvin per second of fully loaded processing; heating slows as the machine approaches the latch. */
    public static double heatingPerSecond(double temperature) {
        double remaining = (OVERHEAT_TEMPERATURE - Math.clamp(temperature, MIN_TEMPERATURE, OVERHEAT_TEMPERATURE))
            / TEMPERATURE_SPAN;
        return 0.65 + 3.35 * remaining * remaining;
    }

    public static double preheatPerSecond(double temperature) {
        return PREHEAT_HEAT_MULTIPLIER * heatingPerSecond(temperature);
    }

    /** Kelvin per second removed by one standard coolant circulation. */
    public static double coolingPerSecond(int tier) {
        return switch (tier) { case 2 -> 0.1; case 6 -> 0.3; case 9 -> 0.6; default -> 0; };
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
        double boundedTarget = Math.clamp(target, MIN_TEMPERATURE, MAX_TARGET_TEMPERATURE);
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

    public static TickResult step(State state, double processingLoad, double preheatFraction, int coolantTier, boolean consumedCoolant) {
        if (state.overheated) {
            if (!consumedCoolant || coolantTier != 9) return new TickResult(new State(OVERHEAT_TEMPERATURE, true, 0), 0, 0, 0, 0);
            int next = state.recoveryTicks + 1;
            State recovered = next >= RECOVERY_TICKS ? new State(MIN_TEMPERATURE, false, 0)
                : new State(0, true, next);
            return new TickResult(recovered, 0, 0, state.temperature - recovered.temperature, 0);
        }
        double preheat = Double.isFinite(preheatFraction)
            ? preheatPerSecond(state.temperature) * Math.clamp(preheatFraction, 0, 1) / TICKS_PER_SECOND : 0;
        double load = Double.isFinite(processingLoad) ? Math.max(0, processingLoad) : 0;
        double processing = heatingPerSecond(state.temperature) * load / TICKS_PER_SECOND;
        double availableHeat = state.temperature + processing + preheat - MIN_TEMPERATURE;
        double cooling = consumedCoolant ? Math.min(availableHeat, coolingPerSecond(coolantTier) / TICKS_PER_SECOND) : 0;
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
        double temperature = tag.contains("kelvin") ? tag.getDouble("kelvin") : fromPercent(tag.getDouble("temperature"));
        // Reloading interrupts continuous coolant delivery; retain the latch but restart the 15-second run.
        boolean locked = tag.getBoolean("overheated") || temperature >= OVERHEAT_TEMPERATURE;
        return new State(temperature, locked, 0);
    }
}
