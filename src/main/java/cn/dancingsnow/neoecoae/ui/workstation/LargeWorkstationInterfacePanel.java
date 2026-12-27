package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.config.LockCraftingMode;
import appeng.api.config.YesNo;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.core.localization.ButtonToolTips;
import appeng.core.localization.GuiText;
import appeng.items.tools.NetworkToolItem;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPatternSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;

/**
 * Component-composed LDLib2 panel for the Large Workstation Smart Pattern Bus:
 * 7x9 = 63 pattern slots (3 rows unlocked by default + 1 row per Capacity Card),
 * AE2 Pattern Provider left toolbar (Guide, Blocking Mode, Lock Crafting, Show in Pattern Access Terminal),
 * 4 Capacity Card slots in the AE2 right upgrade rail, and docked Network Toolbox.
 */
public final class LargeWorkstationInterfacePanel {
    private static final int COLS = 9;
    private static final int ROWS = 7;

    private final LargeWorkstationInterfaceBlockEntity host;

    private LargeWorkstationInterfacePanel(LargeWorkstationInterfaceBlockEntity host) {
        this.host = host;
    }

    public static ModularUI create(LargeWorkstationInterfaceBlockEntity host, Player player) {
        return EcoModularUI.create(new LargeWorkstationInterfacePanel(host).buildRoot(player), player);
    }

    private UIElement buildRoot(Player player) {
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root");
        root.setOverflowVisible(true);

        // 1. Clean title header (162px wide)
        TextElement title = new TextElement();
        title.setText("gui.neoecoae.large_workstation_interface.title", true);
        title.addClass("eco-title");
        title.layout(l -> l.width(160).marginLeft(1).height(10));
        root.addChild(title);

        // 2. 7x9 pattern slot grid (162x126 px, matching AE2 Export/Import Bus & 7-row Pattern Provider)
        var patternHandler = host.patternInventory().toResourceHandler();
        List<ItemSlot> patternSlots = new ArrayList<>(LargeWorkstationInterfaceBlockEntity.MAX_PATTERN_SLOTS);
        UIElement grid = EcoLayout.column().addClass("panel_border");
        for (int row = 0; row < ROWS; row++) {
            UIElement rowEl = EcoLayout.row();
            for (int col = 0; col < COLS; col++) {
                final int slotIndex = row * COLS + col;
                ItemSlot slot = new EcoPatternSlot(new ItemResourceHandlerSlot(patternHandler, slotIndex)
                    .setCanPlace(stack -> slotIndex < host.unlockedPatternSlots()
                        && PatternDetailsHelper.isEncodedPattern(stack)));
                slot.layout(l -> l.width(18).height(18));
                patternSlots.add(slot);
                rowEl.addChild(slot);
            }
            grid.addChild(rowEl);
        }
        root.addChild(grid);

        Runnable applyUnlocked = () -> {
            int unlocked = host.unlockedPatternSlots();
            for (int i = 0; i < patternSlots.size(); i++) {
                ItemSlot slot = patternSlots.get(i);
                boolean open = i < unlocked;
                slot.removeClass(open ? "eco-pattern-slot-locked" : "eco-pattern-slot");
                slot.addClass(open ? "eco-pattern-slot" : "eco-pattern-slot-locked");
            }
        };
        applyUnlocked.run();

        // 3. Player inventory
        var networkTool = NetworkToolItem.findNetworkToolInv(player);
        Integer lockedSlot = networkTool == null ? null : networkTool.getPlayerInventorySlot();
        var playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), lockedSlot);
        playerInv.hotbar.layout(l -> l.marginTop(4));

        UIElement invTitle = new TextElement()
            .setText("container.inventory", true)
            .addClass("eco-title")
            .layout(l -> l.marginLeft(1).height(10));
        root.addChild(EcoLayout.column(invTitle, playerInv).layout(l -> l.gapAll(2).alignSelf(AlignItems.CENTER)));

        // 4. Left AE2 Pattern Provider toolbar (Open Guide, Blocking Mode, Lock Crafting, Pattern Access Terminal)
        Button blockingBtn = buildBlockingButton();
        Button lockBtn = buildLockCraftingButton();
        Button terminalBtn = buildPatternAccessButton();
        root.addChild(EcoSideBar.leftButtons(List.of(
            EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/large_integrated_working_station.md"),
            blockingBtn,
            lockBtn,
            terminalBtn
        )));

        // 5. Right capacity-card rail + optional network toolbox
        var upgradeHandler = host.getUpgrades().toResourceHandler();
        List<UIElement> upgradeSlots = new ArrayList<>(LargeWorkstationInterfaceBlockEntity.MAX_CAPACITY_CARDS);
        for (int i = 0; i < LargeWorkstationInterfaceBlockEntity.MAX_CAPACITY_CARDS; i++) {
            upgradeSlots.add(new ItemSlot(new ItemResourceHandlerSlot(upgradeHandler, i)));
        }
        root.addChild(EcoSideBar.rightUpgradeSlots(
            upgradeSlots,
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get()
        ));
        if (networkTool != null) {
            root.addChild(EcoPlayerInventory.createNetworkToolbox(networkTool));
        }

        // 6. Live refresh directly from @DescSynced client BE fields
        Runnable refreshAll = () -> {
            applyUnlocked.run();
            refreshBlockingIcon(EcoSideBar.iconChild(blockingBtn), host.getBlockingMode());
            refreshLockIcon(EcoSideBar.iconChild(lockBtn), host.getLockCraftingMode());
            refreshTerminalIcon(EcoSideBar.iconChild(terminalBtn), host.getShowInAccessTerminal());
        };
        if (player.level().isClientSide()) {
            root.addEventListener(UIEvents.TICK, e -> refreshAll.run());
        }

        return root;
    }

    private Button buildBlockingButton() {
        Button button = EcoSideBar.createIconButton(blockingIconClass(host.getBlockingMode()));
        button.setOnServerClick(e -> host.toggleBlockingMode());
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            ButtonToolTips.InterfaceBlockingMode.text().withStyle(ChatFormatting.WHITE),
            (host.getBlockingMode() == YesNo.YES ? ButtonToolTips.Blocking : ButtonToolTips.NonBlocking)
                .text().withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private Button buildLockCraftingButton() {
        Button button = EcoSideBar.createIconButton(lockIconClass(host.getLockCraftingMode()));
        button.setOnServerClick(e -> host.cycleLockCraftingMode(e.button == 1));
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            ButtonToolTips.LockCraftingMode.text().withStyle(ChatFormatting.WHITE),
            lockTooltipDetail(host.getLockCraftingMode()).withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private Button buildPatternAccessButton() {
        Button button = EcoSideBar.createIconButton(terminalIconClass(host.getShowInAccessTerminal()));
        button.setOnServerClick(e -> host.togglePatternAccessTerminal());
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            GuiText.PatternAccessTerminal.text().withStyle(ChatFormatting.WHITE),
            GuiText.PatternAccessTerminalHint.text().withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private static void refreshBlockingIcon(UIElement icon, YesNo mode) {
        icon.removeClass("eco-icon-blocking-yes");
        icon.removeClass("eco-icon-blocking-no");
        icon.addClass(blockingIconClass(mode));
    }

    private static String blockingIconClass(YesNo mode) {
        return mode == YesNo.YES ? "eco-icon-blocking-yes" : "eco-icon-blocking-no";
    }

    private static void refreshLockIcon(UIElement icon, LockCraftingMode mode) {
        icon.removeClass("eco-icon-unlocked");
        icon.removeClass("eco-icon-redstone-on");
        icon.removeClass("eco-icon-redstone-off");
        icon.removeClass("eco-icon-redstone-pulse");
        icon.removeClass("eco-icon-enter");
        icon.addClass(lockIconClass(mode));
    }

    private static String lockIconClass(LockCraftingMode mode) {
        return switch (mode) {
            case NONE -> "eco-icon-unlocked";
            case LOCK_WHILE_HIGH -> "eco-icon-redstone-on";
            case LOCK_WHILE_LOW -> "eco-icon-redstone-off";
            case LOCK_UNTIL_PULSE -> "eco-icon-redstone-pulse";
            case LOCK_UNTIL_RESULT -> "eco-icon-enter";
        };
    }

    private static MutableComponent lockTooltipDetail(LockCraftingMode mode) {
        return switch (mode) {
            case NONE -> ButtonToolTips.LockCraftingModeNone.text();
            case LOCK_WHILE_HIGH -> ButtonToolTips.LockCraftingWhileRedstoneHigh.text();
            case LOCK_WHILE_LOW -> ButtonToolTips.LockCraftingWhileRedstoneLow.text();
            case LOCK_UNTIL_PULSE -> ButtonToolTips.LockCraftingUntilRedstonePulse.text();
            case LOCK_UNTIL_RESULT -> ButtonToolTips.LockCraftingUntilResultReturned.text();
        };
    }

    private static void refreshTerminalIcon(UIElement icon, YesNo show) {
        icon.removeClass("eco-icon-pattern-access-show");
        icon.removeClass("eco-icon-pattern-access-hide");
        icon.addClass(terminalIconClass(show));
    }

    private static String terminalIconClass(YesNo show) {
        return show == YesNo.YES ? "eco-icon-pattern-access-show" : "eco-icon-pattern-access-hide";
    }
}
