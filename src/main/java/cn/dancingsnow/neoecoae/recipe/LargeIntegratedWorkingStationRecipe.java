package cn.dancingsnow.neoecoae.recipe;

import cn.dancingsnow.neoecoae.content.NERecipes;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Multiblock-only workstation recipe (up to 12 item inputs + optional fluid).
 * Kept in its own {@link RecipeType} so large-only recipes never appear in the standalone workstation.
 */
public record LargeIntegratedWorkingStationRecipe(
    IntegratedWorkingStationRecipe spec
) implements Recipe<IntegratedWorkingStationRecipe.Input> {

    public static final int MAX_ITEM_INPUTS = 12;

    public static final MapCodec<LargeIntegratedWorkingStationRecipe> CODEC =
        IntegratedWorkingStationRecipe.createCodec(MAX_ITEM_INPUTS)
            .xmap(LargeIntegratedWorkingStationRecipe::new, LargeIntegratedWorkingStationRecipe::spec);

    public static final StreamCodec<RegistryFriendlyByteBuf, LargeIntegratedWorkingStationRecipe> STREAM_CODEC =
        IntegratedWorkingStationRecipe.createStreamCodec(MAX_ITEM_INPUTS)
            .map(LargeIntegratedWorkingStationRecipe::new, LargeIntegratedWorkingStationRecipe::spec);

    @Override
    public boolean matches(IntegratedWorkingStationRecipe.Input input, Level level) {
        return spec.matches(input, level);
    }

    @Override
    public ItemStack assemble(IntegratedWorkingStationRecipe.Input input) {
        return spec.assemble(input);
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public RecipeSerializer<? extends Recipe<IntegratedWorkingStationRecipe.Input>> getSerializer() {
        return NERecipes.LARGE_INTEGRATED_WORKING_STATION.serializer().get();
    }

    @Override
    public RecipeType<? extends Recipe<IntegratedWorkingStationRecipe.Input>> getType() {
        return NERecipes.LARGE_INTEGRATED_WORKING_STATION.type().get();
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }
}
