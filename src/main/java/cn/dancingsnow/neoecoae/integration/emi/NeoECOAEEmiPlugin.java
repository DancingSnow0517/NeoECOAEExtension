package cn.dancingsnow.neoecoae.integration.emi;

import cn.dancingsnow.neoecoae.client.gui.ECOModularContainerScreen;
import dev.emi.emi.registry.EmiStackProviders;
import dev.emi.emi.screen.EmiScreenBase;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.config.EmiConfig;
import net.minecraft.client.gui.screens.Screen;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import mekanism.client.recipe_viewer.emi.ChemicalEmiStack;
import net.neoforged.fml.ModList;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.all.NERecipeTypes;
import cn.dancingsnow.neoecoae.integration.emi.recipe.CoolingEmiRecipe;
import cn.dancingsnow.neoecoae.integration.emi.recipe.IntegrationWorkingStationEmiRecipe;
import cn.dancingsnow.neoecoae.integration.emi.recipe.MultiblockEmiRecipe;
import cn.dancingsnow.neoecoae.client.gui.crafting.ECOCraftConfirmScreen;
import cn.dancingsnow.neoecoae.client.gui.graph.ECOCraftingGraphScreen;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.integration.xei.emi.LDLibEMIPlugin;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import net.minecraft.client.Minecraft;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.api.neoforge.NeoForgeEmiStack;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

@EmiEntrypoint
public class NeoECOAEEmiPlugin implements EmiPlugin {

    public static final EmiRecipeCategory MULTIBLOCK = new EmiRecipeCategory(NeoECOAE.id("multiblock"), EmiStack.of(NEBlocks.STORAGE_SYSTEM_L4));
    public static final EmiRecipeCategory INTEGRATED_WORKING_STATION = new EmiRecipeCategory(NeoECOAE.id("integrated_working_station"), EmiStack.of(NEBlocks.INTEGRATED_WORKING_STATION));
    public static final EmiRecipeCategory COOLING = new EmiRecipeCategory(NeoECOAE.id("cooling"), EmiStack.of(NEBlocks.CRAFTING_SYSTEM_L9));
    public static final EmiRecipeCategory LARGE_WORKING_STATION = new EmiRecipeCategory(
        NeoECOAE.id("large_integrated_working_station"), EmiStack.of(NEBlocks.INTEGRATED_WORKING_STATION));

    @Override
    public void register(EmiRegistry registry) {
        // ECO's planner/report and graph screens draw AE keys directly on a canvas rather than in
        // vanilla slots. Expose those custom hit regions so EMI's recipe and usage actions work there.
        registry.addStackProvider(ECOCraftConfirmScreen.class,
            (screen, x, y) -> Ingredients.interaction(screen.getECOStackAt(x, y)));
        registry.addStackProvider(ECOCraftingGraphScreen.class,
            (screen, x, y) -> Ingredients.interaction(screen.getECOStackAt(x, y)));

        // multiblock
        registry.addCategory(MULTIBLOCK);
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.STORAGE_SYSTEM_L4));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.STORAGE_SYSTEM_L6));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.STORAGE_SYSTEM_L9));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.CRAFTING_SYSTEM_L4));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.CRAFTING_SYSTEM_L6));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.CRAFTING_SYSTEM_L9));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.COMPUTATION_SYSTEM_L4));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.COMPUTATION_SYSTEM_L6));
        registry.addWorkstation(MULTIBLOCK, EmiStack.of(NEBlocks.COMPUTATION_SYSTEM_L9));

        for (MultiBlockDefinition definition : NEMultiBlocks.DEFINITIONS) {
            registry.addRecipe(new MultiblockEmiRecipe(definition));
        }

        // integrated working station
        registry.addCategory(INTEGRATED_WORKING_STATION);
        registry.addWorkstation(INTEGRATED_WORKING_STATION, EmiStack.of(NEBlocks.INTEGRATED_WORKING_STATION));
        for (RecipeHolder<IntegratedWorkingStationRecipe> holder : registry.getRecipeManager().getAllRecipesFor(NERecipeTypes.INTEGRATED_WORKING_STATION.get())) {
            registry.addRecipe(new IntegrationWorkingStationEmiRecipe(holder));
        }

        // large integrated working station
        registry.addCategory(LARGE_WORKING_STATION);
        registry.addWorkstation(LARGE_WORKING_STATION, EmiStack.of(NEBlocks.INTEGRATED_WORKING_STATION));
        registry.addWorkstation(LARGE_WORKING_STATION, EmiStack.of(NEBlocks.LARGE_INTEGRATED_WORKING_STATION_INTERFACE));
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (var recipe : LargeWorkstationRecipes.getAll(registry.getRecipeManager(), level.registryAccess())) {
                registry.addRecipe(new IntegrationWorkingStationEmiRecipe(recipe));
            }
        }

        // cooling
        registry.addCategory(COOLING);
        registry.addWorkstation(COOLING, EmiStack.of(NEBlocks.CRAFTING_SYSTEM_L4));
        registry.addWorkstation(COOLING, EmiStack.of(NEBlocks.CRAFTING_SYSTEM_L6));
        registry.addWorkstation(COOLING, EmiStack.of(NEBlocks.CRAFTING_SYSTEM_L9));
        for (RecipeHolder<CoolingRecipe> holder : registry.getRecipeManager().getAllRecipesFor(NERecipeTypes.COOLING.get())) {
            registry.addRecipe(new CoolingEmiRecipe(holder));
        }
    }

    public static EmiIngredient of(@NotNull SizedIngredient ingredient) {
        return EmiIngredient.of(ingredient.ingredient(), ingredient.count());
    }

    public static EmiIngredient of(@NotNull SizedFluidIngredient ingredient) {
        List<EmiStack> list = Arrays.stream(ingredient.getFluids()).map(stack -> EmiStack.of(stack.getFluid())).toList();
        return EmiIngredient.of(list, ingredient.amount());
    }

    /** Hover conversion can load independently of the recipe categories and their registered blocks. */
    public static final class Ingredients {
        private Ingredients() {}

        // EMI 1.1.22 skips keyboard handling for plain screens and containers without slots.
        public static boolean handleKey(Screen screen, int key, int scanCode) {
            if (!(screen instanceof ECOCraftingGraphScreen || screen instanceof ECOCraftConfirmScreen
                || screen instanceof ECOModularContainerScreen)) return false;
            if (!EmiScreenBase.getCurrent().isEmpty() || EmiScreenManager.isDisabled()) return false;
            if (!EmiConfig.viewRecipes.matchesKey(key, scanCode) && !EmiConfig.viewUses.matchesKey(key, scanCode)
                && !EmiConfig.favorite.matchesKey(key, scanCode)) return false;
            var minecraft = Minecraft.getInstance();
            var window = minecraft.getWindow();
            int x = (int) (minecraft.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
            int y = (int) (minecraft.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
            var hovered = EmiStackProviders.getStackAt(screen, x, y, true);
            return !hovered.isEmpty() && EmiScreenManager.stackInteraction(hovered, bind -> bind.matchesKey(key, scanCode));
        }

        public static void bind(UIElement element, Supplier<@Nullable AEKey> keySupplier) {
            LDLibEMIPlugin.stackProvider(element, () -> interaction(keySupplier.get()));
        }

        private static EmiStackInteraction interaction(@Nullable AEKey key) {
            var stack = stack(key);
            return stack.isEmpty() ? EmiStackInteraction.EMPTY : new EmiStackInteraction(stack, null, false);
        }

        static EmiStack stack(@Nullable AEKey key) {
            if (key instanceof AEItemKey item) return EmiStack.of(item.toStack());
            if (key instanceof AEFluidKey fluid) return NeoForgeEmiStack.of(fluid.toStack(1));
            if (key != null && ModList.get().isLoaded("appmek")) return Chemicals.stack(key);
            return EmiStack.EMPTY;
        }

        private static final class Chemicals {
            static EmiStack stack(AEKey key) {
                return key instanceof MekanismKey chemical
                    ? new ChemicalEmiStack(chemical.withAmount(1)) : EmiStack.EMPTY;
            }
        }
    }
}
