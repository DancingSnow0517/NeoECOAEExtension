package cn.dancingsnow.neoecoae.integration.jei;

import cn.dancingsnow.neoecoae.client.gui.graph.ECOCraftingGraphScreen;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.gui.handlers.IScreenHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.ingredients.ITypedIngredient;
import java.util.Optional;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.integration.xei.jei.LDLibJEIPlugin;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.integration.jei.categories.CoolingCategory;
import cn.dancingsnow.neoecoae.integration.jei.categories.IntegrationWorkingStationCategory;
import cn.dancingsnow.neoecoae.integration.jei.categories.multiblock.MultiBlockInfoCategory;
import cn.dancingsnow.neoecoae.integration.jei.multiblock.MultiBlockRecipeTransferHandler;
import cn.dancingsnow.neoecoae.integration.common.xei.multiblock.MultiBlockInfoWrapper;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipes;
import cn.dancingsnow.neoecoae.integration.jei.categories.LargeWorkingStationCategory;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import java.util.List;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

@JeiPlugin
public class NeoECOAEJeiPlugin implements IModPlugin {
    @Nullable
    private static volatile IJeiRuntime runtime;
    public static final IRecipeType<LargeWorkstationRecipe> LARGE_WORKING_STATION_TYPE = IRecipeType.create(
        NeoECOAE.id("large_integrated_working_station"), LargeWorkstationRecipe.class);

    public static final IRecipeType<MultiBlockInfoWrapper> MULTIBLOCK_TYPE = NEJeiRecipeType.MULTIBLOCK;

    @Override
    public Identifier getPluginUid() {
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

        CoolingCategory.registerRecipes(registration);
        MultiBlockInfoCategory.registerRecipes(registration);
        IntegrationWorkingStationCategory.registerRecipes(registration);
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
    }

    public static @Nullable IJeiRuntime runtime() { return runtime; }

    public static boolean openLargeWorkstationRecipe(Identifier recipeId, InputConstants.Key key) {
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

    public static void bindIngredient(UIElement element, Supplier<@Nullable AEKey> keySupplier) {
        LDLibJEIPlugin.clickableIngredient(element, () -> ingredient(keySupplier.get()));
    }

    static @Nullable ITypedIngredient<Object> ingredient(@Nullable AEKey key) {
        var jei = runtime();
        if (jei == null || key == null) return null;
        Object stack = switch (key) {
            case AEItemKey item -> item.toStack();
            case AEFluidKey fluid -> fluid.toStack(1);
            default -> null;
        };
        return stack == null ? null : jei.getIngredientManager().createTypedIngredient(stack, false).orElse(null);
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

    private record GraphBounds(int screenWidth, int screenHeight) implements IGuiProperties {
        @Override public Class<ECOCraftingGraphScreen> screenClass() { return ECOCraftingGraphScreen.class; }
        @Override public int guiLeft() { return 0; }
        @Override public int guiTop() { return 0; }
        @Override public int guiXSize() { return screenWidth; }
        @Override public int guiYSize() { return screenHeight; }
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(MultiBlockRecipeTransferHandler.create(), MULTIBLOCK_TYPE);
    }
}
