package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.SolveState;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** Advances the nearest producer that can explain a failed leaf, without global route enumeration. */
public final class CandidateResolver {
    public boolean advanceAfterFailure(CompiledNetwork network, SolveState failed, Map<AEKey, Integer> choices) {
        var parent = findRetryParent(network, failed, choices);
        if (parent == null) {
            return false;
        }
        choices.put(parent, choices.getOrDefault(parent, 0) + 1);
        return true;
    }

    /** Inspect this failure without advancing any producer. An ordered trial may change the failed leaves. */
    public @Nullable AEKey findRetryParent(CompiledNetwork network, SolveState failed, Map<AEKey, Integer> choices) {
        var queue = new ArrayDeque<AEKey>();
        var seen = new HashSet<AEKey>();
        for (var missing : failed.missing) {
            queue.add(missing.getKey());
            seen.add(missing.getKey());
        }
        for (AEKey unsupported : failed.unsupported) {
            if (seen.add(unsupported)) {
                queue.add(unsupported);
            }
        }
        while (!queue.isEmpty()) {
            AEKey failedKey = queue.removeFirst();
            for (AEKey parent : failed.parents.getOrDefault(failedKey, Set.of())) {
                int current = choices.getOrDefault(parent, 0);
                if (current + 1 < network.fastProducersOf(parent).size()) {
                    return parent;
                }
                if (seen.add(parent)) {
                    queue.addLast(parent);
                }
            }
        }
        return null;
    }
}
