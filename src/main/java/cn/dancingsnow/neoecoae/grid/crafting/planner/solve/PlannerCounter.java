package cn.dancingsnow.neoecoae.grid.crafting.planner.solve;

import com.y271727uy.computatio.api.amount.PlannerAmount;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

import java.util.Map;

/** Exact planner-side counter. Conversion to AE2's long counter is explicit. */
public final class PlannerCounter implements Iterable<Map.Entry<AEKey, PlannerAmount>> {
    public static final PlannerAmount UNBOUNDED_MARKER = PlannerAmount.of(Long.MAX_VALUE);
    private final Map<AEKey, PlannerAmount> values = new Object2ObjectLinkedOpenHashMap<>();
    private final java.util.Set<AEKey> unbounded = new java.util.LinkedHashSet<>();

    public void setUnbounded(AEKey key) {
        values.put(key, UNBOUNDED_MARKER);
        unbounded.add(key);
    }

    public boolean isUnbounded(AEKey key) { return unbounded.contains(key); }

    public java.util.Set<AEKey> unboundedKeys() { return unbounded; }

    public PlannerAmount available(AEKey key, PlannerAmount requested) {
        return isUnbounded(key) ? requested : requested.min(get(key));
    }

    public PlannerAmount get(AEKey key) {
        return values.getOrDefault(key, PlannerAmount.ZERO);
    }

    public void set(AEKey key, PlannerAmount amount) {
        if (amount.signum() < 0) throw new IllegalArgumentException("negative planner counter amount");
        unbounded.remove(key);
        if (amount.isZero()) values.remove(key);
        else values.put(key, amount);
    }

    public void add(AEKey key, PlannerAmount amount) {
        set(key, get(key).add(amount));
    }

    public void add(AEKey key, long amount) {
        add(key, PlannerAmount.of(amount));
    }

    public void remove(AEKey key, PlannerAmount amount) {
        if (amount.signum() < 0) throw new IllegalArgumentException("negative removal");
        if (isUnbounded(key)) return;
        PlannerAmount current = get(key);
        if (current.compareTo(amount) < 0) throw new IllegalArgumentException("counter underflow");
        set(key, current.subtract(amount));
    }

    boolean isEmpty() {
        return values.isEmpty();
    }

    public Map<AEKey, PlannerAmount> asMap() {
        return values;
    }

    /**
     * Stable keys for loops that consume this counter. Fastutil entries refer to table slots and become
     * invalid when removal shifts or rehashes the table; copying the entry list does not detach them.
     * Read quantities through available/get at the time of consumption instead.
     */
    java.util.List<AEKey> keysSnapshot() {
        return new java.util.ArrayList<>(values.keySet());
    }

    PlannerCounter copy() {
        PlannerCounter copy = new PlannerCounter();
        copy.values.putAll(values);
        copy.unbounded.addAll(unbounded);
        return copy;
    }

    void replaceFrom(PlannerCounter source) {
        values.clear();
        values.putAll(source.values);
        unbounded.clear();
        unbounded.addAll(source.unbounded);
    }

    KeyCounter toKeyCounterExact(String stage) {
        KeyCounter result = new KeyCounter();
        for (var entry : values.entrySet()) {
            if (!entry.getValue().fitsLong()) {
                throw new ArithmeticException(stage + " exceeds AE2 long range for " + entry.getKey()
                    + ": " + entry.getValue());
            }
            result.set(entry.getKey(), entry.getValue().longValueExact());
        }
        return result;
    }

    @Override
    public java.util.Iterator<Map.Entry<AEKey, PlannerAmount>> iterator() {
        return values.entrySet().iterator();
    }
}
