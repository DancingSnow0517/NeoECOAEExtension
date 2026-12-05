package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * Enumerates alternative producer routes for the fallback search, one route per distinct reachable choice.
 * A producer choice can only affect planning when the route reaches its key: as an input of a chosen pattern,
 * as an output/returned/feedback key of a chosen pattern, or as a key whose own candidate outputs a reached
 * key (choosing it adds a structural edge back into the route). Choices are fixed in breadth-first order from
 * the goal, so a fixed key stays reachable whatever is decided later, and keys the route never reaches keep
 * their baseline producer. Routes differing only outside their reach are planned once instead of once per
 * combination of irrelevant choices. Routes come in ascending number of choices that differ from the baseline
 * (iterative deepening); the baseline itself is never returned.
 */
public final class RouteSearch {
    @FunctionalInterface
    public interface BranchPruner {
        boolean reject(Map<AEKey, Integer> choices, Set<AEKey> fixed, ECOCancellation cancellation)
            throws InterruptedException;
    }
    private static final class Frame {
        public final AEKey key;
        public final int base;
        public final int size;
        public int step;

        public Frame(AEKey key, int base, int size) {
            this.key = key;
            this.base = base;
            this.size = size;
        }

        /** Tries every deviation first and the baseline last, so changes near the goal precede deep ones. */
        public int offset() {
            return (step + 1) % size;
        }
    }

    private final CompiledNetwork network;
    /** Keys whose candidate patterns also output (or return) the map key; choosing them touches that key. */
    private final Map<AEKey, Set<AEKey>> sideProducers = new Object2ObjectOpenHashMap<>();
    private final Object2IntMap<AEKey> choices;
    private final Set<AEKey> fixed;
    private final ArrayDeque<Frame> stack = new ArrayDeque<>();
    private final ArrayDeque<AEKey> queue = new ArrayDeque<>();
    private final Set<AEKey> seen;
    private int limit;
    private int deviations;
    private boolean deeper = true;
    private boolean passOpen;
    private long expansions;
    private long prunedBranches;
    private final BranchPruner pruner;

    public RouteSearch(CompiledNetwork network, Map<AEKey, Integer> baseline) {
        this(network, baseline, (choices, fixed, cancellation) -> false);
    }

    public RouteSearch(CompiledNetwork network, Map<AEKey, Integer> baseline, BranchPruner pruner) {
        this.network = network;
        this.pruner = pruner;
        this.choices = new Object2IntLinkedOpenHashMap<>(baseline);
        this.fixed = new ObjectOpenHashSet<>(baseline.size());
        this.seen = new ObjectOpenHashSet<>(network.keys().size());
        for (var entry : network.fastProducers().entrySet()) {
            AEKey key = entry.getKey();
            for (CompiledPattern pattern : entry.getValue()) {
                for (var output : pattern.grossOutputs()) {
                    if (output == null || output.what() == null || output.what().equals(key)) continue;
                    sideProducers.computeIfAbsent(output.what(), ignored -> new ObjectLinkedOpenHashSet<>()).add(key);
                }
                for (var feedback : pattern.semantics().feedbackEdges()) {
                    if (feedback.returnedKey().equals(key)) continue;
                    sideProducers.computeIfAbsent(feedback.returnedKey(), ignored -> new ObjectLinkedOpenHashSet<>()).add(key);
                }
            }
        }
    }

    /** Current iterative-deepening limit: the deviation count of the last returned route. */
    public int pass() {
        return limit;
    }

    /** Number of reachability walks performed. */
    public long expansions() {
        return expansions;
    }

    public long prunedBranches() {
        return prunedBranches;
    }

    public Map<AEKey, Integer> changedChoices() {
        var changed = new Object2IntLinkedOpenHashMap<AEKey>(stack.size());
        for (Frame frame : stack) if (frame.offset() != 0) changed.put(frame.key, choices.getInt(frame.key));
        return changed;
    }

    /** Next route as a full choice map, or null once every route has been returned. */
    public @Nullable Map<AEKey, Integer> next(ECOCancellation cancellation) throws InterruptedException {
        while (true) {
            if (!passOpen) {
                if (!deeper) return null;
                limit++;
                deeper = false;
                passOpen = true;
                if (descend(cancellation)) return new Object2IntLinkedOpenHashMap<>(choices);
                continue;
            }
            if (stack.isEmpty()) {
                passOpen = false;
                continue;
            }
            Frame top = stack.peek();
            if (top.offset() != 0) deviations--;
            top.step++;
            if (top.step >= top.size) {
                choices.put(top.key, top.base);
                fixed.remove(top.key);
                stack.pop();
                continue;
            }
            apply(top);
            if (descend(cancellation)) return new Object2IntLinkedOpenHashMap<>(choices);
        }
    }

    /** Returns true when the current state is a route with exactly {@code limit} deviations. */
    private boolean descend(ECOCancellation cancellation) throws InterruptedException {
        while (true) {
            cancellation.checkpoint();
            expansions++;
            // Every undecided producer stays available to the proof. Rejecting a fixed prefix
            // therefore excludes its entire subtree, including changes in unrelated branches.
            if (pruner.reject(choices, fixed, cancellation)) {
                prunedBranches++;
                return false;
            }
            AEKey frontier = walk();
            // A node at the limit is itself a route (undecided keys keep their baseline); a deeper pass
            // has work only if it still has an undecided frontier.
            if (deviations == limit) {
                if (frontier != null) deeper = true;
                // This pass emits undecided keys at their baseline choices. Test that concrete
                // assignment as well, without pruning its different completions in a later pass.
                if (pruner.reject(choices, choices.keySet(), cancellation)) {
                    prunedBranches++;
                    return false;
                }
                return true;
            }
            // Fully decided with fewer deviations: returned in an earlier pass, or the baseline itself.
            if (frontier == null) return false;
            int size = network.fastProducersOf(frontier).size();
            Frame frame = new Frame(frontier, choice(frontier), size);
            stack.push(frame);
            fixed.add(frontier);
            apply(frame);
        }
    }

    private void apply(Frame frame) {
        int offset = frame.offset();
        choices.put(frame.key, (frame.base + offset) % frame.size);
        if (offset != 0) deviations++;
    }

    private int choice(AEKey key) {
        int size = network.fastProducersOf(key).size();
        return Math.max(0, Math.min(choices.getInt(key), size - 1));
    }

    /**
     * Breadth-first from the goal; returns the first variable key without a decision. Every key processed
     * before it is fixed or single-candidate, so its discovery never depends on later decisions.
     */
    private @Nullable AEKey walk() {
        queue.clear();
        seen.clear();
        enqueue(network.goal());
        while (!queue.isEmpty()) {
            AEKey key = queue.pollFirst();
            var candidates = network.fastProducersOf(key);
            if (candidates.size() > 1 && !fixed.contains(key)) return key;
            if (!candidates.isEmpty()) visit(candidates.get(choice(key)));
            var side = sideProducers.get(key);
            if (side != null) for (AEKey producer : side) enqueue(producer);
        }
        return null;
    }

    private void visit(CompiledPattern pattern) {
        for (var input : pattern.inputs()) enqueue(input.key());
        for (var requirement : pattern.specialAnalysis().requirements()) {
            var source = requirement.input().source();
            if (source == null) continue;
            try {
                for (var possible : source.getPossibleInputs()) {
                    if (possible != null) enqueue(possible.what());
                }
            } catch (RuntimeException ignored) {
                // Unreadable alternatives were never part of the plan; the resolver skips them as well.
            }
        }
        for (var output : pattern.grossOutputs()) {
            if (output != null) enqueue(output.what());
        }
        for (var feedback : pattern.semantics().feedbackEdges()) {
            enqueue(feedback.returnedKey());
            enqueue(feedback.dependentOutput());
        }
    }

    private void enqueue(@Nullable AEKey key) {
        if (key != null && seen.add(key)) queue.addLast(key);
    }
}
