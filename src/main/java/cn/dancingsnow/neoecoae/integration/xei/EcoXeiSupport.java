package cn.dancingsnow.neoecoae.integration.xei;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.integration.jei.EcoJeiElementSupport;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Shared XEI bridge for custom LDLib2 {@link UIElement}s without creating hard runtime
 * dependencies on JEI (or future EMI/REI integrations).
 */
public final class EcoXeiSupport {
    private EcoXeiSupport() {
    }

    /**
     * Exposes a hovered {@link AEKey} (item, fluid, or generic stack) to installed XEI overlays
     * for bookmarking ({@code A}), recipe lookup ({@code R}), and usage lookup ({@code U}).
     */
    public static void bindClickableKey(UIElement element, Supplier<@Nullable AEKey> keySupplier) {
        if (LDLib2.isClient() && LDLib2.isJeiLoaded()) {
            EcoJeiElementSupport.bindClickableKey(element, keySupplier);
        }
    }

    public static void bindClickableItem(UIElement element, Supplier<ItemStack> stackSupplier) {
        if (LDLib2.isClient() && LDLib2.isJeiLoaded()) {
            EcoJeiElementSupport.bindClickableItem(element, stackSupplier);
        }
    }
}
