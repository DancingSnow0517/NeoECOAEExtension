package cn.dancingsnow.neoecoae.content;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmMenu;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftingStatusMenu;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom {@link MenuType} registrations backed by LDLib2 {@link ModularUIContainerMenu}.
 */
public final class NEMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(Registries.MENU, NeoECOAE.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<ModularUIContainerMenu>> CRAFT_CONFIRM =
        MENUS.register("craft_confirm", () -> IMenuTypeExtension.create(EcoCraftConfirmMenu::createClient));

    public static final DeferredHolder<MenuType<?>, MenuType<ModularUIContainerMenu>> CRAFTING_STATUS =
        MENUS.register("crafting_status", () -> IMenuTypeExtension.create(EcoCraftingStatusMenu::createClient));

    private NEMenus() {
    }

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }
}
