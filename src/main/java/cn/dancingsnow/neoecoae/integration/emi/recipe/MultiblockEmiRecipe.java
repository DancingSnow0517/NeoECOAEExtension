package cn.dancingsnow.neoecoae.integration.emi.recipe;

import cn.dancingsnow.neoecoae.integration.emi.NeoECOAEEmiPlugin;
import cn.dancingsnow.neoecoae.integration.common.xei.multiblock.MultiBlockInfoWrapper;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.placement.RequiredItem;
import cn.dancingsnow.neoecoae.platform.ui.runtime.integration.xei.emi.ModularUIEMIRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class MultiblockEmiRecipe extends ModularUIEMIRecipe {
    private final MultiBlockDefinition definition;
    private final RecipeState recipeState;

    public MultiblockEmiRecipe(MultiBlockDefinition definition) {
        this(definition, new RecipeState());
    }

    private MultiblockEmiRecipe(MultiBlockDefinition definition, RecipeState recipeState) {
        super(recipe -> {
            var preview = new MultiBlockInfoWrapper(
                definition, recipe.getDisplayWidth(), recipe.getDisplayHeight(),
                recipeState::setExpand, recipeState::setRequiredItems);
            if (recipeState.preview != null) {
                preview.setSmartCooling(recipeState.preview.isSmartCooling());
            }
            recipeState.preview = preview;
            return preview.createModularUI();
        });
        this.definition = definition;
        this.recipeState = recipeState;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        List<RequiredItem> items = recipeState.requiredItems;
        if (items == null) items = definition.getRequiredItems(recipeState.expand);
        return items.stream()
            .filter(requiredItem -> !requiredItem.isEmpty())
            .map(requiredItem -> (EmiIngredient) EmiStack.of(requiredItem.stackWithCount()))
            .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return NeoECOAEEmiPlugin.MULTIBLOCK;
    }

    @Override
    public @Nullable ResourceLocation getId() {
        return definition.getOwner().unwrapKey().map(key -> key.location().withPrefix("/")).orElse(null);
    }

    @Override
    public int getDisplayWidth() {
        return MultiBlockInfoWrapper.DEFAULT_WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return MultiBlockInfoWrapper.DEFAULT_HEIGHT;
    }

    private static final class RecipeState {
        private MultiBlockInfoWrapper preview;
        private int expand = 1;
        private List<RequiredItem> requiredItems;

        private void setExpand(int expand) {
            this.expand = expand;
        }

        private void setRequiredItems(List<RequiredItem> requiredItems) {
            this.requiredItems = requiredItems;
        }
    }
}
