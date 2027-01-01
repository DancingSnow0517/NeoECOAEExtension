package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningBudget;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.component.CycleComponent;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.QuantityBoundTrace;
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
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.OptimisticSupplyModel;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;

/** Optimistic, exact-quantity proofs; unknown capacity always means infinity, never zero. */
public final class RouteQuantityProof {
    private static final int MAX_REVISIONS = 65_536;
    private static final int MAX_BRANCH_PROOFS = 256;

    private RouteQuantityProof() {}

    public static @Nullable PlannerAmount insufficientOutput(CompiledNetwork network, PlannerInventorySnapshot inventory,
            long requested, ECOCancellation cancellation) throws InterruptedException {
        Prepared prepared = prepare(network, inventory, cancellation);
        return prepared == null ? null : prepared.insufficientOutput(requested, Map.of(), Set.of(), cancellation);
    }

    public static @Nullable Prepared prepare(CompiledNetwork network, PlannerInventorySnapshot inventory,
            ECOCancellation cancellation) throws InterruptedException {
        OptimisticSupplyModel model = OptimisticSupplyModel.compile(network, cancellation);
        if (model == null) return null;
        cancellation.checkpoint();
        return new Prepared(model, inventory);
    }

    public static @Nullable Prepared prepareBounded(CompiledNetwork network, PlannerInventorySnapshot inventory,
            ECOCancellation cancellation) throws InterruptedException {
        try {
            return prepare(network, inventory, ECOPlanningBudget.allowance(cancellation, 200_000L, 50_000_000L));
        } catch (ECOPlanningBudget.Exhausted unknown) {
            return null;
        }
    }

    public record Assessment(Prepared supply, @Nullable PlannerAmount insufficientOutput) {}

    /** Cycle planning must include all owned stock, including seeds that may be borrowed. */
    public static @Nullable Assessment beforeCycles(CompiledNetwork network, PlannerInventorySnapshot owned,
            long requested, ECOPlanningBudget parent, boolean captureProof) throws InterruptedException {
        return beforeExpensiveSearch(network, owned, requested, parent, captureProof);
    }

    /** Share one allowance across compilation and propagation before a dense cycle or wide producer search. */
    public static @Nullable Assessment beforeExpensiveSearch(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long requested,
            ECOCancellation parent,
            boolean captureProof
    ) throws InterruptedException {
        var budget = ECOPlanningBudget.allowance(parent, 400_000L, 500_000_000L);
        try {
            Prepared prepared = prepare(network, inventory, budget);
            return prepared == null ? null : new Assessment(prepared,
                prepared.propagate(requested, Map.of(), Set.of(), budget, captureProof));
        } catch (ECOPlanningBudget.Exhausted unknown) {
            parent.checkpoint();
            return null;
        }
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
        private @Nullable QuantityBoundTrace evidence;

        public @Nullable QuantityBoundTrace evidence() { return evidence; }

        public String metrics() {
            return "proofCalls=" + calls + " proofCacheHits=" + cacheHits + " proofLimited=" + limited
                + " proofCheckpoints=" + checkpoints + " branchProofMs=" + proofNanos / 1_000_000.0D;
        }

        public String explanation() { return explanation; }

        private Prepared(OptimisticSupplyModel model, PlannerInventorySnapshot inventory) {
            this.model = model;
            this.inventory = inventory;
        }

        private PlannerAmount positiveStock(AEKey key) {
            return inventory.amountOf(key).max(PlannerAmount.ZERO);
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
            return insufficientOutput(requested, Map.of(), Set.of(), dagOrder, cancellation, false);
        }

        /** Use only the all-producer condensation. A selected route can hide an outside supply. */
        public @Nullable PlannerAmount mandatoryCycleBound(
                long requested,
                List<AEKey> dagOrder,
                List<CycleComponent> cycles,
                ECOCancellation cancellation
        ) throws InterruptedException {
            if (requested <= 0) {
                return null;
            }
            evidence = null;
            var budget = ECOPlanningBudget.allowance(cancellation, 200_000L, 50_000_000L);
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
                        if (demand == null || demand.compareTo(positiveStock(key)) <= 0) {
                            continue;
                        }
                        if (insufficientCycleStock(cycle.members(), required, budget)) {
                            explanation = "no material balance for mandatory inputs of cycle " + cycle.componentId()
                                    + " including " + key + ">=" + demand + ", stock=" + positiveStock(key);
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
         * Project all producers onto the cycle. External ingredients and flexible slots are free.
         * The DAG only forced single-output recipes outside this component, so their demand is
         * additional to the internal consumption here. A co-product could overlap both sides.
         */
        private boolean insufficientCycleStock(
                List<AEKey> members,
                Map<AEKey, PlannerAmount> required,
                ECOCancellation cancellation
        ) throws InterruptedException {
            int size = members.size();
            var index = new Object2IntOpenHashMap<AEKey>(size);
            index.defaultReturnValue(-1);
            var stock = new PlannerAmount[size];
            var target = new PlannerAmount[size];
            for (int i = 0; i < size; i++) {
                cancellation.checkpoint();
                var key = members.get(i);
                if (inventory.isUnbounded(key) || model.emitted.contains(key)) {
                    return false;
                }
                index.put(key, i);
                stock[i] = positiveStock(key);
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
                        var fixed = input.alternatives().get(0);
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
                    columns, new boolean[size], stock, target, true, cancellation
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
                var available = positiveStock(key);
                if (demand.compareTo(available) <= 0) {
                    continue;
                }

                var producers = model.producers.getOrDefault(key, List.of());
                if (producers.isEmpty()) {
                    explanation = "mandatory input " + key + " needs at least " + demand + ", stock=" + available;
                    return PlannerAmount.of(requested - 1);
                }
                var first = producers.get(0);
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
                        var fixed = input.alternatives().get(0);
                        var amount = firings.multiply(input.multiplier()).multiply(fixed.units());
                        required.merge(fixed.key(), amount, PlannerAmount::add);
                    }
                }
            }
            return null;
        }

        public @Nullable PlannerAmount insufficientOutput(long requested, Map<AEKey, Integer> choices, Set<AEKey> fixed,
                ECOCancellation cancellation) throws InterruptedException {
            return insufficientOutput(requested, choices, fixed, cancellation, false);
        }

        public @Nullable PlannerAmount insufficientOutput(long requested, Map<AEKey, Integer> choices, Set<AEKey> fixed,
                ECOCancellation cancellation, boolean captureProof) throws InterruptedException {
            return insufficientOutput(requested, choices, fixed, null, cancellation, captureProof);
        }

        public @Nullable PlannerAmount insufficientOutput(
                long requested,
                Map<AEKey, Integer> choices,
                Set<AEKey> fixed,
                @Nullable List<AEKey> dagOrder,
                ECOCancellation cancellation,
                boolean captureProof
        ) throws InterruptedException {
            boolean global = fixed.isEmpty();
            evidence = null;
            var budget = ECOPlanningBudget.allowance(
                    cancellation, global ? 200_000L : 25_000L, global ? 50_000_000L : 10_000_000L
            );
            long started = System.nanoTime();
            calls++;
            try {
                if (dagOrder != null && requested > 0) {
                    var bound = mandatoryInputBound(requested, dagOrder, new Object2ObjectOpenHashMap<>(), budget);
                    if (bound != null) {
                        return bound;
                    }
                }
                return propagate(requested, choices, fixed, budget, global && captureProof);
            } catch (ECOPlanningBudget.Exhausted unknown) {
                limited++;
                return null;
            } finally {
                proofNanos += System.nanoTime() - started;
                checkpoints += budget.work();
            }
        }

        private record Limit(PlannerAmount firings, OptimisticSupplyModel.Production production,
                             OptimisticSupplyModel.InputGroup input) {}

        private @Nullable PlannerAmount propagate(long requested, Map<AEKey, Integer> choices, Set<AEKey> fixed,
                ECOCancellation cancellation, boolean captureProof) throws InterruptedException {
            if (requested <= 0) return null;
            Map<AEKey, PlannerAmount> finite = new Object2ObjectOpenHashMap<>(model.keys.size());
            Map<AEKey, List<Limit>> reasons = fixed.isEmpty() ? new Object2ObjectOpenHashMap<>(model.keys.size()) : null;
            Map<AEKey, QuantityBoundTrace.Node> versions = captureProof ? new Object2ObjectOpenHashMap<>() : null;
            ArrayDeque<AEKey> queue = new ArrayDeque<>(model.keys);
            Set<AEKey> queued = new ObjectOpenHashSet<>(model.keys);
            PlannerAmount target = PlannerAmount.of(requested);
            int revisions = 0;
            while (!queue.isEmpty() && revisions++ < MAX_REVISIONS) {
                cancellation.checkpoint();
                AEKey key = queue.removeFirst();
                queued.remove(key);
                if (model.emitted.contains(key) || inventory.isUnbounded(key)) continue;
                PlannerAmount bound = positiveStock(key);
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
                        if (limits != null) limits.add(new Limit(firings, production, limitingInput));
                    }
                }
                if (infinite) continue;
                PlannerAmount previous = finite.get(key);
                if (previous != null && previous.compareTo(bound) <= 0) continue;
                finite.put(key, bound);
                if (reasons != null) reasons.put(key, limits);
                if (versions != null) {
                    versions.put(key, recordBound(revisions, key, bound, limits, versions));
                }
                if (key.equals(model.goal) && bound.compareTo(target) < 0) {
                    if (versions != null) evidence = new QuantityBoundTrace(requested, versions.get(key));
                    if (reasons != null) explanation = explain(finite, reasons);
                    return bound;
                }
                for (AEKey dependent : model.dependents.getOrDefault(key, Set.of())) {
                    if (queued.add(dependent)) queue.addLast(dependent);
                }
            }
            return null;
        }

        /** Freeze just the finite input revisions that established this bound (before updating the key itself). */
        private QuantityBoundTrace.Node recordBound(int revision, AEKey key, PlannerAmount bound, List<Limit> limits,
                Map<AEKey, QuantityBoundTrace.Node> versions) {
            var routes = new ArrayList<QuantityBoundTrace.Route>(limits.size());
            for (Limit limit : limits) {
                var input = limit.input();
                var alternatives = new ArrayList<QuantityBoundTrace.Input>(input.alternatives().size());
                for (var alt : input.alternatives()) {
                    alternatives.add(new QuantityBoundTrace.Input(versions.get(alt.key()), alt.units()));
                }
                routes.add(new QuantityBoundTrace.Route(limit.production().recipe().pattern(), limit.production().amount(),
                    limit.firings(), input.slot(), input.multiplier(), alternatives));
            }
            return new QuantityBoundTrace.Node(revision, key, positiveStock(key), bound, routes);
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
                    .append(" stock=").append(positiveStock(key));
                for (Limit limit : reasons.getOrDefault(key, List.of())) {
                    text.append(" + firings<=").append(limit.firings()).append(" * ").append(limit.production().amount())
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
