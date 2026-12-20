package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import net.minecraft.Util;

final class ECOCraftingDispatchBudget {
    private long tick = Long.MIN_VALUE;
    private long deadline;
    private int remainingThisTick;
    private int remainingInPass;
    private int acceptedCrafts;
    private boolean started;

    int beginPass(long currentTick, int parallelism, int requested, long nextTickTime) {
        if (tick != currentTick) {
            tick = currentTick;
            remainingThisTick = Math.max(1, parallelism);
            deadline = nextTickTime;
            started = false;
        }

        acceptedCrafts = 0;
        remainingInPass = Math.min(remainingThisTick, Math.max(0, requested));
        return remainingInPass;
    }

    int remainingInPass() {
        return remainingInPass;
    }

    int acceptedCrafts() {
        return acceptedCrafts;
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

    boolean accept(long crafts) {
        return accept(crafts, false);
    }

    /** One successful smart push consumes one slot, even when it carries many recipe copies. */
    boolean accept(long crafts, boolean merged) {
        if (crafts == 0) {
            return false;
        }

        long cost = merged ? 1L : crafts;
        if (crafts < 0 || cost > remainingInPass) {
            throw new IllegalStateException("Invalid accepted craft count: " + crafts);
        }

        remainingThisTick -= (int) cost;
        remainingInPass -= (int) cost;
        // Only the legacy executeCrafting return value is int-sized. Accounting uses the full receipt.
        acceptedCrafts += (int) Math.min(crafts, Integer.MAX_VALUE - acceptedCrafts);
        return true;
    }
}
