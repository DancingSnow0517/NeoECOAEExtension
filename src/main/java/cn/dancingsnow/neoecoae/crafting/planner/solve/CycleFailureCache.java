package cn.dancingsnow.neoecoae.crafting.planner.solve;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.crafting.planner.ECOCancellation;
import cn.dancingsnow.neoecoae.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.crafting.planner.cycle.CycleSolveDiagnostic;
import cn.dancingsnow.neoecoae.crafting.planner.cycle.CycleSolveLimits;
import cn.dancingsnow.neoecoae.crafting.planner.cycle.CycleSolveRequest;
import cn.dancingsnow.neoecoae.crafting.planner.cycle.CycleSolveResult;
import cn.dancingsnow.neoecoae.crafting.planner.cycle.CycleSolveStatus;
import cn.dancingsnow.neoecoae.crafting.planner.cycle.CycleSolver;
import cn.dancingsnow.neoecoae.crafting.planner.graph.CraftingGraphEdge;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import com.y271727uy.computatio.api.cycle.FailureMemo;

/**
 * Invocation-local proofs only. Boundary/seed provisioning is still checked by each caller. The exact and dominance
 * reuse is Computatio's {@link FailureMemo}; this class decides what is remembered and how a reuse is reported.
 */
public final class CycleFailureCache {
    private final CycleSolver solver;
    private final FailureMemo<Structure, AEKey, PlannerAmount, CycleSolveResult> memo =
        new FailureMemo<>(PlannerAmount.ZERO);
    /**
     * Verified witnesses for identical requests. Startup recovery, candidate supply and route fallback re-ask the
     * same exact cycle question; re-running the rational simplex for it was most of the deep-search time.
     */
    private static final int MAX_SUCCESSES = 32;
    private final java.util.Map<FailureMemo.Request<Structure, AEKey, PlannerAmount>, CycleSolveResult> successes =
        new java.util.LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(
                    java.util.Map.Entry<FailureMemo.Request<Structure, AEKey, PlannerAmount>, CycleSolveResult> eldest) {
                return size() > MAX_SUCCESSES;
            }
        };
    private int reusedSuccesses;
    private int reusedFailures;
    private int solverCalls;

    public CycleFailureCache(CycleSolver solver) { this.solver = solver; }

    public int solverCalls() { return solverCalls; }

    public int reusedFailures() { return reusedFailures; }

    public int reusedSuccesses() { return reusedSuccesses; }

    public CycleSolveResult solve(CycleSolveRequest request, ECOCancellation cancellation) throws InterruptedException {
        cancellation.checkpoint();
        var key = fingerprint(request);
        CycleSolveResult previous = memo.exact(key);
        if (previous != null) {
            reusedFailures++;
            return previous.withAdditionalDiagnostics(List.of(new CycleSolveDiagnostic(
                CycleSolveDiagnostic.Code.PROVEN_FAILURE_REUSED,
                "Reused current-stock impossibility proof for identical structure, targets, stock and boundary")));
        }
        CycleSolveResult verified = successes.get(key);
        if (verified != null) {
            // Results are immutable; the same request against the same structure keeps the same witness.
            reusedSuccesses++;
            return verified;
        }
        solverCalls++;
        CycleSolveResult result = solver.solve(request, cancellation);
        if (result.status() == CycleSolveStatus.SUCCESS) successes.put(key, result);
        // This status is a proof under the CycleSolver contract. UNKNOWN_BUDGET and capability
        // failures never become nogoods, and a cached seed proposal never bypasses recovery.
        if (result.status() == CycleSolveStatus.INSUFFICIENT_EXTERNAL_INPUT) memo.recordFailure(key, result);
        return result;
    }

    /**
     * For callers that only branch on the verdict. INSUFFICIENT_EXTERNAL_INPUT is monotone: with the same
     * structure, a request that asks for at least as much, owns at most the same stock and may import no more on
     * any boundary key cannot succeed either. Such a request reuses the earlier proof. Its seed shortfall and
     * startup proposals describe the earlier request, so callers that read them must use {@link #solve}.
     */
    CycleSolveResult solveVerdict(CycleSolveRequest request, ECOCancellation cancellation) throws InterruptedException {
        cancellation.checkpoint();
        var key = fingerprint(request);
        if (!memo.hasExact(key) && !successes.containsKey(key)) {
            CycleSolveResult proof = memo.dominating(key, cancellation::checkpoint);
            if (proof != null) {
                reusedFailures++;
                return proof.withAdditionalDiagnostics(List.of(new CycleSolveDiagnostic(
                    CycleSolveDiagnostic.Code.PROVEN_FAILURE_REUSED,
                    "Reused impossibility proof of a request with no more targets, at least as much stock and no"
                        + " tighter boundary imports for the same cycle structure")));
            }
        }
        return solve(request, cancellation);
    }

    /** Structure part of the fingerprint: everything except amounts. */
    private record Structure(Set<AEKey> members, List<CompiledPattern> patterns, Set<CraftingGraphEdge> internalEdges,
            Set<CraftingGraphEdge> boundaryEdges, Set<AEKey> unboundedStock, CycleSolveLimits limits) {}

    /** Component numbering can change when unrelated routes change; it is not solver state. */
    private static FailureMemo.Request<Structure, AEKey, PlannerAmount> fingerprint(CycleSolveRequest request) {
        Structure structure = new Structure(new HashSet<>(request.component().members()),
            request.component().patterns().stream().sorted(Comparator.comparingInt(CompiledPattern::id)).toList(),
            new HashSet<>(request.component().internalEdges()),
            request.externalResourceBoundary().stream().flatMap(edge -> edge.relationships().stream())
                .collect(Collectors.toSet()),
            Set.copyOf(request.unboundedStock()), request.options().limits());
        // Frozen: callers build these maps locally and a cached key must not change with them later.
        return new FailureMemo.Request<>(structure, java.util.Map.copyOf(request.plannerRequiredOutputs()),
            java.util.Map.copyOf(request.plannerRelevantStock()), java.util.Map.copyOf(request.boundaryImportCaps()));
    }
}
