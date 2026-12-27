package cn.dancingsnow.neoecoae.api.computation;

import appeng.menu.me.crafting.CraftingStatusMenu;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Mixin-injected accessor carrying ECO CPU ownership and tier badge overlay texture on AE2's
 * {@link CraftingStatusMenu.CraftingCpuListEntry}.
 */
public interface EcoCraftingCpuEntryAccess {
    boolean neoecoae$isEcoCpu();

    void neoecoae$setEcoCpu(boolean ecoCpu);

    @Nullable Identifier neoecoae$getOverlay();

    void neoecoae$setOverlay(@Nullable Identifier overlay);

    static EcoCraftingCpuEntryAccess of(CraftingStatusMenu.CraftingCpuListEntry entry) {
        return (EcoCraftingCpuEntryAccess) (Object) entry;
    }

    static boolean isEcoCpu(Object entry) {
        return entry instanceof EcoCraftingCpuEntryAccess access && access.neoecoae$isEcoCpu();
    }
}
