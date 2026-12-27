package cn.dancingsnow.neoecoae.computation.engine.plan;

import com.y271727uy.computatio.api.dispensatio.Limits;

/**
 * Pure-Java configuration for {@link ComputatioPlanner}.
 */
public record PlannerOptions(
    boolean allowSubstitutions,
    boolean cyclePlanning,
    boolean keepSeed,
    boolean craftLess,
    long maxEffort,
    long maxImprovement,
    long maxTimeMillis,
    long maxImprovementMillis
) {
    public static final long DEFAULT_MAX_EFFORT = 50_000_000L;
    public static final long DEFAULT_MAX_IMPROVEMENT = 2_000_000L;
    public static final long DEFAULT_MAX_TIME_MILLIS = 5_000L;
    public static final long DEFAULT_MAX_IMPROVEMENT_MILLIS = 150L;

    public static PlannerOptions defaults(boolean allowSubstitutions, boolean cyclePlanning, boolean craftLess) {
        return new PlannerOptions(
            allowSubstitutions,
            cyclePlanning,
            cyclePlanning,
            craftLess,
            DEFAULT_MAX_EFFORT,
            DEFAULT_MAX_IMPROVEMENT,
            DEFAULT_MAX_TIME_MILLIS,
            DEFAULT_MAX_IMPROVEMENT_MILLIS
        );
    }

    public Limits toLimits() {
        return new Limits(Math.max(1L, maxEffort), Math.max(0L, maxImprovement));
    }
}
