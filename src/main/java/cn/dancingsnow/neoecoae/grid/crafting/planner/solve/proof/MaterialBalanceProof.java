package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledInput;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.PatternContractReader;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningBudget;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.CondensationGraph;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleStateEquation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;

/** Necessary whole-network balance; a feasible balance is never a startup or scheduling witness. */
public final class MaterialBalanceProof {
    private static final long WORK = 500_000L;
    private static final long NANOS = 2_000_000_000L;

    private MaterialBalanceProof() {}

    public record Result(boolean materialInfeasible, @Nullable PlannerAmount byteLowerBound, String reason) {
        public boolean excludesAe2Long() {
            return byteLowerBound != null && byteLowerBound.compareTo(PlannerAmount.of(Long.MAX_VALUE)) > 0;
        }
    }

    public static boolean infeasible(
            CompiledNetwork network,
            PlannerInventorySnapshot inventory,
            long amount,
            Map<AEKey, PlannerAmount> floors,
            boolean ignorePatternSubstitutions,
            ECOCancellation cancellation
    ) throws InterruptedException {
        return assess(
                network,
                inventory,
                amount,
                floors,
                ignorePatternSubstitutions,
                null,
                inventory,
                cancellation
        )
                .materialInfeasible();
    }

    /** A non-null universe requests the optional byte proof. Never use a selected-route condensation here. */
    public static Result assess(
            CompiledNetwork network,
            PlannerInventorySnapshot available,
            long amount,
            Map<AEKey, PlannerAmount> floors,
            boolean ignorePatternSubstitutions,
            @Nullable CondensationGraph universe,
            PlannerInventorySnapshot owned,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var bounded = cancellation instanceof ECOPlanningBudget budget
                ? budget.slice(WORK, NANOS)
                : new ECOPlanningBudget(cancellation, WORK, NANOS, System::nanoTime);
        try {
            return solve(
                    network,
                    available,
                    amount,
                    floors,
                    ignorePatternSubstitutions,
                    universe,
                    owned,
                    bounded
            );
        } catch (ECOPlanningBudget.Exhausted exhausted) {
            cancellation.checkpoint(); // propagate real session exhaustion/cancellation; a local timeout proves nothing
            return new Result(false, null, "PROOF_BUDGET");
        }
    }

    private static Result solve(
            CompiledNetwork network,
            PlannerInventorySnapshot available,
            long amount,
            Map<AEKey, PlannerAmount> floors,
            boolean ignoreSubstitutions,
            @Nullable CondensationGraph universe,
            PlannerInventorySnapshot owned,
            ECOCancellation check
    ) throws InterruptedException {
        if (amount <= 0) {
            return new Result(false, null, "EMPTY_ORDER");
        }

        Map<AEKey, Integer> keys = new LinkedHashMap<>();
        keys.put(network.goal(), 0);
        List<Map<Integer, PlannerAmount>> columns = new ArrayList<>();
        List<CompiledPattern> patterns = new ArrayList<>();
        var seen = new IdentityHashMap<IPatternDetails, CompiledPattern>();

        // PatternDependencyEdges can change the co-product dependency anchor if another view of the same
        // producer is selected. Only with stable anchors is every selected SCC a subgraph of this universe.
        var anchors = new HashMap<IPatternDetails, AEKey>();
        String byteExclusion = null;

        for (var producer : network.producers().entrySet()) {
            if (universe != null && !producer.getValue().isEmpty()) {
                var node = universe.source().nodes().get(producer.getKey());
                if (node == null || !node.candidatePatterns().equals(producer.getValue())) {
                    byteExclusion = "INCOMPLETE_PRODUCER_UNIVERSE";
                }
            }

            for (var view : producer.getValue()) {
                check.checkpoint();
                if (!exact(view, ignoreSubstitutions && universe == null)) {
                    return new Result(false, null, "UNSUPPORTED_CONTRACT pattern=" + view.id());
                }

                if (universe != null) {
                    var anchor = anchors.putIfAbsent(view.details(), producer.getKey());
                    if (anchor != null && !anchor.equals(producer.getKey())) {
                        byteExclusion = "VARIABLE_COPRODUCT_ANCHOR";
                    }
                }

                var known = seen.putIfAbsent(view.details(), view);
                if (known != null) {
                    if (!known.grossOutputs().equals(view.grossOutputs()) || !known.inputs().equals(view.inputs())) {
                        return new Result(false, null, "DIFFERING_PHYSICAL_VIEWS");
                    }

                    continue;
                }

                patterns.add(view);
            }
        }

        if (patterns.isEmpty()) {
            return new Result(false, null, "NO_PATTERNS");
        }

        // Most mixed-mod networks fail the static checks above. Build/verify the matrix only for eligible networks.
        for (var view : patterns) {
            check.checkpoint();
            if (universe != null && !fixedPhysicalContract(view)) {
                return new Result(false, null, "UNVERIFIED_PHYSICAL_CONTRACT pattern=" + view.id());
            }

            Map<Integer, PlannerAmount> column = new LinkedHashMap<>();

            // Slot remainders and the normalized aggregate are two descriptions of the same returns.
            Map<AEKey, PlannerAmount> slotReturns = new LinkedHashMap<>();

            for (var input : view.inputs()) {
                check.checkpoint();
                column.merge(index(keys, input.key()), input.amountPerPattern(), PlannerAmount::add);
                if (input.remainderKey() != null) {
                    slotReturns.merge(input.remainderKey(), input.remainderAmountPerPattern(), PlannerAmount::add);
                }
            }

            var declared = new LinkedHashMap<AEKey, PlannerAmount>();

            for (var output : view.semantics().returnedOutputs()) {
                declared.merge(output.what(), PlannerAmount.of(output.amount()), PlannerAmount::add);
            }

            if (!declared.isEmpty() && !declared.equals(slotReturns)) {
                return new Result(false, null, "AMBIGUOUS_RETURNS");
            }

            slotReturns
                    .forEach(
                            (key, returned) -> column.merge(
                                    index(
                                            keys,
                                            key
                                    ),
                                    returned.negate(),
                                    PlannerAmount::add
                            )
                    );
            for (var out : view.outputs()) {
                column.merge(index(keys, out.what()), PlannerAmount.of(out.amount()).negate(), PlannerAmount::add);
            }

            column.values().removeIf(value -> value.signum() == 0);
            columns.add(column);
        }

        floors.keySet().forEach(key -> index(keys, key));
        boolean[] imports = new boolean[keys.size()];
        PlannerAmount[] stock = new PlannerAmount[keys.size()], target = new PlannerAmount[keys.size()];

        for (var entry : keys.entrySet()) {
            check.checkpoint();
            int k = entry.getValue();
            AEKey key = entry.getKey();
            imports[k] = network.emittable().contains(key) || available.isUnbounded(key);
            stock[k] = k == 0 ? PlannerAmount.ZERO : available.amountOf(key);
            target[k] = floors.getOrDefault(key, PlannerAmount.ZERO).max(PlannerAmount.ZERO);
        }

        target[0] = target[0].add(amount);
        var balance = CycleStateEquation.solveSparseAmounts(
                columns,
                imports,
                stock,
                target,
                true,
                check
        );
        if (balance.status() == CycleStateEquation.Status.INFEASIBLE) {
            return new Result(true, null, "MATERIAL_INFEASIBLE");
        }

        if (universe == null || balance.status() == CycleStateEquation.Status.UNKNOWN) {
            return new Result(false, null, balance.status().name());
        }

        if (byteExclusion != null) {
            return new Result(false, null, byteExclusion);
        }

        return minimumChargedFirings(
                owned,
                keys,
                columns,
                amount,
                imports,
                check
        );
    }

    private static Result minimumChargedFirings(
            PlannerInventorySnapshot owned,
            Map<AEKey, Integer> keys,
            List<Map<Integer, PlannerAmount>> columns,
            long amount,
            boolean[] imports,
            ECOCancellation check
    ) throws InterruptedException {
        PlannerAmount[] stock = new PlannerAmount[keys.size()], target = new PlannerAmount[keys.size()];
        Arrays.fill(target, PlannerAmount.ZERO);
        target[0] = PlannerAmount.of(amount);

        for (var entry : keys.entrySet()) {
            check.checkpoint();
            stock[entry.getValue()] = owned.amountOf(entry.getKey());
            imports[entry.getValue()] |= owned.isUnbounded(entry.getKey());
        }

        if (imports[0] || stock[0].compareTo(target[0]) >= 0) {
            return new Result(false, PlannerAmount.ZERO, "FREE_GOAL");
        }

        var minimum = CycleStateEquation.solveSparseAmounts(
                columns,
                imports,
                stock,
                target,
                false,
                check
        );
        if (minimum.status() != CycleStateEquation.Status.OPTIMAL
                || minimum.counts() == null
                || minimum.counts().length != columns.size()) {
            // FEASIBLE is an upper bound, not a minimum
            return new Result(false, null, "MINIMUM_" + minimum.status());
        }

        PlannerAmount bytes = PlannerAmount.ZERO;

        for (var count : minimum.counts()) {
            check.checkpoint();
            bytes = bytes.add(count);
        }

        return new Result(false, bytes, "OPTIMAL_CHARGED_FIRINGS");
    }

    private static boolean exact(CompiledPattern p, boolean ignoreSubstitutions) {
        if (!p.fastSupported()
                || !p.semantics().completeForStaticPlanning()
                || p.specialAnalysis().special()
                || p.outputs().isEmpty()
                || !p.outputs().equals(p.semantics().producedOutputs())) {
            return false;
        }

        for (GenericStack output : p.grossOutputs()) {
            if (output == null || output.what() == null || output.amount() <= 0) {
                return false;
            }
        }

        for (CompiledInput input : p.inputs()) {
            if (!input.fastSupported()
                    || input.ignoresComponents()
                    || input.amountPerPattern().signum() <= 0
                    || (input.remainderKey() == null
                            ? !input.remainderAmountPerPattern().isZero()
                            : input.remainderAmountPerPattern().signum() <= 0)) {
                return false;
            }

            // The raw validator treats same-item state changes as working stock, not per-firing consumption.
            if (input.remainderKey() != null
                    && !input.reusable()
                    && ECOPlanMaterialValidator.sameItemStateTransition(input.key(), input.remainderKey())) {
                return false;
            }

            if (!ignoreSubstitutions && input.source() != null) {
                try {
                    var possible = input.source().getPossibleInputs();
                    if (possible == null || possible.length != 1 || possible[0] == null) {
                        return false;
                    }
                } catch (RuntimeException unreadable) {
                    return false;
                }
            }
        }

        return true;
    }

    /** The byte objective may only price a complete, fixed physical firing, not a normalized recipe guess. */
    private static boolean fixedPhysicalContract(CompiledPattern pattern) {
        var raw = PatternContractReader.read(pattern.details());
        if (!raw.wellFormed()
                || !raw.outputs().equals(pattern.outputs())
                || raw.inputs().size() != pattern.inputs().size()) {
            return false;
        }

        try {
            var slots = pattern.details().getInputs();
            if (slots == null || slots.length != raw.inputs().size()) {
                return false;
            }

            for (int i = 0; i < slots.length; i++) {
                var actual = raw.inputs().get(i);
                var input = pattern.inputs().get(i);
                if (slots[i] == null
                        || actual.possible().length != 1
                        || actual.multiplier() <= 0
                        || actual.primary().amount() <= 0
                        || !actual.primary().what().equals(input.key())
                        || !PlannerAmount.of(actual.primary().amount()).multiply(actual.multiplier())
                                .equals(input.amountPerPattern())
                        || !Objects.equals(slots[i].getRemainingKey(input.key()), input.remainderKey())
                        || input.remainderKey() != null
                                && !input.remainderAmountPerPattern().equals(PlannerAmount.of(actual.multiplier()))) {
                    return false;
                }
            }

            return true;
        } catch (RuntimeException unreadable) {
            return false;
        }
    }

    private static int index(Map<AEKey, Integer> keys, AEKey key) {
        return keys.computeIfAbsent(key, ignored -> keys.size());
    }
}
