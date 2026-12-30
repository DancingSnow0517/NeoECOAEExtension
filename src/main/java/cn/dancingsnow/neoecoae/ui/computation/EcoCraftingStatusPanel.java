package cn.dancingsnow.neoecoae.ui.computation;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchState;
import cn.dancingsnow.neoecoae.integration.xei.EcoXeiSupport;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.CpuEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.DispatchEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.Snapshot;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.StatusEntry;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftingStatusMenu.StatusUIHolder;
import cn.dancingsnow.neoecoae.ui.kit.EcoCardGrid;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Custom AE2-aligned LDLib2 crafting status panel:
 * <ul>
 *   <li>Centered main Crafting Status panel ({@code 238x180}) holding the 3x5 smooth-scrolling
 *       item status grid ({@link EcoCardGrid}) and Suspend/Cancel controls.</li>
 *   <li>Left-docked CPU selection panel ({@code 96x161}, 67x22 cards matching AE2's
 *       {@code CPUSelectionList}) with the left toolbar docked cleanly to its outer edge.</li>
 *   <li>Optional right-docked Dispatch Progress Drawer ({@code 138x180}) toggled from the left
 *       toolbar and synced on demand.</li>
 * </ul>
 */
public final class EcoCraftingStatusPanel {
    public static final int TABLE_COLS = 3;
    public static final int TABLE_ROWS = 5;
    public static final int CARD_WIDTH = 69;
    public static final int CARD_HEIGHT = 24;
    public static final int INNER_WIDTH =
        (TABLE_COLS * (CARD_WIDTH - 1) + 3) + EcoCardGrid.SCROLLBAR_GAP + EcoCardGrid.AE2_SCROLLBAR_WIDTH; // 222
    public static final int PANEL_WIDTH = INNER_WIDTH + 16; // 238
    public static final int PANEL_HEIGHT = 180;

    public static final int CPU_ROWS = 6;
    public static final int CPU_CARD_WIDTH = 67;
    public static final int CPU_CARD_HEIGHT = 22;
    public static final int CPU_GRID_WIDTH =
        (CPU_CARD_WIDTH + 2) + EcoCardGrid.SCROLLBAR_GAP + EcoCardGrid.AE2_SCROLLBAR_WIDTH; // 84
    public static final int CPU_DRAWER_WIDTH = CPU_GRID_WIDTH + 12; // 96 (matches AE2 94px CPU panel)
    public static final int CPU_DRAWER_HEIGHT = 163; // aligns header (12px) and grid top (y=24) with main panel

    public static final int DISPATCH_ROWS = 6;
    public static final int DISPATCH_CARD_WIDTH = 74;
    public static final int DISPATCH_CARD_HEIGHT = 22;
    public static final int DRAWER_INNER_WIDTH =
        (DISPATCH_CARD_WIDTH + 2) + EcoCardGrid.SCROLLBAR_GAP + EcoCardGrid.AE2_SCROLLBAR_WIDTH; // 91
    public static final int DRAWER_WIDTH = DRAWER_INNER_WIDTH + 12; // 103
    public static final int DRAWER_HEIGHT = CPU_DRAWER_HEIGHT; // 163, symmetric with left CPU drawer

    private static final int COLOR_TEXT_NORMAL = 0xFF2B2F40;
    private static final int COLOR_TEXT_ECO = 0xFF3D266B;
    private static final int COLOR_TEXT_SUB = 0xFF4B5066;
    private static final int COLOR_TEXT_CYCLE = 0xFF2D1E52;
    private static final int COLOR_TEXT_BORROWED = 0xFF54390C;
    private static final int COLOR_STATUS_OK = 0xFF3F4357;
    private static final int COLOR_STATUS_META = 0xFF596177;
    private static final int COLOR_STATUS_ERROR = 0xFF9B2424;

    private static final String[] STATUS_BG_CLASSES = {
        "eco-plan-cell-normal",
        "eco-status-cell-active",
        "eco-status-cell-pending",
        "eco-plan-cell-cycle",
        "eco-plan-cell-borrowed",
        "eco-status-cell-selected"
    };

    private EcoCraftingStatusPanel() {
    }

    public static ModularUI create(StatusUIHolder holder, Player player) {
        return EcoModularUI.create(buildRoot(holder, player), player);
    }

    static UIElement buildRoot(StatusUIHolder holder, @Nullable Player player) {
        AtomicReference<Snapshot> stateRef =
            new AtomicReference<>(Snapshot.empty(holder.containerId()));
        AtomicBoolean drawerOpen = new AtomicBoolean(false);
        AtomicReference<@Nullable AEKey> filterKeyRef = new AtomicReference<>(null);
        AtomicInteger selectedCpuSerialRef = new AtomicInteger(-1);

        // Centered main Crafting Status panel (238 x 180)
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-craft-status-root")
            .layout(l -> l.width(PANEL_WIDTH).height(PANEL_HEIGHT));
        root.setOverflowVisible(true);

        RPCEmitter selectCpuRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, serial -> {
            if (serial != null) {
                holder.onSelectCpu(serial);
            }
        }));
        RPCEmitter toggleSuspendRpc = root.addRPCEvent(RPCEventBuilder.simple(holder::onToggleSuspend));
        RPCEmitter cancelRpc = root.addRPCEvent(RPCEventBuilder.simple(holder::onCancelJob));
        RPCEmitter setDrawerRpc = root.addRPCEvent(RPCEventBuilder.simple(Boolean.class, open -> {
            if (open != null) {
                holder.onSetDrawerOpen(open);
            }
        }));
        RPCEmitter returnRpc = root.addRPCEvent(RPCEventBuilder.simple(holder::onReturnToHost));

        // ---------------------------------------------------------------------
        // Row 1: Main Header (Title + Progress/ETA or Warning)
        // ---------------------------------------------------------------------
        TextElement titleLabel = new TextElement();
        titleLabel.addClass("eco-title");
        titleLabel.setText(GuiText.CraftingStatus.text());
        titleLabel.layout(l -> l.width(114).height(12));
        titleLabel.setOverflowVisible(false);

        TextElement metaLabel = new TextElement();
        metaLabel.addClass("eco-plan-meta");
        metaLabel.layout(l -> l.width(88).height(12));
        metaLabel.setOverflowVisible(false);

        UIElement headerRow = EcoLayout.row(titleLabel, metaLabel)
            .layout(l -> l.width(INNER_WIDTH - 20).height(12).alignItems(AlignItems.CENTER));
        root.addChild(headerRow);

        // ---------------------------------------------------------------------
        // Row 2: Main 3x5 Item Status Grid
        // ---------------------------------------------------------------------
        Runnable[] refreshDrawerRef = new Runnable[1];
        Runnable[] refreshStatusGridRef = new Runnable[1];

        EcoCardGrid<StatusEntry, StatusCellView> statusGrid = EcoCardGrid.create(
            TABLE_COLS,
            TABLE_ROWS,
            CARD_WIDTH,
            CARD_HEIGHT,
            () -> new StatusCellView(clickedKey -> {
                if (!drawerOpen.get()) {
                    return;
                }
                AEKey current = filterKeyRef.get();
                filterKeyRef.set(Objects.equals(current, clickedKey) ? null : clickedKey);
                if (refreshStatusGridRef[0] != null) {
                    refreshStatusGridRef[0].run();
                }
                if (refreshDrawerRef[0] != null) {
                    refreshDrawerRef[0].run();
                }
            }),
            StatusCellView::root,
            (cell, entry) -> {
                if (entry != null) {
                    boolean filtered = drawerOpen.get() && Objects.equals(filterKeyRef.get(), entry.what());
                    cell.show(entry, filtered);
                } else {
                    cell.clear();
                }
            }
        );
        statusGrid.root().layout(l -> l.marginTop(4));
        root.addChild(statusGrid.root());

        // ---------------------------------------------------------------------
        // Row 3: Footer (Suspend / Dispatch Summary / Cancel)
        // ---------------------------------------------------------------------
        Button suspendBtn = EcoSideBar.createTextButton(
            GuiText.Suspend.text(),
            70,
            18
        );
        TextElement suspendBtnLabel = (TextElement) EcoSideBar.iconChild(suspendBtn);
        suspendBtn.setOnClick(e -> {
            if (e.button == 0 && stateRef.get().hasJob()) {
                toggleSuspendRpc.send();
            }
        });

        TextElement statusSummaryLabel = new TextElement();
        statusSummaryLabel.addClass("eco-plan-status");
        statusSummaryLabel.layout(l -> l.width(78).height(18).marginLeft(2).marginRight(2));
        statusSummaryLabel.setOverflowVisible(false);

        Button cancelBtn = EcoSideBar.createTextButton(
            GuiText.Cancel.text(),
            70,
            18
        );
        cancelBtn.setOnClick(e -> {
            if (e.button == 0 && stateRef.get().hasJob()) {
                cancelRpc.send();
            }
        });

        UIElement footerRow = EcoLayout.row(suspendBtn, statusSummaryLabel, cancelBtn)
            .layout(l -> l.width(INNER_WIDTH).height(20).marginTop(6).alignItems(AlignItems.CENTER));
        root.addChild(footerRow);

        // ---------------------------------------------------------------------
        // Left-Docked CPU Selection Panel (96 x 161, AE2 CPUSelectionList style)
        // ---------------------------------------------------------------------
        TextElement cpuHeaderLabel = new TextElement();
        cpuHeaderLabel.addClass("eco-title");
        cpuHeaderLabel.setText(Component.translatable("gui.neoecoae.craft_status.cpu_header", 0));
        cpuHeaderLabel.layout(l -> l.width(CPU_GRID_WIDTH).height(12));
        cpuHeaderLabel.setOverflowVisible(false);

        EcoCardGrid<CpuEntry, CpuCellView> cpuGrid = EcoCardGrid.create(
            1,
            CPU_ROWS,
            CPU_CARD_WIDTH,
            CPU_CARD_HEIGHT,
            () -> new CpuCellView(serial -> {
                selectedCpuSerialRef.set(serial);
                filterKeyRef.set(null);
                selectCpuRpc.send(serial);
            }),
            CpuCellView::root,
            (cell, entry) -> {
                if (entry != null) {
                    cell.show(entry, entry.serial() == selectedCpuSerialRef.get());
                } else {
                    cell.clear();
                }
            }
        );
        cpuGrid.root().layout(l -> l.marginTop(4));

        UIElement cpuDrawer = EcoLayout.column(cpuHeaderLabel, cpuGrid.root())
            .addClass("eco-status-cpu-drawer")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(-(CPU_DRAWER_WIDTH - 2))
                .top(0)
                .width(CPU_DRAWER_WIDTH)
                .height(CPU_DRAWER_HEIGHT));
        cpuDrawer.setOverflowVisible(true);

        // ---------------------------------------------------------------------
        // Right-Docked Dispatch Progress Drawer (103 x 161 at left PANEL_WIDTH - 2)
        // ---------------------------------------------------------------------
        TextElement drawerHeaderLabel = new TextElement();
        drawerHeaderLabel.addClass("eco-title");
        drawerHeaderLabel.setText(Component.translatable("gui.neoecoae.craft_status.dispatch_header", 0));
        drawerHeaderLabel.layout(l -> l.width(63).height(12));
        drawerHeaderLabel.setOverflowVisible(false);

        Button clearFilterBtn = EcoSideBar.createTextButton(
            Component.translatable("gui.neoecoae.craft_status.clear_filter"),
            26,
            11
        );
        clearFilterBtn.layout(l -> l.display(TaffyDisplay.NONE));
        clearFilterBtn.setOnClick(e -> {
            if (e.button == 0) {
                filterKeyRef.set(null);
                if (refreshStatusGridRef[0] != null) {
                    refreshStatusGridRef[0].run();
                }
                if (refreshDrawerRef[0] != null) {
                    refreshDrawerRef[0].run();
                }
            }
        });

        UIElement drawerHeaderRow = EcoLayout.row(drawerHeaderLabel, clearFilterBtn)
            .layout(l -> l.width(DRAWER_INNER_WIDTH).height(12).alignItems(AlignItems.CENTER));

        EcoCardGrid<DispatchEntry, DispatchCellView> dispatchGrid = EcoCardGrid.create(
            1,
            DISPATCH_ROWS,
            DISPATCH_CARD_WIDTH,
            DISPATCH_CARD_HEIGHT,
            DispatchCellView::new,
            DispatchCellView::root,
            (cell, entry) -> {
                if (entry != null) {
                    cell.show(entry);
                } else {
                    cell.clear();
                }
            }
        );
        dispatchGrid.root().layout(l -> l.marginTop(4));

        UIElement dispatchDrawer = EcoLayout.column(drawerHeaderRow, dispatchGrid.root())
            .addClass("eco-status-dispatch-drawer")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(PANEL_WIDTH - 2)
                .top(0)
                .width(DRAWER_WIDTH)
                .height(DRAWER_HEIGHT)
                .display(TaffyDisplay.NONE));

        refreshStatusGridRef[0] = () -> statusGrid.setItems(stateRef.get().entries());
        refreshDrawerRef[0] = () -> {
            Snapshot s = stateRef.get();
            AEKey filter = filterKeyRef.get();
            List<DispatchEntry> all = s.dispatches();
            List<DispatchEntry> shown;
            if (filter == null) {
                shown = all;
                clearFilterBtn.layout(l -> l.display(TaffyDisplay.NONE));
            } else {
                List<DispatchEntry> filtered = new ArrayList<>();
                for (DispatchEntry d : all) {
                    if (filter.equals(d.primaryOutput())) {
                        filtered.add(d);
                    }
                }
                shown = filtered;
                clearFilterBtn.layout(l -> l.display(TaffyDisplay.FLEX));
            }
            drawerHeaderLabel.setText(Component.translatable("gui.neoecoae.craft_status.dispatch_header", shown.size()));
            dispatchGrid.setItems(shown);
        };

        // ---------------------------------------------------------------------
        // Left Sidebar docked to the outer edge of cpuDrawer
        // ---------------------------------------------------------------------
        Button guideBtn = player != null
            ? EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/computation_system.md")
            : EcoSideBar.createGuideButton();

        Button drawerToggleBtn = EcoSideBar.createIconButton("eco-icon-cpu-selector-closed");
        drawerToggleBtn.setOnClick(e -> {
            if (e.button != 0) {
                return;
            }
            boolean next = !drawerOpen.get();
            drawerOpen.set(next);
            if (!next) {
                filterKeyRef.set(null);
            }
            dispatchDrawer.layout(l -> l.display(next ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            UIElement icon = EcoSideBar.iconChild(drawerToggleBtn);
            icon.removeClass(next ? "eco-icon-cpu-selector-closed" : "eco-icon-cpu-selector-open");
            icon.addClass(next ? "eco-icon-cpu-selector-open" : "eco-icon-cpu-selector-closed");
            setDrawerRpc.send(next);
            refreshStatusGridRef[0].run();
            if (next) {
                refreshDrawerRef[0].run();
            }
        });
        drawerToggleBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            Snapshot s = stateRef.get();
            event.hoverTooltips = EcoTooltip.builder()
                .header(
                    Component.translatable("gui.neoecoae.craft_status.dispatch_toggle"),
                    drawerOpen.get()
                        ? Badge.ok(Component.translatable("gui.neoecoae.craft_status.drawer_on"))
                        : Badge.muted(Component.translatable("gui.neoecoae.craft_status.drawer_off"))
                )
                .divider()
                .kv(
                    Component.translatable("gui.neoecoae.craft_status.active_dispatches"),
                    Integer.toString(s.activeDispatchCount()),
                    EcoTooltip.COLOR_CYAN
                )
                .hint(Component.translatable("gui.neoecoae.craft_status.dispatch_toggle_hint"))
                .toHoverTooltips();
        });

        Button backBtn = EcoSideBar.createIconButton("eco-icon-back");
        backBtn.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .right(5)
            .top(-7)
            .width(18)
            .height(20)
            .paddingAll(0)
            .display(TaffyDisplay.NONE));
        backBtn.setOnClick(e -> {
            if (e.button == 0) {
                returnRpc.send();
            }
        });
        backBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.craft_status.return_terminal")
        ));

        cpuDrawer.addChild(EcoSideBar.leftButtons(List.of(guideBtn, drawerToggleBtn)));
        root.addChild(cpuDrawer);
        root.addChild(dispatchDrawer);
        root.addChild(backBtn);

        // ---------------------------------------------------------------------
        // State Refresh Handler (Merged Incremental Snapshot -> UI)
        // ---------------------------------------------------------------------
        holder.setSyncListener(snapshot -> {
            int prevSelectedCpu = selectedCpuSerialRef.get();
            stateRef.set(snapshot);
            selectedCpuSerialRef.set(snapshot.selectedCpuSerial());

            backBtn.layout(l -> l.display(snapshot.canReturnToHost() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            if (snapshot.cpusChanged() || prevSelectedCpu != snapshot.selectedCpuSerial()) {
                cpuHeaderLabel.setText(Component.translatable("gui.neoecoae.craft_status.cpu_header", snapshot.cpus().size()));
                cpuGrid.setItems(snapshot.cpus());
            }
            titleLabel.setText(GuiText.CraftingStatus.text());

            if (snapshot.cantStoreItems()) {
                metaLabel.setText(GuiText.CantStoreItems.text());
                metaLabel.textStyle(ts -> ts.textColor(COLOR_STATUS_ERROR));
            } else if (snapshot.suspended()) {
                metaLabel.setText(Component.translatable("gui.neoecoae.craft_status.suspended"));
                metaLabel.textStyle(ts -> ts.textColor(COLOR_TEXT_BORROWED));
            } else if (snapshot.hasJob()) {
                long done = Math.max(0L, snapshot.totalItems() - snapshot.remainingItems());
                double pct = snapshot.totalItems() > 0L ? (double) done / snapshot.totalItems() : 0.0D;
                String eta = formatEta(snapshot.elapsedTimeNanos(), done, snapshot.totalItems());
                metaLabel.setText(Component.literal(EcoHostFormat.percent(pct) + " · " + eta));
                metaLabel.textStyle(ts -> ts.textColor(COLOR_STATUS_META));
            } else {
                metaLabel.setText(Component.empty());
            }

            suspendBtn.setActive(snapshot.hasJob());
            suspendBtnLabel.setText(snapshot.suspended() ? GuiText.Resume.text() : GuiText.Suspend.text());
            cancelBtn.setActive(snapshot.hasJob());

            if (snapshot.hasJob()) {
                statusSummaryLabel.setText(Component.translatable(
                    "gui.neoecoae.craft_status.dispatch_summary",
                    snapshot.activeDispatchCount()
                ));
                statusSummaryLabel.textStyle(ts -> ts.textColor(COLOR_STATUS_OK));
            } else if (snapshot.selectedCpuSerial() >= 0) {
                statusSummaryLabel.setText(Component.literal(EcoHostFormat.compactBinaryBytes(snapshot.cpuStorage())));
                statusSummaryLabel.textStyle(ts -> ts.textColor(COLOR_STATUS_OK));
            } else {
                statusSummaryLabel.setText(Component.translatable("gui.neoecoae.craft_status.idle"));
                statusSummaryLabel.textStyle(ts -> ts.textColor(COLOR_STATUS_OK));
            }

            if (snapshot.entriesChanged()) {
                statusGrid.setItems(snapshot.entries());
            }
            if (drawerOpen.get() && snapshot.dispatchesChanged()) {
                refreshDrawerRef[0].run();
            }
        });

        return root;
    }

    private static String formatEta(long elapsedNanos, long done, long total) {
        long elapsedSec = Math.max(0L, elapsedNanos / 1_000_000_000L);
        if (done <= 0L || total <= done || elapsedNanos <= 0L) {
            return formatSeconds(elapsedSec);
        }
        double rate = (double) done / (elapsedNanos / 1_000_000_000.0D);
        if (rate <= 1e-6D) {
            return formatSeconds(elapsedSec);
        }
        long remSec = Math.max(0L, Math.round((total - done) / rate));
        return formatSeconds(remSec);
    }

    private static String formatSeconds(long totalSec) {
        if (totalSec < 60L) {
            return totalSec + "s";
        }
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        if (mins < 60L) {
            return mins + "m" + secs + "s";
        }
        long hrs = mins / 60L;
        return hrs + "h" + (mins % 60L) + "m";
    }

    private static String formatTicksDuration(int ticks) {
        if (ticks < 0) {
            return "";
        }
        double sec = ticks / 20.0D;
        if (sec < 10.0D) {
            return String.format(Locale.ROOT, "%.1fs", sec);
        }
        return formatSeconds(Math.round(sec));
    }

    private static String fmtSlot(AEKey key, long amount) {
        return key.formatAmount(Math.max(0L, amount), AmountFormat.SLOT);
    }

    private static String fmtFull(AEKey key, long amount) {
        return key.formatAmount(Math.max(0L, amount), AmountFormat.FULL);
    }

    // -------------------------------------------------------------------------
    // Left-Docked CPU Selection Cell (67 x 22, matching AE2 CPUSelectionList)
    // -------------------------------------------------------------------------
    private static final class CpuCellView {
        final UIElement root;
        final UIElement iconBox;
        final UIElement ecoBadge;
        final UIElement suspendedIcon;
        final TextElement nameLine;
        final UIElement storageIcon;
        final TextElement storageLine;
        final UIElement procIcon;
        final TextElement procLine;
        @Nullable CpuEntry current;
        @Nullable AEKey cachedIconKey;

        CpuCellView(IntConsumer onSelect) {
            this.nameLine = new TextElement();
            this.nameLine.addClass("eco-status-left-line");
            this.nameLine.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(2).width(51).height(8));
            this.nameLine.setOverflowVisible(false);
            this.nameLine.setAllowHitTest(false);

            this.ecoBadge = new UIElement()
                .addClass("eco-status-cpu-badge-l4")
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .right(2)
                    .top(2)
                    .width(7)
                    .height(7)
                    .display(TaffyDisplay.NONE));
            this.ecoBadge.setAllowHitTest(false);

            this.suspendedIcon = new UIElement()
                .addClass("eco-status-cpu-icon-suspended")
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .right(10)
                    .top(2)
                    .width(7)
                    .height(7)
                    .display(TaffyDisplay.NONE));
            this.suspendedIcon.setAllowHitTest(false);

            this.procIcon = new UIElement()
                .addClass("eco-status-cpu-icon-processor")
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(12).width(6).height(6));
            this.procIcon.setAllowHitTest(false);

            this.procLine = new TextElement();
            this.procLine.addClass("eco-status-cpu-stat");
            this.procLine.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(10).top(12).width(21).height(7));
            this.procLine.setAllowHitTest(false);

            this.storageIcon = new UIElement()
                .addClass("eco-status-cpu-icon-storage")
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(32).top(12).width(6).height(6));
            this.storageIcon.setAllowHitTest(false);

            this.storageLine = new TextElement();
            this.storageLine.addClass("eco-status-cpu-stat");
            this.storageLine.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(39).top(12).width(26).height(7));
            this.storageLine.setAllowHitTest(false);

            this.iconBox = new UIElement()
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .right(2)
                    .top(9)
                    .width(11)
                    .height(11)
                    .display(TaffyDisplay.NONE));
            this.iconBox.setAllowHitTest(false);

            this.root = new UIElement()
                .addClass("eco-plan-cell-normal")
                .addChildren(
                    this.nameLine,
                    this.ecoBadge,
                    this.suspendedIcon,
                    this.storageIcon,
                    this.storageLine,
                    this.procIcon,
                    this.procLine,
                    this.iconBox
                );

            this.root.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                CpuEntry entry = this.current;
                if (e.button == 0 && entry != null) {
                    onSelect.accept(entry.serial());
                    e.hasHandler = true;
                    e.stopImmediatePropagation();
                }
            });
            this.root.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                CpuEntry entry = this.current;
                if (entry != null) {
                    e.hoverTooltips = buildCpuTooltip(entry);
                    e.stopImmediatePropagation();
                }
            });
        }

        UIElement root() {
            return root;
        }

        void show(CpuEntry entry, boolean selected) {
            this.current = entry;
            this.root.removeClass("eco-plan-cell-normal");
            this.root.removeClass("eco-status-cpu-selected");
            this.root.addClass(selected ? "eco-status-cpu-selected" : "eco-plan-cell-normal");

            ecoBadge.removeClass("eco-status-cpu-badge-l4");
            ecoBadge.removeClass("eco-status-cpu-badge-l6");
            ecoBadge.removeClass("eco-status-cpu-badge-l9");
            if (entry.isEco()) {
                String tierClass = entry.ecoTierLevel() >= 3
                    ? "eco-status-cpu-badge-l9"
                    : (entry.ecoTierLevel() >= 2 ? "eco-status-cpu-badge-l6" : "eco-status-cpu-badge-l4");
                ecoBadge.addClass(tierClass);
                ecoBadge.layout(l -> l.display(TaffyDisplay.FLEX));
            } else {
                ecoBadge.layout(l -> l.display(TaffyDisplay.NONE));
            }

            suspendedIcon.layout(l -> l
                .right(entry.isEco() ? 10 : 2)
                .display(entry.suspended() ? TaffyDisplay.FLEX : TaffyDisplay.NONE));

            int rightBadges = (entry.isEco() ? 9 : 0) + (entry.suspended() ? 8 : 0);
            int nameWidth = Math.max(36, 61 - rightBadges);
            nameLine.layout(l -> l.width(nameWidth));

            GenericStack out = entry.currentOutput();
            AEKey nextIcon = out != null ? out.what() : null;
            if (!Objects.equals(cachedIconKey, nextIcon)) {
                cachedIconKey = nextIcon;
                if (nextIcon != null) {
                    iconBox.getStyle().backgroundTexture(new ItemStackTexture(EcoFilterSlot.toDisplayStack(nextIcon)));
                } else {
                    iconBox.getStyle().backgroundTexture(IGuiTexture.EMPTY);
                }
            }

            nameLine.setText(entry.name());
            boolean showProc = entry.coProcessors() > 0;
            procIcon.layout(l -> l.left(3).display(showProc ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            procLine.layout(l -> l.left(10).width(21).display(showProc ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            if (showProc) {
                procLine.setText(Component.literal(EcoHostFormat.compactAmount(entry.coProcessors())));
                procLine.textStyle(ts -> ts.textColor(COLOR_TEXT_SUB));
            }

            if (out != null) {
                iconBox.layout(l -> l.display(TaffyDisplay.FLEX));
                storageIcon.layout(l -> l.display(TaffyDisplay.NONE));
                storageLine.layout(l -> l.left(32).width(20).display(TaffyDisplay.FLEX));
                storageLine.setText(Component.literal(fmtSlot(out.what(), out.amount())));
                storageLine.textStyle(ts -> ts.textColor(entry.suspended() ? COLOR_TEXT_BORROWED : COLOR_TEXT_SUB));
            } else {
                iconBox.layout(l -> l.display(TaffyDisplay.NONE));
                storageIcon.layout(l -> l.left(32).display(TaffyDisplay.FLEX));
                storageLine.layout(l -> l.left(39).width(26).display(TaffyDisplay.FLEX));
                storageLine.setText(Component.literal(compactCpuStorage(entry.availableStorage())));
                storageLine.textStyle(ts -> ts.textColor(COLOR_TEXT_SUB));
            }
            nameLine.textStyle(ts -> ts.textColor(entry.isEco() ? COLOR_TEXT_ECO : COLOR_TEXT_NORMAL));
        }

        private static String compactCpuStorage(long bytes) {
            if (bytes == Long.MAX_VALUE) {
                return "∞";
            }
            return EcoHostFormat.compactBinaryBytes(bytes).replace(" ", "");
        }

        void clear() {
            this.current = null;
            this.cachedIconKey = null;
            this.root.removeClass("eco-status-cpu-selected");
            this.root.addClass("eco-plan-cell-normal");
            this.ecoBadge.layout(l -> l.display(TaffyDisplay.NONE));
            this.suspendedIcon.layout(l -> l.display(TaffyDisplay.NONE));
            this.storageIcon.layout(l -> l.display(TaffyDisplay.NONE));
            this.storageLine.setText(Component.empty());
            this.procIcon.layout(l -> l.display(TaffyDisplay.NONE));
            this.procLine.setText(Component.empty());
            this.iconBox.getStyle().backgroundTexture(IGuiTexture.EMPTY);
            this.iconBox.layout(l -> l.display(TaffyDisplay.NONE));
            this.nameLine.setText(Component.empty());
        }

        private static HoverTooltips buildCpuTooltip(CpuEntry entry) {
            Badge badge = entry.suspended()
                ? Badge.warn(Component.translatable("gui.neoecoae.craft_status.suspended"))
                : (entry.busy()
                    ? (entry.isEco()
                        ? Badge.purple(Component.literal("ECO-L" + (entry.ecoTierLevel() >= 3 ? "9" : (entry.ecoTierLevel() >= 2 ? "6" : "4"))))
                        : Badge.info(Component.literal("AE2")))
                    : Badge.muted(Component.translatable("gui.neoecoae.craft_status.idle")));
            EcoTooltip.Builder b = EcoTooltip.builder()
                .header(entry.name(), badge)
                .divider()
                .kv(
                    Component.translatable("gui.neoecoae.computation.ui.storage"),
                    EcoHostFormat.compactBinaryBytes(entry.availableStorage()),
                    EcoTooltip.COLOR_CYAN
                )
                .kv(
                    Component.translatable("gui.neoecoae.craft_confirm.cpu_coprocessors"),
                    EcoHostFormat.fullNumber(entry.coProcessors()),
                    EcoTooltip.COLOR_VALUE
                );
            if (entry.currentOutput() != null) {
                GenericStack out = entry.currentOutput();
                long done = Math.max(0L, entry.totalItems() - entry.remainingItems());
                double ratio = entry.totalItems() > 0L
                    ? Math.clamp((double) done / entry.totalItems(), 0.0D, 1.0D)
                    : 0.0D;
                b.divider()
                    .kv(
                        out.what().getDisplayName(),
                        fmtFull(out.what(), out.amount()),
                        EcoTooltip.COLOR_PURPLE
                    )
                    .kv(
                        Component.translatable("gui.neoecoae.tooltip.progress"),
                        EcoHostFormat.percent(ratio),
                        EcoTooltip.COLOR_GREEN
                    )
                    .progressBar(ratio, 0xFF46C2FF, 0xFF5EE39A);
            }
            return b.toHoverTooltips();
        }
    }

    // -------------------------------------------------------------------------
    // Main 3x5 Grid: Item Status Cell (69 x 24)
    // -------------------------------------------------------------------------
    private static final class StatusCellView {
        final UIElement root;
        final UIElement iconBox;
        final TextElement line1;
        final TextElement line2;
        final UIElement miniProgFill;
        @Nullable StatusEntry current;
        @Nullable AEKey cachedIconKey;

        StatusCellView(Consumer<AEKey> onClickKey) {
            this.iconBox = new UIElement()
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(2).top(4).width(16).height(16));
            this.iconBox.setAllowHitTest(false);

            this.line1 = new TextElement();
            this.line1.addClass("eco-status-cell-line");
            this.line1.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(4).width(48).height(7));
            this.line1.setOverflowVisible(false);
            this.line1.setAllowHitTest(false);

            this.line2 = new TextElement();
            this.line2.addClass("eco-status-cell-line");
            this.line2.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(12).width(48).height(7));
            this.line2.setOverflowVisible(false);
            this.line2.setAllowHitTest(false);

            this.miniProgFill = new UIElement()
                .addClass("eco-status-mini-prog")
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(1)
                    .bottom(1)
                    .width(0)
                    .height(2)
                    .display(TaffyDisplay.NONE));
            this.miniProgFill.setAllowHitTest(false);

            this.root = new UIElement()
                .addClass("eco-plan-cell-normal")
                .addChildren(this.iconBox, this.line1, this.line2, this.miniProgFill);

            this.root.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                StatusEntry entry = this.current;
                if (e.button == 0 && entry != null) {
                    onClickKey.accept(entry.what());
                    e.hasHandler = true;
                    e.stopImmediatePropagation();
                }
            });
            this.root.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                StatusEntry entry = this.current;
                if (entry != null) {
                    e.hoverTooltips = buildStatusTooltip(entry);
                    e.stopImmediatePropagation();
                }
            });
            EcoXeiSupport.bindClickableKey(this.root, () -> {
                StatusEntry entry = this.current;
                return entry != null ? entry.what() : null;
            });
        }

        UIElement root() {
            return root;
        }

        void show(StatusEntry entry, boolean filterSelected) {
            this.current = entry;
            for (String cls : STATUS_BG_CLASSES) {
                this.root.removeClass(cls);
            }
            int textColor;
            if (filterSelected) {
                this.root.addClass("eco-status-cell-selected");
                textColor = COLOR_TEXT_NORMAL;
            } else if (entry.hasWaitingSeed()) {
                this.root.addClass("eco-plan-cell-borrowed");
                textColor = COLOR_TEXT_BORROWED;
            } else if (entry.hasActive()) {
                this.root.addClass("eco-status-cell-active");
                textColor = COLOR_TEXT_NORMAL;
            } else if (entry.inCycle() && entry.hasPending()) {
                this.root.addClass("eco-plan-cell-cycle");
                textColor = COLOR_TEXT_CYCLE;
            } else if (entry.hasPending()) {
                this.root.addClass("eco-status-cell-pending");
                textColor = COLOR_TEXT_NORMAL;
            } else {
                this.root.addClass("eco-plan-cell-normal");
                textColor = COLOR_TEXT_NORMAL;
            }

            if (!Objects.equals(cachedIconKey, entry.what())) {
                cachedIconKey = entry.what();
                iconBox.getStyle().backgroundTexture(new ItemStackTexture(EcoFilterSlot.toDisplayStack(entry.what())));
            }
            iconBox.layout(l -> l.display(TaffyDisplay.FLEX));

            List<Component> lines = new ArrayList<>(2);
            if (entry.hasWaitingSeed()) {
                lines.add(Component.translatable(
                    "gui.neoecoae.craft_status.cell.waiting_seed",
                    fmtSlot(entry.what(), entry.waitingSeedAmount())
                ));
            }
            if (entry.hasActive() && lines.size() < 2) {
                lines.add(GuiText.Crafting.text(fmtSlot(entry.what(), entry.activeAmount())));
            }
            if (entry.hasPending() && lines.size() < 2) {
                lines.add(entry.inCycle()
                    ? Component.translatable(
                        "gui.neoecoae.craft_confirm.cell.cycle",
                        fmtSlot(entry.what(), entry.pendingAmount())
                    )
                    : GuiText.Scheduled.text(fmtSlot(entry.what(), entry.pendingAmount())));
            }
            if (entry.storedAmount() > 0L && lines.size() < 2) {
                lines.add(GuiText.FromStorage.text(fmtSlot(entry.what(), entry.storedAmount())));
            }

            if (lines.size() == 1) {
                line1.layout(l -> l.top(8));
                line1.setText(lines.getFirst());
                line1.textStyle(ts -> ts.textColor(textColor));
                line2.setText(Component.empty());
            } else if (lines.size() >= 2) {
                line1.layout(l -> l.top(4));
                line1.setText(lines.get(0));
                line1.textStyle(ts -> ts.textColor(textColor));
                line2.setText(lines.get(1));
                line2.textStyle(ts -> ts.textColor(textColor));
            } else {
                line1.setText(Component.empty());
                line2.setText(Component.empty());
            }

            if (entry.hasActive() && entry.hasProgress()) {
                int w = Math.max(2, Math.round(67.0F * Math.clamp(entry.dispatchProgress(), 0.0F, 1.0F)));
                miniProgFill.layout(l -> l.width(w).display(TaffyDisplay.FLEX));
            } else {
                miniProgFill.layout(l -> l.width(0).display(TaffyDisplay.NONE));
            }
        }

        void clear() {
            this.current = null;
            this.cachedIconKey = null;
            for (String cls : STATUS_BG_CLASSES) {
                this.root.removeClass(cls);
            }
            this.root.addClass("eco-plan-cell-normal");
            this.iconBox.getStyle().backgroundTexture(IGuiTexture.EMPTY);
            this.iconBox.layout(l -> l.display(TaffyDisplay.NONE));
            this.line1.setText(Component.empty());
            this.line2.setText(Component.empty());
            this.miniProgFill.layout(l -> l.width(0).display(TaffyDisplay.NONE));
        }

        private static HoverTooltips buildStatusTooltip(StatusEntry entry) {
            Badge badge;
            if (entry.hasWaitingSeed()) {
                badge = Badge.warn(Component.translatable("gui.neoecoae.craft_status.badge.waiting_seed"));
            } else if (entry.hasActive()) {
                badge = Badge.ok(Component.translatable("gui.neoecoae.craft_status.badge.active"));
            } else if (entry.inCycle()) {
                badge = Badge.purple(Component.translatable("gui.neoecoae.craft_confirm.badge.cycle"));
            } else if (entry.hasPending()) {
                badge = Badge.warn(Component.translatable("gui.neoecoae.craft_status.badge.pending"));
            } else {
                badge = Badge.muted(Component.translatable("gui.neoecoae.craft_confirm.badge.stored"));
            }

            EcoTooltip.Builder b = EcoTooltip.builder()
                .header(entry.what().getDisplayName(), badge);
            if (entry.hasProgress()) {
                b.progressBar(entry.dispatchProgress(), 0xFF46C2FF, 0xFF5EE39A);
            }
            b.divider();
            if (entry.storedAmount() > 0L) {
                b.kv(
                    Component.translatable("gui.neoecoae.craft_confirm.tip.stored"),
                    fmtFull(entry.what(), entry.storedAmount()),
                    EcoTooltip.COLOR_GREEN
                );
            }
            if (entry.hasActive()) {
                b.kv(
                    Component.translatable("gui.neoecoae.craft_status.tip.active"),
                    fmtFull(entry.what(), entry.activeAmount()),
                    EcoTooltip.COLOR_CYAN
                );
            }
            if (entry.hasPending()) {
                b.kv(
                    Component.translatable("gui.neoecoae.craft_status.tip.pending"),
                    fmtFull(entry.what(), entry.pendingAmount()),
                    EcoTooltip.COLOR_BLUE
                );
            }
            if (entry.hasWaitingSeed()) {
                b.kv(
                    Component.translatable("gui.neoecoae.craft_status.tip.waiting_seed"),
                    fmtFull(entry.what(), entry.waitingSeedAmount()),
                    EcoTooltip.COLOR_AMBER
                );
            }
            return b.toHoverTooltips();
        }
    }

    // -------------------------------------------------------------------------
    // Right Drawer: Compact Merged (Pattern, Machine) Dispatch Card (74 x 22)
    // Uses a full-height background-color progress bar behind the icon and text.
    // -------------------------------------------------------------------------
    private static final class DispatchCellView {
        private static final int BG_FILL_MAX_WIDTH = DISPATCH_CARD_WIDTH - 2;
        private static final int BG_FILL_HEIGHT = DISPATCH_CARD_HEIGHT - 2;

        final UIElement root;
        final UIElement bgProgressFill;
        final UIElement iconBox;
        final TextElement machineLine;
        final TextElement batchLine;
        final TextElement detailLine;
        @Nullable DispatchEntry current;
        @Nullable AEKey cachedIconKey;

        DispatchCellView() {
            this.bgProgressFill = new UIElement()
                .addClass("eco-status-dispatch-running")
                .layout(l -> l
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(1)
                    .top(1)
                    .width(0)
                    .height(BG_FILL_HEIGHT)
                    .display(TaffyDisplay.NONE));
            this.bgProgressFill.setAllowHitTest(false);

            this.iconBox = new UIElement()
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(3).width(16).height(16));
            this.iconBox.setAllowHitTest(false);

            this.machineLine = new TextElement();
            this.machineLine.addClass("eco-status-dispatch-name");
            this.machineLine.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(3).width(30).height(7));
            this.machineLine.setOverflowVisible(false);
            this.machineLine.setAllowHitTest(false);

            this.batchLine = new TextElement();
            this.batchLine.addClass("eco-status-right-sub");
            this.batchLine.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(2).top(3).width(21).height(7));
            this.batchLine.setOverflowVisible(false);
            this.batchLine.setAllowHitTest(false);

            this.detailLine = new TextElement();
            this.detailLine.addClass("eco-status-cpu-stat");
            this.detailLine.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(12).width(52).height(7));
            this.detailLine.setOverflowVisible(false);
            this.detailLine.setAllowHitTest(false);

            this.root = new UIElement()
                .addClass("eco-plan-cell-normal")
                .addChildren(this.bgProgressFill, this.iconBox, this.machineLine, this.batchLine, this.detailLine);

            this.root.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
                DispatchEntry entry = this.current;
                if (entry != null) {
                    e.hoverTooltips = buildDispatchTooltip(entry);
                    e.stopImmediatePropagation();
                }
            });
            EcoXeiSupport.bindClickableKey(this.root, () -> {
                DispatchEntry entry = this.current;
                return entry != null ? entry.primaryOutput() : null;
            });
        }

        UIElement root() {
            return root;
        }

        void show(DispatchEntry entry) {
            this.current = entry;
            if (!Objects.equals(cachedIconKey, entry.primaryOutput())) {
                cachedIconKey = entry.primaryOutput();
                iconBox.getStyle().backgroundTexture(new ItemStackTexture(EcoFilterSlot.toDisplayStack(entry.primaryOutput())));
            }
            iconBox.layout(l -> l.display(TaffyDisplay.FLEX));

            machineLine.setText(entry.machineName());
            machineLine.textStyle(ts -> ts.textColor(COLOR_TEXT_NORMAL));
            batchLine.setText(Component.literal("x" + EcoHostFormat.compactAmount(entry.dispatchedCrafts())));

            bgProgressFill.removeClass("eco-status-dispatch-running");
            bgProgressFill.removeClass("eco-status-dispatch-queued");
            bgProgressFill.removeClass("eco-status-dispatch-waiting");
            bgProgressFill.removeClass("eco-status-dispatch-stalled");
            bgProgressFill.removeClass("eco-status-dispatch-unknown");

            String fillClass = switch (entry.state()) {
                case RUNNING -> "eco-status-dispatch-running";
                case QUEUED -> "eco-status-dispatch-queued";
                case WAITING_OUTPUT -> "eco-status-dispatch-waiting";
                case STALLED -> "eco-status-dispatch-stalled";
                case UNKNOWN -> "eco-status-dispatch-unknown";
            };
            bgProgressFill.addClass(fillClass);

            int fillWidth;
            if (entry.hasProgress()) {
                fillWidth = Math.max(entry.progress() > 0.0F ? 2 : 0, Math.round(BG_FILL_MAX_WIDTH * entry.progress()));
            } else {
                // Machines without CRAFTING_PROGRESS capability (or full-card queued/warning state) fill the card width.
                fillWidth = BG_FILL_MAX_WIDTH;
            }
            bgProgressFill.layout(l -> l
                .width(fillWidth)
                .display(fillWidth > 0 ? TaffyDisplay.FLEX : TaffyDisplay.NONE));

            detailLine.setText(formatDispatchDetailLine(entry));
            int detailColor = switch (entry.state()) {
                case STALLED -> 0xFF6E1418;
                case WAITING_OUTPUT -> 0xFF633E08;
                case QUEUED -> 0xFF5A4A10;
                case RUNNING, UNKNOWN -> COLOR_TEXT_SUB;
            };
            detailLine.textStyle(ts -> ts.textColor(detailColor));
        }

        void clear() {
            this.current = null;
            this.cachedIconKey = null;
            this.iconBox.getStyle().backgroundTexture(IGuiTexture.EMPTY);
            this.iconBox.layout(l -> l.display(TaffyDisplay.NONE));
            this.machineLine.setText(Component.empty());
            this.batchLine.setText(Component.empty());
            this.bgProgressFill.layout(l -> l.width(0).display(TaffyDisplay.NONE));
            this.detailLine.setText(Component.empty());
        }

        private static Component formatDispatchDetailLine(DispatchEntry d) {
            if (d.state() == EcoDispatchState.STALLED) {
                return !d.statusDetail().getString().isEmpty()
                    ? d.statusDetail()
                    : Component.translatable("gui.neoecoae.craft_status.dispatch.stalled");
            }
            if (d.state() == EcoDispatchState.WAITING_OUTPUT) {
                return Component.translatable("gui.neoecoae.craft_status.dispatch.waiting_output");
            }
            if (d.state() == EcoDispatchState.QUEUED) {
                return Component.translatable("gui.neoecoae.craft_status.dispatch.state.queued");
            }
            if (d.hasProgress()) {
                StringBuilder sb = new StringBuilder(EcoHostFormat.percent(d.progress()));
                if (d.remainingTicks() >= 0) {
                    sb.append(" · ").append(formatTicksDuration(d.remainingTicks()));
                }
                if (d.activeLanes() > 1) {
                    sb.append(" · ").append(d.activeLanes()).append('x');
                }
                return Component.literal(sb.toString());
            }
            return Component.translatable(
                "gui.neoecoae.craft_status.dispatch.elapsed",
                formatSeconds(Math.max(0L, d.elapsedTicks() / 20L))
            );
        }

        private static HoverTooltips buildDispatchTooltip(DispatchEntry d) {
            Badge badge = switch (d.state()) {
                case RUNNING -> Badge.ok(Component.translatable("gui.neoecoae.craft_status.dispatch.state.running"));
                case QUEUED -> Badge.warn(Component.translatable("gui.neoecoae.craft_status.dispatch.state.queued"));
                case WAITING_OUTPUT -> Badge.warn(Component.translatable("gui.neoecoae.craft_status.dispatch.state.waiting_output"));
                case STALLED -> Badge.danger(Component.translatable("gui.neoecoae.craft_status.dispatch.state.stalled"));
                case UNKNOWN -> Badge.info(Component.translatable("gui.neoecoae.craft_status.dispatch.state.unknown"));
            };
            EcoTooltip.Builder b = EcoTooltip.builder()
                .header(d.primaryOutput().getDisplayName(), badge);
            if (d.hasProgress()) {
                int start = d.state() == EcoDispatchState.STALLED ? 0xFFE05A63
                    : (d.state() == EcoDispatchState.WAITING_OUTPUT ? 0xFFE6A94C : 0xFF46C2FF);
                b.progressBar(d.progress(), start, 0xFF5EE39A);
            }
            b.divider()
                .kv(
                    Component.translatable("gui.neoecoae.craft_status.dispatch.tip.machine"),
                    d.machineName(),
                    EcoTooltip.COLOR_VALUE
                )
                .kv(
                    Component.translatable("gui.neoecoae.craft_status.dispatch.tip.dispatched"),
                    EcoHostFormat.fullNumber(d.dispatchedCrafts()),
                    EcoTooltip.COLOR_CYAN
                )
                .kv(
                    Component.translatable("gui.neoecoae.craft_status.dispatch.tip.in_flight"),
                    fmtFull(d.primaryOutput(), d.inFlightAmount()),
                    EcoTooltip.COLOR_BLUE
                );
            if (d.activeLanes() > 0) {
                b.kv(
                    Component.translatable("gui.neoecoae.craft_status.dispatch.tip.lanes"),
                    Integer.toString(d.activeLanes()),
                    EcoTooltip.COLOR_PURPLE
                );
            }
            if (d.remainingTicks() >= 0) {
                b.kv(
                    Component.translatable("gui.neoecoae.craft_status.dispatch.tip.remaining"),
                    formatTicksDuration(d.remainingTicks()),
                    EcoTooltip.COLOR_GREEN
                );
            }
            b.kv(
                Component.translatable("gui.neoecoae.craft_status.dispatch.tip.elapsed"),
                formatSeconds(Math.max(0L, d.elapsedTicks() / 20L)),
                EcoTooltip.COLOR_MUTED
            );
            if (!d.statusDetail().getString().isEmpty()) {
                b.divider().text(d.statusDetail(), EcoTooltip.COLOR_AMBER);
            }
            if (d.machinePos() != null) {
                b.hint(Component.literal(
                    d.machinePos().getX() + ", " + d.machinePos().getY() + ", " + d.machinePos().getZ()
                ));
            }
            return b.toHoverTooltips();
        }
    }
}
