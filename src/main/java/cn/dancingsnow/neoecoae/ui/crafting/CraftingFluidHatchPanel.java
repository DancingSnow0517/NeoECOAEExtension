package cn.dancingsnow.neoecoae.ui.crafting;

import appeng.api.stacks.AEFluidKey;
import appeng.items.tools.NetworkToolItem;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoFluidInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoFluidOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoFluidTank;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import com.lowdragmc.lowdraglib2.gui.slot.ItemResourceHandlerSlot;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Reusable LDLib2 panels for the ECO Crafting Subsystem Coolant Input and Output Hatches.
 */
public final class CraftingFluidHatchPanel {
    public static final int PANEL_WIDTH = 178;

    private CraftingFluidHatchPanel() {
    }

    public static ModularUI createInput(EcoFluidInputHatchBlockEntity hatch, Player player) {
        return EcoModularUI.create(buildInputRoot(hatch, player), player);
    }

    public static ModularUI createOutput(EcoFluidOutputHatchBlockEntity hatch, Player player) {
        return EcoModularUI.create(buildOutputRoot(hatch, player), player);
    }

    static UIElement buildInputRoot(EcoFluidInputHatchBlockEntity hatch, Player player) {
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.width(PANEL_WIDTH));
        root.setOverflowVisible(true);

        RPCEmitter targetRpc = root.addRPCEvent(RPCEventBuilder.simple(Integer.class, amount -> {
            if (amount != null && amount >= 0) {
                hatch.setTargetAmount(amount);
            }
        }));

        TextElement title = new TextElement();
        title.setText("gui.neoecoae.crafting.input_hatch.title", true);
        title.addClass("eco-title");
        title.layout(l -> l.width(162).height(10));
        root.addChild(title);

        UIElement tank = EcoFluidTank.create(hatch.internalTank(), 0, true, true, 18, 56, 6);

        // Compact Network Pull stocking controls — only shown when a Network Pull Card is installed
        UIElement filterEmptyIcon = new UIElement()
            .addClass("eco-icon-fluid-filter")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(16).height(16));

        EcoFilterSlot filterSlot = EcoFilterSlot.fluidOnly(
            player,
            () -> {
                FluidStack marked = hatch.markedFluid();
                return marked.isEmpty() ? null : AEFluidKey.of(marked);
            },
            fluidKey -> hatch.setMarkedFluid(fluidKey == null ? FluidStack.EMPTY : fluidKey.toStack(1)),
            () -> !hatch.isRemoved(),
            "eco-filter-slot",
            filterEmptyIcon,
            () -> {
                FluidStack marked = hatch.markedFluid();
                if (marked.isEmpty()) {
                    return HoverTooltips.create(
                        Component.translatable("gui.neoecoae.crafting.input_hatch.filter").withStyle(ChatFormatting.WHITE),
                        Component.translatable("gui.neoecoae.crafting.input_hatch.filter_hint").withStyle(ChatFormatting.GRAY)
                    );
                }
                return HoverTooltips.create(
                    marked.getHoverName().copy().withStyle(ChatFormatting.WHITE),
                    Component.translatable("gui.neoecoae.crafting.input_hatch.filter_hint").withStyle(ChatFormatting.GRAY)
                );
            }
        );

        TextField targetField = new TextField();
        targetField.setNumbersOnlyInt(0, EcoFluidInputHatchBlockEntity.CAPACITY);
        targetField.setText(String.valueOf(hatch.targetAmount()), false);
        targetField.addClass("eco-text-field");
        targetField.layout(l -> l.width(56).height(14));

        Button applyBtn = EcoSideBar.createTextButton(Component.translatable("gui.neoecoae.crafting.input_hatch.set"), 28, 14);
        applyBtn.setOnClick(e -> {
            try {
                int parsed = Integer.parseInt(targetField.getText().trim());
                targetRpc.send(Math.clamp(parsed, 0, EcoFluidInputHatchBlockEntity.CAPACITY));
            } catch (NumberFormatException ignored) {
                targetField.setText(String.valueOf(hatch.targetAmount()), false);
            }
        });

        UIElement targetRow = EcoLayout.row(targetField, applyBtn)
            .layout(l -> l.width(88).height(14).gapColumn(4).alignItems(AlignItems.CENTER));

        UIElement networkControls = EcoLayout.column(filterSlot.element(), targetRow)
            .layout(l -> l.width(88).height(38).marginLeft(8).gapRow(6)
                .alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));

        Runnable refreshControls = () -> {
            boolean pullCard = hatch.hasNetworkPullCard();
            networkControls.layout(l -> l.display(pullCard ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
            filterSlot.refresh();
        };

        BindableValue<Boolean> cardBind = new BindableValue<>(hatch.hasNetworkPullCard());
        cardBind.setDisplay(false);
        cardBind.bind(DataBindingBuilder.boolS2C(hatch::hasNetworkPullCard).build());
        cardBind.registerValueListener(v -> refreshControls.run());
        root.addChild(cardBind);

        BindableValue<FluidStack> markedBind = new BindableValue<>(hatch.markedFluid());
        markedBind.setDisplay(false);
        markedBind.bind(DataBindingBuilder.fluidStackS2C(hatch::markedFluid).build());
        markedBind.registerValueListener(v -> filterSlot.refresh());
        root.addChild(markedBind);

        BindableValue<Integer> targetBind = new BindableValue<>(hatch.targetAmount());
        targetBind.setDisplay(false);
        targetBind.bind(DataBindingBuilder.intValS2C(hatch::targetAmount).build());
        targetBind.registerValueListener(v -> {
            if (v != null && !targetField.isFocused()) {
                targetField.setText(String.valueOf(v), false);
            }
        });
        root.addChild(targetBind);

        UIElement workRow = EcoLayout.row(tank, networkControls)
            .layout(l -> l.width(162).height(58)
                .justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        root.addChild(workRow);

        var networkTool = NetworkToolItem.findNetworkToolInv(player);
        Integer lockedSlot = networkTool != null ? networkTool.getPlayerInventorySlot() : null;
        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), lockedSlot);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        root.addChild(playerInv);

        // Right-docked Upgrade Rail (1 slot for Network Pull Card) + AE2 Network Toolbox
        ItemSlot upgradeSlot = new ItemSlot(new ItemResourceHandlerSlot(hatch.getUpgrades().toResourceHandler(), 0));
        upgradeSlot.addClass("eco-upgrade-slot");
        upgradeSlot.layout(l -> l.width(18).height(18));
        root.addChild(EcoSideBar.rightUpgradeSlots(List.of(upgradeSlot), CraftingContent.INPUT_HATCH.get()));
        if (networkTool != null) {
            root.addChild(EcoPlayerInventory.createNetworkToolbox(networkTool));
        }

        refreshControls.run();
        return root;
    }

    static UIElement buildOutputRoot(EcoFluidOutputHatchBlockEntity hatch, Player player) {
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.width(PANEL_WIDTH));
        root.setOverflowVisible(true);

        TextElement title = new TextElement();
        title.setText("gui.neoecoae.crafting.output_hatch.title", true);
        title.addClass("eco-title");
        title.layout(l -> l.width(162).height(10));
        root.addChild(title);

        UIElement tank = EcoFluidTank.create(hatch.internalTank(), 0, false, true, 18, 56, 6);
        UIElement workRow = EcoLayout.row(tank)
            .layout(l -> l.width(162).height(58)
                .justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));
        root.addChild(workRow);

        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        root.addChild(playerInv);
        return root;
    }
}
