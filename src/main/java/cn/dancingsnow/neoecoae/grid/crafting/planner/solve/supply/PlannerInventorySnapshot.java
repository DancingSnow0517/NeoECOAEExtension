package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import org.jetbrains.annotations.Nullable;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.PlannerCounter;

/** Immutable exact stock shared by calculation probes and candidate retries. */
public final class PlannerInventorySnapshot {
    private final AEKey[] keys;
    private final PlannerAmount[] amounts;
    private final java.util.Map<AEKey, PlannerAmount> exactAmounts;
    private final java.util.Set<AEKey> unboundedKeys;
    private final int positiveEntries;
    private final boolean negativeStock;

    private final @Nullable Integer captureServerTick;

    private PlannerInventorySnapshot(java.util.Map<AEKey, PlannerAmount> inventory,
            java.util.Set<AEKey> unboundedKeys, @Nullable Integer captureServerTick) {
        this.captureServerTick = captureServerTick;
        this.keys = new AEKey[inventory.size()];
        this.amounts = new PlannerAmount[inventory.size()];
        this.unboundedKeys = java.util.Set.copyOf(unboundedKeys);
        int index = 0, positive = 0;
        boolean negative = false;
        for (var entry : inventory.entrySet()) {
            keys[index] = entry.getKey();
            PlannerAmount amount = entry.getValue();
            amounts[index++] = amount;
            int sign = amount.signum();
            if (sign > 0) positive++;
            else if (sign < 0) negative = true;
        }
        this.positiveEntries = positive;
        this.negativeStock = negative;
        this.exactAmounts = java.util.Map.copyOf(inventory);
    }

    /** Lazily computed content hash; 0 means not yet computed (a real 0 is merely recomputed). */
    private int contentHash;

    /** Content hash of amounts and unbounded keys, computed once per immutable snapshot. */
    public int contentHash() {
        int hash = contentHash;
        if (hash == 0) {
            hash = 31 * exactAmounts.hashCode() + unboundedKeys.hashCode();
            contentHash = hash;
        }
        return hash;
    }

    /** Same exact stock; identity and the cached hashes short-cut the common cases without a full scan. */
    public boolean sameContent(PlannerInventorySnapshot other) {
        if (other == this) return true;
        return other != null && contentHash() == other.contentHash()
            && unboundedKeys.equals(other.unboundedKeys) && exactAmounts.equals(other.exactAmounts);
    }

    /** Trusted derivation: arrays and map are freshly built by this class and never escape mutable. */
    private PlannerInventorySnapshot(AEKey[] keys, PlannerAmount[] amounts,
            java.util.Map<AEKey, PlannerAmount> exactAmounts, java.util.Set<AEKey> unboundedKeys,
            int positiveEntries, boolean negativeStock, @Nullable Integer captureServerTick) {
        this.keys = keys;
        this.amounts = amounts;
        this.exactAmounts = java.util.Collections.unmodifiableMap(exactAmounts);
        this.unboundedKeys = unboundedKeys;
        this.positiveEntries = positiveEntries;
        this.negativeStock = negativeStock;
        this.captureServerTick = captureServerTick;
    }

    public static PlannerInventorySnapshot of(KeyCounter inventory) {
        return of(inventory, java.util.Set.of());
    }

    public static PlannerInventorySnapshot of(KeyCounter inventory, java.util.Set<AEKey> unboundedKeys) {
        var amounts = new java.util.LinkedHashMap<AEKey, PlannerAmount>();
        for (var entry : inventory) {
            if (entry.getLongValue() <= 0) continue;
            amounts.put(entry.getKey(), PlannerAmount.of(entry.getLongValue()));
        }
        return exact(amounts, unboundedKeys);
    }

    public static PlannerInventorySnapshot exact(java.util.Map<AEKey, PlannerAmount> inventory,
            java.util.Set<AEKey> unboundedKeys) {
        return exact(inventory, unboundedKeys, null);
    }

    public static PlannerInventorySnapshot exact(java.util.Map<AEKey, PlannerAmount> inventory,
            java.util.Set<AEKey> unboundedKeys, @Nullable Integer captureServerTick) {
        return new PlannerInventorySnapshot(inventory, unboundedKeys, captureServerTick);
    }

    /** Tick passed to the inventory sampler (not the last provider update or the confirmation tick). */
    public @Nullable Integer captureServerTick() { return captureServerTick; }
    public java.util.Map<AEKey, PlannerAmount> amounts() { return exactAmounts; }
    public PlannerAmount amountOf(AEKey key) { return exactAmounts.getOrDefault(key, PlannerAmount.ZERO); }
    public java.util.Set<AEKey> unboundedKeys() { return unboundedKeys; }

    /** Same point value as the initialized worker counter, including its unbounded marker. */
    public PlannerAmount storedAmount(AEKey key) {
        return isUnbounded(key) ? PlannerCounter.UNBOUNDED_MARKER : amountOf(key);
    }

    // Models that previously initialized a counter must still reject malformed stock, even for unrelated keys.
    public void requireValidStock() {
        if (negativeStock) throw new IllegalArgumentException("negative planner counter amount");
    }

    public PlannerCounter newStoredCounter() {
        requireValidStock();
        return new PlannerCounter(keys, amounts, unboundedKeys, Math.max(positiveEntries, unboundedKeys.size()));
    }

    public java.util.Set<AEKey> copyStoredKeys() {
        requireValidStock();
        var result = new java.util.LinkedHashSet<AEKey>();
        for (int i = 0; i < keys.length; i++) if (!amounts[i].isZero()) result.add(keys[i]);
        result.addAll(unboundedKeys);
        return result;
    }

    public boolean isUnbounded(AEKey key) {
        return unboundedKeys.contains(key);
    }

    /** The same stock with {@code reserved} amounts set aside; unbounded keys stay unbounded. */
    public PlannerInventorySnapshot withoutReserved(java.util.Map<AEKey, PlannerAmount> reserved) {
        if (reserved.isEmpty()) return this;
        var remaining = new java.util.LinkedHashMap<AEKey, PlannerAmount>();
        for (int i = 0; i < keys.length; i++) {
            PlannerAmount held = reserved.get(keys[i]);
            PlannerAmount amount = amounts[i];
            if (held != null && !unboundedKeys.contains(keys[i])) {
                amount = amount.subtract(held).max(PlannerAmount.ZERO);
            }
            remaining.put(keys[i], amount);
        }
        return new PlannerInventorySnapshot(remaining, unboundedKeys, captureServerTick);
    }

    /**
     * Stock left after {@code consumed}, built in one pass instead of counter + map copy + {@code Map.copyOf}.
     * Equals {@code exact(counter.asMap(), unbounded)} for a counter filled from this stock, debited by
     * {@code consumed} (clamped at zero) and then marked {@code unbounded}: key order is preserved, exhausted
     * finite keys are dropped and unbounded keys carry {@link PlannerCounter#UNBOUNDED_MARKER}.
     */
    public PlannerInventorySnapshot remainingAfter(java.util.Map<AEKey, PlannerAmount> consumed,
            java.util.Set<AEKey> unbounded) {
        int capacity = keys.length + unbounded.size();
        AEKey[] resultKeys = new AEKey[capacity];
        PlannerAmount[] resultAmounts = new PlannerAmount[capacity];
        var exact = new java.util.HashMap<AEKey, PlannerAmount>(Math.max(16, capacity * 4 / 3 + 1));
        int size = 0, positive = 0;
        for (int i = 0; i < keys.length; i++) {
            AEKey key = keys[i];
            PlannerAmount amount;
            if (unbounded.contains(key)) {
                amount = PlannerCounter.UNBOUNDED_MARKER;
            } else {
                amount = amounts[i];
                PlannerAmount used = consumed.get(key);
                if (used != null) amount = amount.subtract(used);
                if (amount.signum() <= 0) continue;
            }
            if (exact.putIfAbsent(key, amount) != null) continue;
            resultKeys[size] = key;
            resultAmounts[size++] = amount;
            positive++;
        }
        for (AEKey key : unbounded) {
            if (exact.putIfAbsent(key, PlannerCounter.UNBOUNDED_MARKER) != null) continue;
            resultKeys[size] = key;
            resultAmounts[size++] = PlannerCounter.UNBOUNDED_MARKER;
            positive++;
        }
        if (size < capacity) {
            resultKeys = java.util.Arrays.copyOf(resultKeys, size);
            resultAmounts = java.util.Arrays.copyOf(resultAmounts, size);
        }
        return new PlannerInventorySnapshot(resultKeys, resultAmounts, exact, java.util.Set.copyOf(unbounded),
            positive, false, captureServerTick);
    }

    /** Independent bounded projection for APIs that still require long-valued stock. */
    public KeyCounter toKeyCounter() {
        KeyCounter result = new KeyCounter();
        for (int i = 0; i < keys.length; i++) result.set(keys[i], amounts[i].longValueSaturated());
        unboundedKeys.forEach(key -> result.set(key, Long.MAX_VALUE));
        return result;
    }
}
