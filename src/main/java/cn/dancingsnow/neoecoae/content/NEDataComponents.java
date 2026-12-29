package cn.dancingsnow.neoecoae.content;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.api.component.AutoExportSides;
import cn.dancingsnow.neoecoae.integration.common.EcoUnboundedCellContents;
import com.mojang.serialization.Codec;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;

/**
 * Custom DataComponents registered via {@code NERegistrum.dataComponent(...)}.
 */
public final class NEDataComponents {
    public static final RegistryEntry<DataComponentType<?>, DataComponentType<AutoExportSides>> AUTO_EXPORT_SIDES =
        REGISTRUM.dataComponent("auto_export_sides", AutoExportSides.class)
            .persistent(AutoExportSides.CODEC)
            .networkSynchronized(AutoExportSides.STREAM_CODEC)
            .register();

    public static final RegistryEntry<DataComponentType<?>, DataComponentType<Integer>> CELL_PRIORITY =
        REGISTRUM.dataComponent("cell_priority", Integer.class)
            .persistent(Codec.INT)
            .networkSynchronized(ByteBufCodecs.VAR_INT)
            .register();

    public static final RegistryEntry<DataComponentType<?>, DataComponentType<EcoUnboundedCellContents>> UNBOUNDED_CELL_CONTENTS =
        REGISTRUM.dataComponent("unbounded_cell_contents", EcoUnboundedCellContents.class)
            .persistent(EcoUnboundedCellContents.CODEC)
            .networkSynchronized(EcoUnboundedCellContents.STREAM_CODEC)
            .register();

    private NEDataComponents() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }
}
