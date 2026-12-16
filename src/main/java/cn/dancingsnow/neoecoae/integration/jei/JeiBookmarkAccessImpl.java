package cn.dancingsnow.neoecoae.integration.jei;

import appeng.integration.modules.jei.GenericEntryStackHelper;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.stacks.AEKey;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.forge.ForgeTypes;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Small client-side bridge for the JEI bookmark list (the list itself is not exposed by JEI's public API). */
final class JeiBookmarkAccessImpl {
    private JeiBookmarkAccessImpl() {}

    public static boolean isAvailable() {
        return NeoECOAEJeiPlugin.runtime() != null;
    }

    public static List<AEKey> bookmarkedKeys() {
        try {
            var runtime = NeoECOAEJeiPlugin.runtime();
            if (runtime == null) return List.of();
            Object overlay = runtime.getBookmarkOverlay();
            Field listField = overlay.getClass().getDeclaredField("bookmarkList");
            listField.setAccessible(true);
            Object list = listField.get(overlay);
            Method elements = list.getClass().getMethod("getElements");
            List<?> result = (List<?>) elements.invoke(list);
            return result.stream().map(JeiBookmarkAccessImpl::elementKey).filter(java.util.Objects::nonNull).distinct()
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to read JEI bookmarks", failure);
            return List.of();
        }
    }

    public static void addMissingToBookmarks(List<? extends AEKey> keys) {
        try {
            var runtime = NeoECOAEJeiPlugin.runtime();
            if (runtime == null) return;
            Object overlay = runtime.getBookmarkOverlay();
            Field listField = overlay.getClass().getDeclaredField("bookmarkList");
            listField.setAccessible(true);
            Object list = listField.get(overlay);
            // Both JEI 15 APIs notify the overlay and save the bookmark file.
            // Later releases renamed this operation while retaining the typed-ingredient overload.
            Method add;
            try {
                add = list.getClass().getMethod("addIngredientBookmark", ITypedIngredient.class);
            } catch (NoSuchMethodException renamed) {
                add = list.getClass().getMethod("add", ITypedIngredient.class);
            }
            for (AEKey key : keys) {
                var typed = NeoECOAEJeiPlugin.ingredient(key);
                if (typed != null) add.invoke(list, typed);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to save missing ingredients to JEI bookmarks", failure);
        }
    }

    private static AEKey elementKey(Object element) {
        try {
            Object typed = element.getClass().getMethod("getTypedIngredient").invoke(element);
            return ingredientKey((ITypedIngredient<?>) typed);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    static AEKey ingredientKey(ITypedIngredient<?> ingredient) {
        var item = ingredient.getIngredient(VanillaTypes.ITEM_STACK);
        if (item.isPresent()) {
            var stack = ECOKeyFactory.fromItemStack(item.get());
            return stack == null ? null : stack.what();
        }
        var fluid = ingredient.getIngredient(ForgeTypes.FLUID_STACK);
        if (fluid.isPresent()) {
            var stack = ECOKeyFactory.fromFluidStack(fluid.get());
            return stack == null ? null : stack.what();
        }

        var stack = GenericEntryStackHelper.ingredientToStack(ingredient);
        return stack == null ? null : stack.what();
    }
}
