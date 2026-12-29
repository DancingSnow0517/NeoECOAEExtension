package cn.dancingsnow.neoecoae.client.gui.graph;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.graph.cycle.CycleChain;
import cn.dancingsnow.neoecoae.grid.crafting.graph.cycle.CycleChain.Effect;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.CycleGroup;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.Edge;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.MaterialNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.PatternNode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** A local what-if view of one module. Never changes the snapshot, the job or any provider. */
final class GraphCyclePreview {
    private static final int PREVIEW_EDGE_BUDGET = 200_000;
    private final GraphPatternSelection selection;
    private final CycleChain chain;
    private final List<Edge> original;
    private final Set<Integer> excluded = new LinkedHashSet<>();
    private final Map<Integer, Effect> effects = new HashMap<>();
    private final Map<AEKey, PlannerAmount> stock = new HashMap<>();
    private final Set<AEKey> targets = new HashSet<>();
    private final CycleGroup group;
    private List<Edge> steps;

    private GraphCyclePreview(GraphPatternSelection selection, CycleGroup group, int root, int material, int pattern) {
        this.selection = selection;
        this.group = group;
        chain = new CycleChain(group);
        for (var value : group.availableAmounts()) {
            stock.put(value.key(), value.plannerAmount());
        }
        for (var value : group.requiredOutputs()) {
            targets.add(value.key());
        }
        if (selection.materials.containsKey(root)) {
            targets.add(selection.materials.get(root).key());
        }
        if (material == -1) {
            for (int id : group.memberNodeIds()) {
                if (selection.materials.containsKey(id) && targets.contains(selection.materials.get(id).key())) {
                    material = id;
                    if (id == root) {
                        break;
                    }
                }
            }
        }
        original = chain.trace(material, pattern);
        steps = original;
    }

    static @Nullable GraphCyclePreview open(GraphPatternSelection selection, int root, int material, int pattern) {
        for (var group : selection.traceable) {
            if (pattern != -1 && group.internalEdges().stream().noneMatch(edge -> edge.viaPatternId() == pattern)) {
                continue;
            }
            var preview = new GraphCyclePreview(selection, group, root, material, pattern);
            if (!preview.steps.isEmpty()) {
                return preview;
            }
        }
        return null;
    }

    int componentId() { return group.componentId(); }
    boolean inactive() { return !group.relevantToOrder(); }
    int excludedCount() { return excluded.size(); }
    MaterialNode product(int index) { return selection.materials.get(steps.get(index).fromId()); }
    MaterialNode dependency(int index) { return selection.materials.get(steps.get(index).toId()); }
    boolean target(int index) {
        if (targets.contains(product(index).key())) {
            return true;
        }
        var pattern = selection.patternsById.get(steps.get(index).viaPatternId());
        for (var output : pattern.outputs()) {
            var material = selection.materials.get(output.materialNodeId());
            if (material != null && targets.contains(material.key())) {
                return true;
            }
        }
        return false;
    }
    @Nullable PlannerAmount available(int index) { return stock.get(product(index).key()); }

    List<PatternNode> patterns() {
        return steps.stream().map(edge -> selection.patternsById.get(edge.viaPatternId())).toList();
    }

    /** Every pattern capable of breaking all loops must occur on this loop. Check the entire component for each. */
    int inspectFirst() {
        int best = 0;
        int bestRank = -1;
        int limit = Math.max(1, PREVIEW_EDGE_BUDGET / Math.max(1, group.internalEdges().size()));
        for (int i = 0; i < steps.size() && i < limit; i++) {
            var effect = inspect(i);
            if (target(i)) {
                continue;
            }
            var amount = available(i);
            boolean stocked = amount != null ? amount.signum() > 0 : product(i).fromInventoryBigInteger().signum() > 0;
            int rank = (effect == Effect.CLEAR ? 4 : effect == Effect.OTHER_LOOP ? 2 : 0) + (stocked ? 1 : 0);
            if (rank > bestRank) {
                bestRank = rank;
                best = i;
            }
        }
        return best;
    }

    boolean breaksModule(int index) {
        return effects.get(steps.get(index).viaPatternId()) == Effect.CLEAR;
    }

    Effect inspect(int index) {
        int id = steps.get(index).viaPatternId();
        return effects.computeIfAbsent(id, ignored -> CycleChain.effect(steps.get(0).fromId(), without(id)));
    }

    private List<Edge> without(int id) {
        var skip = new HashSet<>(excluded);
        skip.add(id);
        return chain.remaining(steps.get(0).fromId(), skip);
    }

    void followRemaining(int index) {
        int id = steps.get(index).viaPatternId();
        var next = without(id);
        if (!next.isEmpty()) {
            excluded.add(id);
            steps = next;
            effects.clear();
        }
    }

    void reset() {
        excluded.clear();
        effects.clear();
        steps = original;
    }

    String describe() {
        var text = new StringBuilder();
        if (!excluded.isEmpty()) {
            for (int id : excluded) {
                text.append("−#").append(-id - 1).append("  ");
            }
            text.append('\n');
        }
        text.append(product(0).key().getDisplayName().getString());
        for (int i = 0; i < steps.size(); i++) {
            text.append("  —[#").append(-steps.get(i).viaPatternId() - 1).append("]→  ")
                .append(dependency(i).key().getDisplayName().getString());
        }
        return text.toString();
    }
}
