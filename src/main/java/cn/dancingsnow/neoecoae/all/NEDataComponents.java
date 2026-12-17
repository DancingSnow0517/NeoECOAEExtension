package cn.dancingsnow.neoecoae.all;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.components.AutoExportSides;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class NEDataComponents {
    private static final DeferredRegister.DataComponents DATA_COMPONENT_TYPES =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, NeoECOAE.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AutoExportSides>> AUTO_EXPORT_SIDES =
        DATA_COMPONENT_TYPES.registerComponentType("auto_export_sides",
            builder -> builder.networkSynchronized(AutoExportSides.STREAM_CODEC).persistent(AutoExportSides.CODEC));

    public static void register(IEventBus eventBus) {
        DATA_COMPONENT_TYPES.register(eventBus);
    }
}
