package cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.PlanIdentity;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.PatternSemanticAdapters;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.PatternSemantics;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/** Shared pattern semantics, growth feedback and phase-completion compatibility. */
public final class ECOPhaseScheduler {
    private ECOPhaseScheduler() {}

    private static final ConcurrentHashMap<PlanIdentity.PatternIdentity, PatternSemantics> SEMANTIC_CACHE =
            new ConcurrentHashMap<>();
    private static volatile long semanticGeneration = -1L;

    public static PlannerAmount growingPatternFeedbackReserveExact(IPatternDetails pattern, long remaining, AEKey key) {
        if (remaining <= 0L) {
            return PlannerAmount.ZERO;
        }

        try {
            PatternSemantics semantics = semantic(pattern);
            if (!semantics.supported()) {
                return PlannerAmount.ZERO;
            }

            PlannerAmount consumed = PlannerAmount.ZERO;

            for (var input : semantics.consumedInputs()) {
                if (input.amountPerPattern().signum() <= 0L) {
                    return PlannerAmount.ZERO;
                }

                if (key.equals(input.key())) {
                    consumed = consumed.add(input.amountPerPattern());
                }
            }

            if (consumed.signum() <= 0) {
                return PlannerAmount.ZERO;
            }

            PlannerAmount produced = PlannerAmount.ZERO;

            for (var output : semantics.producedOutputs()) {
                if (output != null && key.equals(output.what()) && output.amount() > 0L) {
                    produced = produced.add(output.amount());
                }
            }

            for (var output : semantics.returnedOutputs()) {
                if (output != null && key.equals(output.what()) && output.amount() > 0L) {
                    produced = produced.add(output.amount());
                }
            }

            if (produced.compareTo(consumed) <= 0) {
                return PlannerAmount.ZERO;
            }

            return consumed.multiply(remaining);
        } catch (RuntimeException rejected) {
            return PlannerAmount.ZERO;
        }
    }

    static PatternSemantics semantic(IPatternDetails pattern) {
        long generation = AE2PatternIntrospection.reloadGeneration();
        if (semanticGeneration != generation) {
            synchronized (SEMANTIC_CACHE) {
                if (semanticGeneration != generation) {
                    SEMANTIC_CACHE.clear();
                    semanticGeneration = generation;
                }
            }
        }

        var identity = PlanIdentity.patternIdentityFor(pattern);
        if (identity != null) {
            var cached = SEMANTIC_CACHE.get(identity);
            if (cached != null && cached.physicalPattern() == pattern) {
                return cached;
            }
        }

        PatternSemantics result = PatternSemanticAdapters.analyze(pattern);
        if (generation != AE2PatternIntrospection.reloadGeneration()) {
            return PatternSemantics.unsupported(pattern, null, "PATTERN_CONTRACT_CHANGED_DURING_ANALYSIS");
        }

        synchronized (SEMANTIC_CACHE) {
            if (identity != null && semanticGeneration == generation) {
                if (SEMANTIC_CACHE.size() >= 512) {
                    SEMANTIC_CACHE.clear();
                }

                SEMANTIC_CACHE.put(identity, result);
            }
        }

        return result;
    }

    /** Pattern detail instances may be reconstructed by AE2; use the shared strict structural identity. */
    public static boolean samePattern(IPatternDetails left, IPatternDetails right) {
        return PlanIdentity.samePattern(left, right);
    }

    public static boolean isComplete(
            ECOExecutionSchedule.ComponentExecutionPhase phase,
            int witnessIndex,
            ToLongFunction<IPatternDetails> remainingTasks
    ) {
        if (phase.type() == ECOExecutionSchedule.Type.CYCLE && witnessIndex < phase.cycleWitness().size()) {
            return false;
        }

        for (var pattern : phase.patternSet()) {
            if (remainingTasks.applyAsLong(pattern) > 0) {
                return false;
            }
        }

        return true;
    }

    /**
     * Compatibility overload for callers compiled against the pre-deadlock API.
     * The in-flight predicate is intentionally ignored: transport state is not a
     * phase-completion condition.
     */
    @Deprecated
    public static boolean isComplete(
            ECOExecutionSchedule.ComponentExecutionPhase phase,
            int witnessIndex,
            ToLongFunction<IPatternDetails> remainingTasks,
            Predicate<AEKey> ignoredInFlightPredicate
    ) {
        return isComplete(phase, witnessIndex, remainingTasks);
    }
}
