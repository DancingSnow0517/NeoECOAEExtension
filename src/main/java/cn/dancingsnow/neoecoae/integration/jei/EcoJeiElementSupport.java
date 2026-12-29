package cn.dancingsnow.neoecoae.integration.jei;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.integration.xei.jei.LDLibJEIPlugin;
import java.util.function.Supplier;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * JEI-specific {@link UIElement} clickable-ingredient wiring so hovering custom ECO cards
 * supports JEI bookmarks ({@code A}), recipes ({@code R}), and uses ({@code U}) for items,
 * fluids, and wrapped AE2 keys.
 */
public final class EcoJeiElementSupport {
    private EcoJeiElementSupport() {
    }

    public static void bindClickableKey(UIElement element, Supplier<@Nullable AEKey> keySupplier) {
        LDLibJEIPlugin.clickableIngredient(element, () -> toTypedIngredient(keySupplier.get()));
    }

    public static void bindClickableItem(UIElement element, Supplier<ItemStack> stackSupplier) {
        LDLibJEIPlugin.clickableIngredient(element, () -> {
            ItemStack stack = stackSupplier.get();
            if (stack == null || stack.isEmpty()) {
                return null;
            }
            return LDLibJEIPlugin.createTypedIngredient(VanillaTypes.ITEM_STACK, stack).orElse(null);
        });
    }

    private static @Nullable ITypedIngredient<?> toTypedIngredient(@Nullable AEKey key) {
        if (key == null) {
            return null;
        }
        if (key instanceof AEItemKey itemKey) {
            return LDLibJEIPlugin.createTypedIngredient(VanillaTypes.ITEM_STACK, itemKey.toStack(1)).orElse(null);
        }
        if (key instanceof AEFluidKey fluidKey) {
            return LDLibJEIPlugin.createTypedIngredient(NeoForgeTypes.FLUID_STACK, fluidKey.toStack(1000)).orElse(null);
        }
        ItemStack wrapped = key.wrapForDisplayOrFilter();
        if (!wrapped.isEmpty()) {
            return LDLibJEIPlugin.createTypedIngredient(VanillaTypes.ITEM_STACK, wrapped).orElse(null);
        }
        return null;
    }
}
