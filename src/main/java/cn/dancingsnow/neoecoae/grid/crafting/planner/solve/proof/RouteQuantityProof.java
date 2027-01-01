package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof;

import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.OptimisticSupplyModel;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;
import appeng.api.stacks.AEKey;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningBudget;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.component.CycleComponent;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleStateEquation;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** Optimistic, exact-quantity proofs; unknown capacity always means infinity, never zero. */
public final class RouteQuantityProof {
    private static final int MAX_REVISIONS = 65_536;
    private static final int MAX_BRANCH_PROOFS = 256;

    private RouteQuantityProof() {}

    public static @Nullable Prepared prepare(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            ECOCancellation cancellation
    ) throws InterruptedException {
        OptimisticSupplyModel model = OptimisticSupplyModel.compile(network, cancellation);
        return model == null ? null : new Prepared(model, inventory);
    }

    public static @Nullable Prepared prepareBounded(CompiledNetwork network, PlannerInventorySnapshot inventory,
            ECOCancellation cancellation) throws InterruptedException {
        try {
            return prepare(network, inventory, allowance(cancellation, 200_000L, 50_000_000L));
        } catch (ECOPlanningBudget.Exhausted unknown) {
            return null;
        }
    }

    public record Assessment(Prepared supply, @Nullable PlannerAmount insufficientOutput) {}

    /** Share one allowance across compilation and propagation before a dense cycle solve. */
    public static @Nullable Assessment beforeCycles(CompiledNetwork network, PlannerInventorySnapshot owned,
            long requested, ECOPlanningBudget parent) throws InterruptedException {
        var budget = parent.slice(400_000L, 500_000_000L);
        try {
            Prepared prepared = prepare(network, owned, budget);
            return prepared == null ? null : new Assessment(prepared,
                prepared.propagate(requested, Map.of(), Set.of(), budget));
        } catch (ECOPlanningBudget.Exhausted unknown) {
            parent.checkpoint();
            return null;
        }
    }

    private static ECOPlanningBudget allowance(ECOCancellation parent, long work, long nanos) {
        return parent instanceof ECOPlanningBudget budget ? budget.slice(work, nanos)
            : new ECOPlanningBudget(parent, work, nanos, System::nanoTime);
    }

    /** Invocation-local immutable stock and structure; never reuses another order's numeric proof. */
    public static final class Prepared {
        private record Branch(long requested, Map<AEKey, Integer> choices) {}
        private final OptimisticSupplyModel model;
        private final PlannerInventorySnapshot inventory;
        private final Map<Branch, Boolean> branchProofs = new Object2ObjectOpenHashMap<>();
        private long proofNanos;
        private long checkpoints;
        private int calls;
        private int cacheHits;
        private int limited;
        private String explanation = "";

        public String metrics() {
            return "proofCalls=" + calls + " proofCacheHits=" + cacheHits + " proofLimited=" + limited
                + " proofCheckpoints=" + checkpoints + " branchProofMs=" + proofNanos / 1_000_000.0D;
        }

        public String explanation() { return explanation; }

        private Prepared(OptimisticSupplyModel model, PlannerInventorySnapshot inventory) {
            this.model = model;
            this.inventory = inventory;
        }

        public boolean goalUnreachable(ECOCancellation cancellation) throws InterruptedException {
            return RouteAvailabilityProof.goalUnreachable(model, inventory, cancellation);
        }

        /** Even with free inputs, each firing can supply at most the largest gross yield of the goal. */
        public PlannerAmount minimumGoalFirings(long requested, ECOCancellation cancellation)
                throws InterruptedException {
            if (model.emitted.contains(model.goal) || inventory.isUnbounded(model.goal)) {
                return PlannerAmount.ZERO;
            }
            var largest = PlannerAmount.ZERO;
            for (var producer : model.producers.getOrDefault(model.goal, List.of())) {
                cancellation.checkpoint();
                largest = largest.max(producer.amount());
            }
            var needed = PlannerAmount.of(requested).subtract(inventory.amountOf(model.goal));
            return largest.isZero() || needed.signum() <= 0 ? PlannerAmount.ZERO : needed.ceilDiv(largest);
        }

        public boolean rejectsBranch(long requested, Map<AEKey, Integer> choices, Set<AEKey> fixed,
                ECOCancellation cancellation) throws InterruptedException {
            cancellation.checkpoint();
            var signature = new Object2IntOpenHashMap<AEKey>(Math.min(model.variableKeys.size(), fixed.size()));
            for (AEKey key : model.variableKeys) {
                if (fixed.contains(key)) signature.put(key, choices.getOrDefault(key, 0).intValue());
            }
            Branch branch = new Branch(requested, signature);
            Boolean cached = branchProofs.get(branch);
            if (cached != null) { cacheHits++; return cached; }
            boolean rejected = insufficientOutput(requested, choices, fixed, cancellation) != null;
            if (branchProofs.size() < MAX_BRANCH_PROOFS) branchProofs.put(new Branch(requested, Map.copyOf(signature)), rejected);
            return rejected;
        }

        public @Nullable PlannerAmount insufficientOutput(
                long requested,
                List<AEKey> dagOrder,
                ECOCancellation cancellation
        ) throws InterruptedException {
            return insufficientOutput(requested, Map.of(), Set.of(), dagOrder, cancellation);
        }

        /** Both lists must come from the full producer graph, before selecting a route. */
        public @Nullable PlannerAmount mandatoryCycleBound(
                long requested,
                List<AEKey> dagOrder,
                List<CycleComponent> cycles,
                ECOCancellation cancellation
        ) throws InterruptedException {
            if (requested <= 0) {
                return null;
            }
            var budget = allowance(cancellation, 200_000L, 50_000_000L);
            try {
                var required = new Object2ObjectOpenHashMap<AEKey, PlannerAmount>();
                var bound = mandatoryInputBound(requested, dagOrder, required, budget);
                if (bound != null || required.isEmpty()) {
                    return bound;
                }
                for (var cycle : cycles) {
                    for (var key : cycle.members()) {
                        budget.checkpoint();
                        var demand = required.get(key);
                        if (demand == null) {
                            continue;
                        }
                        var available = inventory.amountOf(key).max(PlannerAmount.ZERO);
                        if (demand.compareTo(available) <= 0) {
                            continue;
                        }
                        // One balance covers all demanded forms of this material together.
                        if (insufficientCycleStock(cycle.members(), required, budget)) {
                            explanation = "no material balance for mandatory inputs of cycle " + cycle.componentId()
                                    + " including " + key + ">=" + demand + ", stock=" + available;
                            return PlannerAmount.of(requested - 1);
                        }
                        break;
                    }
                }
            } catch (ECOPlanningBudget.Exhausted unknown) {
                cancellation.checkpoint();
            }
            return null;
        }

        /**
         * External ingredients and flexible inputs are free. A co-product could satisfy
         * both a downstream demand and a conversion, so skip that component entirely.
         */
        private boolean insufficientCycleStock(
                List<AEKey> members,
                Map<AEKey, PlannerAmount> required,
                ECOCancellation cancellation
        ) throws InterruptedException {
            int size = members.size();
            var index = new Object2IntOpenHashMap<AEKey>(size);
            index.defaultReturnValue(-1);
            var available = new PlannerAmount[size];
            var target = new PlannerAmount[size];
            for (int i = 0; i < size; i++) {
                cancellation.checkpoint();
                var key = members.get(i);
                if (inventory.isUnbounded(key) || model.emitted.contains(key)) {
                    return false;
                }
                index.put(key, i);
                available[i] = inventory.amountOf(key).max(PlannerAmount.ZERO);
                target[i] = required.getOrDefault(key, PlannerAmount.ZERO);
            }

            var columns = new ArrayList<Map<Integer, PlannerAmount>>(size);
            for (var key : members) {
                for (var producer : model.producers.getOrDefault(key, List.of())) {
                    cancellation.checkpoint();
                    var recipe = producer.recipe();
                    if (recipe.outputs().size() != 1) {
                        return false;
                    }
                    var column = new Object2ObjectOpenHashMap<Integer, PlannerAmount>();
                    column.put(index.getInt(key), producer.amount().negate());
                    for (var input : recipe.inputs()) {
                        cancellation.checkpoint();
                        if (input.alternatives().size() != 1) {
                            continue;
                        }
                        var fixed = input.alternatives().getFirst();
                        int slot = index.getInt(fixed.key());
                        if (slot >= 0) {
                            column.merge(slot, input.multiplier().multiply(fixed.units()), PlannerAmount::add);
                        }
                    }
                    column.values().removeIf(PlannerAmount::isZero);
                    columns.add(column);
                }
            }
            var balance = CycleStateEquation.solveSparseAmounts(
                    columns, new boolean[size], available, target, true, cancellation
            );
            return balance.status() == CycleStateEquation.Status.INFEASIBLE;
        }

        /**
         * The forward bound lets sibling recipes each spend the whole stock. Walk the DAG
         * goal-first to sum unavoidable demand before consuming stock and rounding up batches.
         * Only single-output recipes with identical input costs can force the next demand.
         */
        private @Nullable PlannerAmount mandatoryInputBound(
                long requested,
                List<AEKey> dagOrder,
                Map<AEKey, PlannerAmount> required,
                ECOCancellation cancellation
        ) throws InterruptedException {
            required.put(model.goal, PlannerAmount.of(requested));
            for (var key : dagOrder) {
                cancellation.checkpoint();
                var demand = required.remove(key);
                if (demand == null || model.emitted.contains(key) || inventory.isUnbounded(key)) {
                    continue;
                }
                var available = inventory.amountOf(key).max(PlannerAmount.ZERO);
                if (demand.compareTo(available) <= 0) {
                    continue;
                }

                var producers = model.producers.getOrDefault(key, List.of());
                if (producers.isEmpty()) {
                    explanation = "mandatory input " + key + " needs at least " + demand + ", stock=" + available;
                    return PlannerAmount.of(requested - 1);
                }
                var first = producers.getFirst();
                var recipe = first.recipe();
                if (recipe.outputs().size() != 1 || producers.stream().anyMatch(other ->
                        !other.recipe().outputs().equals(recipe.outputs())
                                || !other.recipe().inputs().equals(recipe.inputs()))) {
                    continue;
                }

                var firings = demand.subtract(available).ceilDiv(first.amount());
                for (var input : recipe.inputs()) {
                    cancellation.checkpoint();
                    if (input.alternatives().size() == 1) {
                        var fixed = input.alternatives().getFirst();
                        var amount = firings.multiply(input.multiplier()).multiply(fixed.units());
                        required.merge(fixed.key(), amount, PlannerAmount::add);
                    }
                }
            }
            return null;
        }

        public @Nullable PlannerAmount insufficientOutput(long requested, Map<AEKey, Integer> choices, Set<AEKey> fixed,
                ECOCancellation cancellation) throws InterruptedException {
            return insufficientOutput(requested, choices, fixed, null, cancellation);
        }

        private @Nullable PlannerAmount insufficientOutput(
                long requested,
                Map<AEKey, Integer> choices,
                Set<AEKey> fixed,
                @Nullable List<AEKey> dagOrder,
                ECOCancellation cancellation
        ) throws InterruptedException {
            boolean global = fixed.isEmpty();
            ECOPlanningBudget budget = allowance(cancellation, global ? 200_000L : 25_000L,
                global ? 50_000_000L : 10_000_000L);
            long started = System.nanoTime();
            calls++;
            try {
                if (dagOrder != null && requested > 0) {
                    var bound = mandatoryInputBound(requested, dagOrder, new Object2ObjectOpenHashMap<>(), budget);
                    if (bound != null) {
                        return bound;
                    }
                }
                return propagate(requested, choices, fixed, budget);
            } catch (ECOPlanningBudget.Exhausted unknown) {
                limited++;
                return null;
            } finally {
                proofNanos += System.nanoTime() - started;
                checkpoints += budget.work();
            }
        }

        private record Limit(PlannerAmount firings, PlannerAmount output, OptimisticSupplyModel.InputGroup input) {}

        private @Nullable PlannerAmount propagate(long requested, Map<AEKey, Integer> choices, Set<AEKey> fixed,
                ECOCancellation cancellation) throws InterruptedException {
            if (requested <= 0) return null;
            Map<AEKey, PlannerAmount> finite = new Object2ObjectOpenHashMap<>(model.keys.size());
            Map<AEKey, List<Limit>> reasons = fixed.isEmpty() ? new Object2ObjectOpenHashMap<>(model.keys.size()) : null;
            ArrayDeque<AEKey> queue = new ArrayDeque<>(model.keys);
            Set<AEKey> queued = new ObjectOpenHashSet<>(model.keys);
            PlannerAmount target = PlannerAmount.of(requested);
            int revisions = 0;
            while (!queue.isEmpty() && revisions++ < MAX_REVISIONS) {
                cancellation.checkpoint();
                AEKey key = queue.removeFirst();
                queued.remove(key);
                if (model.emitted.contains(key) || inventory.isUnbounded(key)) continue;
                PlannerAmount bound = inventory.amountOf(key).max(PlannerAmount.ZERO);
                List<Limit> limits = reasons == null ? null : new ArrayList<>();
                boolean infinite = false;
                for (var production : model.producers.getOrDefault(key, java.util.List.of())) {
                    cancellation.checkpoint();
                    var recipe = production.recipe();
                    if (!recipe.allowed(choices, fixed)) continue;
                    PlannerAmount firings = null;
                    OptimisticSupplyModel.InputGroup limitingInput = null;
                    for (var input : recipe.inputs()) {
                        PlannerAmount allowed = input.firings(finite, cancellation);
                        if (allowed != null && (firings == null || allowed.compareTo(firings) < 0)) {
                            firings = allowed;
                            limitingInput = input;
                        }
                        if (firings != null && firings.signum() == 0) break;
                    }
                    if (firings == null) infinite = true;
                    else {
                        bound = bound.add(firings.multiply(production.amount()));
                        if (limits != null) limits.add(new Limit(firings, production.amount(), limitingInput));
                    }
                }
                if (infinite) continue;
                PlannerAmount previous = finite.get(key);
                if (previous != null && previous.compareTo(bound) <= 0) continue;
                finite.put(key, bound);
                if (reasons != null) reasons.put(key, limits);
                if (key.equals(model.goal) && bound.compareTo(target) < 0) {
                    if (reasons != null) explanation = explain(finite, reasons);
                    return bound;
                }
                for (AEKey dependent : model.dependents.getOrDefault(key, Set.of())) {
                    if (queued.add(dependent)) queue.addLast(dependent);
                }
            }
            return null;
        }

        private String explain(Map<AEKey, PlannerAmount> finite, Map<AEKey, List<Limit>> reasons) {
            StringBuilder text = new StringBuilder("supplyUpperBounds=[");
            ArrayDeque<AEKey> pending = new ArrayDeque<>();
            pending.add(model.goal);
            Set<AEKey> visited = new ObjectOpenHashSet<>(16);
            while (!pending.isEmpty() && visited.size() < 16) {
                AEKey key = pending.removeFirst();
                if (!visited.add(key)) continue;
                if (visited.size() > 1) text.append("; ");
                text.append(key).append(" <= ").append(finite.get(key))
                    .append(" stock=").append(inventory.amountOf(key).max(PlannerAmount.ZERO));
                for (Limit limit : reasons.getOrDefault(key, List.of())) {
                    text.append(" + firings<=").append(limit.firings()).append(" * ").append(limit.output())
                        .append(" limitedBy=").append(limit.input().alternatives())
                        .append(" multiplier=").append(limit.input().multiplier());
                    for (var input : limit.input().alternatives()) if (!visited.contains(input.key())) pending.add(input.key());
                }
            }
            if (!pending.isEmpty()) text.append("; further dependencies omitted");
            return text.append("]; optimistic bound, not an executable maximum").toString();
        }
    }
}
