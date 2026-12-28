package cn.dancingsnow.neoecoae.computation.engine.plan;

import com.y271727uy.computatio.api.dispensatio.Plan;
import java.math.BigInteger;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Pure-Java exact planning outcome produced by {@link ComputatioPlanner}.
 *
 * <p>All quantities are exact {@link BigInteger} values. {@code requiredInitialStock} is computed
 * via exact closed-form high-water deficit simulation across every round so catalysts and
 * seed-doubling cycles extract the exact minimum seed stock needed to start.</p>
 */
public record PlanResult<N, P>(
    Status status,
    N target,
    BigInteger requestedAmount,
    BigInteger plannedAmount,
    boolean simulation,
    boolean multiplePaths,
    Map<N, BigInteger> requiredInitialStock,
    Map<N, BigInteger> emittedItems,
    Map<N, BigInteger> missingItems,
    Map<P, BigInteger> processCounts,
    @Nullable Plan<N, SolverToken<N, P>> rawPlan,
    Map<N, BigInteger> returnableSeeds
) {
    public PlanResult(
        Status status,
        N target,
        BigInteger requestedAmount,
        BigInteger plannedAmount,
        boolean simulation,
        boolean multiplePaths,
        Map<N, BigInteger> requiredInitialStock,
        Map<N, BigInteger> emittedItems,
        Map<N, BigInteger> missingItems,
        Map<P, BigInteger> processCounts,
        @Nullable Plan<N, SolverToken<N, P>> rawPlan
    ) {
        this(
            status,
            target,
            requestedAmount,
            plannedAmount,
            simulation,
            multiplePaths,
            requiredInitialStock,
            emittedItems,
            missingItems,
            processCounts,
            rawPlan,
            Map.of()
        );
    }

    public PlanResult {
        returnableSeeds = returnableSeeds == null ? Map.of() : Map.copyOf(returnableSeeds);
    }
    public enum Status {
        SOLVED,
        MISSING_ITEMS,
        UNDECIDED
    }

    /**
     * Internal process token submitted to {@code Computatio}'s {@code Dispensatio} solver,
     * distinguishing real crafting/processing patterns from AE2 level-emitter virtual supplies.
     */
    public sealed interface SolverToken<N, P> permits SolverToken.RealProcess, SolverToken.EmitSupply {
        record RealProcess<N, P>(PlanGraph.ProcessSpec<N, P> spec) implements SolverToken<N, P> {}

        record EmitSupply<N, P>(N key) implements SolverToken<N, P> {}
    }
}
