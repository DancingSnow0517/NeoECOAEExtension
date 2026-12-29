package cn.dancingsnow.neoecoae.client.gui.graph;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.graph.ClientCraftingGraph;
import cn.dancingsnow.neoecoae.grid.crafting.graph.cycle.RecursiveCycleNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.CycleGroup;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.Edge;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.MaterialNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.PatternNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.Relationship;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Resolve one click against original snapshot IDs, independent of projection IDs and visible depth. */
final class GraphPatternSelection {
    final Map<Integer, MaterialNode> materials = new HashMap<>();
    final Map<Integer, PatternNode> patternsById = new HashMap<>();
    final List<CycleGroup> traceable = new ArrayList<>();
    final Map<Integer, Set<Edge>> dependencies = new HashMap<>();
    final Map<Integer, PlannerAmount> layerCounts = new HashMap<>();
    final List<PatternNode> related = new ArrayList<>();
    final List<PatternNode> cyclePatterns = new ArrayList<>();
    final boolean layer;

    GraphPatternSelection(CraftingGraphSnapshot snapshot, ClientCraftingGraph.Node node) {
        for (var material : snapshot.nodes()) {
            materials.put(material.nodeId(), material);
        }
        var components = new HashSet<Integer>();
        if (node.cluster() != null) {
            components.addAll(node.cluster().componentIds());
        } else if (node.cycle() != null) {
            components.add(node.cycle().componentId());
        }
        var legacy = new HashSet<Integer>();
        for (var cycle : snapshot.cycleGroups()) {
            boolean inScope = components.contains(cycle.componentId());
            boolean member = node.material() != null && cycle.memberNodeIds().contains(node.material().nodeId());
            boolean direct = node.pattern() != null && node.pattern().componentId() == cycle.componentId();
            if (!inScope && !member && !direct) {
                continue;
            }
            boolean mapped = false;
            for (var edge : cycle.internalEdges()) {
                if (edge.viaPatternId() != -1) {
                    dependencies.computeIfAbsent(edge.viaPatternId(), ignored -> new LinkedHashSet<>()).add(edge);
                    mapped = true;
                }
            }
            // Older saves know component membership but do not identify the cause of each edge.
            if (mapped && cycle.internalEdges().stream().noneMatch(edge -> edge.viaPatternId() == -1)) {
                traceable.add(cycle);
            } else if (!mapped && inScope) {
                legacy.add(cycle.componentId());
            }
        }
        var recursion = node.recursion();
        layer = recursion != null && recursion.role() == RecursiveCycleNode.Role.STEP && recursion.layer() != null;
        if (layer) {
            for (var firing : recursion.layer().patternTimes()) {
                layerCounts.merge(firing.patternNodeId(), firing.plannerAmount(), PlannerAmount::add);
            }
        }
        var material = node.material();
        for (var pattern : snapshot.patterns()) {
            boolean internal = dependencies.containsKey(pattern.patternNodeId()) || legacy.contains(pattern.componentId());
            if (internal) {
                patternsById.put(pattern.patternNodeId(), pattern);
                if (!components.isEmpty()) {
                    cyclePatterns.add(pattern);
                }
            }
            if (layer) {
                if (layerCounts.containsKey(pattern.patternNodeId())) {
                    related.add(pattern);
                }
            } else if (material != null) {
                if ((components.isEmpty() || internal) && (contains(pattern.outputs(), material.nodeId())
                        || contains(pattern.inputs(), material.nodeId()))) {
                    related.add(pattern);
                }
            } else if (node.pattern() != null && pattern.patternNodeId() == node.pattern().patternNodeId()) {
                related.add(pattern);
            }
        }
        traceable.removeIf(cycle -> cycle.internalEdges().stream().anyMatch(edge ->
            !patternsById.containsKey(edge.viaPatternId()) || !materials.containsKey(edge.fromId())
                || !materials.containsKey(edge.toId())));
        var order = Comparator.comparing(PatternNode::status);
        cyclePatterns.sort(order);
        if (material != null) {
            order = order.thenComparing(pattern -> !contains(pattern.outputs(), material.nodeId()));
        }
        related.sort(order);
    }

    static boolean contains(List<Relationship> relationships, int id) {
        return relationships.stream().anyMatch(value -> value.materialNodeId() == id);
    }
}
