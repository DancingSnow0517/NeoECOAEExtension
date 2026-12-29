package cn.dancingsnow.neoecoae.ui.computation;

import appeng.api.stacks.AmountFormat;
import cn.dancingsnow.neoecoae.integration.xei.EcoXeiSupport;
import cn.dancingsnow.neoecoae.network.EcoCraftConfirmSyncPayload;
import cn.dancingsnow.neoecoae.network.EcoCraftConfirmSyncPayload.PlanEntry;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmMenu.ConfirmUIHolder;
import cn.dancingsnow.neoecoae.ui.kit.EcoCardGrid;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * AE2-aligned {@code 240x208} LDLib2 crafting confirmation panel styled via {@code eco.lss}:
 * <ul>
 *   <li>Single left-docked {@code ?} GuideME help button via {@link EcoSideBar}.</li>
 *   <li>Reusable {@link EcoCardGrid} ({@code 3x5}, {@code 69x24} cards with overlapping 1px
 *       {@code #696d88} borders on {@code #9a9fb4} fill inside an outer white border), pixel-smooth
 *       scrolling, and an authentic AE2 {@code big_scroller} scrollbar.</li>
 *   <li>AE2 coloring: uncolored for sufficient items, soft red wash for missing items/seeds, soft
 *       purple wash + 7x7 pixel cycle badge for cyclic/self-amplifying entries, and soft amber wash
 *       + 7x7 pixel handoff badge for cross-CPU borrowed seeds.</li>
 *   <li>Bottom AE2 layout: centered CPU selector button, storage/parallel status line, Cancel
 *       (left) and Start (right) buttons.</li>
 * </ul>
 */
public final class EcoCraftConfirmPanel {
    public static final int TABLE_COLS = 3;
    public static final int TABLE_ROWS = 5;
    public static final int CARD_WIDTH = 69;
    public static final int CARD_HEIGHT = 24;
    public static final int TABLE_VIEWPORT_WIDTH = TABLE_COLS * (CARD_WIDTH - 1) + 1;   // 205
    public static final int TABLE_VIEWPORT_HEIGHT = TABLE_ROWS * (CARD_HEIGHT - 1) + 1; // 116
    public static final int TABLE_BOX_WIDTH = TABLE_VIEWPORT_WIDTH + 2;                 // 207
    public static final int TABLE_BOX_HEIGHT = TABLE_VIEWPORT_HEIGHT + 2;               // 118
    public static final int INNER_WIDTH =
        TABLE_BOX_WIDTH + EcoCardGrid.SCROLLBAR_GAP + EcoCardGrid.AE2_SCROLLBAR_WIDTH;  // 224
    public static final int PANEL_WIDTH = INNER_WIDTH + 16;                             // 240
    public static final int PANEL_HEIGHT = 208;

    private static final int COLOR_TEXT_NORMAL = 0x2B2F40;
    private static final int COLOR_TEXT_MISSING = 0x5E1717;
    private static final int COLOR_TEXT_CYCLE = 0x2D1E52;
    private static final int COLOR_TEXT_BORROWED = 0x54390C;
    private static final int COLOR_STATUS_OK = 0x3F4357;
    private static final int COLOR_STATUS_ERROR = 0x9B2424;

    private static final String[] CELL_BG_CLASSES = {
        "eco-plan-cell-normal",
        "eco-plan-cell-missing",
        "eco-plan-cell-cycle",
        "eco-plan-cell-borrowed"
    };

    private EcoCraftConfirmPanel() {
    }

    public static ModularUI create(ConfirmUIHolder holder, Player player) {
        return EcoModularUI.create(buildRoot(holder, player), player);
    }

    static UIElement buildRoot(ConfirmUIHolder holder, @Nullable Player player) {
        AtomicReference<EcoCraftConfirmSyncPayload> stateRef =
            new AtomicReference<>(EcoCraftConfirmSyncPayload.emptyCalculating(0));

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-craft-confirm-root")
            .layout(l -> l.width(PANEL_WIDTH).height(PANEL_HEIGHT));
        root.setOverflowVisible(true);

        RPCEmitter cycleCpuRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, delta -> {
            if (delta != null && delta != 0) {
                holder.onCycleCpu(delta);
            }
        }));
        RPCEmitter startRpc = root.addRPCEvent(RPCEventBuilder.simple(holder::onStart));
        RPCEmitter cancelRpc = root.addRPCEvent(RPCEventBuilder.simple(holder::onCancel));

        // Left-docked single ? help button (AE2 style)
        Button guideBtn = player != null
            ? EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/computation_system.md")
            : EcoSideBar.createGuideButton();
        root.addChild(EcoSideBar.leftButtons(List.of(guideBtn)));

        // ---------------------------------------------------------------------
        // Row 1: Title + concise cycle/timing metadata
        // ---------------------------------------------------------------------
        TextElement titleLabel = new TextElement();
        titleLabel.addClass("eco-title");
        titleLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.calculating"));
        titleLabel.layout(l -> l.width(134).height(10));
        titleLabel.setOverflowVisible(false);

        TextElement metaLabel = new TextElement();
        metaLabel.addClass("eco-plan-meta");
        metaLabel.layout(l -> l.width(88).height(10));
        metaLabel.setOverflowVisible(false);

        UIElement headerRow = EcoLayout.row(titleLabel, metaLabel)
            .layout(l -> l.width(INNER_WIDTH).height(10).alignItems(AlignItems.CENTER));
        root.addChild(headerRow);

        // ---------------------------------------------------------------------
        // Row 2: Reusable smooth-scrolling AE2 Card Grid + AE2 Scrollbar
        // ---------------------------------------------------------------------
        EcoCardGrid<PlanEntry, PlanCellView> cardGrid = EcoCardGrid.create(
            TABLE_COLS,
            TABLE_ROWS,
            CARD_WIDTH,
            CARD_HEIGHT,
            PlanCellView::new,
            PlanCellView::root,
            (cell, entry) -> {
                if (entry != null) {
                    cell.show(entry);
                } else {
                    cell.clear();
                }
            }
        );
        cardGrid.root().layout(l -> l.marginTop(2));
        root.addChild(cardGrid.root());

        // ---------------------------------------------------------------------
        // Row 3: Centered CPU Selector + Storage/Parallel Status Line
        // ---------------------------------------------------------------------
        Button cpuButton = EcoSideBar.createTextButton(
            Component.translatable("gui.neoecoae.craft_confirm.cpu_none"),
            188,
            18
        );
        TextElement cpuButtonLabel = (TextElement) EcoSideBar.iconChild(cpuButton);
        cpuButton.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            if (e.button == 0) {
                cycleCpuRpc.send(1);
                e.hasHandler = true;
                e.stopImmediatePropagation();
            } else if (e.button == 1) {
                cycleCpuRpc.send(-1);
                e.hasHandler = true;
                e.stopImmediatePropagation();
            }
        });
        cpuButton.addEventListener(UIEvents.MOUSE_WHEEL, e -> {
            if (e.deltaY != 0) {
                cycleCpuRpc.send(e.deltaY < 0 ? 1 : -1);
                e.stopImmediatePropagation();
            }
        });
        cpuButton.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            EcoCraftConfirmSyncPayload s = stateRef.get();
            EcoTooltip.Builder tip = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.craft_confirm.cpu_tooltip_title"),
                    s.noCpu()
                        ? Badge.danger(Component.translatable("gui.neoecoae.craft_confirm.cpu_none"))
                        : (s.selectedCpuIsEco()
                            ? Badge.purple(Component.literal("ECO"))
                            : Badge.muted(Component.literal("AE2")))
                );
            if (!s.noCpu()) {
                tip.divider()
                    .kv(
                        Component.translatable("gui.neoecoae.computation.ui.storage"),
                        EcoHostFormat.compactBinaryBytes(s.cpuBytesAvail()),
                        EcoTooltip.COLOR_CYAN
                    )
                    .kv(
                        Component.translatable("gui.neoecoae.craft_confirm.cpu_coprocessors"),
                        EcoHostFormat.fullNumber(s.cpuCoProcessors()),
                        EcoTooltip.COLOR_VALUE
                    );
                if (s.hasBorrowedSeeds() && !s.selectedCpuIsEco()) {
                    tip.divider().text(
                        Component.translatable("gui.neoecoae.craft_confirm.error.borrowed_seed_eco_only"),
                        EcoTooltip.COLOR_RED
                    );
                }
            }
            tip.divider().hint(Component.translatable("gui.neoecoae.craft_confirm.cpu_cycle_hint"));
            event.hoverTooltips = tip.toHoverTooltips();
        });

        TextElement cpuStatusLabel = new TextElement();
        cpuStatusLabel.addClass("eco-plan-status");
        cpuStatusLabel.layout(l -> l.width(INNER_WIDTH).height(10).marginTop(3));
        cpuStatusLabel.setOverflowVisible(false);

        UIElement cpuSection = EcoLayout.column(cpuButton, cpuStatusLabel)
            .layout(l -> l.width(INNER_WIDTH).height(33).marginTop(6).alignItems(AlignItems.CENTER));
        root.addChild(cpuSection);

        // ---------------------------------------------------------------------
        // Row 4: Cancel (left) and Start (right)
        // ---------------------------------------------------------------------
        Button cancelButton = EcoSideBar.createTextButton(
            Component.translatable("gui.neoecoae.craft_confirm.cancel"),
            62,
            18
        );
        cancelButton.setOnClick(e -> {
            if (e.button == 0) {
                cancelRpc.send();
            }
        });

        Button startButton = EcoSideBar.createTextButton(
            Component.translatable("gui.neoecoae.craft_confirm.start"),
            62,
            18
        );
        TextElement startButtonLabel = (TextElement) EcoSideBar.iconChild(startButton);
        boolean[] canStartRef = new boolean[] { false };
        startButton.setOnClick(e -> {
            if (e.button == 0 && canStartRef[0]) {
                startRpc.send();
            }
        });

        UIElement footerRow = EcoLayout.row(cancelButton, startButton)
            .layout(l -> l.width(INNER_WIDTH).height(18).marginTop(4).justifyContent(AlignContent.SPACE_BETWEEN));
        root.addChild(footerRow);

        // ---------------------------------------------------------------------
        // State binding
        // ---------------------------------------------------------------------
        holder.setClientSink(payload -> {
            stateRef.set(payload);

            // Title & meta
            if (payload.calculating()) {
                titleLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.calculating"));
                metaLabel.setText(Component.empty());
            } else if (payload.hasPlan()) {
                String bytesStr = EcoHostFormat.compactBinaryBytes(payload.usedBytes());
                if (!payload.simulation() && payload.plannedAmount() < payload.requestedAmount()) {
                    titleLabel.setText(Component.translatable(
                        "gui.neoecoae.craft_confirm.title_partial",
                        EcoHostFormat.compactAmount(payload.plannedAmount()),
                        EcoHostFormat.compactAmount(payload.requestedAmount()),
                        bytesStr
                    ));
                } else {
                    titleLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.title_bytes", bytesStr));
                }
                metaLabel.setText(formatMetaText(payload));
            } else {
                titleLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.title"));
                metaLabel.setText(Component.empty());
            }

            // CPU button & status
            cpuButtonLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.cpu_btn", payload.cpuName()));
            boolean borrowedBlocked = payload.hasPlan()
                && !payload.simulation()
                && payload.hasBorrowedSeeds()
                && !payload.noCpu()
                && !payload.selectedCpuIsEco();

            if (!payload.submitError().getString().isEmpty()) {
                cpuStatusLabel.setText(payload.submitError().copy().withColor(COLOR_STATUS_ERROR));
            } else if (borrowedBlocked) {
                cpuStatusLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.error.borrowed_seed_eco_only")
                    .withColor(COLOR_STATUS_ERROR));
            } else if (payload.undecided()) {
                cpuStatusLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.status_undecided")
                    .withColor(COLOR_STATUS_ERROR));
            } else if (payload.noCpu()) {
                cpuStatusLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.error.no_cpu")
                    .withColor(COLOR_STATUS_ERROR));
            } else {
                cpuStatusLabel.setText(Component.translatable(
                    "gui.neoecoae.craft_confirm.cpu_status",
                    EcoHostFormat.compactBinaryBytes(payload.cpuBytesAvail()),
                    EcoHostFormat.compactAmount(payload.cpuCoProcessors())
                ).withColor(COLOR_STATUS_OK));
            }

            // Start button enablement
            boolean canStart = payload.hasPlan()
                && !payload.calculating()
                && !payload.simulation()
                && !payload.noCpu()
                && !borrowedBlocked;
            canStartRef[0] = canStart;
            startButton.setActive(canStart);
            startButtonLabel.setText(Component.translatable("gui.neoecoae.craft_confirm.start")
                .withColor(canStart ? 0x303448 : 0x7E8396));

            cardGrid.setItems(payload.entries());
        });

        return root;
    }

    private static Component formatMetaText(EcoCraftConfirmSyncPayload payload) {
        String timeStr = formatPlanningTime(payload.planningTimeNanos());
        if (payload.cycleTaskCount() > 0) {
            return Component.translatable("gui.neoecoae.craft_confirm.meta_cycles", payload.cycleTaskCount(), timeStr)
                .withColor(0x5A3D94);
        }
        return Component.literal(timeStr).withColor(0x596177);
    }

    static String formatPlanningTime(long nanos) {
        if (nanos <= 0L) {
            return "<0.1ms";
        }
        if (nanos < 1_000_000L) {
            return String.format("%.2fms", nanos / 1_000_000.0D);
        }
        if (nanos < 1_000_000_000L) {
            return String.format("%.1fms", nanos / 1_000_000.0D);
        }
        return String.format("%.2fs", nanos / 1_000_000_000.0D);
    }

    private static final class PlanCellView {
        private final UIElement root;
        private final TextElement[] lines;
        private final UIElement iconEl;
        private @Nullable PlanEntry current;

        private PlanCellView() {
            this.lines = new TextElement[3];
            for (int i = 0; i < 3; i++) {
                TextElement line = new TextElement();
                line.addClass("eco-plan-cell-line");
                line.layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(3)
                    .top(9)
                    .width(46)
                    .height(6)
                    .display(TaffyDisplay.NONE));
                line.setOverflowVisible(false);
                line.setAllowHitTest(false);
                lines[i] = line;
            }

            this.iconEl = new UIElement()
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .right(3)
                    .top(4)
                    .width(16)
                    .height(16)
                    .display(TaffyDisplay.NONE));
            this.iconEl.setAllowHitTest(false);

            this.root = new UIElement()
                .addClass("eco-plan-cell-normal")
                .addChildren(lines[0], lines[1], lines[2], iconEl);

            EcoXeiSupport.bindClickableKey(this.root, () -> {
                PlanEntry entry = current;
                return entry != null ? entry.what() : null;
            });

            this.root.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                PlanEntry entry = current;
                if (entry == null) {
                    return;
                }
                event.hoverTooltips = buildEntryTooltip(entry);
            });
        }

        private UIElement root() {
            return root;
        }

        private void show(PlanEntry entry) {
            this.current = entry;

            String bgClass;
            int textColor;
            if (entry.hasMissing()) {
                bgClass = "eco-plan-cell-missing";
                textColor = COLOR_TEXT_MISSING;
            } else if (entry.inCycle()) {
                bgClass = "eco-plan-cell-cycle";
                textColor = COLOR_TEXT_CYCLE;
            } else if (entry.hasBorrowed()) {
                bgClass = "eco-plan-cell-borrowed";
                textColor = COLOR_TEXT_BORROWED;
            } else {
                bgClass = "eco-plan-cell-normal";
                textColor = COLOR_TEXT_NORMAL;
            }
            for (String cls : CELL_BG_CLASSES) {
                if (!cls.equals(bgClass)) {
                    root.removeClass(cls);
                }
            }
            root.addClass(bgClass);

            iconEl.getStyle().backgroundTexture(new ItemStackTexture(entry.what().wrapForDisplayOrFilter()));
            iconEl.layout(l -> l.display(TaffyDisplay.FLEX));

            List<Component> textLines = buildCompactLines(entry, textColor);
            int count = textLines.size();
            int startTop = count == 1 ? 9 : (count == 2 ? 5 : 2);
            int stepTop = count == 2 ? 8 : 7;
            for (int i = 0; i < lines.length; i++) {
                if (i < count) {
                    int y = startTop + i * stepTop;
                    lines[i].setText(textLines.get(i));
                    lines[i].layout(l -> l.top(y).display(TaffyDisplay.FLEX));
                } else {
                    lines[i].setText(Component.empty());
                    lines[i].layout(l -> l.display(TaffyDisplay.NONE));
                }
            }
        }

        private void clear() {
            this.current = null;
            for (String cls : CELL_BG_CLASSES) {
                if (!cls.equals("eco-plan-cell-normal")) {
                    root.removeClass(cls);
                }
            }
            root.addClass("eco-plan-cell-normal");
            iconEl.layout(l -> l.display(TaffyDisplay.NONE));
            for (TextElement line : lines) {
                line.setText(Component.empty());
                line.layout(l -> l.display(TaffyDisplay.NONE));
            }
        }
    }

    private static List<Component> buildCompactLines(PlanEntry entry, int color) {
        List<Component> out = new ArrayList<>(3);
        if (entry.hasMissing()) {
            String key = (entry.inCycle() && entry.isCycleSeed())
                ? "gui.neoecoae.craft_confirm.cell.missing_seed"
                : "gui.neoecoae.craft_confirm.cell.missing";
            out.add(Component.translatable(key, fmtSlot(entry, entry.missingAmount())).withColor(color));
        }
        if (entry.hasBorrowed() && out.size() < 3) {
            out.add(Component.translatable(
                "gui.neoecoae.craft_confirm.cell.borrowed", fmtSlot(entry, entry.borrowedAmount())
            ).withColor(color));
        }
        if (entry.craftAmount() > 0L && out.size() < 3) {
            String key = entry.inCycle()
                ? "gui.neoecoae.craft_confirm.cell.cycle"
                : "gui.neoecoae.craft_confirm.cell.craft";
            out.add(Component.translatable(key, fmtSlot(entry, entry.craftAmount())).withColor(color));
        }
        if (entry.emittedAmount() > 0L && out.size() < 3) {
            out.add(Component.translatable(
                "gui.neoecoae.craft_confirm.cell.emitted", fmtSlot(entry, entry.emittedAmount())
            ).withColor(color));
        }
        if (entry.storedAmount() > 0L && out.size() < 3) {
            out.add(Component.translatable(
                "gui.neoecoae.craft_confirm.cell.stored", fmtSlot(entry, entry.storedAmount())
            ).withColor(color));
        }
        if (entry.hasReturnSeed() && out.size() < 3) {
            out.add(Component.translatable(
                "gui.neoecoae.craft_confirm.cell.return_seed", fmtSlot(entry, entry.returnSeedAmount())
            ).withColor(color));
        }
        return out;
    }

    private static HoverTooltips buildEntryTooltip(PlanEntry entry) {
        Badge badge;
        if (entry.hasMissing()) {
            badge = Badge.danger(Component.translatable(
                entry.inCycle() && entry.isCycleSeed()
                    ? "gui.neoecoae.craft_confirm.badge.missing_seed"
                    : "gui.neoecoae.craft_confirm.badge.missing"
            ));
        } else if (entry.inCycle()) {
            badge = Badge.purple(Component.translatable(
                entry.selfAmplifying()
                    ? "gui.neoecoae.craft_confirm.badge.self_amplifying"
                    : "gui.neoecoae.craft_confirm.badge.cycle"
            ));
        } else if (entry.hasBorrowed()) {
            badge = Badge.warn(Component.translatable("gui.neoecoae.craft_confirm.badge.borrowed"));
        } else if (entry.emittedAmount() > 0L) {
            badge = Badge.info(Component.translatable("gui.neoecoae.craft_confirm.badge.emitted"));
        } else if (entry.craftAmount() > 0L) {
            badge = Badge.info(Component.translatable("gui.neoecoae.craft_confirm.badge.craft"));
        } else {
            badge = Badge.muted(Component.translatable("gui.neoecoae.craft_confirm.badge.stored"));
        }

        EcoTooltip.Builder tip = EcoTooltip.builder()
            .header(entry.what().getDisplayName(), badge)
            .divider();

        if (entry.missingAmount() > 0L) {
            tip.kv(
                Component.translatable("gui.neoecoae.craft_confirm.tip.missing"),
                fmtFull(entry, entry.missingAmount()),
                EcoTooltip.COLOR_RED
            );
        }
        if (entry.storedAmount() > 0L) {
            tip.kv(
                Component.translatable("gui.neoecoae.craft_confirm.tip.stored"),
                fmtFull(entry, entry.storedAmount()),
                EcoTooltip.COLOR_VALUE
            );
        }
        if (entry.borrowedAmount() > 0L) {
            tip.kv(
                Component.translatable("gui.neoecoae.craft_confirm.tip.borrowed"),
                fmtFull(entry, entry.borrowedAmount()),
                EcoTooltip.COLOR_AMBER
            );
        }
        if (entry.craftAmount() > 0L) {
            tip.kv(
                Component.translatable(entry.inCycle()
                    ? "gui.neoecoae.craft_confirm.tip.cycle_craft"
                    : "gui.neoecoae.craft_confirm.tip.craft"),
                fmtFull(entry, entry.craftAmount()),
                entry.inCycle() ? EcoTooltip.COLOR_PURPLE : EcoTooltip.COLOR_CYAN
            );
        }
        if (entry.emittedAmount() > 0L) {
            tip.kv(
                Component.translatable("gui.neoecoae.craft_confirm.tip.emitted"),
                fmtFull(entry, entry.emittedAmount()),
                EcoTooltip.COLOR_PURPLE
            );
        }
        if (entry.returnSeedAmount() > 0L) {
            tip.kv(
                Component.translatable("gui.neoecoae.craft_confirm.tip.return_seed"),
                fmtFull(entry, entry.returnSeedAmount()),
                EcoTooltip.COLOR_GREEN
            );
        }

        return tip.toHoverTooltips();
    }

    private static String fmtSlot(PlanEntry entry, long amount) {
        return entry.what().formatAmount(amount, AmountFormat.SLOT);
    }

    private static String fmtFull(PlanEntry entry, long amount) {
        return entry.what().formatAmount(amount, AmountFormat.FULL);
    }
}
