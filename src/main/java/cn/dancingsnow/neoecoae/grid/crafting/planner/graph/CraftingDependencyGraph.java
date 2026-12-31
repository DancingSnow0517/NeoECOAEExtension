package cn.dancingsnow.neoecoae.grid.crafting.planner.graph;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Amount-free graph compiled only from the current goal's reachable closure. */
public final class CraftingDependencyGraph {
    private final AEKey goal;
    private final Map<AEKey, CraftingGraphNode> nodes;
    private final Map<AEKey, List<CompiledPattern>> fastProducers;
    private final List<CraftingGraphEdge> edges;
    private final Map<AEKey, List<CraftingGraphEdge>> outgoing;

    public CraftingDependencyGraph(AEKey goal, Map<AEKey, CraftingGraphNode> nodes,
            List<CraftingGraphEdge> edges) {
        this(goal, nodes, edges, Map.of());
    }

    CraftingDependencyGraph(
            AEKey goal,
            Map<AEKey, CraftingGraphNode> nodes,
            List<CraftingGraphEdge> edges,
            Map<AEKey, List<CompiledPattern>> fastProducers
    ) {
        this.goal = goal;
        this.nodes = nodes;
        this.fastProducers = fastProducers;
        this.edges = edges;
        Map<AEKey, List<CraftingGraphEdge>> byProducer = new LinkedHashMap<>();
        for (AEKey key : nodes.keySet()) byProducer.put(key, new ArrayList<>());
        for (CraftingGraphEdge edge : edges) {
            byProducer.computeIfAbsent(edge.producer(), ignored -> new ArrayList<>()).add(edge);
        }
        Map<AEKey, List<CraftingGraphEdge>> frozen = new LinkedHashMap<>();
        byProducer.forEach((key, value) -> frozen.put(key, value));
        this.outgoing = frozen;
    }

    public AEKey goal() { return goal; }
    public Map<AEKey, CraftingGraphNode> nodes() { return nodes; }

    /** A shared producer table may cover other goals. Selected and material subgraphs own only their local views. */
    public List<CompiledPattern> fastProducersOf(AEKey key) {
        var node = nodes.get(key);
        if (node == null) {
            return List.of();
        }
        var compiled = fastProducers.get(key);
        if (compiled != null) {
            return compiled;
        }
        var local = node.candidatePatterns();
        for (var pattern : local) {
            if (!pattern.fastSupported()) {
                return local.stream().filter(CompiledPattern::fastSupported).toList();
            }
        }
        return local;
    }

    public List<CraftingGraphEdge> edges() { return edges; }
    public List<CraftingGraphEdge> outgoing(AEKey key) { return outgoing.getOrDefault(key, List.of()); }
}
