package cn.dancingsnow.neoecoae.content;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.content.core.CoreItems;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.minecraft.world.item.CreativeModeTab;

/**
 * Default creative mode tab for NeoECOAE items and blocks.
 */
public final class NECreativeTabs {
    public static final RegistryEntry<CreativeModeTab, CreativeModeTab> MAIN = REGISTRUM
        .defaultCreativeTab("main", builder -> builder.icon(CoreItems.ENERGIZED_CRYSTAL::asStack))
        .register();

    static {
        REGISTRUM.defaultCreativeTab(MAIN);
    }

    private NECreativeTabs() {
    }

    public static void init() {
        // Triggers static Registrum registration and default tab selection.
    }
}
