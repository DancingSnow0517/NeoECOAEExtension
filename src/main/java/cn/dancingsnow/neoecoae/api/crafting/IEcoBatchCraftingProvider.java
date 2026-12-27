package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;

/**
 * Optional extension of AE2's {@link ICraftingProvider} allowing an ECO Computation CPU executor
 * to dispatch multiple identical executions of a pattern in a single atomic call.
 *
 * <p>Conservation contract:
 * <ul>
 *   <li>{@code unitInputs} describes the exact per-slot inputs for a <b>single</b> craft execution.
 *       Implementations must treat {@code unitInputs} as read-only and must not mutate it.</li>
 *   <li>If {@link #pushPatternBatch} returns {@code accepted} ({@code 0 <= accepted <= maxBatchCount}),
 *       the provider takes ownership of exactly {@code accepted} copies of every key in
 *       {@code unitInputs} and commits to eventually returning {@code accepted} copies of the
 *       pattern's outputs (and container remaining items) to the ME network.</li>
 *   <li>The caller deducts only {@code accepted} copies from CPU inventory and energy, leaving the
 *       remaining {@code maxBatchCount - accepted} copies untouched with zero rollback loss.</li>
 * </ul>
 */
public interface IEcoBatchCraftingProvider extends ICraftingProvider {
    /**
     * Returns the maximum number of identical executions of {@code pattern} this provider can
     * currently accept in one {@link #pushPatternBatch} call, or {@code 0} if busy or unsupported.
     */
    long maxBatchSize(IPatternDetails pattern);

    /**
     * Returns the total parallel batch capacity this provider has for {@code pattern} across all
     * of its execution lanes (both busy and idle), used by the executor to detect when cyclic
     * seed amplification has saturated its machines and surplus seeds can flow downstream.
     */
    default long totalParallelCapacity(IPatternDetails pattern) {
        return maxBatchSize(pattern);
    }

    /**
     * Attempts to push up to {@code maxBatchCount} identical executions of {@code pattern}.
     *
     * @param pattern       the pattern to execute
     * @param unitInputs    per-slot inputs for a single execution (read-only)
     * @param maxBatchCount maximum identical executions requested ({@code >= 1})
     * @return the exact number of executions accepted ({@code 0 <= result <= maxBatchCount})
     */
    long pushPatternBatch(IPatternDetails pattern, KeyCounter[] unitInputs, long maxBatchCount);
}
