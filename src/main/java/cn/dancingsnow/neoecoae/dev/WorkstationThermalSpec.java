package cn.dancingsnow.neoecoae.dev;

import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermal;
import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermalDifficulty;

/**
 * Independent restatement of the large-workstation thermal design, written from the formula document rather than
 * from {@link LargeWorkstationThermal}. {@link DevWorkstationProbe} replays every live tick through it, so a change to
 * the production code that drifts from the design shows up as a mismatch instead of being checked against itself.
 * Only the server difficulty is read from the game.
 */
final class WorkstationThermalSpec {
    static final double FLOOR = 273.15;
    static final double BOILING = 373.15;
    static final double PENALTY_START = 358.15;
    static final double MEDIUM_LATCH = 398.15;
    static final double ACTIVATION = 7413;
    static final double MIN_SPEED = 0.4;
    static final double MIN_PARALLEL = 0.25;
    static final double PARALLEL_EXPONENT = 2.0 / 3;
    static final double IDLE_COOLING = 0.1;
    static final double PREHEAT_MULTIPLIER = 2;
    static final int RECOVERY_TICKS = 300;
    static final int STANDARD_COOLANT = 100;
    static final int SMART_CIRCULATION = 300;
    static final double SMART_POWER = 100_000;
    static final double NEWTON_REFERENCE = 85;
    static final double GOLDEN_INVERSE = 2 / (1 + Math.sqrt(5));
    /** A full 9-tier batch of 262,144 crafts heats at 90%. */
    static final double FULL_HEAT_CRAFTS = 262_144 / 0.9;

    private final boolean medium;
    final double latch;

    private WorkstationThermalSpec(boolean medium, double latch) {
        this.medium = medium;
        this.latch = latch;
    }

    static WorkstationThermalSpec current() {
        LargeWorkstationThermalDifficulty difficulty = LargeWorkstationThermal.difficulty();
        return switch (difficulty) {
            case MEDIUM -> new WorkstationThermalSpec(true, MEDIUM_LATCH);
            case EASY -> new WorkstationThermalSpec(false, BOILING);
            case NONE -> new WorkstationThermalSpec(false, MEDIUM_LATCH);
        };
    }

    boolean medium() {
        return medium;
    }

    double progress(double t) {
        if (!medium || !(t > PENALTY_START)) return 0;
        return Math.min(1, (t - PENALTY_START) / (latch - PENALTY_START));
    }

    double energyMultiplier(double t) {
        if (progress(t) <= 0) return 1;
        return Math.exp(ACTIVATION * (1 / PENALTY_START - 1 / Math.min(t, latch)));
    }

    /** Heat load from the crafts worked since the last thermal tick: linear on MEDIUM, any work is full load on EASY. */
    double processingLoad(long crafts) {
        if (crafts <= 0) return 0;
        return medium ? Math.min(1, crafts / FULL_HEAT_CRAFTS) : 1;
    }

    double speed(double t) {
        return 1 - (1 - MIN_SPEED) * progress(t);
    }

    /** Continuous parallel share: the energy multiplier to the power -2/3, 25% at the latch. */
    double parallelCurve(double t) {
        return Math.max(MIN_PARALLEL, Math.pow(energyMultiplier(t), -PARALLEL_EXPONENT));
    }

    /** The cap moves in 5% steps; the stepped share never exceeds the continuous curve by more than one step. */
    double parallelMultiplier(int step) {
        return 1 - 0.05 * step;
    }

    /** Whole 5% steps below the continuous curve at this temperature, at most 15. */
    int rawParallelStep(double t) {
        return Math.min(15, (int) Math.floor((1 - parallelCurve(t)) / 0.05 + 1e-9));
    }

    double ripple(double t) {
        double x = progress(t);
        if (x <= 0) return 1;
        return (1 + 2.5 * x * x) * (1 + 0.15 * Math.sqrt(x) * (0.6 * Math.sin(3 / (1.08 - x)) + 0.4 * Math.sin(t * GOLDEN_INVERSE)));
    }

    /** Kelvin per second of fully loaded processing. */
    double heating(double t) {
        double r = Math.max(0, (BOILING - Math.max(FLOOR, t)) / 100);
        return (0.65 + 3.35 * r * r) * ripple(t);
    }

    double fixedCooling(int tier) {
        return switch (tier) { case 2 -> 0.1; case 6 -> 0.3; case 9 -> 0.6; default -> 0; };
    }

    /** Kelvin per second of one standard circulation; Newton-scaled on MEDIUM. */
    double cooling(int tier, double t) {
        double rate = fixedCooling(tier);
        return medium ? rate * Math.max(0, t - FLOOR) / NEWTON_REFERENCE : rate;
    }

    double smartPower(int coolant) {
        if (!medium) return SMART_POWER;
        double flow = coolant / (double) SMART_CIRCULATION;
        return SMART_POWER * flow * flow;
    }

    record Outcome(double temperature, boolean overheated, int recoveryTicks, int coolant) {}

    /** Mirrors the State constructor: clamp to the floor and latch, then latch at or above the shutdown line. */
    Outcome settle(double t, boolean overheated, int recovery, int coolant) {
        double clamped = Double.isFinite(t) ? Math.clamp(t, FLOOR, latch) : latch;
        boolean locked = overheated || clamped >= latch;
        int ticks = locked ? Math.clamp(recovery, 0, RECOVERY_TICKS - 1) : 0;
        if (locked) clamped = FLOOR + (latch - FLOOR) * (RECOVERY_TICKS - ticks) / RECOVERY_TICKS;
        return new Outcome(clamped, locked, ticks, coolant);
    }

    /** One manual tick: processing heat, preheat, one coolant circulation, idle cooling, overheat recovery. */
    Outcome step(double t, boolean overheated, int recovery, double load, double preheatFraction, int tier, boolean consumed) {
        if (overheated) {
            if (!consumed || tier != 9) return settle(latch, true, 0, 0);
            int next = recovery + 1;
            return next >= RECOVERY_TICKS ? settle(FLOOR, false, 0, 0) : settle(0, true, next, 0);
        }
        double preheat = Double.isFinite(preheatFraction) ? PREHEAT_MULTIPLIER * heating(t) * Math.clamp(preheatFraction, 0, 1) / 20 : 0;
        double l = Double.isFinite(load) ? Math.max(0, load) : 0;
        double processing = heating(t) * l / 20;
        double available = t + processing + preheat - FLOOR;
        double cool = consumed ? Math.min(available, cooling(tier, t) / 20) : 0;
        double idle = l == 0 && preheat == 0 ? Math.min(available - cool, IDLE_COOLING / 20) : 0;
        return settle(FLOOR + available - cool - idle, false, 0, 0);
    }

    /** One paid thermostat tick of the smart cooling controller, including the coolant it bills. */
    Outcome regulate(double t, boolean overheated, int recovery, double load, double target, int tier) {
        int circulation = SMART_CIRCULATION;
        if (overheated) {
            Outcome recovered = step(t, true, recovery, 0, 0, tier, true);
            return new Outcome(recovered.temperature(), recovered.overheated(), recovered.recoveryTicks(), circulation);
        }
        double l = Double.isFinite(load) ? Math.max(0, load) : 0;
        double processing = heating(t) * l / 20;
        double idle = l == 0 ? Math.min(t - FLOOR, IDLE_COOLING / 20) : 0;
        double baseline = t + processing - idle;
        double bounded = Math.clamp(target, FLOOR, latch - 1);
        double perTick = (medium ? cooling(tier, t) : fixedCooling(tier)) / 20;
        double overhead = circulation / (double) STANDARD_COOLANT;
        double cool = 0;
        double next;
        if (baseline <= bounded) {
            double heat = Math.min(bounded - baseline, PREHEAT_MULTIPLIER * heating(t) / 20);
            next = Math.min(bounded, baseline + heat);
        } else if (perTick > 0) {
            cool = Math.min(baseline - bounded, processing + perTick * overhead);
            next = Math.max(bounded, baseline - cool);
        } else {
            next = baseline;
        }
        int coolant;
        if (medium) {
            coolant = cool > 0 ? (int) Math.min(Integer.MAX_VALUE, Math.ceil(overhead * cool / perTick * STANDARD_COOLANT)) : 0;
        } else {
            coolant = (int) Math.min(Integer.MAX_VALUE, Math.max(circulation, Math.ceil(cool / perTick * STANDARD_COOLANT)));
        }
        return settle(next, false, 0, coolant);
    }
}
