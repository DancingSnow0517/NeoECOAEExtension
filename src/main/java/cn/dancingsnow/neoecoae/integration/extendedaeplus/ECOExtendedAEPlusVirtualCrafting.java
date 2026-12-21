package cn.dancingsnow.neoecoae.integration.extendedaeplus;

import com.extendedae_plus.compat.PatternProviderLogicVirtualCompatBridge;

/** Resolve the optional interface once, but always read the provider's live upgrade state. */
public final class ECOExtendedAEPlusVirtualCrafting {
    private static final boolean AVAILABLE = hasBridge();

    private ECOExtendedAEPlusVirtualCrafting() {
    }

    public static boolean isEnabled(Object provider) {
        if (!AVAILABLE || !(provider instanceof PatternProviderLogicVirtualCompatBridge bridge)) {
            return false;
        }
        try {
            return bridge.eap$compatIsVirtualCraftingEnabled();
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static boolean hasBridge() {
        try {
            var method = PatternProviderLogicVirtualCompatBridge.class.getMethod("eap$compatIsVirtualCraftingEnabled");
            return method.getReturnType() == boolean.class;
        } catch (NoSuchMethodException | LinkageError unavailable) {
            return false;
        }
    }
}
