package cn.dancingsnow.neoecoae.ui.workstation;

import appeng.api.orientation.RelativeSide;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.NetworkToolItem;
import cn.dancingsnow.neoecoae.block.entity.workstation.IntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationStructures;
import cn.dancingsnow.neoecoae.ui.kit.EcoBuildPanel;
import cn.dancingsnow.neoecoae.ui.kit.EcoFluidTank;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoOutputSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoProgressBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoSlotGrid;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Component-composed LDLib2 view for the standalone Integrated Working Station.
 * Built entirely from reusable {@code ui/kit/} components styled by {@code eco.lss} (no baked panel background).
 */
public final class IntegratedWorkstationPanel {
    private final IntegratedWorkingStationBlockEntity vm;

    private IntegratedWorkstationPanel(IntegratedWorkingStationBlockEntity vm) {
        this.vm = vm;
    }

    public static ModularUI create(IntegratedWorkingStationBlockEntity vm, Player player) {
        return EcoModularUI.create(new IntegratedWorkstationPanel(vm).buildRoot(player), player);
    }

    private UIElement buildRoot(Player player) {
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root");
        root.setOverflowVisible(true);

        UIElement outputSidesWindow = buildOutputSidesWindow();
        UIElement builderWindow = EcoBuildPanel.createFloatingWindow(
            Component.translatable("gui.neoecoae.builder.title"),
            player,
            vm.blockPosition(),
            vm::frontFacing,
            List.of(
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.builder.variant.standard"),
                    Component.translatable("gui.neoecoae.builder.variant.standard_desc"),
                    () -> new ItemStack(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING.get()),
                    WorkstationStructures::largeWorkstation
                ),
                new EcoBuildPanel.VariantOption(
                    Component.translatable("gui.neoecoae.builder.variant.smart_cooling"),
                    Component.translatable("gui.neoecoae.builder.variant.smart_cooling_desc"),
                    () -> new ItemStack(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE.get()),
                    WorkstationStructures::largeWorkstationWithSmartCooling
                )
            ),
            vm::tryFormLargeMultiblock
        );

        // 1. Machine title
        root.addChild(new TextElement()
            .setText("block.neoecoae.integrated_working_station", true)
            .addClass("eco-title")
            .layout(l -> l.marginLeft(1).height(10)));

        // 2. Processing section: top row aligns 58px tanks & 3x3 input grid, bottom row holds tank clear buttons
        UIElement arrow = new UIElement()
            .addClass("eco-craft-arrow")
            .layout(l -> l.width(25).height(10));

        UIElement inputWithArrow = EcoLayout.row(
            EcoSlotGrid.grid(vm.items(), 0, 3, 3),
            arrow
        ).layout(l -> l.alignItems(AlignItems.CENTER));

        UIElement outputCol = EcoLayout.column(
            EcoOutputSlot.create(new ItemResourceHandlerSlot(vm.items(), 9).setCanPlace(stack -> false)),
            EcoProgressBar.create(vm::displayProgress, vm.maxDisplayProgress())
        ).layout(l -> l.alignItems(AlignItems.CENTER).gapAll(3).paddingTop(9));

        UIElement craftFlow = EcoLayout.row(inputWithArrow, outputCol)
            .layout(l -> l.gapColumn(1).alignItems(AlignItems.CENTER));

        // 20 + 6 + (58 + 25 + 1 + 26) + 6 + 20 = 162px, matching the 9x18 player inventory width exactly.
        UIElement workingRow = EcoLayout.row(
            EcoFluidTank.create(vm.inputFluid(), 0, true, true, 18, 56, 5),
            craftFlow,
            EcoFluidTank.create(vm.outputFluid(), 0, true, false, 18, 56, 5)
        ).layout(l -> l.gapColumn(6).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));

        UIElement clearRow = EcoLayout.row(
            EcoLayout.row(EcoFluidTank.clearButton(vm::clearInputFluid))
                .layout(l -> l.width(20).justifyContent(AlignContent.CENTER)),
            EcoLayout.row(EcoFluidTank.clearButton(vm::clearOutputFluid))
                .layout(l -> l.width(20).justifyContent(AlignContent.CENTER))
        ).layout(l -> l.justifyContent(AlignContent.SPACE_BETWEEN));

        UIElement workingSection = EcoLayout.column(workingRow, clearRow)
            .layout(l -> l.gapAll(3).marginTop(2));
        root.addChild(workingSection);

        // 3. Player inventory section (centered cleanly beneath wider working area)
        var networkTool = NetworkToolItem.findNetworkToolInv(player);
        Integer lockedSlot = networkTool == null ? null : networkTool.getPlayerInventorySlot();

        var playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), lockedSlot);
        playerInv.hotbar.layout(l -> l.marginTop(4));

        UIElement invTitle = new TextElement()
            .setText("container.inventory", true)
            .addClass("eco-title")
            .layout(l -> l.marginLeft(1).height(10));

        UIElement invSection = EcoLayout.column(invTitle, playerInv)
            .layout(l -> l.gapAll(2).alignSelf(AlignItems.CENTER));
        root.addChild(invSection);

        // 4. Out-of-flow side rails, optional network toolbox, and floating dialogs
        root.addChild(buildUpgradeRail());
        root.addChild(EcoSideBar.leftButtons(List.of(
            EcoSideBar.createGuideButton(player, "neoecoae:neoecoae_intro/integrated_working_station.md"),
            buildAutoExportButton(),
            buildOutputPanelButton(outputSidesWindow),
            buildAutoBuilderButton(builderWindow)
        )));
        if (networkTool != null) {
            root.addChild(EcoPlayerInventory.createNetworkToolbox(networkTool));
        }
        root.addChild(outputSidesWindow);
        root.addChild(builderWindow);
        return root;
    }

    private UIElement buildUpgradeRail() {
        List<UIElement> upgradeSlots = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            upgradeSlots.add(new ItemSlot(new ItemResourceHandlerSlot(vm.upgrades(), i)));
        }
        return EcoSideBar.rightUpgradeSlots(upgradeSlots, WorkstationContent.INTEGRATED_WORKING_STATION.get());
    }

    private Button buildAutoExportButton() {
        String initialClass = vm.isAutoExportEnabled() ? "eco-icon-auto-export-on" : "eco-icon-auto-export-off";
        Button button = EcoSideBar.createIconButton(initialClass);
        button.setOnServerClick(e -> vm.setAutoExportEnabled(!vm.isAutoExportEnabled()));

        UIElement icon = EcoSideBar.iconChild(button);
        button.addEventListener(UIEvents.TICK, e -> {
            boolean enabled = vm.isAutoExportEnabled();
            icon.removeClass(enabled ? "eco-icon-auto-export-off" : "eco-icon-auto-export-on");
            icon.addClass(enabled ? "eco-icon-auto-export-on" : "eco-icon-auto-export-off");
        });

        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            ButtonToolTips.AutoExport.text().withStyle(ChatFormatting.WHITE),
            (vm.isAutoExportEnabled() ? ButtonToolTips.AutoExportOn : ButtonToolTips.AutoExportOff)
                .text().withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private Button buildOutputPanelButton(UIElement outputWindow) {
        Button button = EcoSideBar.createIconButton("eco-icon-outputs");
        button.setOnClick(e -> outputWindow.layout(layout -> layout.display(TaffyDisplay.FLEX)));
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.integrated_working_station.allow_outputs")
                .withStyle(ChatFormatting.WHITE)
        ));
        return button;
    }

    private Button buildAutoBuilderButton(UIElement builderWindow) {
        Button button = EcoSideBar.createIconButton("eco-icon-builder");
        button.setOnClick(e -> builderWindow.layout(layout -> layout.display(TaffyDisplay.FLEX)));
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.builder.title").withStyle(ChatFormatting.WHITE),
            Component.translatable("gui.neoecoae.builder.open_hint").withStyle(ChatFormatting.GRAY)
        ));
        return button;
    }

    private UIElement buildOutputSidesWindow() {
        UIElement window = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-output-sides-window")
            .layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(33)
                .top(20)
                .width(112)
                .display(TaffyDisplay.NONE));
        window.setOverflowVisible(true);

        // Draggable title bar stopping short of the border-docked AE2 Back button
        TextElement titleLabel = new TextElement();
        titleLabel.setText("gui.neoecoae.integrated_working_station.allow_outputs", true);
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.width(76).height(10));

        UIElement titleBar = EcoLayout.row(titleLabel)
            .layout(layout -> layout
                .width(76)
                .height(10)
                .alignItems(AlignItems.CENTER));
        window.addChild(titleBar);
        WindowDragHelper.setDragMove(titleBar, window, e -> true, e -> {});

        // AE2-style Back button docked half-protruding across the top-right panel border
        Button closeBtn = EcoSideBar.createIconButton("eco-icon-back");
        closeBtn.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .right(5)
            .top(-7)
            .width(18)
            .height(20)
            .paddingAll(0));
        closeBtn.setOnClick(e -> {
            if (e.button == 0) {
                window.layout(layout -> layout.display(TaffyDisplay.NONE));
            }
        });
        closeBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.storage.host.infinite_window.close").withStyle(ChatFormatting.WHITE)
        ));
        window.addChild(closeBtn);

        // Compact 3x3 relative-side grid (20px buttons + 2px gaps = 64x64)
        UIElement grid = new UIElement().layout(layout -> layout
            .display(TaffyDisplay.GRID)
            .width(64)
            .height(64)
            .gridTemplateColumns("20px 20px 20px")
            .gridTemplateRows("20px 20px 20px")
            .gapAll(2)
            .alignSelf(AlignItems.CENTER)
            .alignItems(AlignItems.CENTER)
            .justifyItems(AlignItems.CENTER));

        grid.addChild(sideToggleCell(RelativeSide.TOP, "1", "2", "gui.neoecoae.relative_side.top"));
        grid.addChild(sideToggleCell(RelativeSide.LEFT, "2", "1", "gui.neoecoae.relative_side.left"));
        grid.addChild(sideToggleCell(RelativeSide.FRONT, "2", "2", "gui.neoecoae.relative_side.front"));
        grid.addChild(sideToggleCell(RelativeSide.RIGHT, "2", "3", "gui.neoecoae.relative_side.right"));
        grid.addChild(sideToggleCell(RelativeSide.BOTTOM, "3", "2", "gui.neoecoae.relative_side.bottom"));
        grid.addChild(sideToggleCell(RelativeSide.BACK, "3", "3", "gui.neoecoae.relative_side.back"));
        window.addChild(grid);

        // Block clicks from passing through the floating window to slots underneath.
        window.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            e.hasHandler = true;
            e.stopPropagation();
        });
        return window;
    }

    private UIElement sideToggleCell(
        RelativeSide uiSide,
        String row,
        String col,
        String labelKey
    ) {
        RelativeSide machineSide = switch (uiSide) {
            case LEFT -> RelativeSide.RIGHT;
            case RIGHT -> RelativeSide.LEFT;
            default -> uiSide;
        };

        ItemStack neighbor = vm.adjacentBlockIcon(machineSide);
        IGuiTexture iconTexture = neighbor.isEmpty() ? IGuiTexture.EMPTY : new ItemStackTexture(neighbor);

        Button button = new Button().noText();
        button.layout(l -> l
            .gridRow(row)
            .gridColumn(col)
            .width(20)
            .height(20)
            .paddingAll(0));
        applySideStateClass(button, vm.isOutputAllowed(machineSide));

        UIElement icon = new UIElement().layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .left(2)
            .top(1)
            .width(16)
            .height(16));
        icon.getStyle().backgroundTexture(iconTexture);
        icon.setAllowHitTest(false);
        button.addChild(icon);

        button.addEventListener(UIEvents.MOUSE_ENTER, e -> icon.layout(l -> l.top(2)));
        button.addEventListener(UIEvents.MOUSE_LEAVE, e -> icon.layout(l -> l.top(1)));
        button.setOnServerClick(e -> vm.toggleOutputSide(machineSide));
        button.addEventListener(UIEvents.TICK, e -> applySideStateClass(button, vm.isOutputAllowed(machineSide)));

        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            boolean enabled = vm.isOutputAllowed(machineSide);
            event.hoverTooltips = HoverTooltips.create(
                Component.translatable(labelKey).withStyle(ChatFormatting.WHITE),
                Component.translatable(enabled
                    ? "gui.neoecoae.integrated_working_station.allow_outputs.enabled"
                    : "gui.neoecoae.integrated_working_station.allow_outputs.disabled")
                    .withStyle(ChatFormatting.GRAY)
            );
        });

        return button;
    }

    private static void applySideStateClass(Button button, boolean enabled) {
        button.removeClass(enabled ? "eco-output-side-disabled" : "eco-output-side-enabled");
        button.addClass(enabled ? "eco-output-side-enabled" : "eco-output-side-disabled");
    }
}
