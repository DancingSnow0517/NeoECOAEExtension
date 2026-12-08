package cn.dancingsnow.neoecoae.grid.crafting.graph.cycle;

import cn.dancingsnow.neoecoae.grid.crafting.graph.ClientCraftingGraph;
import cn.dancingsnow.neoecoae.grid.crafting.graph.GraphLayoutEngine;
import cn.dancingsnow.neoecoae.grid.crafting.graph.GraphLayoutSnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.graph.tree.CompactTreeLayout;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.graph.GraphLayoutSnapshot.Bounds;
import cn.dancingsnow.neoecoae.grid.crafting.graph.GraphLayoutSnapshot.Box;
import cn.dancingsnow.neoecoae.grid.crafting.graph.GraphLayoutSnapshot.Point;
import cn.dancingsnow.neoecoae.grid.crafting.graph.GraphLayoutSnapshot.RecursionRegion;
import cn.dancingsnow.neoecoae.grid.crafting.graph.cycle.RecursiveCycleNode.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Left-to-right checkpoints with stable material lanes and a single input row above each execution icon. */
public final class RecursiveCycleLayout implements GraphLayoutEngine {
    private static final float WIDTH = GraphLayoutSnapshot.COMPACT_MATERIAL_WIDTH;
    private static final float HEIGHT = GraphLayoutSnapshot.COMPACT_MATERIAL_HEIGHT;
    private static final float GAP = CompactTreeLayout.SIBLING_GAP;
    private static final float LANE_GAP = 6;
    private static final float EDGE_GAP = 12;
    private static final float TRUNK_GAP = 8;
    private static final float REGION_BOTTOM_PADDING = 6;
    private static final float RESULT_GAP = 44;
    private static final float STEP_SIZE = 20;
    private static final float INPUT_Y = -HEIGHT - 40;

    @Override
    public GraphLayoutSnapshot layout(ClientCraftingGraph graph, long version) {
        long started = System.nanoTime();
        Map<Integer, List<ClientCraftingGraph.Node>> levels = new TreeMap<>();
        Map<AEKey, Integer> lanes = new LinkedHashMap<>();
        var ordered = graph.nodes().values().stream().sorted(Comparator.comparingInt(ClientCraftingGraph.Node::id)).toList();
        for (var node : ordered) {
            levels.computeIfAbsent(node.recursion().level(), ignored -> new ArrayList<>()).add(node);
            if (node.key() != null && (node.recursion().role() == Role.SEED || node.recursion().role() == Role.STOCK)) {
                lanes.computeIfAbsent(node.key(), ignored -> lanes.size());
            }
        }
        float coreHeight = Math.max(HEIGHT, lanes.size() * (HEIGHT + LANE_GAP) - LANE_GAP);
        // Depleted external materials only need lanes in the final remainder, not gaps in every checkpoint.
        for (var node : ordered) if (node.key() != null && node.recursion().role() == Role.RETAINED) {
            lanes.computeIfAbsent(node.key(), ignored -> lanes.size());
        }
        int lastLevel = levels.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
        Map<Integer, Float> columnX = new LinkedHashMap<>();
        Map<Integer, Float> columnWidth = new LinkedHashMap<>();
        Map<Integer, Float> columnPadding = new LinkedHashMap<>();
        Map<Integer, Float> stepX = new LinkedHashMap<>();
        float x = 0;
        for (int level = 0; level <= lastLevel; level += 2) {
            var nodes = levels.getOrDefault(level, List.of());
            Map<AEKey, Integer> occurrences = new LinkedHashMap<>();
            int inputs = 0, outputs = 0;
            float width = WIDTH, keyedWidth = WIDTH;
            boolean placeholder = false;
            for (var node : nodes) {
                if (node.recursion().role() == Role.INPUT) inputs++;
                else if (node.recursion().role() == Role.OUTPUT) outputs++;
                else if (node.key() == null) placeholder = true;
                else keyedWidth = Math.max(keyedWidth, width(occurrences.merge(node.key(), 1, Integer::sum)));
            }
            width = Math.max(placeholder ? Math.max(keyedWidth, 60) : keyedWidth, width(outputs));
            // Region frames are padded beyond the cards; reserve that space so trunks never run on a frame.
            float padding = Math.max(regionPadding(placeholder ? width : keyedWidth),
                outputs > 0 ? regionPadding(width(outputs)) : 0);
            x += padding;
            columnX.put(level, x);
            columnWidth.put(level, width);
            columnPadding.put(level, padding);
            float right = x + width + padding;
            float gap = levels.containsKey(level + 1) ? Math.max(STEP_SIZE + TRUNK_GAP * 4,
                inputs > 0 ? Math.max(60, width(inputs) + 12) + EDGE_GAP : 0) : RESULT_GAP;
            stepX.put(level + 1, right + (gap - STEP_SIZE) / 2);
            x = right + gap;
        }
        Map<Integer, Box> boxes = new LinkedHashMap<>();
        Set<Integer> blocked = new HashSet<>();
        for (var entry : levels.entrySet()) {
            int level = entry.getKey();
            if (level % 2 != 0) continue;
            int inputIndex = 0, outputIndex = 0;
            int inputCount = (int) entry.getValue().stream()
                .filter(node -> node.recursion().role() == Role.INPUT).count();
            float inputLeft = stepX.get(level + 1) + STEP_SIZE / 2 - width(inputCount) / 2;
            Map<AEKey, Integer> occurrences = new LinkedHashMap<>();
            Map<AEKey, Integer> laneTail = new LinkedHashMap<>();
            for (var node : entry.getValue()) {
                float cardX = columnX.get(level), cardY, cardWidth = WIDTH;
                if (node.recursion().role() == Role.INPUT) {
                    cardX = inputLeft + inputIndex++ * (WIDTH + GAP);
                    cardY = INPUT_Y;
                } else if (node.recursion().role() == Role.OUTPUT) {
                    cardX += outputIndex++ * (WIDTH + GAP);
                    cardY = INPUT_Y;
                } else if (node.key() != null) {
                    cardX += (occurrences.merge(node.key(), 1, Integer::sum) - 1) * (WIDTH + GAP);
                    cardY = lanes.get(node.key()) * (HEIGHT + LANE_GAP);
                    // Only cards followed by another card in the same lane have to route around it.
                    Integer previous = laneTail.put(node.key(), node.id());
                    if (previous != null) blocked.add(previous);
                } else {
                    cardY = (coreHeight - HEIGHT) / 2;
                    cardWidth = columnWidth.get(level);
                }
                boxes.put(node.id(), new Box(node.id(), cardX, cardY, cardWidth, HEIGHT));
            }
        }
        for (var node : ordered) {
            int level = node.recursion().level();
            if (level % 2 == 0) continue;
            boxes.put(node.id(), new Box(node.id(), stepX.get(level), (coreHeight - STEP_SIZE) / 2,
                STEP_SIZE, STEP_SIZE));
        }

        Map<ClientCraftingGraph.Link, List<Point>> routes = new LinkedHashMap<>();
        for (var link : graph.links()) {
            Box from = boxes.get(link.fromId()), to = boxes.get(link.toId());
            boolean external = graph.nodes().get(link.fromId()).recursion().role() == Role.INPUT;
            if (external) {
                // Keep the horizontal input collector below the region frame, not alongside its bottom edge.
                float bendY = from.y() + from.height() + REGION_BOTTOM_PADDING + EDGE_GAP;
                routes.put(link, List.of(new Point(from.centerX(), from.y() + from.height()),
                    new Point(from.centerX(), bendY), new Point(to.centerX(), bendY), new Point(to.centerX(), to.y())));
            } else {
                var fromNode = graph.nodes().get(link.fromId());
                var toNode = graph.nodes().get(link.toId());
                boolean fromStep = fromNode.key() == null && fromNode.recursion().level() % 2 != 0;
                boolean toStep = toNode.key() == null && toNode.recursion().level() % 2 != 0;
                boolean output = toNode.recursion().role() == Role.OUTPUT;
                // Inputs share one trunk left of the step and enter at its centre; outputs fan out from one
                // trunk right of it, so the step has a single port on each side.
                float trunk;
                if (toStep) trunk = to.x() - TRUNK_GAP;
                else if (fromStep) trunk = from.x() + from.width() + TRUNK_GAP;
                else {
                    int fromLevel = fromNode.recursion().level();
                    float sourceRight = columnX.get(fromLevel) + columnWidth.get(fromLevel) + columnPadding.get(fromLevel);
                    trunk = (sourceRight + to.x()) / 2;
                }
                List<Point> route = new ArrayList<>();
                float y;
                if (blocked.contains(link.fromId())) {
                    // A later card in the same lane sits to the right; leave through the gap above the lane.
                    y = from.y() - LANE_GAP / 2;
                    route.add(new Point(from.centerX(), from.y()));
                    route.add(new Point(from.centerX(), y));
                } else {
                    y = from.centerY();
                    route.add(new Point(from.x() + from.width(), y));
                }
                float endY = toStep ? to.centerY() : output ? to.y() + to.height() + 8 : to.centerY();
                if (y != endY) {
                    route.add(new Point(trunk, y));
                    route.add(new Point(trunk, endY));
                }
                if (output) {
                    route.add(new Point(to.centerX(), endY));
                    route.add(new Point(to.centerX(), to.y() + to.height()));
                } else route.add(new Point(to.x(), endY));
                routes.put(link, route);
            }
        }

        List<RecursionRegion> regions = new ArrayList<>();
        for (int level = 0; level <= lastLevel; level += 2) {
            var nodes = levels.getOrDefault(level, List.of());
            var material = nodes.stream()
                .filter(node -> node.recursion().role() != Role.INPUT && node.recursion().role() != Role.OUTPUT).toList();
            Role role = level == 0 ? Role.SEED
                : material.stream().anyMatch(node -> node.recursion().role() == Role.RETAINED) ? Role.RETAINED : Role.STOCK;
            addRegion(regions, boxes, material, role, level, role == Role.STOCK ? 18 : 28);
            addRegion(regions, boxes, nodes.stream().filter(node -> node.recursion().role() == Role.INPUT).toList(), Role.INPUT, level, 8);
            addRegion(regions, boxes, nodes.stream().filter(node -> node.recursion().role() == Role.OUTPUT).toList(), Role.OUTPUT, level, 8);
        }
        float minX = 0, top = 0, maxX = 0, bottom = coreHeight;
        for (Box box : boxes.values()) {
            minX = Math.min(minX, box.x()); top = Math.min(top, box.y());
            maxX = Math.max(maxX, box.x() + box.width()); bottom = Math.max(bottom, box.y() + box.height());
        }
        for (var region : regions) {
            minX = Math.min(minX, region.bounds().left()); top = Math.min(top, region.bounds().top());
            maxX = Math.max(maxX, region.bounds().right()); bottom = Math.max(bottom, region.bounds().bottom());
        }
        return new GraphLayoutSnapshot(boxes, graph.links(), routes,
            new Bounds(minX - 8, top - 6, maxX + 8, bottom + 8),
            System.nanoTime() - started, version, regions);
    }

    private static void addRegion(List<RecursionRegion> regions, Map<Integer, Box> boxes,
            List<ClientCraftingGraph.Node> group, Role role, int level, float header) {
        if (group.isEmpty()) return;
        float left = Float.POSITIVE_INFINITY, top = Float.POSITIVE_INFINITY;
        float right = Float.NEGATIVE_INFINITY, bottom = Float.NEGATIVE_INFINITY;
        for (var node : group) {
            var box = boxes.get(node.id());
            left = Math.min(left, box.x()); top = Math.min(top, box.y());
            right = Math.max(right, box.x() + box.width()); bottom = Math.max(bottom, box.y() + box.height());
        }
        float padding = regionPadding(right - left);
        regions.add(new RecursionRegion(role, level,
            new Bounds(left - padding, top - header, right + padding, bottom + REGION_BOTTOM_PADDING)));
    }

    private static float width(int count) { return Math.max(0, count * (WIDTH + GAP) - GAP); }
    private static float regionPadding(float width) { return Math.max(6, (60 - width) / 2); }
}
