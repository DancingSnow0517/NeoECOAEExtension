package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

final class ECOCraftingDispatchBudget {
    // A candidate includes its first provider and offer. Extra providers and offers each cost
    // another step, regardless of batch size. This bounds single-copy loops on very large CPUs.
    private static final int MAX_STEPS_PER_TICK = 256;

    private long tick = Long.MIN_VALUE;
    private int remainingThisTick;
    private int remainingSteps;
    private int remainingInPass;
    private PlannerAmount acceptedCrafts = PlannerAmount.ZERO;

    int beginPass(long currentTick, int parallelism, int requested) {
        if (tick != currentTick) {
            tick = currentTick;
            remainingThisTick = Math.max(1, parallelism);
            remainingSteps = MAX_STEPS_PER_TICK;
        }

        acceptedCrafts = PlannerAmount.ZERO;
        remainingInPass = remainingSteps > 0 ? Math.min(remainingThisTick, Math.max(0, requested)) : 0;
        return remainingInPass;
    }

    int remainingInPass() {
        return remainingInPass;
    }

    int acceptedCrafts() {
        // Only the legacy executeCrafting return value is int-sized.
        return (int) Math.min(Integer.MAX_VALUE, acceptedCrafts.longValueSaturated());
    }

    boolean hasSteps() {
        return remainingInPass > 0 && remainingSteps > 0;
    }

    boolean tryStartStep() {
        if (!hasSteps()) {
            return false;
        }

        remainingSteps--;
        return true;
    }

    /** A positive receipt consumes one dispatch slot, including a partially accepted batch. */
    boolean accept(PlannerAmount crafts) {
        if (crafts.isZero()) {
            return false;
        }

        if (crafts.signum() < 0 || remainingInPass <= 0) {
            throw new IllegalStateException("Invalid accepted craft count: " + crafts);
        }

        remainingThisTick--;
        remainingInPass--;
        acceptedCrafts = acceptedCrafts.add(crafts);
        return true;
    }
}
