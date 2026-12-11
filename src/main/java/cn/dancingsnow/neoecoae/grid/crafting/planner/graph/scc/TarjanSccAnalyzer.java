package cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc;

import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingDependencyGraph;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingGraphEdge;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import com.y271727uy.computatio.api.graph.Graphs;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Tarjan SCC analysis of the crafting dependency graph, delegated to Computatio's iterative
 * {@link Graphs#stronglyConnectedComponents}: roots in node order, edges in outgoing order, components sinks first,
 * members in stack-pop order. Runtime and memory are O(V + E), without Java recursion.
 */
public final class TarjanSccAnalyzer {
    public List<SccComponent> analyze(CraftingDependencyGraph graph, ECOCancellation cancellation)
            throws InterruptedException {
        List<List<AEKey>> memberSets = Graphs.stronglyConnectedComponents(graph.nodes().keySet(),
            node -> graph.outgoing(node).stream().map(CraftingGraphEdge::requiredInput).toList(),
            cancellation::checkpoint);

        List<SccComponent> result = new ArrayList<>(memberSets.size());
        int id = 0;
        for (List<AEKey> members : memberSets) {
            cancellation.checkpoint();
            Set<AEKey> memberLookup = new LinkedHashSet<>(members);
            List<CraftingGraphEdge> internal = new ArrayList<>();
            for (AEKey member : members) {
                for (CraftingGraphEdge edge : graph.outgoing(member)) {
                    if (memberLookup.contains(edge.requiredInput())) internal.add(edge);
                }
            }
            boolean cyclic = members.size() > 1 || internal.stream()
                .anyMatch(edge -> edge.producer().equals(edge.requiredInput()));
            result.add(new SccComponent(id++, members, internal, cyclic));
        }
        return result;
    }
}
