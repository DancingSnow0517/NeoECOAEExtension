package cn.dancingsnow.neoecoae.computation.engine.exec;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AE2-compatible unit-normalized progress and elapsed-time tracker.
 *
 * <p>Mirrors AE2 26.4's {@code ElapsedTimeTracker}: work for every resource key is normalized by
 * its {@code amountPerUnit} divisor (e.g. {@code 1} for items, {@code 1000} for fluids) so fluids
 * do not drown out item progress, and exposes {@link #startItemCount()} = {@link Integer#MAX_VALUE}
 * and {@link #remainingItemCount()} scaled to {@code Integer.MAX_VALUE * (1 - progress)} so AE2's
 * native {@code CraftingCPUScreen} ETA formula works out of the box.</p>
 */
public final class NormalizedProgressTracker {
    private static final double SCALE = Integer.MAX_VALUE;

    private final Map<Integer, Long> startedWorkByUnit = new LinkedHashMap<>();
    private final Map<Integer, Long> completedWorkByUnit = new LinkedHashMap<>();
    private long elapsedTimeNanos;
    private long lastNanos;
    private boolean hasLastNanos;

    public NormalizedProgressTracker() {
        this.lastNanos = System.nanoTime();
        this.hasLastNanos = true;
    }

    public void reset(long nowNanos) {
        startedWorkByUnit.clear();
        completedWorkByUnit.clear();
        elapsedTimeNanos = 0L;
        lastNanos = nowNanos;
        hasLastNanos = true;
    }

    public void addExpectedWork(long amount, int amountPerUnit) {
        if (amount <= 0L) {
            return;
        }
        int unit = Math.max(1, amountPerUnit);
        startedWorkByUnit.merge(unit, amount, CompiledExecutionPlan::saturatingAdd);
    }

    public void recordCompletedWork(long amount, int amountPerUnit) {
        if (amount <= 0L) {
            return;
        }
        int unit = Math.max(1, amountPerUnit);
        long started = startedWorkByUnit.getOrDefault(unit, 0L);
        long next = CompiledExecutionPlan.saturatingAdd(completedWorkByUnit.getOrDefault(unit, 0L), amount);
        if (started > 0L && next > started) {
            next = started;
        }
        completedWorkByUnit.put(unit, next);
    }

    public void tick(long nowNanos) {
        if (!isWorkComplete() && hasLastNanos) {
            long delta = nowNanos - lastNanos;
            if (delta > 0L) {
                elapsedTimeNanos += delta;
            }
        }
        lastNanos = nowNanos;
        hasLastNanos = true;
    }

    public boolean isWorkComplete() {
        if (startedWorkByUnit.isEmpty()) {
            return true;
        }
        for (Map.Entry<Integer, Long> e : startedWorkByUnit.entrySet()) {
            long started = e.getValue();
            if (started > 0L && completedWorkByUnit.getOrDefault(e.getKey(), 0L) < started) {
                return false;
            }
        }
        return true;
    }

    public float progress() {
        double totalStarted = 0.0D;
        double totalCompleted = 0.0D;
        for (Map.Entry<Integer, Long> e : startedWorkByUnit.entrySet()) {
            int unit = Math.max(1, e.getKey());
            double started = (double) e.getValue() / unit;
            double completed = (double) completedWorkByUnit.getOrDefault(unit, 0L) / unit;
            totalStarted += started;
            totalCompleted += Math.min(started, completed);
        }
        if (totalStarted <= 0.0D) {
            return 1.0F;
        }
        return Math.clamp((float) (totalCompleted / totalStarted), 0.0F, 1.0F);
    }

    public long elapsedTimeNanos() {
        return elapsedTimeNanos;
    }

    public long startItemCount() {
        return Integer.MAX_VALUE;
    }

    public long remainingItemCount() {
        return Math.max(0L, (long) (int) (SCALE - progress() * SCALE));
    }

    public Map<Integer, Long> startedWorkSnapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(startedWorkByUnit));
    }

    public Map<Integer, Long> completedWorkSnapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(completedWorkByUnit));
    }

    public void restore(
        long elapsedNanos,
        Map<Integer, Long> started,
        Map<Integer, Long> completed,
        long nowNanos
    ) {
        this.elapsedTimeNanos = Math.max(0L, elapsedNanos);
        this.startedWorkByUnit.clear();
        started.forEach((unit, amt) -> {
            if (unit != null && unit > 0 && amt != null && amt > 0L) {
                this.startedWorkByUnit.put(unit, amt);
            }
        });
        this.completedWorkByUnit.clear();
        completed.forEach((unit, amt) -> {
            if (unit != null && unit > 0 && amt != null && amt > 0L) {
                this.completedWorkByUnit.put(unit, amt);
            }
        });
        this.lastNanos = nowNanos;
        this.hasLastNanos = true;
    }
}
