package cn.dancingsnow.neoecoae.api.registry;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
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

    private NERegistries() {
    }

    public static void onNewRegistry(NewRegistryEvent event) {
        event.register(ECO_TIER);
    }

    public static final class Keys {
        public static final ResourceKey<Registry<EcoTierSpec>> ECO_TIER =
            ResourceKey.createRegistryKey(NeoECOAE.id("eco_tier"));

        private Keys() {
        }
    }
}
