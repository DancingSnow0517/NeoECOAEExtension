package cn.dancingsnow.neoecoae.recipe;

import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.NeoECOAE;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/** Module rights remain restricted to the existing Forge integration families. */
final class LargeWorkstationRecipeSources {
    private static final ResourceLocation REACTION = new ResourceLocation("advanced_ae", "reaction");

    private LargeWorkstationRecipeSources() {}

    static LargeWorkstationRecipeGroup.Variant direct(LargeWorkstationRecipe recipe) {
        var module = LargeWorkstationModule.fromSourceType(recipe.sourceType());
        return new LargeWorkstationRecipeGroup.Variant(recipe, recipe.id(), recipe.sourceType(),
            module == LargeWorkstationModule.REGULAR ? Set.of() : Set.of(module), module == LargeWorkstationModule.REGULAR, false);
    }

    static @Nullable LargeWorkstationRecipeGroup.Variant borrowed(RecipeManager manager, LargeWorkstationRecipe source) {
        if (!source.sourceType().equals(REACTION) || !ModList.get().isLoaded("ae2lt")) return null;
        return Lightning.borrow(manager, source);
    }

    private static final class Lightning {
        private static final ResourceLocation OVERLOAD = new ResourceLocation("ae2lt", "overload_processing");

        static @Nullable LargeWorkstationRecipeGroup.Variant borrow(RecipeManager manager, LargeWorkstationRecipe source) {
            // The 1.20.1 factory validates the exact reaction class, slots and outputs. Query its
            // public catalog by the original ID; do not import unrelated factory recipes.
            var factory = com.moakiee.ae2lt.machine.overloadfactory.recipe.OverloadProcessingRecipeCatalog
                .find(manager, source.id()).orElse(null);
            if (factory == null) return null;
            var id = NeoECOAE.id("workstation_borrowed/ae2lt/" + source.id().getNamespace() + "/" + source.id().getPath());
            var lightning = new GenericStack(com.moakiee.ae2lt.me.key.LightningKey.of(factory.lightningTier()), factory.lightningCost());
            // The direct AAE view retains the Forge fluid predicate, not merely its example stack.
            var recipe = new LargeWorkstationRecipe(id, source.display(), 0, List.of(lightning), OVERLOAD)
                .processing(LightningWorkstationTiming.ticks(OVERLOAD.toString(), factory.totalEnergy()), factory.totalEnergy(), false);
            return new LargeWorkstationRecipeGroup.Variant(recipe, source.id(), source.sourceType(),
                Set.of(LargeWorkstationModule.LIGHTNING_TECH), false, true);
        }
    }
}
