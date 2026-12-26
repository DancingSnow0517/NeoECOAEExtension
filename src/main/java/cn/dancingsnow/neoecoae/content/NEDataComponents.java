package cn.dancingsnow.neoecoae.content;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.api.component.AutoExportSides;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.minecraft.core.component.DataComponentType;

/**
 * Custom DataComponents registered via {@code NERegistrum.dataComponent(...)}.
 */
public final class NEDataComponents {
    public static final RegistryEntry<DataComponentType<?>, DataComponentType<AutoExportSides>> AUTO_EXPORT_SIDES =
        REGISTRUM.dataComponent("auto_export_sides", AutoExportSides.class)
            .persistent(AutoExportSides.CODEC)
            .networkSynchronized(AutoExportSides.STREAM_CODEC)
            .register();

    private NEDataComponents() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }
}
