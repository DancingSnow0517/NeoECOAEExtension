package cn.dancingsnow.neoecoae.computation.engine.plan;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable pure-Java crafting problem snapshot decoupled from Minecraft/AE2 world state so
 * {@link ComputatioPlanner} can run safely on background threads and in standalone JUnit tests.
 *
 * @param <N> resource key type (e.g. {@code AEKey})
 * @param <P> process/pattern key type (e.g. {@code IPatternDetails})
 */
public record PlanGraph<N, P>(
    Map<N, BigInteger> stock,
    List<ProcessSpec<N, P>> processes,
    Set<N> emittable,
    boolean multiplePaths,
    Map<N, BigInteger> loanableSeeds
) {
    public PlanGraph(
        Map<N, BigInteger> stock,
        List<ProcessSpec<N, P>> processes,
        Set<N> emittable,
        boolean multiplePaths
    ) {
        this(stock, processes, emittable, multiplePaths, Map.of());
    }

    public PlanGraph {
        loanableSeeds = loanableSeeds == null ? Map.of() : Map.copyOf(loanableSeeds);
    }
    /**
     * One input slot of a process: requires {@code multiplier} units per execution drawn in any
     * combination from {@code options}.
     */
    public record InputSpec<N>(
        BigInteger multiplier,
        List<N> options
    ) {
        public InputSpec {
            if (multiplier.signum() <= 0) {
                throw new IllegalArgumentException("Input multiplier must be positive: " + multiplier);
            }
            if (options.isEmpty()) {
                throw new IllegalArgumentException("Input options must not be empty");
            }
            options = List.copyOf(options);
        }
    }

    /**
     * One executable recipe/process in the hypergraph.
     *
     * @param key           caller process key (may be shared by multiple variants of the same pattern)
     * @param cost          per-execution planning cost ({@code >= 0})
     * @param inputs        ordered input slots matching the underlying pattern's input indices
     * @param outputs       total per-execution yields including primary outputs, byproducts, and container remainders
     * @param syntheticEmit true iff this process represents an AE2 level-emitter virtual supply
     * @param priority      provider priority for competing recipes producing the same output (higher is preferred)
     */
    public record ProcessSpec<N, P>(
        P key,
        long cost,
        List<InputSpec<N>> inputs,
        Map<N, BigInteger> outputs,
        boolean syntheticEmit,
        int priority
    ) {
        public ProcessSpec(
            P key,
            long cost,
            List<InputSpec<N>> inputs,
            Map<N, BigInteger> outputs,
            boolean syntheticEmit
        ) {
            this(key, cost, inputs, outputs, syntheticEmit, 0);
        }

        public ProcessSpec {
            if (cost < 0L) {
                throw new IllegalArgumentException("Process cost cannot be negative: " + cost);
            }
            inputs = List.copyOf(inputs);
            outputs = Map.copyOf(outputs);
        }
    }
}
