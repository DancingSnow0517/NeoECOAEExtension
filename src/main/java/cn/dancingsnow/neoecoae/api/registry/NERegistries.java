package cn.dancingsnow.neoecoae.api.registry;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;

/**
 * Native NeoForge game registries owned by NeoECOAE.
 *
 * <p>Addons extend NeoECOAE by registering entries into these standard registries using
 * {@code DeferredRegister} rather than ad-hoc static callback maps.
 */
public final class NERegistries {
    public static final Registry<EcoTierSpec> ECO_TIER =
        new RegistryBuilder<>(Keys.ECO_TIER)
            .sync(true)
            .create();

    public static final Registry<WorkstationModule> WORKSTATION_MODULE =
        new RegistryBuilder<>(Keys.WORKSTATION_MODULE)
            .sync(true)
            .create();

    public static final Registry<EcoCellType> ECO_CELL_TYPE =
        new RegistryBuilder<>(Keys.ECO_CELL_TYPE)
            .sync(true)
            .create();

    private NERegistries() {
    }

    public static void onNewRegistry(NewRegistryEvent event) {
        event.register(ECO_TIER);
        event.register(WORKSTATION_MODULE);
        event.register(ECO_CELL_TYPE);
    }

    public static final class Keys {
        public static final ResourceKey<Registry<EcoTierSpec>> ECO_TIER =
            ResourceKey.createRegistryKey(NeoECOAE.id("eco_tier"));

        public static final ResourceKey<Registry<WorkstationModule>> WORKSTATION_MODULE =
            ResourceKey.createRegistryKey(NeoECOAE.id("workstation_module"));

        public static final ResourceKey<Registry<EcoCellType>> ECO_CELL_TYPE =
            ResourceKey.createRegistryKey(NeoECOAE.id("eco_cell_type"));

        private Keys() {
        }
    }
}
