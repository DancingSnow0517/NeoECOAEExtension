package cn.dancingsnow.neoecoae.api.crafting;

/**
 * Execution state of a merged {@code (pattern, machine)} crafting dispatch reported by an
 * {@link IEcoCraftingProgressProvider}.
 */
public enum EcoDispatchState {
    /** Accepted by the machine or subsystem and waiting for an execution slot. */
    QUEUED,
    /** Actively processing one or more runs of the pattern. */
    RUNNING,
    /** Craft finished; waiting to return outputs into ME storage (e.g. storage full). */
    WAITING_OUTPUT,
    /** Blocked by an external condition (insufficient power, missing coolant, overheated, etc.). */
    STALLED,
    /** Provider does not report live execution progress (e.g. vanilla AE2 pattern provider). */
    UNKNOWN;

    private static final EcoDispatchState[] VALUES = values();

    public static EcoDispatchState byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : UNKNOWN;
    }
}
