package cn.dancingsnow.neoecoae.api.workstation;

import cn.dancingsnow.neoecoae.recipe.LargeWorkstationModule;
import cn.dancingsnow.neoecoae.api.extension.ECOExtensionRegistry;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipe;
import java.util.Objects;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.Nullable;

/** Adapts complete external recipe contracts, including energy and extra resource costs. */
public final class ECOWorkstationRecipeAdapters {
    private static final ECOExtensionRegistry<Registration> REGISTRY = new ECOExtensionRegistry<>();
    private ECOWorkstationRecipeAdapters() {}
    @FunctionalInterface public interface Adapter {
        LargeWorkstationRecipe adapt(Recipe<?> recipe, RegistryAccess registries);
    }
    private record Registration(ResourceLocation sourceType, Adapter adapter) {}
    public static void register(ResourceLocation id, int priority, ResourceLocation sourceType, Adapter adapter) {
        if (!LargeWorkstationModule.supportsAddonSource(sourceType)) {
            throw new IllegalArgumentException("Unsupported Forge workstation source " + sourceType);
        }
        REGISTRY.register(id, priority, new Registration(Objects.requireNonNull(sourceType), Objects.requireNonNull(adapter)));
    }
    public static boolean unregister(ResourceLocation id) { return REGISTRY.unregister(id); }
    public static long revision() { return REGISTRY.revision(); }
    @Nullable public static LargeWorkstationRecipe adapt(ResourceLocation sourceType, Recipe<?> recipe,
                                                        RegistryAccess registries) {
        for (var entry : REGISTRY.entries()) {
            if (!entry.extension().sourceType().equals(sourceType)) continue;
            var result = Objects.requireNonNull(entry.extension().adapter().adapt(recipe, registries), "Adapted recipe");
            if (!recipe.getId().equals(result.id()) || !sourceType.equals(result.sourceType()))
                throw new IllegalArgumentException("Adapter changed recipe identity or source type: " + recipe.getId());
            return result;
        }
        return null;
    }
}
