package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import com.y271727uy.computatio.api.amount.PlannerAmount;
import net.minecraft.Util;

final class ECOCraftingDispatchBudget {
    private long tick = Long.MIN_VALUE;
    private long deadline;
    private int remainingThisTick;
    private int remainingInPass;
    private PlannerAmount acceptedCrafts = PlannerAmount.ZERO;
    private boolean started;

    int beginPass(long currentTick, int parallelism, int requested, long nextTickTime) {
        if (tick != currentTick) {
            tick = currentTick;
            remainingThisTick = Math.max(1, parallelism);
            deadline = nextTickTime;
            started = false;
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

    boolean startCandidate() {
        if (remainingInPass <= 0 || started && !hasTime()) {
            return false;
        }

        started = true;
        return true;
    }

    boolean hasTime() {
        return deadline == Long.MAX_VALUE || Util.getNanos() - deadline < 0;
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
