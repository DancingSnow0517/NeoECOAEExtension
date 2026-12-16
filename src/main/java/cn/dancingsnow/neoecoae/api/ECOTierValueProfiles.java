package cn.dancingsnow.neoecoae.api;

import cn.dancingsnow.neoecoae.api.extension.ECOExtensionRegistry;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Replaces the numbers of built-in tiers. Register on both logical sides during setup; thread counts are read when
 * threading cores are created. Custom {@link IECOTier} implementations return their own values instead.
 */
public final class ECOTierValueProfiles {
    private static final ECOExtensionRegistry<Provider> REGISTRY = new ECOExtensionRegistry<>();
    private ECOTierValueProfiles() {}

    @FunctionalInterface
    public interface Provider {
        /** Null delegates to the next provider. Must be pure: results are cached until the registry changes. */
        @Nullable ECOTierValues values(ECOTier tier, ECOTierValues defaults);
    }

    public static void register(ResourceLocation id, int priority, Provider provider) {
        REGISTRY.register(id, priority, provider);
    }
    public static boolean unregister(ResourceLocation id) { return REGISTRY.unregister(id); }
    public static long revision() { return REGISTRY.revision(); }

    public static ECOTierValues resolve(ECOTier tier, ECOTierValues defaults) {
        for (var entry : REGISTRY.entries()) {
            ECOTierValues values = entry.extension().values(tier, defaults);
            if (values != null) return values;
        }
        return defaults;
    }
}
