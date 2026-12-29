package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import com.y271727uy.computatio.api.amount.PlannerAmount;

final class ECOCraftingDispatchBudget {
    private long tick = Long.MIN_VALUE;
    private int remainingThisTick;
    private int remainingInPass;
    private PlannerAmount acceptedCrafts = PlannerAmount.ZERO;

    int beginPass(long currentTick, int parallelism, int requested) {
        if (tick != currentTick) {
            tick = currentTick;
            remainingThisTick = Math.max(1, parallelism);
        }

        acceptedCrafts = PlannerAmount.ZERO;
        remainingInPass = Math.min(remainingThisTick, Math.max(0, requested));
        return remainingInPass;
    }

    int remainingInPass() {
        return remainingInPass;
    }

    int acceptedCrafts() {
        // Only the legacy executeCrafting return value is int-sized.
        return (int) Math.min(Integer.MAX_VALUE, acceptedCrafts.longValueSaturated());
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
