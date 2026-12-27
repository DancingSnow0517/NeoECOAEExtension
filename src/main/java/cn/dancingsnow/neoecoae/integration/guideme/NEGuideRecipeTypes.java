package cn.dancingsnow.neoecoae.integration.guideme;

import cn.dancingsnow.neoecoae.content.NERecipes;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import guideme.compiler.tags.RecipeTypeMappingSupplier;
import guideme.document.DefaultStyles;
import guideme.document.LytRect;
import guideme.document.LytSize;
import guideme.document.block.AlignItems;
import guideme.document.block.LytBlock;
import guideme.document.block.LytGuiSprite;
import guideme.document.block.LytHBox;
import guideme.document.block.LytParagraph;
import guideme.document.block.LytVBox;
import guideme.document.block.recipes.LytStandardRecipeBox;
import guideme.document.interaction.GuideTooltip;
import guideme.document.interaction.InteractiveElement;
import guideme.document.interaction.ItemTooltip;
import guideme.document.interaction.TextTooltip;
import guideme.layout.LayoutContext;
import guideme.render.GuiAssets;
import guideme.render.RenderContext;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * Lets GuideME's {@code <RecipeFor>} and {@code <Recipe>} tags render Integrated Working Station
 * and Large Integrated Working Station recipes. Discovered by GuideME via ServiceLoader.
 */
public final class NEGuideRecipeTypes implements RecipeTypeMappingSupplier {
    private static final int CYCLE_MILLIS = 2000;

    @Override
    public void collect(RecipeTypeMappings mappings) {
        mappings.add(
            NERecipes.INTEGRATED_WORKING_STATION.type().get(),
            holder -> box(
                holder,
                holder.value(),
                WorkstationContent.INTEGRATED_WORKING_STATION,
                "category.neoecoae.integrated_working_station",
                3
            )
        );
        mappings.add(
            NERecipes.LARGE_INTEGRATED_WORKING_STATION.type().get(),
            holder -> box(
                holder,
                holder.value().spec(),
                WorkstationContent.INTEGRATED_WORKING_STATION,
                "category.neoecoae.large_integrated_working_station",
                4
            )
        );
    }

    private static <T extends Recipe<?>> LytStandardRecipeBox<T> box(
        RecipeHolder<T> holder,
        IntegratedWorkingStationRecipe recipe,
        ItemLike icon,
        String titleKey,
        int columns
    ) {
        LytHBox body = new LytHBox();
        body.setGap(2);
        body.setAlignItems(AlignItems.CENTER);

        LytHBox inputs = new LytHBox();
        inputs.setGap(2);
        inputs.setAlignItems(AlignItems.CENTER);
        if (!recipe.inputItems().isEmpty()) {
            inputs.append(itemGrid(recipe.inputItems(), columns));
        }
        recipe.inputFluid().ifPresent(fluidReq -> {
            List<FluidStack> fluids = resolveFluids(fluidReq);
            if (!fluids.isEmpty()) {
                inputs.append(new FluidSlot(fluids));
            }
        });
        body.append(inputs);

        body.append(new LytGuiSprite(GuiAssets.ARROW, new LytSize(24, 17)));

        LytHBox outputs = new LytHBox();
        outputs.setGap(2);
        outputs.setAlignItems(AlignItems.CENTER);
        if (recipe.hasItemOutput()) {
            outputs.append(new ItemSlot(List.of(recipe.createItemOutput())));
        }
        if (recipe.hasFluidOutput()) {
            outputs.append(new FluidSlot(List.of(recipe.createFluidOutput())));
        }
        body.append(outputs);

        LytParagraph details = new LytParagraph();
        details.setStyle(DefaultStyles.CRAFTING_RECIPE_TYPE);
        details.appendComponent(Component.translatable(
            "gui.neoecoae.guide.recipe_energy",
            Component.literal(EcoHostFormat.fullNumber(recipe.energy()) + " ")
                .append(Component.literal("AE").withStyle(ChatFormatting.DARK_PURPLE))
        ));
        details.appendBreak();
        String seconds = BigDecimal.valueOf(recipe.processingTicks())
            .divide(BigDecimal.valueOf(20))
            .stripTrailingZeros()
            .toPlainString();
        details.appendComponent(Component.translatable(
            "gui.neoecoae.guide.recipe_time",
            recipe.processingTicks(),
            seconds
        ));

        return LytStandardRecipeBox.builder()
            .icon(icon)
            .title(Component.translatable(titleKey).getString())
            .customBody(body)
            .addBottom(details)
            .build(holder);
    }

    private static LytBlock itemGrid(List<SizedIngredient> ingredients, int columns) {
        LytVBox grid = new LytVBox();
        LytHBox row = null;
        for (int i = 0; i < ingredients.size(); i++) {
            if (i % columns == 0) {
                row = new LytHBox();
                grid.append(row);
            }
            if (row != null) {
                row.append(new ItemSlot(resolveItems(ingredients.get(i))));
            }
        }
        return grid;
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

    private static int cycle(int length) {
        return (int) ((System.currentTimeMillis() / CYCLE_MILLIS) % Math.max(1, length));
    }

    private static final class ItemSlot extends LytBlock implements InteractiveElement {
        private static final int SIZE = 18;
        private final List<ItemStack> stacks;

        private ItemSlot(List<ItemStack> stacks) {
            this.stacks = stacks;
        }

        private ItemStack displayed() {
            return stacks.isEmpty() ? ItemStack.EMPTY : stacks.get(cycle(stacks.size()));
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            return new LytRect(x, y, SIZE, SIZE);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {
        }

        @Override
        public void render(RenderContext context) {
            context.fillIcon(bounds, GuiAssets.SLOT);
            ItemStack stack = displayed();
            if (!stack.isEmpty()) {
                context.renderItem(stack, bounds.x() + 1, bounds.y() + 1, 1, 16, 16);
            }
        }

        @Override
        public Optional<GuideTooltip> getTooltip(float x, float y) {
            ItemStack stack = displayed();
            return stack.isEmpty() ? Optional.empty() : Optional.of(new ItemTooltip(stack));
        }
    }

    private static final class FluidSlot extends LytBlock implements InteractiveElement {
        private static final int SIZE = 18;
        private final List<FluidStack> stacks;

        private FluidSlot(List<FluidStack> stacks) {
            this.stacks = stacks;
        }

        private FluidStack displayed() {
            return stacks.isEmpty() ? FluidStack.EMPTY : stacks.get(cycle(stacks.size()));
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            return new LytRect(x, y, SIZE, SIZE);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {
        }

        @Override
        public void render(RenderContext context) {
            context.fillIcon(bounds, GuiAssets.SLOT);
            FluidStack stack = displayed();
            if (!stack.isEmpty()) {
                context.renderFluid(stack, bounds.x() + 1, bounds.y() + 1, 16, 16);
            }
        }

        @Override
        public Optional<GuideTooltip> getTooltip(float x, float y) {
            FluidStack stack = displayed();
            if (stack.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new TextTooltip(
                stack.getHoverName(),
                Component.literal(EcoHostFormat.fullNumber(stack.getAmount()) + " mB")
                    .withStyle(ChatFormatting.GRAY)
            ));
        }
    }
}
