package cn.dancingsnow.neoecoae.grid.crafting.graph.cycle;

import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.CycleGroup;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.Edge;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A directed, pattern-labelled loop in one snapshot component. Edges run from product to dependency. */
public final class CycleChain {
    public enum Effect { CLEAR, OTHER_LOOP, STILL_RETURNS }

    private final Map<Integer, List<Edge>> outgoing = new LinkedHashMap<>();
    private final Map<Integer, List<Edge>> incoming = new HashMap<>();

    public CycleChain(CycleGroup cycle) {
        for (var edge : cycle.internalEdges()) {
            outgoing.computeIfAbsent(edge.fromId(), ignored -> new ArrayList<>()).add(edge);
            incoming.computeIfAbsent(edge.toId(), ignored -> new ArrayList<>()).add(edge);
        }
    }

    /** Prefer a short loop through the clicked material or pattern, including loops longer than log samples. */
    public List<Edge> trace(int material, int pattern) {
        if (pattern == -1) {
            return remaining(material, Set.of());
        }
        var path = through(material, pattern, Set.of());
        if (!path.isEmpty()) {
            return path;
        }
        for (var entry : outgoing.entrySet()) {
            if (entry.getKey() != material && entry.getValue().stream().anyMatch(edge -> edge.viaPatternId() == pattern)) {
                path = through(entry.getKey(), pattern, Set.of());
                if (!path.isEmpty()) {
                    return path;
                }
            }
        }
        return List.of();
    }

    /** Exclusion is by pattern, so all its edges disappear together. Parallel recipes remain independent. */
    public List<Edge> remaining(int start, Set<Integer> excluded) {
        var path = through(start, -1, excluded);
        return path.isEmpty() ? any(excluded) : path;
    }

    public static Effect effect(int start, List<Edge> remaining) {
        if (remaining.isEmpty()) {
            return Effect.CLEAR;
        }
        return remaining.get(0).fromId() == start ? Effect.STILL_RETURNS : Effect.OTHER_LOOP;
    }

    private List<Edge> through(int start, int firstPattern, Set<Integer> excluded) {
        var previous = new HashMap<Integer, Edge>();
        var queue = new ArrayDeque<Integer>();
        queue.add(start);
        while (!queue.isEmpty()) {
            int at = queue.removeFirst();
            for (var edge : outgoing.getOrDefault(at, List.of())) {
                if (excluded.contains(edge.viaPatternId())
                        || at == start && firstPattern != -1 && edge.viaPatternId() != firstPattern) {
                    continue;
                }
                if (edge.toId() == start) {
                    var path = new ArrayList<Edge>();
                    path.add(edge);
                    while (at != start) {
                        var parent = previous.get(at);
                        path.add(parent);
                        at = parent.fromId();
                    }
                    Collections.reverse(path);
                    return path;
                }
                if (previous.putIfAbsent(edge.toId(), edge) == null) {
                    queue.addLast(edge.toId());
                }
            }
        }
        return List.of();
    }

    /** Peel sinks in linear time. Every remaining vertex has a successor, so following edges yields a witness. */
    private List<Edge> any(Set<Integer> excluded) {
        var degree = new HashMap<Integer, Integer>();
        var sinks = new ArrayDeque<Integer>();
        for (var entry : outgoing.entrySet()) {
            int count = 0;
            for (var edge : entry.getValue()) {
                if (!excluded.contains(edge.viaPatternId()) && outgoing.containsKey(edge.toId())) {
                    count++;
                }
            }
            degree.put(entry.getKey(), count);
            if (count == 0) {
                sinks.add(entry.getKey());
            }
        }
        while (!sinks.isEmpty()) {
            for (var edge : incoming.getOrDefault(sinks.removeFirst(), List.of())) {
                if (!excluded.contains(edge.viaPatternId()) && degree.merge(edge.fromId(), -1, Integer::sum) == 0) {
                    sinks.addLast(edge.fromId());
                }
            }
        }
        for (int node : outgoing.keySet()) {
            if (degree.get(node) == 0) {
                continue;
            }
            var path = new ArrayList<Edge>();
            var seen = new HashMap<Integer, Integer>();
            while (seen.putIfAbsent(node, path.size()) == null) {
                for (var edge : outgoing.get(node)) {
                    if (!excluded.contains(edge.viaPatternId()) && degree.getOrDefault(edge.toId(), 0) > 0) {
                        path.add(edge);
                        node = edge.toId();
                        break;
                    }
                }
            }
            return List.copyOf(path.subList(seen.get(node), path.size()));
        }
        return List.of();
    }
}
