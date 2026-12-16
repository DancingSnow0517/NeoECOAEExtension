package cn.dancingsnow.neoecoae.integration.jei;

import appeng.api.stacks.GenericStack;
import appeng.integration.modules.jei.GenericEntryStackHelper;
import cn.dancingsnow.neoecoae.client.gui.graph.ECOCraftingGraphScreen;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.gui.handlers.IScreenHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.ingredients.ITypedIngredient;
import java.util.Optional;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.integration.jei.categories.CoolingCategory;
import cn.dancingsnow.neoecoae.integration.jei.categories.IntegrationWorkingStationCategory;
import cn.dancingsnow.neoecoae.integration.jei.categories.multiblock.MultiBlockInfoCategory;
import cn.dancingsnow.neoecoae.integration.jei.multiblock.MultiBlockRecipeTransferHandler;
import cn.dancingsnow.neoecoae.integration.common.xei.multiblock.MultiBlockInfoWrapper;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipes;
import cn.dancingsnow.neoecoae.integration.jei.categories.LargeWorkingStationCategory;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import appeng.api.stacks.AEKey;
import com.lowdragmc.lowdraglib.jei.ClickableIngredient;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IClickableIngredient;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.Objects;

@JeiPlugin
public class NeoECOAEJeiPlugin implements IModPlugin {
    @Nullable
    private static volatile IJeiRuntime runtime;
    public static final RecipeType<CoolingRecipe> COOLING_TYPE = new RecipeType<>(NeoECOAE.id("cooling"), CoolingRecipe.class);
    public static final RecipeType<IntegratedWorkingStationRecipe> INTEGRATED_WORKING_STATION_TYPE = new RecipeType<>(NeoECOAE.id("integrated_working_station"), IntegratedWorkingStationRecipe.class);
    public static final RecipeType<LargeWorkstationRecipe> LARGE_WORKING_STATION_TYPE = new RecipeType<>(
        NeoECOAE.id("large_integrated_working_station"), LargeWorkstationRecipe.class);

    public static final RecipeType<MultiBlockInfoWrapper> MULTIBLOCK_TYPE = new RecipeType<>(
        NeoECOAE.id("multiblock"),
        MultiBlockInfoWrapper.class
    );

    @Override
    public ResourceLocation getPluginUid() {
        return NeoECOAE.id("jei_plugin");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new CoolingCategory(guiHelper));
        registration.addRecipeCategories(new MultiBlockInfoCategory(guiHelper));
        registration.addRecipeCategories(new IntegrationWorkingStationCategory(guiHelper));
        registration.addRecipeCategories(new LargeWorkingStationCategory(guiHelper));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        // JEI guards startup with a client level. Bind this whole registration to that one world and recipe set.
        var level = Objects.requireNonNull(Minecraft.getInstance().level,
            "JEI recipe registration requires an active client level");
        var recipes = level.getRecipeManager();
        CoolingCategory.registerRecipes(registration, recipes);
        MultiBlockInfoCategory.registerRecipes(registration);
        IntegrationWorkingStationCategory.registerRecipes(registration, recipes);
        registration.addRecipes(LARGE_WORKING_STATION_TYPE, LargeWorkstationRecipes.getAll(level));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        CoolingCategory.registerRecipeCatalysts(registration);
        MultiBlockInfoCategory.registerRecipeCatalysts(registration);
        IntegrationWorkingStationCategory.registerRecipeCatalysts(registration);
        registration.addRecipeCatalysts(LARGE_WORKING_STATION_TYPE,
            NEBlocks.INTEGRATED_WORKING_STATION, NEBlocks.LARGE_INTEGRATED_WORKING_STATION_INTERFACE);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        NeoECOAEJeiPlugin.runtime = runtime;
        var manager = runtime.getRecipeManager();
        manager.createRecipeCategoryLookup().includeHidden().get()
            .forEach(category -> HiddenJeiRecipes.hide(manager, category.getRecipeType()));
    }

    public static @Nullable IJeiRuntime runtime() { return runtime; }

    public static boolean openLargeWorkstationRecipe(ResourceLocation recipeId, InputConstants.Key key) {
        var jei = runtime();
        var level = Minecraft.getInstance().level;
        if (jei == null || level == null || !jei.getKeyMappings().getShowRecipe().isActiveAndMatches(key)) return false;
        var group = LargeWorkstationRecipes.getGroup(level, recipeId);
        if (group == null) return false;
        var representativeId = group.representative().id();
        var manager = jei.getRecipeManager();
        var recipe = manager.createRecipeLookup(LARGE_WORKING_STATION_TYPE).get()
            .filter(candidate -> candidate.id().equals(representativeId)).findFirst().orElse(null);
        if (recipe == null) return false;
        jei.getRecipesGui().showRecipes(manager.getRecipeCategory(LARGE_WORKING_STATION_TYPE), List.of(recipe), List.of());
        return true;
    }

    static @Nullable ITypedIngredient<?> ingredient(@Nullable AEKey key) {
        var jei = runtime();
        if (jei == null || key == null) return null;
        return GenericEntryStackHelper.stackToIngredient(jei.getIngredientManager(), new GenericStack(key, 1));
    }

    public static @Nullable IClickableIngredient<?> clickableIngredient(AEKey key, double mouseX, double mouseY) {
        var typed = ingredient(key);
        return typed == null ? null : new ClickableIngredient<>(typed, (int) mouseX - 8, (int) mouseY - 8, 16, 16);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiScreenHandler(ECOCraftingGraphScreen.class, new IScreenHandler<ECOCraftingGraphScreen>() {
            @Override
            public IGuiProperties apply(ECOCraftingGraphScreen screen) {
                return new GraphBounds(screen.width, screen.height);
            }

            @Override
            public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    IClickableIngredientFactory factory, ECOCraftingGraphScreen screen, double x, double y) {
                var typed = ingredient(screen.getECOStackAt((int) x, (int) y));
                if (typed == null) return Optional.empty();
                return factory.createBuilder(typed).buildWithArea((int) x - 8, (int) y - 8, 16, 16);
            }
        });
    }

    private record GraphBounds(int getScreenWidth, int getScreenHeight) implements IGuiProperties {
        @Override public Class<ECOCraftingGraphScreen> getScreenClass() { return ECOCraftingGraphScreen.class; }
        @Override public int getGuiLeft() { return 0; }
        @Override public int getGuiTop() { return 0; }
        @Override public int getGuiXSize() { return getScreenWidth; }
        @Override public int getGuiYSize() { return getScreenHeight; }
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new MultiBlockRecipeTransferHandler(), MULTIBLOCK_TYPE);
    }

}
