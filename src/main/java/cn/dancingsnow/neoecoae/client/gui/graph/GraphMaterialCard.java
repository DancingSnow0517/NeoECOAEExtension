package cn.dancingsnow.neoecoae.client.gui.graph;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.client.gui.ClientModularUITooltipComponent;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.BigNumberFormatter;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.grid.crafting.graph.ClientCraftingGraph;
import cn.dancingsnow.neoecoae.grid.crafting.graph.CraftingGraphProgress;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.MaterialStatus;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingListCard;
import java.math.BigInteger;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

/** Material details and hover content composed from the shared card rows, measured once per selection. */
final class GraphMaterialCard {
    private static final int PADDING = 8;
    private final ClientCraftingGraph graph;
    private final ClientCraftingGraph.Node node;
    private final Language language = Language.getInstance();
    private final Font font;
    private final GraphTheme theme = GraphTheme.current();
    private final @Nullable CraftingGraphProgress progress;
    private final ClientModularUITooltipComponent content;
    private final int width, height;

    GraphMaterialCard(ClientCraftingGraph graph, ClientCraftingGraph.Node node, Font font, boolean details,
            @Nullable CraftingGraphProgress progress) {
        this.graph = graph;
        this.node = node;
        this.font = font;
        this.progress = progress;
        content = new ClientModularUITooltipComponent(builder(graph, node, details, progress, theme).build());
        width = content.getWidth(font) + PADDING * 2;
        height = content.getHeight() + PADDING * 2;
    }

    static boolean supports(@Nullable ClientCraftingGraph.Node node) {
        return node != null
            && (node.kind() == ClientCraftingGraph.Kind.MATERIAL || node.kind() == ClientCraftingGraph.Kind.REFERENCE)
            && node.material() != null && node.recursion() == null;
    }

    boolean matches(ClientCraftingGraph graph, ClientCraftingGraph.Node node, Font font,
            @Nullable CraftingGraphProgress progress) {
        return this.graph == graph && this.node == node && this.font == font && this.progress == progress
            && language == Language.getInstance() && theme == GraphTheme.current();
    }

    static CraftingListCard.Builder builder(ClientCraftingGraph graph, ClientCraftingGraph.Node node, boolean details) {
        return builder(graph, node, details, null);
    }

    static CraftingListCard.Builder builder(ClientCraftingGraph graph, ClientCraftingGraph.Node node, boolean details,
            @Nullable CraftingGraphProgress progress) {
        return builder(graph, node, details, progress, GraphTheme.DARK);
    }

    private static CraftingListCard.Builder builder(ClientCraftingGraph graph, ClientCraftingGraph.Node node,
            boolean details, @Nullable CraftingGraphProgress progress, GraphTheme theme) {
        if (progress != null && progress.amounts().containsKey(node.material().nodeId()))
            return liveBuilder(node, details, progress, theme);
        int primary = theme.text(), muted = theme.muted(), gold = theme.pending(), cyan = theme.accent();
        int green = theme.stock(), red = theme.missing(), divider = theme.line();
        var material = node.material();
        var key = material.key();
        var requested = value(key, material.requestedBigInteger(), !details, primary);
        var inventory = value(key, material.fromInventoryBigInteger(), !details,
            material.fromInventoryBigInteger().signum() == 0 ? muted : cyan);
        var toCraft = value(key, material.toCraftBigInteger(), !details,
            material.toCraftBigInteger().signum() == 0 ? muted : gold);
        var missing = value(key, material.missingBigInteger(), !details,
            material.missingBigInteger().signum() == 0 ? green : red);
        var consumed = value(key, material.consumedBigInteger(), !details,
            material.consumedBigInteger().signum() == 0 ? muted : primary);
        var produced = value(key, material.producedBigInteger(), !details,
            material.producedBigInteger().signum() == 0 ? muted : cyan);
        var title = key.getDisplayName().copy().withStyle(style -> style.withColor(gold & 0xffffff));
        int statusColor = statusColor(theme, material.status());
        var status = Component.literal(material.status() == MaterialStatus.SATISFIED ? "✓ " : "○ ")
            .append(Component.translatable("gui.neoecoae.crafting_graph.status." + material.status().name().toLowerCase(Locale.ROOT)))
            .withStyle(style -> style.withColor(statusColor & 0xffffff));
        var card = CraftingListCard.builder().withoutTextShadow().minimumWidth(details ? 272 : 150);
        if (details) card.header(CraftingListCard.Glyph.SPARKLE, title, label(theme, "request"), muted);
        else card.header(null, title, Component.empty(), cyan, CraftingListCard.Glyph.CUBE);
        var treeNode = graph.compactTreeNode(node.id());
        if (treeNode != null && treeNode.sharedBatch()) {
            card.space(6).row(null, 0,
                Component.translatable("gui.neoecoae.crafting_graph.shared_batch").withStyle(style -> style.withColor(muted)), Component.empty(), muted);
        } else if (node.kind() == ClientCraftingGraph.Kind.REFERENCE) {
            card.space(6).row(null, 0,
                Component.translatable("gui.neoecoae.crafting_graph.reference.description").withStyle(style -> style.withColor(muted)), Component.empty(), muted);
        }
        card.space(8).divider(divider).space(6);
        if (details) {
            card.metricColumns(label(theme, "requested"), requested, primary, label(theme, "inventory"), inventory, muted)
                .space(8)
                .metricColumns(label(theme, "to_craft"), toCraft, gold, label(theme, "missing"), missing, green)
                .space(8).divider(divider).space(6)
                .row(null, 0, label(theme, "consumed").append(" ").append(consumed),
                    label(theme, "produced").append(" ").append(produced), cyan)
                .space(6).divider(divider).space(6)
                .row(null, 0, status, label(theme, "source_patterns", DisplayNumbers.grouped(graph.source().patterns().size())), muted);
        } else {
            card.row(null, 0, label(theme, "requested"), requested, primary).space(7)
                .row(null, 0, label(theme, "inventory"), inventory, muted).space(7)
                .row(null, 0, label(theme, "to_craft"), toCraft, gold).space(7)
                .row(null, 0, label(theme, "missing"), missing, green)
                .space(7).divider(divider).space(6)
                .row(null, 0, label(theme, "consumed"), consumed, muted).space(7)
                .row(null, 0, label(theme, "produced"), produced, cyan)
                .space(7).divider(divider).space(6)
                .row(null, 0, label(theme, "status"), status, statusColor);
        }
        return card;
    }

    private static CraftingListCard.Builder liveBuilder(ClientCraftingGraph.Node node, boolean details,
            CraftingGraphProgress progress, GraphTheme theme) {
        var material = node.material();
        var amounts = progress.amounts().get(material.nodeId());
        var key = material.key();
        boolean complete = progress.completed().contains(material.nodeId());
        int color = progress.cancelled() ? theme.missing() : complete ? theme.stock() : theme.pending();
        String state = progress.cancelled() ? "gui.neoecoae.crafting_graph.status.cancelled"
            : progress.paused() ? "gui.neoecoae.cpu.status.suspended"
            : complete ? "gui.neoecoae.crafting_graph.status.satisfied"
            : "gui.neoecoae.computation.ui.card.state." + (amounts.active().signum() > 0 ? "crafting" : "scheduled");
        var card = CraftingListCard.builder().withoutTextShadow().minimumWidth(details ? 272 : 150)
            .header(CraftingListCard.Glyph.CUBE, key.getDisplayName().copy().withStyle(style -> style.withColor(theme.accent())), Component.empty(), theme.accent())
            .space(8).divider(theme.line()).space(6)
            .row(null, 0, label(theme, "requested"), value(key, material.requestedBigInteger(), !details, theme.text()), theme.text())
            .space(7).row(null, 0, Component.translatable("gui.neoecoae.computation.ui.card.stored").withStyle(style -> style.withColor(theme.muted())),
                value(key, amounts.stored(), !details, theme.stock()), theme.muted())
            .space(7).row(null, 0, Component.translatable("gui.neoecoae.computation.ui.card.crafting").withStyle(style -> style.withColor(theme.muted())),
                value(key, amounts.active(), !details, theme.accent()), theme.accent())
            .space(7).row(null, 0, Component.translatable("gui.neoecoae.computation.ui.card.scheduled").withStyle(style -> style.withColor(theme.muted())),
                value(key, amounts.pending(), !details, theme.pending()), theme.pending())
            .space(7).row(null, 0, Component.translatable("gui.neoecoae.big_order.completed").withStyle(style -> style.withColor(theme.muted())),
                value(key, amounts.produced(), !details, theme.stock()), theme.stock())
            .space(7).divider(theme.line()).space(6)
            .row(null, 0, label(theme, "status"), Component.translatable(state), color);
        return card;
    }

    void renderDetails(GuiGraphics graphics, int screenWidth, int contentBottom, int top) {
        float scale = fit(Math.min(242, screenWidth - 16), contentBottom - top - 8);
        draw(graphics, screenWidth - 8 - (int) Math.ceil(width * scale), top, scale, 300);
    }

    boolean containsDetails(double mouseX, double mouseY, int screenWidth, int contentBottom, int top) {
        float scale = fit(Math.min(242, screenWidth - 16), contentBottom - top - 8);
        int drawnWidth = (int) Math.ceil(width * scale), drawnHeight = (int) Math.ceil(height * scale);
        return mouseX >= screenWidth - 8 - drawnWidth && mouseX < screenWidth - 8
            && mouseY >= top && mouseY < top + drawnHeight;
    }

    void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        float scale = fit(screenWidth - 8, screenHeight - 8);
        int drawnWidth = (int) Math.ceil(width * scale), drawnHeight = (int) Math.ceil(height * scale);
        var position = DefaultTooltipPositioner.INSTANCE.positionTooltip(screenWidth, screenHeight,
            mouseX, mouseY, drawnWidth, drawnHeight);
        int left = Math.max(4, Math.min(screenWidth - drawnWidth - 4, position.x()));
        int top = Math.max(4, Math.min(screenHeight - drawnHeight - 4, position.y()));
        draw(graphics, left, top, scale, 400);
    }

    private float fit(int availableWidth, int availableHeight) {
        return Math.min(1, Math.min(Math.max(1, availableWidth) / (float) width, Math.max(1, availableHeight) / (float) height));
    }

    private void draw(GuiGraphics graphics, int left, int top, float scale, int z) {
        graphics.flush();
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(left, top, z);
            pose.scale(scale, scale, 1);
            rounded(graphics, 0, 0, width, height, theme.line());
            rounded(graphics, 1, 1, width - 2, height - 2, theme.panel());
            graphics.flush();
            content.renderImage(font, PADDING, PADDING, graphics);
        } finally {
            graphics.flush();
            pose.popPose();
        }
    }

    private static void rounded(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x + 3, y, x + width - 3, y + height, color);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, color);
        graphics.fill(x, y + 3, x + width, y + height - 3, color);
    }

    private static MutableComponent label(GraphTheme theme, String key, Object... args) {
        return Component.translatable("gui.neoecoae.crafting_graph.card." + key, args).withStyle(style -> style.withColor(theme.muted()));
    }

    private static Component value(AEKey key, BigInteger amount, boolean full, int color) {
        String unit = key.getUnitSymbol();
        return Component.literal(BigNumberFormatter.format(amount, key.getAmountPerUnit(), full)
            + (unit == null ? "" : " " + unit)).withStyle(style -> style.withColor(color & 0xffffff));
    }

    private static int statusColor(GraphTheme theme, MaterialStatus status) {
        return switch (status) {
            case SATISFIED -> theme.stock();
            case CRAFTING, CYCLE -> theme.pending();
            case MISSING, UNSUPPORTED -> theme.missing();
        };
    }
}
