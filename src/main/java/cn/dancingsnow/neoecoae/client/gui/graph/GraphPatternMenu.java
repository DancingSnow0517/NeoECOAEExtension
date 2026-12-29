package cn.dancingsnow.neoecoae.client.gui.graph;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.client.rendering.BlockHighlightRenderer;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.graph.ClientCraftingGraph;
import cn.dancingsnow.neoecoae.grid.crafting.graph.cycle.CycleChain.Effect;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.CandidateStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.PatternNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.ProviderLocation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.Relationship;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

/** A screen-space inspector. Both columns scroll independently of the graph camera. */
final class GraphPatternMenu {
    private static final int HEADER = 24;
    private static final int PATTERN = 24;
    private static final int LINE = 16;
    private final GraphTheme theme = GraphTheme.current();
    private final GraphPatternSelection selection;
    private final ClientCraftingGraph.Node node;
    private final List<Action> actions = new ArrayList<>();
    private final List<Action> chainActions = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final int root;
    private @Nullable GraphCyclePreview preview;
    private List<PatternNode> previousPatterns = List.of();
    private int previousSelection, previousOffset;
    private boolean pickedPattern;
    private final int left, right, split, top, bottom, bodyHeight;
    private List<PatternNode> patterns;
    private int selected, firstPattern, firstLine;
    private @Nullable ProviderLocation copied;

    private record Action(Component title, Runnable callback) {}
    private record Row(String text, int color, @Nullable AEKey key, @Nullable ProviderLocation provider) {}

    GraphPatternMenu(CraftingGraphSnapshot snapshot, ClientCraftingGraph.Node node,
            int x, int y, int screenWidth, int screenHeight) {
        this.node = node;
        root = snapshot.rootNodeId();
        selection = new GraphPatternSelection(snapshot, node);
        int width = Math.min(432, screenWidth - 8);
        bodyHeight = Math.min(4, Math.max(1, (screenHeight - 8 - HEADER * 2) / 48)) * 48;
        int height = bodyHeight + HEADER * 2;
        left = Math.max(4, Math.min(x + 2, screenWidth - width - 4));
        top = Math.max(4, Math.min(y + 2, screenHeight - height - 4));
        right = left + width;
        split = left + width * 35 / 100;
        bottom = top + height;
        boolean scoped = selection.layer || node.material() != null;
        patterns = scoped || node.pattern() != null ? selection.related : selection.cyclePatterns;
        if (scoped && !selection.cyclePatterns.isEmpty()) {
            addAction(tr("all"), this::toggleScope);
        }
        if (!selection.traceable.isEmpty()) {
            addAction(tr("trace"), () -> trace(false));
            if (!scoped && node.cycle() != null && trace(true)) {
                return;
            }
        }
        select(0);
    }

    void addAction(Component title, Runnable action) {
        actions.add(new Action(title, action));
    }

    private void toggleScope() {
        boolean all = patterns == selection.cyclePatterns;
        patterns = all ? selection.related : selection.cyclePatterns;
        actions.set(0, new Action(tr(all ? "all" : selection.layer ? "layer" : "related"), this::toggleScope));
        firstPattern = 0;
        pickedPattern = false;
        select(0);
    }

    private boolean trace(boolean automatic) {
        int material = node.material() == null ? -1 : node.material().nodeId();
        boolean focusMaterial = material != -1 && !pickedPattern && patterns == selection.related
            && selection.traceable.stream().anyMatch(group -> group.memberNodeIds().contains(material));
        int pattern = automatic || focusMaterial || patterns.isEmpty() ? -1 : patterns.get(selected).patternNodeId();
        var next = GraphCyclePreview.open(selection, root, material, pattern);
        if (next == null) {
            if (!automatic) {
                select(selected);
                rows.add(0, new Row(tr("no_loop").getString(), theme.pending(), null, null));
            }
            return false;
        }
        previousPatterns = patterns;
        previousSelection = selected;
        previousOffset = firstPattern;
        preview = next;
        showChain(!automatic && pattern != -1);
        return true;
    }

    private void showChain(boolean focusPattern) {
        patterns = preview.patterns();
        int first = preview.inspectFirst();
        int index = focusPattern ? 0 : first;
        firstPattern = Math.max(0, index + 1 - bodyHeight / PATTERN);
        select(index);
    }

    private void leaveChain() {
        preview = null;
        patterns = previousPatterns;
        firstPattern = previousOffset;
        select(previousSelection);
    }

    private void appendPreview(GraphCyclePreview chain, int index) {
        var effect = chain.inspect(index);
        var start = chain.product(0).key().getDisplayName();
        int number = -patterns.get(index).patternNodeId() - 1;
        var verdict = switch (effect) {
            case CLEAR -> tr("clear", number);
            case OTHER_LOOP -> tr("other", number, start);
            case STILL_RETURNS -> tr("returns", number, start);
        };
        rows.add(new Row(verdict.getString(), effect == Effect.CLEAR ? theme.stock() : theme.pending(), null, null));
        var key = chain.product(index).key();
        var amount = chain.available(index);
        var stock = amount == null ? PlannerAmount.of(chain.product(index).fromInventoryBigInteger()) : amount;
        rows.add(new Row(tr(amount == null ? "used" : "available", key.getDisplayName(),
            RecursiveCycleRenderer.exact(key, stock)).getString(), theme.text(), key, null));
        if (chain.inactive()) {
            rows.add(new Row(tr("inactive").getString(), theme.stock(), null, null));
        }
        if (chain.target(index)) {
            rows.add(new Row(tr("target").getString(), theme.missing(), null, null));
        }
        rows.add(new Row(tr("preview").getString(), theme.muted(), null, null));
        chainActions.clear();
        chainActions.add(new Action(tr("list"), this::leaveChain));
        if (effect != Effect.CLEAR) {
            chainActions.add(new Action(tr("follow"), () -> {
                chain.followRemaining(index);
                showChain(false);
            }));
        }
        if (chain.excludedCount() > 0) {
            chainActions.add(new Action(tr("reset"), () -> {
                chain.reset();
                showChain(false);
            }));
        }
        chainActions.add(new Action(tr("copy"), this::copyChain));
    }

    private void copyChain() {
        if (preview != null) {
            Minecraft.getInstance().keyboardHandler.setClipboard(preview.describe());
            chainActions.set(chainActions.size() - 1, new Action(tr("chain_copied"), this::copyChain));
        }
    }

    private void select(int index) {
        selected = index;
        firstLine = 0;
        rows.clear();
        if (patterns.isEmpty()) {
            return;
        }
        var pattern = patterns.get(index);
        if (preview != null) {
            appendPreview(preview, index);
        }
        int id = pattern.patternNodeId();
        var count = patterns == selection.related && selection.layer
            ? selection.layerCounts.get(id) : pattern.plannerFiringCount();
        String number = GraphRenderer.recursionText("pattern_id", -id - 1).getString();
        String label = pattern.status() == CandidateStatus.SELECTED
            ? GraphRenderer.recursionText("firings", count.toString()).getString() : status(pattern);
        rows.add(new Row(number + "  ·  " + label, theme.accent(), pattern.workstationIcon(), null));
        if (pattern.providers().isEmpty()) {
            rows.add(new Row(tr("unknown").getString(), theme.muted(), null, null));
        } else {
            rows.add(new Row(tr("providers", pattern.providers().size()).getString(), theme.muted(), null, null));
            for (var location : pattern.providers()) {
                String side = location.side() == null ? "" : " · " + location.side().getName();
                rows.add(new Row(location.position().toShortString() + "  ·  " + location.dimension() + side,
                    theme.accent(), null, location));
            }
        }
        var dependencies = selection.dependencies.getOrDefault(id, Set.of());
        if (preview != null) {
            rows.add(new Row(tr("step_edge", preview.product(index).key().getDisplayName(),
                preview.dependency(index).key().getDisplayName()).getString(), theme.byproduct(), null, null));
        } else if (!dependencies.isEmpty()) {
            rows.add(new Row(tr("dependency").getString(), theme.byproduct(), null, null));
            for (var edge : dependencies) {
                var from = selection.materials.get(edge.fromId());
                var to = selection.materials.get(edge.toId());
                if (from != null && to != null) {
                    rows.add(new Row(from.key().getDisplayName().getString() + " ← " + to.key().getDisplayName().getString(),
                        theme.text(), null, null));
                }
            }
        }
        appendMaterials("inputs", pattern.inputs(), theme.pending());
        appendMaterials("outputs", pattern.outputs(), theme.stock());
    }

    private void appendMaterials(String title, List<Relationship> values, int color) {
        rows.add(new Row(tr(title).getString(), color, null, null));
        for (var value : values) {
            var material = selection.materials.get(value.materialNodeId());
            if (material == null || value.plannerAmount().isZero()) {
                continue;
            }
            var key = material.key();
            String amount = RecursiveCycleRenderer.exact(key, value.plannerAmount());
            rows.add(new Row(amount + " × " + key.getDisplayName().getString(),
                key.equals(node.key()) ? theme.accent() : theme.text(), key, null));
        }
    }

    private String status(PatternNode pattern) {
        return Component.translatable("gui.neoecoae.crafting_graph.status."
            + pattern.status().name().toLowerCase(Locale.ROOT)).getString();
    }

    private String subtitle(PatternNode pattern) {
        String status = status(pattern);
        if (node.material() != null && patterns == selection.related) {
            int id = node.material().nodeId();
            boolean output = GraphPatternSelection.contains(pattern.outputs(), id);
            boolean input = GraphPatternSelection.contains(pattern.inputs(), id);
            return status + " · " + tr(output && input ? "both" : output ? "produces" : "uses").getString();
        }
        if (node.cluster() != null) {
            return status + " · " + GraphRenderer.recursionText("module", pattern.componentId()).getString();
        }
        return status + " · #" + (-pattern.patternNodeId() - 1);
    }

    private String title() {
        if (preview != null) {
            return tr("chain", preview.componentId(), preview.excludedCount()).getString();
        }
        if (patterns == selection.cyclePatterns) {
            return node.cluster() != null ? GraphRenderer.recursionText("modules", node.cluster().clusterId()).getString()
                : GraphRenderer.recursionText("module", node.cycle().componentId()).getString();
        }
        if (selection.layer) {
            return GraphRenderer.recursionText("layer", (node.recursion().level() + 1) / 2).getString();
        }
        return node.key() == null ? tr("recipe").getString() : node.key().getDisplayName().getString();
    }

    boolean contains(double x, double y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    private int actionAt(double x, double y) {
        var actions = visibleActions();
        return !actions.isEmpty() && contains(x, y) && y >= bottom - HEADER
            ? (int) ((x - left) * actions.size() / (right - left)) : -1;
    }

    private List<Action> visibleActions() {
        return preview == null ? actions : chainActions;
    }

    private int rowAt(double x, double y) {
        if (!contains(x, y) || y < top + HEADER || y >= bottom - HEADER) {
            return -1;
        }
        int offset = (int) y - top - HEADER;
        return x < split ? firstPattern + offset / PATTERN : firstLine + offset / LINE;
    }

    void scroll(double x, double y, double delta) {
        if (!contains(x, y) || delta == 0) {
            return;
        }
        int step = delta > 0 ? -1 : 1;
        if (x < split) {
            firstPattern = Math.max(0, Math.min(patterns.size() - bodyHeight / PATTERN, firstPattern + step));
        } else {
            firstLine = Math.max(0, Math.min(rows.size() - bodyHeight / LINE, firstLine + step));
        }
    }

    boolean click(double x, double y) {
        if (y < top + HEADER && x >= right - HEADER) {
            return true;
        }
        int action = actionAt(x, y);
        if (action >= 0) {
            visibleActions().get(action).callback().run();
            return false;
        }
        int row = rowAt(x, y);
        if (row >= 0 && x < split && row < patterns.size()) {
            if (preview == null) {
                pickedPattern = true;
            }
            select(row);
        } else if (row >= 0 && x >= split && row < rows.size()) {
            var location = rows.get(row).provider();
            if (location != null) {
                var pos = location.position();
                Minecraft.getInstance().keyboardHandler.setClipboard(pos.getX() + " " + pos.getY() + " " + pos.getZ());
                BlockHighlightRenderer.add(location.dimension(), location.position());
                copied = location;
            }
        }
        return false;
    }

    void render(GuiGraphics graphics, Font font, int x, int y) {
        graphics.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(0, 0, 400);
        var tooltip = new ArrayList<Component>();
        try {
            GraphDraw.card(graphics, left, top, right, bottom, theme.line(), theme.panel(), 1);
            graphics.fill(left + 1, top + HEADER, split, bottom - HEADER, theme.bar());
            graphics.fill(split, top + HEADER, split + 1, bottom - HEADER, theme.line());
            String count = tr(preview == null ? "count" : "steps", patterns.size()).getString();
            int countX = right - HEADER - font.width(count) - 6;
            text(graphics, font, title(), left + 7, top + 8, countX - 6, theme.text());
            graphics.drawString(font, count, countX, top + 8, theme.accent(), false);
            graphics.drawString(font, "×", right - 15, top + 8, theme.muted(), false);
            int hover = rowAt(x, y);
            drawPatterns(graphics, font, x < split ? hover : -1, tooltip);
            drawDetails(graphics, font, x >= split ? hover : -1, tooltip);
            int action = actionAt(x, y);
            var actions = visibleActions();
            for (int i = 0; i < actions.size(); i++) {
                int start = left + i * (right - left) / actions.size();
                int end = left + (i + 1) * (right - left) / actions.size();
                graphics.fill(start + 2, bottom - HEADER + 2, end - 2, bottom - 2, i == action ? theme.hover() : theme.bar());
                String title = GraphDraw.fit(font, actions.get(i).title().getString(), end - start - 10);
                graphics.drawString(font, title, (start + end - font.width(title)) / 2, bottom - 16, theme.accent(), false);
            }
            if (actions.isEmpty()) {
                text(graphics, font, tr("scroll").getString(), left + 7, bottom - 16, right - 6, theme.muted());
            }
            graphics.flush();
        } finally {
            pose.popPose();
        }
        if (!tooltip.isEmpty()) {
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            graphics.renderComponentTooltip(font, tooltip, x, y);
        }
    }

    private void drawPatterns(GuiGraphics graphics, Font font, int hover, List<Component> tooltip) {
        for (int i = firstPattern; i < Math.min(patterns.size(), firstPattern + bodyHeight / PATTERN); i++) {
            var pattern = patterns.get(i);
            int y = top + HEADER + (i - firstPattern) * PATTERN;
            if (i == selected || i == hover) {
                graphics.fill(left + 1, y, split, y + PATTERN, theme.hover());
            }
            if (i == selected) {
                graphics.fill(left + 1, y, left + 3, y + PATTERN, theme.accent());
            }
            var product = pattern.outputs().isEmpty() ? null : selection.materials.get(pattern.outputs().get(0).materialNodeId());
            if (preview != null) {
                product = preview.product(i);
            }
            String name = product == null ? pattern.displayIdentity() : product.key().getDisplayName().getString();
            if (product != null) {
                AEKeyRendering.drawInGui(Minecraft.getInstance(), graphics, left + 6, y + 4, product.key());
            }
            String subtitle;
            int color;
            if (preview != null) {
                name = (i + 1) + ". " + name;
                String arrow = i + 1 == patterns.size() ? " ↩ " : " → ";
                subtitle = "#" + (-pattern.patternNodeId() - 1) + arrow + preview.dependency(i).key().getDisplayName().getString();
                color = preview.breaksModule(i) ? theme.stock() : theme.muted();
                if (preview.breaksModule(i)) {
                    graphics.fill(split - 5, y + 2, split - 3, y + PATTERN - 2, theme.stock());
                }
            } else {
                subtitle = subtitle(pattern);
                color = pattern.status() == CandidateStatus.SELECTED ? theme.stock() : theme.muted();
            }
            text(graphics, font, name, left + 26, y + 2, split - 6, theme.text());
            text(graphics, font, subtitle, left + 26, y + 13, split - 6, color);
            if (hover == i && Math.max(font.width(name), font.width(subtitle)) > split - left - 31) {
                tooltip.add(Component.literal(name));
                tooltip.add(Component.literal(subtitle));
            }
            if (hover == i && preview != null && preview.breaksModule(i)) {
                tooltip.add(tr("clear", -pattern.patternNodeId() - 1));
            }
        }
        scrollbar(graphics, split, firstPattern, patterns.size(), bodyHeight / PATTERN);
    }

    private void drawDetails(GuiGraphics graphics, Font font, int hover, List<Component> tooltip) {
        if (patterns.isEmpty()) {
            text(graphics, font, tr("empty").getString(), split + 7, top + HEADER + 7, right - 6, theme.muted());
        }
        for (int i = firstLine; i < Math.min(rows.size(), firstLine + bodyHeight / LINE); i++) {
            var row = rows.get(i);
            int y = top + HEADER + (i - firstLine) * LINE;
            int x = split + 7;
            if (i == hover && row.provider() != null) {
                graphics.fill(split + 1, y, right - 3, y + LINE, theme.hover());
            }
            if (row.key() != null) {
                AEKeyRendering.drawInGui(Minecraft.getInstance(), graphics, x, y, row.key());
                x += 20;
            }
            text(graphics, font, row.text(), x, y + 4, right - 6, row.color());
            if (hover == i) {
                if (row.provider() != null || font.width(row.text()) > right - x - 6) {
                    tooltip.add(Component.literal(row.text()));
                }
                if (row.provider() != null) {
                    tooltip.add(tr(row.provider().equals(copied) ? "copied" : "locate"));
                } else if (row.key() != null) {
                    tooltip.addAll(AEKeyRendering.getTooltip(row.key()));
                }
            }
        }
        scrollbar(graphics, right, firstLine, rows.size(), bodyHeight / LINE);
    }

    private void scrollbar(GuiGraphics graphics, int edge, int first, int total, int visible) {
        if (total > visible) {
            int size = Math.max(6, bodyHeight * visible / total);
            int start = top + HEADER + (bodyHeight - size) * first / (total - visible);
            graphics.fill(edge - 3, start, edge - 1, start + size, theme.muted());
        }
    }

    private static void text(GuiGraphics graphics, Font font, String value, int x, int y, int end, int color) {
        graphics.drawString(font, GraphDraw.fit(font, value, end - x), x, y, color, false);
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.neoecoae.crafting_graph.patterns." + key, args);
    }
}
