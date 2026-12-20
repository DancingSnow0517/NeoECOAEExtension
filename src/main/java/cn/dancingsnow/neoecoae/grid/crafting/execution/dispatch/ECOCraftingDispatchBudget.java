package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import net.minecraft.Util;

final class ECOCraftingDispatchBudget {
    private long tick = Long.MIN_VALUE;
    private long deadline;
    private int remaining;
    private boolean started;

    int beginPass(long currentTick, int parallelism, int requested, long nextTickTime) {
        if (tick != currentTick) {
            tick = currentTick;
            remaining = Math.max(1, parallelism);
            deadline = nextTickTime;
            started = false;
        }

        return Math.min(remaining, Math.max(0, requested));
    }

    boolean startCandidate() {
        if (remaining <= 0 || started && !hasTime()) {
            return false;
        }

        started = true;
        return true;
    }

    boolean hasTime() {
        return deadline == Long.MAX_VALUE || Util.getNanos() - deadline < 0;
    }

    void accept(long crafts) {
        if (crafts <= 0 || crafts > remaining) {
            throw new IllegalStateException("Invalid accepted craft count: " + crafts);
        }

        remaining -= (int) crafts;
    }
}
