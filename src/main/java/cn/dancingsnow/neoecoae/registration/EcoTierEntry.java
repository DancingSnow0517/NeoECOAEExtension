package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Typed {@link RegistryEntry} for {@link EcoTierSpec} entries registered into {@code neoecoae:eco_tier}.
 */
public final class EcoTierEntry extends RegistryEntry<EcoTierSpec, EcoTierSpec> {
    public EcoTierEntry(AbstractRegistrum<?> owner, DeferredHolder<EcoTierSpec, EcoTierSpec> delegate) {
        super(owner, delegate);
    }

    public boolean supportsFeature(EcoFeature feature) {
        return get().supportsFeature(feature);
    }

    public boolean supportsComponentTier(EcoTierEntry componentTier) {
        return get().supportsComponentTier(componentTier.get());
    }
}
