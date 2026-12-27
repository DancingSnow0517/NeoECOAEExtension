package cn.dancingsnow.neoecoae.integration.xei;

import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeIntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoProgressBar;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.FluidSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.utils.IModularUIProvider;
import com.lowdragmc.lowdraglib2.integration.xei.IngredientIO;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * XEI-agnostic LDLib2 {@link ModularUI} recipe display builders shared across JEI and future
 * recipe viewers (EMI / REI). Styled exclusively through {@code assets/neoecoae/lss/eco.lss}.
 */
public final class EcoXeiRecipeUIs {
    private static final ColorRectTexture TICK_MARK = new ColorRectTexture(0xFFF2F2F2);

    public static final int WORKSTATION_WIDTH = 160;
    public static final int WORKSTATION_HEIGHT = 84;
    public static final int LARGE_WORKSTATION_WIDTH = 172;
    public static final int LARGE_WORKSTATION_HEIGHT = 84;
    public static final int COOLING_WIDTH = 112;
    public static final int COOLING_HEIGHT = 70;

    private EcoXeiRecipeUIs() {
    }

    public static IModularUIProvider<RecipeHolder<IntegratedWorkingStationRecipe>> integratedWorkstation() {
        return holder -> buildWorkstationUi(holder.value(), 3, WORKSTATION_WIDTH, WORKSTATION_HEIGHT, 8);
    }

    public static IModularUIProvider<RecipeHolder<LargeIntegratedWorkingStationRecipe>> largeWorkstation() {
        return holder -> buildWorkstationUi(holder.value().spec(), 4, LARGE_WORKSTATION_WIDTH, LARGE_WORKSTATION_HEIGHT, 6);
    }

    public static IModularUIProvider<RecipeHolder<CoolingRecipe>> cooling() {
        return holder -> buildCoolingUi(holder.value());
    }

    private static ModularUI buildWorkstationUi(
        IntegratedWorkingStationRecipe recipe,
        int columns,
        int width,
        int height,
        int columnGap
    ) {
        UIElement inputFluidTank = buildFramedFluidTank(
            recipe.inputFluid().map(EcoXeiRecipeUIs::resolveFluids).orElse(List.of()),
            IngredientIO.INPUT,
            18,
            56,
            5
        );

        UIElement itemGridInner = EcoLayout.column().addClass("panel_border");
        List<SizedIngredient> inputs = recipe.inputItems();
        for (int row = 0; row < 3; row++) {
            UIElement rowEl = EcoLayout.row();
            for (int col = 0; col < columns; col++) {
                int idx = row * columns + col;
                ItemSlot slot = new ItemSlot();
                slot.layout(l -> l.width(18).height(18));
                if (idx < inputs.size()) {
                    List<ItemStack> stacks = resolveItems(inputs.get(idx));
                    if (!stacks.isEmpty()) {
                        ItemStack first = stacks.getFirst();
                        slot.setItem(first, false);
                        slot.xeiRecipeIngredient(IngredientIO.INPUT, stacks::stream);
                        slot.xeiRecipeSlot(IngredientIO.INPUT, 1.0F, first.getCount(), stacks::stream);
                    }
                }
                rowEl.addChild(slot);
            }
            itemGridInner.addChild(rowEl);
        }
        UIElement itemGrid = new UIElement().addClass("eco-input-group-frame");
        itemGrid.addChild(itemGridInner);

        ItemSlot outputItem = new ItemSlot();
        outputItem.addClass("eco-output-slot-inner");
        outputItem.layout(l -> l.width(18).height(18));
        if (recipe.hasItemOutput()) {
            ItemStack out = recipe.createItemOutput();
            outputItem.setItem(out, false);
            outputItem.xeiRecipeIngredient(IngredientIO.OUTPUT, () -> List.of(out).stream());
            outputItem.xeiRecipeSlot(IngredientIO.OUTPUT, 1.0F, out.getCount(), () -> List.of(out).stream());
        }
        UIElement outputItemBox = new UIElement()
            .addClass("eco-output-slot")
            .layout(l -> l.width(26).height(26)
                .alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        outputItemBox.addChild(outputItem);

        UIElement outputCol = EcoLayout.column(
            outputItemBox,
            EcoProgressBar.looping(40)
        ).layout(l -> l.alignItems(AlignItems.CENTER).gapAll(3).paddingTop(9));

        UIElement outputFluidTank = buildFramedFluidTank(
            recipe.hasFluidOutput() ? List.of(recipe.createFluidOutput()) : List.of(),
            IngredientIO.OUTPUT,
            18,
            56,
            5
        );

        int innerWidth = width - 12;
        UIElement mainRow = EcoLayout.row(
            inputFluidTank,
            itemGrid,
            outputCol,
            outputFluidTank
        ).layout(l -> l.width(innerWidth).height(58).gapColumn(columnGap)
            .justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));

        TextElement energyText = new TextElement();
        energyText.setText(Component.translatable(
            "gui.neoecoae.guide.recipe_energy",
            Component.literal(EcoHostFormat.fullNumber(recipe.energy()) + " ")
                .append(Component.literal("AE").withStyle(ChatFormatting.DARK_PURPLE))
        ));
        energyText.addClass("eco-xei-meta-left");
        energyText.layout(l -> l.width(innerWidth).height(7).marginTop(4));

        UIElement root = EcoLayout.column(mainRow, energyText)
            .addClass("eco-xei-recipe-root")
            .layout(l -> l.width(width).height(height).alignItems(AlignItems.CENTER));

        return EcoModularUI.createPreview(root);
    }

    private static ModularUI buildCoolingUi(CoolingRecipe recipe) {
        UIElement inputTank = buildFramedFluidTank(resolveFluids(recipe.input()), IngredientIO.INPUT, 18, 30, 5, true);

        List<FluidStack> outFluids = recipe.output()
            .map(tpl -> List.of(tpl.create()))
            .orElse(List.of());
        UIElement outputTank = buildFramedFluidTank(outFluids, IngredientIO.OUTPUT, 18, 30, 5, true);

        UIElement snowflake = EcoProgressBar.loopingVerticalTopDown(
            30,
            30,
            "eco-xei-cooling-empty",
            "eco-xei-cooling-fill",
            40
        );

        int innerWidth = COOLING_WIDTH - 12;
        UIElement topRow = EcoLayout.row(inputTank, snowflake, outputTank)
            .layout(l -> l.width(innerWidth).height(32).gapColumn(10)
                .justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));

        TextElement coolantLine = new TextElement();
        coolantLine.setText(Component.translatable(
            "category.neoecoae.cooling.coolant",
            EcoHostFormat.fullNumber(recipe.coolant())
        ));
        coolantLine.addClass("eco-xei-cooling-text");
        coolantLine.layout(l -> l.width(innerWidth).height(9));

        TextElement ocLine = new TextElement();
        ocLine.setText(Component.translatable(
            "category.neoecoae.cooling.max_overclock",
            recipe.maxOverclock()
        ));
        ocLine.addClass("eco-xei-cooling-text");
        ocLine.layout(l -> l.width(innerWidth).height(9));

        UIElement textCol = EcoLayout.column(coolantLine, ocLine)
            .layout(l -> l.width(innerWidth).gapRow(2).marginTop(4));

        UIElement root = EcoLayout.column(topRow, textCol)
            .addClass("eco-xei-recipe-root")
            .layout(l -> l.width(COOLING_WIDTH).height(COOLING_HEIGHT).alignItems(AlignItems.CENTER));

        return EcoModularUI.createPreview(root);
    }

    private static UIElement buildFramedFluidTank(
        List<FluidStack> fluids,
        IngredientIO io,
        int width,
        int height,
        int firstTickOffset
    ) {
        return buildFramedFluidTank(fluids, io, width, height, firstTickOffset, false);
    }

    private static UIElement buildFramedFluidTank(
        List<FluidStack> fluids,
        IngredientIO io,
        int width,
        int height,
        int firstTickOffset,
        boolean fillToAmount
    ) {
        FluidSlot slot = new FluidSlot();
        slot.amountLabel.setAllowHitTest(false);
        slot.setAllowClickFilled(false);
        slot.setAllowClickDrained(false);
        slot.layout(l -> l.width(width).height(height).paddingAll(1));
        if (!fluids.isEmpty()) {
            FluidStack first = fluids.getFirst();
            int capacity = fillToAmount ? Math.max(1, first.getAmount()) : Math.max(1000, first.getAmount());
            slot.setCapacity(capacity);
            slot.setFluid(first, false);
            slot.xeiRecipeIngredient(io, fluids::stream);
            slot.xeiRecipeSlot(io, 1.0F, first.getAmount(), fluids::stream);
        }

        UIElement ticks = new UIElement() {
            @Override
            protected void drawBackgroundAdditional(IGUIContext context) {
                float right = getPositionX() + getSizeWidth() - 1;
                float top = getPositionY() + 1;
                int innerHeight = Math.round(getSizeHeight()) - 2;
                for (int y = firstTickOffset; y < innerHeight; y += 5) {
                    int tickWidth = (y - firstTickOffset) % 10 == 0 ? 5 : 3;
                    context.drawTexture(TICK_MARK, right - tickWidth, top + y, tickWidth, 1);
                }
            }
        };
        ticks.setAllowHitTest(false);
        ticks.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
        slot.addChild(ticks);

        UIElement border = new UIElement().addClass("panel_border");
        border.addChild(slot);

        UIElement frame = new UIElement().addClass("eco-tank-frame");
        frame.addChild(border);
        return frame;
    }

    private static List<ItemStack> resolveItems(SizedIngredient sized) {
        int count = Math.max(1, sized.count());
        return sized.ingredient().items()
            .map(holder -> new ItemStack(holder, count))
            .toList();
    }

    private static List<FluidStack> resolveFluids(SizedFluidIngredient sized) {
        int amount = Math.max(1, sized.amount());
        return sized.ingredient().fluids().stream()
            .map(holder -> new FluidStack(holder, amount))
            .filter(stack -> !stack.isEmpty())
            .toList();
    }
}
