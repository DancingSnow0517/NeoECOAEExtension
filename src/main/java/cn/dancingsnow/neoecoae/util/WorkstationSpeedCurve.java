package cn.dancingsnow.neoecoae.util;

/**
 * Pure, deterministic processing speed and energy-funded progress math for the standalone workstation.
 */
public final class WorkstationSpeedCurve {
    public static final int DEFAULT_DISPLAY_STEPS = 200;

    private WorkstationSpeedCurve() {
    }

    /**
     * Converts recipe processing ticks into internal half-tick progress steps.
     */
    public static int totalSteps(int processingTicks) {
        if (processingTicks <= 0) {
            throw new IllegalArgumentException("processingTicks must be positive: " + processingTicks);
        }
        return (int) Math.min(Integer.MAX_VALUE, (long) processingTicks * 2L);
    }

    /**
     * Progress steps advanced per tick given the number of installed AE2 Speed Cards (0..4).
     */
    public static int stepsPerTick(int speedCards) {
        return switch (speedCards) {
            case 1 -> 3;
            case 2 -> 5;
            case 3 -> 10;
            default -> speedCards >= 4 ? 50 : 2;
        };
    }

    /**
     * Computes cumulative energy required to reach {@code targetStep} out of {@code totalSteps}.
     */
    public static long cumulativeEnergyForStep(int totalEnergy, int targetStep, int totalSteps) {
        if (totalEnergy <= 0 || targetStep <= 0) {
            return 0L;
        }
        if (totalSteps <= 0) {
            throw new IllegalArgumentException("totalSteps must be positive: " + totalSteps);
        }
        int clampedStep = Math.min(targetStep, totalSteps);
        return Math.ceilDiv((long) totalEnergy * clampedStep, totalSteps);
    }

    /**
     * Computes the funded progress step given total paid energy so far.
     */
    public static int fundedStep(double paidEnergy, long targetStepEnergy, int targetStep, int totalEnergy, int totalSteps) {
        if (totalEnergy <= 0 || paidEnergy >= targetStepEnergy) {
            return targetStep;
        }
        if (paidEnergy <= 0.0 || totalSteps <= 0) {
            return 0;
        }
        long step = (long) (paidEnergy * totalSteps / totalEnergy);
        return (int) Math.clamp(step, 0L, targetStep);
    }

    /**
     * Scales raw step progress into a 0..{@link #DEFAULT_DISPLAY_STEPS} bar value.
     */
    public static int displayProgress(int currentStep, int totalSteps) {
        if (currentStep <= 0 || totalSteps <= 0) {
            return 0;
        }
        return (int) Math.clamp((long) currentStep * DEFAULT_DISPLAY_STEPS / totalSteps, 0L, DEFAULT_DISPLAY_STEPS);
    }
}
