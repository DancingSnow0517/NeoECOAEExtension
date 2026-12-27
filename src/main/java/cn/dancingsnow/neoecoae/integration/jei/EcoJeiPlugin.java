package cn.dancingsnow.neoecoae.integration.jei;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.NERecipes;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.integration.xei.EcoClientRecipes;
import cn.dancingsnow.neoecoae.integration.xei.EcoXeiRecipeUIs;
import cn.dancingsnow.neoecoae.integration.xei.multiblock.EcoMultiblockPreviewEntry;
import cn.dancingsnow.neoecoae.integration.xei.multiblock.EcoMultiblockPreviewUI;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeIntegratedWorkingStationRecipe;
import com.lowdragmc.lowdraglib2.integration.xei.jei.ModularUIRecipeCategory;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Optional JEI integration delegating all recipe layouts to shared LDLib2 UIs in {@code integration.xei}.
 */
@JeiPlugin
public final class EcoJeiPlugin implements IModPlugin {
    public static final Identifier UID = NeoECOAE.id("jei_plugin");

    public static final IRecipeHolderType<IntegratedWorkingStationRecipe> INTEGRATED_WORKSTATION_TYPE =
        IRecipeHolderType.create(NeoECOAE.id("integrated_working_station"));
    public static final IRecipeHolderType<LargeIntegratedWorkingStationRecipe> LARGE_WORKSTATION_TYPE =
        IRecipeHolderType.create(NeoECOAE.id("large_integrated_working_station"));
    public static final IRecipeHolderType<CoolingRecipe> COOLING_TYPE =
        IRecipeHolderType.create(NeoECOAE.id("cooling"));
    public static final IRecipeType<EcoMultiblockPreviewEntry> MULTIBLOCK_TYPE =
        IRecipeType.create(NeoECOAE.id("multiblock"), EcoMultiblockPreviewEntry.class);

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
            new IntegratedWorkstationCategory(guiHelper),
            new LargeWorkstationCategory(guiHelper),
            new CoolingCategory(guiHelper),
            new MultiblockCategory(guiHelper)
        );
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(
            INTEGRATED_WORKSTATION_TYPE,
            EcoClientRecipes.byType(NERecipes.INTEGRATED_WORKING_STATION.type().get())
        );
        registration.addRecipes(
            LARGE_WORKSTATION_TYPE,
            EcoClientRecipes.byType(NERecipes.LARGE_INTEGRATED_WORKING_STATION.type().get())
        );
        registration.addRecipes(
            COOLING_TYPE,
            EcoClientRecipes.byType(NERecipes.COOLING.type().get())
        );
        registration.addRecipes(MULTIBLOCK_TYPE, EcoMultiblockPreviewEntry.all());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addCraftingStation(INTEGRATED_WORKSTATION_TYPE, WorkstationContent.INTEGRATED_WORKING_STATION.asStack());
        registration.addCraftingStation(INTEGRATED_WORKSTATION_TYPE, WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.asStack());
        registration.addCraftingStation(LARGE_WORKSTATION_TYPE, WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.asStack());
        registration.addCraftingStation(LARGE_WORKSTATION_TYPE, WorkstationContent.INTEGRATED_WORKING_STATION.asStack());

        registration.addCraftingStation(COOLING_TYPE, CraftingContent.INPUT_HATCH.asStack());
        registration.addCraftingStation(COOLING_TYPE, CraftingContent.CRAFTING_SYSTEM_L4.asStack());
        registration.addCraftingStation(COOLING_TYPE, CraftingContent.CRAFTING_SYSTEM_L6.asStack());
        registration.addCraftingStation(COOLING_TYPE, CraftingContent.CRAFTING_SYSTEM_L9.asStack());
        registration.addCraftingStation(COOLING_TYPE, WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH.asStack());
        registration.addCraftingStation(COOLING_TYPE, WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE.asStack());

        for (EcoMultiblockPreviewEntry entry : EcoMultiblockPreviewEntry.all()) {
            registration.addCraftingStation(MULTIBLOCK_TYPE, new ItemStack(entry.controllerBlock()));
        }
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new EcoMultiblockTransferHandler(), MULTIBLOCK_TYPE);
    }

    private static final class IntegratedWorkstationCategory
        extends ModularUIRecipeCategory<RecipeHolder<IntegratedWorkingStationRecipe>> {
        private final IDrawable icon;

        private IntegratedWorkstationCategory(IGuiHelper guiHelper) {
            super(EcoXeiRecipeUIs.integratedWorkstation());
            this.icon = guiHelper.createDrawableItemStack(WorkstationContent.INTEGRATED_WORKING_STATION.asStack());
        }

        @Override
        public IRecipeType<RecipeHolder<IntegratedWorkingStationRecipe>> getRecipeType() {
            return INTEGRATED_WORKSTATION_TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("category.neoecoae.integrated_working_station");
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return EcoXeiRecipeUIs.WORKSTATION_WIDTH;
        }

        @Override
        public int getHeight() {
            return EcoXeiRecipeUIs.WORKSTATION_HEIGHT;
        }

        @Override
        public boolean needsRecipeBorder() {
            return false;
        }
    }

    private static final class LargeWorkstationCategory
        extends ModularUIRecipeCategory<RecipeHolder<LargeIntegratedWorkingStationRecipe>> {
        private final IDrawable icon;

        private LargeWorkstationCategory(IGuiHelper guiHelper) {
            super(EcoXeiRecipeUIs.largeWorkstation());
            this.icon = guiHelper.createDrawableItemStack(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.asStack());
        }

        @Override
        public IRecipeType<RecipeHolder<LargeIntegratedWorkingStationRecipe>> getRecipeType() {
            return LARGE_WORKSTATION_TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("category.neoecoae.large_integrated_working_station");
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return EcoXeiRecipeUIs.LARGE_WORKSTATION_WIDTH;
        }

        @Override
        public int getHeight() {
            return EcoXeiRecipeUIs.LARGE_WORKSTATION_HEIGHT;
        }

        @Override
        public boolean needsRecipeBorder() {
            return false;
        }
    }

    private static final class CoolingCategory extends ModularUIRecipeCategory<RecipeHolder<CoolingRecipe>> {
        private final IDrawable icon;

        private CoolingCategory(IGuiHelper guiHelper) {
            super(EcoXeiRecipeUIs.cooling());
            this.icon = guiHelper.createDrawableItemStack(new ItemStack(CoreFluids.CRYOTHEUM_SOLUTION.getBucket().get()));
        }

        @Override
        public IRecipeType<RecipeHolder<CoolingRecipe>> getRecipeType() {
            return COOLING_TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("category.neoecoae.cooling");
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return EcoXeiRecipeUIs.COOLING_WIDTH;
        }

        @Override
        public int getHeight() {
            return EcoXeiRecipeUIs.COOLING_HEIGHT;
        }

        @Override
        public boolean needsRecipeBorder() {
            return false;
        }
    }

    private static final class MultiblockCategory extends ModularUIRecipeCategory<EcoMultiblockPreviewEntry> {
        private final IDrawable icon;

        private MultiblockCategory(IGuiHelper guiHelper) {
            super(EcoMultiblockPreviewUI.provider());
            this.icon = guiHelper.createDrawableItemStack(ComputationContent.COMPUTATION_SYSTEM_L4.asStack());
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, EcoMultiblockPreviewEntry recipe, IFocusGroup focuses) {
            super.setRecipe(builder, recipe, focuses);
            var selection = EcoMultiblockPreviewUI.currentSelection(recipe);
            builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT)
                .add(recipe.controllerBlock())
                .add(recipe.namedPaperOutput(selection.repeats(), selection.smartCooling()));
            var spec = recipe.spec(recipe.hasSmartCoolingVariant());
            var materials = recipe.requiredMaterials(spec.maxRepeats(), recipe.hasSmartCoolingVariant());
            if (materials.size() > 10) {
                var hidden = builder.addInvisibleIngredients(RecipeIngredientRole.INPUT);
                for (int i = 10; i < materials.size(); i++) {
                    hidden.add(materials.get(i).item());
                }
            }
        }

        @Override
        public IRecipeType<EcoMultiblockPreviewEntry> getRecipeType() {
            return MULTIBLOCK_TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("category.neoecoae.multiblock");
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return EcoMultiblockPreviewUI.DEFAULT_WIDTH;
        }

        @Override
        public int getHeight() {
            return EcoMultiblockPreviewUI.DEFAULT_HEIGHT;
        }

        @Override
        public boolean needsRecipeBorder() {
            return false;
        }
    }
}
