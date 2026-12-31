package cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution.PlannedInputAllocation;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Mutable solve-local ledger for material sources and unconsumed byproduct credit. */
public final class MaterialProvenance {
    private final MaterialProvenance parent;
    private final Map<AEKey, Map<MaterialSource, PlannerAmount>> suppliers = new LinkedHashMap<>();
    private final Map<AEKey, Map<IPatternDetails, PlannerAmount>> creditLedger = new LinkedHashMap<>();
    private final Map<UUID, MaterialDemand> demands = new LinkedHashMap<>();
    private final List<SupplyAllocation> allocations = new ArrayList<>();
    private Map<IPatternDetails, List<PlannedInputAllocation>> fixedInputs = Map.of();
    private final Map<UUID, PlannerAmount> allocated = new LinkedHashMap<>();
    /** Only outstanding demands, in their original registration order, indexed by the complete AE key. */
    private final Map<AEKey, PendingDemands> pending = new LinkedHashMap<>();

    private static final class PendingDemands {
        final Map<UUID, MaterialDemand> demands = new LinkedHashMap<>();
        PlannerAmount amount = PlannerAmount.ZERO;
    }

    public MaterialProvenance() {
        this(null);
    }

    private MaterialProvenance(MaterialProvenance parent) {
        this.parent = parent;
    }

    public int demandCount() {
        return demands.size() + (parent == null ? 0 : parent.demandCount());
    }

    /** Forks a trial while keeping the parent unchanged until one trial is committed or all are discarded. */
    public MaterialProvenance forkTrial() {
        MaterialProvenance trial = new MaterialProvenance(this);
        trial.copyLiveState(this);
        return trial;
    }

    /** Commits one direct trial; neither it nor its siblings may be used afterwards. */
    public void commitTrial(MaterialProvenance trial) {
        if (trial.parent != this) throw new IllegalArgumentException("Not a direct provenance trial");
        demands.putAll(trial.demands);
        allocations.addAll(trial.allocations);
        allocated.putAll(trial.allocated);
        copyLiveState(trial);
    }

    private void copyLiveState(MaterialProvenance source) {
        suppliers.clear();
        source.suppliers.forEach((key, entries) -> suppliers.put(key, new LinkedHashMap<>(entries)));
        creditLedger.clear();
        source.creditLedger.forEach((key, entries) -> creditLedger.put(key, new LinkedHashMap<>(entries)));
        pending.clear();
        source.pending.forEach((key, bucket) -> {
            PendingDemands copy = new PendingDemands();
            copy.demands.putAll(bucket.demands);
            copy.amount = bucket.amount;
            pending.put(key, copy);
        });
    }

    private MaterialDemand findDemand(UUID id) {
        MaterialDemand demand = demands.get(id);
        return demand != null || parent == null ? demand : parent.findDemand(id);
    }

    private PlannerAmount allocatedAmount(UUID id) {
        PlannerAmount amount = allocated.get(id);
        if (amount != null) return amount;
        return parent == null || demands.containsKey(id) ? PlannerAmount.ZERO : parent.allocatedAmount(id);
    }

    public void register(MaterialDemand demand) {
        MaterialDemand previous = findDemand(demand.id());
        if (previous != null && !previous.equals(demand)) {
            throw new IllegalStateException("Conflicting demand identity: " + demand.id());
        }
        if (previous == null) {
            demands.put(demand.id(), demand);
            PendingDemands bucket = pending.computeIfAbsent(demand.key(), ignored -> new PendingDemands());
            bucket.demands.put(demand.id(), demand);
            bucket.amount = bucket.amount.add(demand.amount());
        }
    }

    public PlannerAmount remaining(MaterialDemand demand) {
        if (!demand.equals(findDemand(demand.id()))) {
            throw new IllegalStateException("Unregistered demand: " + demand.id());
        }
        return demand.amount().subtract(allocatedAmount(demand.id()));
    }

    public PlannerAmount pendingAmount(AEKey key) {
        PendingDemands bucket = pending.get(key);
        return bucket == null ? PlannerAmount.ZERO : bucket.amount;
    }

    /** Snapshot for demand-specific matching while allocations mutate the pending bucket. */
    public List<MaterialDemand> pendingDemands(AEKey key) {
        PendingDemands bucket = pending.get(key);
        return bucket == null ? List.of() : List.copyOf(bucket.demands.values());
    }

    /** Apportions an aggregated numeric draw to the original demands in registration order. */
    public void allocatePending(AEKey key, AEKey material, MaterialSource source, PlannerAmount amount) {
        allocatePending(key, material, source, amount, true);
    }

    private void allocatePending(AEKey key, AEKey material, MaterialSource source, PlannerAmount amount,
            boolean recordSupply) {
        requirePositive(amount);
        PendingDemands bucket = pending.get(key);
        if (bucket == null || bucket.amount.compareTo(amount) < 0) {
            throw new IllegalStateException("Supply exceeds pending demand: " + key + " amount=" + amount);
        }
        PlannerAmount left = amount;
        var iterator = bucket.demands.values().iterator();
        while (left.signum() > 0 && iterator.hasNext()) {
            MaterialDemand demand = iterator.next();
            PlannerAmount remaining = remaining(demand);
            PlannerAmount take = remaining.min(left);
            SupplyAllocation allocation = new SupplyAllocation(demand.id(), material, source, take);
            if (recordSupply) supplied(material, source, take);
            allocations.add(allocation);
            allocated.put(demand.id(), demand.amount().subtract(remaining).add(take));
            bucket.amount = bucket.amount.subtract(take);
            if (take.equals(remaining)) iterator.remove();
            left = left.subtract(take);
        }
        if (bucket.amount.isZero()) pending.remove(key);
    }

    public void consumePendingCredit(AEKey key, PlannerAmount amount) {
        requirePositive(amount);
        if (pendingAmount(key).compareTo(amount) < 0) {
            throw new IllegalStateException("Credit exceeds pending demand: " + key);
        }
        Map<IPatternDetails, PlannerAmount> consumed = previewCredit(key, amount);
        applyCreditDraw(key, consumed);
        consumed.forEach((pattern, count) -> {
            MaterialSource source = new MaterialSource.PatternOutput(pattern, false);
            allocatePending(key, key, source, count, false);
        });
    }

    /** An external solve's root demand belongs to its requesting cycle, not to the player's final output. */
    public MaterialProvenance forCycleBoundary(int componentId) {
        MaterialProvenance copy = copy();
        copy.demands.replaceAll((id, demand) -> {
            if (demand.kind() != MaterialDemand.Kind.GOAL) return demand;
            MaterialDemand boundary = new MaterialDemand(id, MaterialDemand.Kind.CYCLE_BOUNDARY,
                null, -1, componentId, demand.key(), demand.amount());
            PendingDemands bucket = copy.pending.get(demand.key());
            if (bucket != null && bucket.demands.containsKey(id)) bucket.demands.put(id, boundary);
            return boundary;
        });
        return copy;
    }

    /** Resolves a deferred numeric promise after the owning cycle has selected its physical work. */
    public void resolveDeferred(AEKey key, IPatternDetails pattern, MaterialSource resolved) {
        requireCommittedLedger();
        for (int i = 0; i < allocations.size(); i++) {
            SupplyAllocation allocation = allocations.get(i);
            if (!allocation.material().equals(key)
                    || !(allocation.source() instanceof MaterialSource.PatternOutput output)
                    || !output.primary() || output.pattern() != pattern) continue;
            Map<MaterialSource, PlannerAmount> sources = suppliers.get(key);
            PlannerAmount left = sources.get(allocation.source()).subtract(allocation.amount());
            if (left.isZero()) sources.remove(allocation.source()); else sources.put(allocation.source(), left);
            sources.merge(resolved, allocation.amount(), PlannerAmount::add);
            allocations.set(i, new SupplyAllocation(allocation.demandId(), key, resolved, allocation.amount()));
        }
    }

    /** A delegated cycle that needs no firings supplies its output from reserved stock. */
    public void resolveStockSatisfiedCycle(int componentId) {
        requireCommittedLedger();
        MaterialSource.CycleOutput cycleOutput = new MaterialSource.CycleOutput(componentId);
        for (int i = 0; i < allocations.size(); i++) {
            SupplyAllocation allocation = allocations.get(i);
            if (!cycleOutput.equals(allocation.source())) continue;
            Map<MaterialSource, PlannerAmount> sources = suppliers.get(allocation.material());
            PlannerAmount attributed = sources == null ? null : sources.get(cycleOutput);
            if (attributed == null || attributed.compareTo(allocation.amount()) < 0) {
                throw new IllegalStateException("Cycle output attribution exceeds its source total: " + allocation);
            }
            PlannerAmount left = attributed.subtract(allocation.amount());
            if (left.isZero()) sources.remove(cycleOutput); else sources.put(cycleOutput, left);
            sources.merge(MaterialSource.Stock.INSTANCE, allocation.amount(), PlannerAmount::add);
            allocations.set(i, new SupplyAllocation(allocation.demandId(), allocation.material(),
                MaterialSource.Stock.INSTANCE, allocation.amount()));
        }
    }

    /** The material may be a concrete component-sensitive alternative to the demand's key. */
    public void allocate(MaterialDemand demand, AEKey material, MaterialSource source, PlannerAmount amount) {
        SupplyAllocation allocation = new SupplyAllocation(demand.id(), material, source, amount);
        PlannerAmount remaining = remaining(demand);
        if (remaining.compareTo(amount) < 0) {
            throw new IllegalStateException("Demand over-allocation: " + demand.id());
        }
        supplied(material, source, amount);
        allocations.add(allocation);
        allocated.put(demand.id(), demand.amount().subtract(remaining).add(amount));
        subtractPending(demand, amount);
    }

    /** Consumes credit and assigns it to one demand atomically. Unused credit creates no allocation. */
    public void consumeCredit(MaterialDemand demand, AEKey material, PlannerAmount amount) {
        requirePositive(amount);
        PlannerAmount remaining = remaining(demand);
        if (remaining.compareTo(amount) < 0) {
            throw new IllegalStateException("Demand over-allocation: " + demand.id());
        }
        Map<IPatternDetails, PlannerAmount> consumed = previewCredit(material, amount);
        List<SupplyAllocation> planned = new ArrayList<>(consumed.size());
        consumed.forEach((pattern, count) -> {
            planned.add(new SupplyAllocation(demand.id(), material,
                new MaterialSource.PatternOutput(pattern, false), count));
        });
        applyCreditDraw(material, consumed);
        allocations.addAll(planned);
        allocated.put(demand.id(), demand.amount().subtract(remaining).add(amount));
        subtractPending(demand, amount);
    }

    public void credit(AEKey key, IPatternDetails pattern, PlannerAmount amount) {
        requirePositive(amount);
        creditLedger.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
            .merge(pattern, amount, PlannerAmount::add);
    }

    /** Consumes exactly {@code amount} in insertion order, or fails before changing the ledger. */
    public Map<IPatternDetails, PlannerAmount> consumeCredit(AEKey key, PlannerAmount amount) {
        Map<IPatternDetails, PlannerAmount> consumed = previewCredit(key, amount);
        applyCreditDraw(key, consumed);
        return consumed;
    }

    /** Preflight the entire draw, including source validity, before changing either ledger. */
    private Map<IPatternDetails, PlannerAmount> previewCredit(AEKey key, PlannerAmount amount) {
        requirePositive(amount);
        Map<IPatternDetails, PlannerAmount> credits = creditLedger.get(key);
        PlannerAmount available = PlannerAmount.ZERO;
        if (credits != null) {
            for (PlannerAmount credit : credits.values()) available = available.add(credit);
        }
        if (available.compareTo(amount) < 0) {
            throw new IllegalStateException("Crafted credit and provenance ledger diverged for " + key);
        }
        Map<IPatternDetails, PlannerAmount> consumed = new LinkedHashMap<>();
        PlannerAmount remaining = amount;
        for (var entry : credits.entrySet()) {
            if (remaining.isZero()) break;
            PlannerAmount drawn = remaining.min(entry.getValue());
            if (drawn.signum() <= 0) continue;
            new MaterialSource.PatternOutput(entry.getKey(), false);
            consumed.put(entry.getKey(), drawn);
            remaining = remaining.subtract(drawn);
        }
        if (remaining.signum() > 0) {
            throw new IllegalStateException("Crafted credit and provenance ledger diverged for " + key);
        }
        return consumed;
    }

    private void applyCreditDraw(AEKey key, Map<IPatternDetails, PlannerAmount> consumed) {
        Map<IPatternDetails, PlannerAmount> credits = creditLedger.get(key);
        consumed.forEach((pattern, amount) -> {
            PlannerAmount left = credits.get(pattern).subtract(amount);
            if (left.isZero()) credits.remove(pattern); else credits.put(pattern, left);
            supplied(key, new MaterialSource.PatternOutput(pattern, false), amount);
        });
        if (credits.isEmpty()) creditLedger.remove(key);
    }

    public void supplied(AEKey key, MaterialSource source, PlannerAmount amount) {
        requirePositive(amount);
        suppliers.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
            .merge(source, amount, PlannerAmount::add);
    }

    public MaterialProvenance copy() {
        MaterialProvenance copy = new MaterialProvenance();
        copy.mergeFrom(this);
        return copy;
    }

    public void mergeFrom(MaterialProvenance other) {
        mergeSuppliersFrom(other);
        other.creditLedger.forEach((key, credits) -> credits.forEach((pattern, amount) ->
            creditLedger.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                .merge(pattern, amount, PlannerAmount::add)));
    }

    public void mergeSuppliersFrom(MaterialProvenance other) {
        requireCommittedLedger();
        other.requireCommittedLedger();
        // Validate before mutating either source totals or demand allocations.
        for (MaterialDemand demand : other.demands.values()) {
            MaterialDemand previous = demands.get(demand.id());
            if (previous != null && !previous.equals(demand)) {
                throw new IllegalStateException("Conflicting demand identity: " + demand.id());
            }
            PlannerAmount combined = allocated.getOrDefault(demand.id(), PlannerAmount.ZERO)
                .add(other.allocated.getOrDefault(demand.id(), PlannerAmount.ZERO));
            if (combined.compareTo(demand.amount()) > 0) {
                throw new IllegalStateException("Demand over-allocation during merge: " + demand.id());
            }
        }
        other.demands.values().forEach(this::register);
        allocations.addAll(other.allocations);
        other.allocated.forEach((id, amount) -> {
            allocated.merge(id, amount, PlannerAmount::add);
            subtractPending(demands.get(id), amount);
        });
        other.suppliers.forEach((key, sources) -> sources.forEach((source, amount) ->
            suppliers.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                .merge(source, amount, PlannerAmount::add)));
    }

    public void replaceWith(MaterialProvenance other) {
        if (other == this) return;
        requireCommittedLedger();
        other.requireCommittedLedger();
        suppliers.clear();
        creditLedger.clear();
        demands.clear();
        allocations.clear();
        allocated.clear();
        pending.clear();
        mergeFrom(other);
    }

    private void subtractPending(MaterialDemand demand, PlannerAmount amount) {
        PendingDemands bucket = pending.get(demand.key());
        bucket.amount = bucket.amount.subtract(amount);
        if (allocated.get(demand.id()).equals(demand.amount())) bucket.demands.remove(demand.id());
        if (bucket.amount.isZero()) pending.remove(demand.key());
    }

    /** Bind only after the complete physical task vector has passed replay. */
    public void bindFixedInputs(Map<IPatternDetails, List<PlannedInputAllocation>> inputs) {
        requireCommittedLedger();
        fixedInputs = Collections.unmodifiableMap(inputs);
    }

    public ExecutionProvenance freeze() {
        requireCommittedLedger();
        return new ExecutionProvenance(suppliers, demands, allocations, fixedInputs);
    }

    private void requireCommittedLedger() {
        if (parent != null) throw new IllegalStateException("Operation requires committed provenance");
    }

    private static void requirePositive(PlannerAmount amount) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("amount must be positive");
    }
}
