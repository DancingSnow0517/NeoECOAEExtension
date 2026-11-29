package cn.dancingsnow.neoecoae.integration.modernfix;

/**
 * Whether ModernFix bakes models on demand. Free of ModernFix types, so model code can read it when the
 * mod is absent; it then stays false.
 */
public final class ModernFixDynamicResources {
    private static volatile boolean enabled;

    private ModernFixDynamicResources() {}

    public static boolean isEnabled() {
        return enabled;
    }

    static void setEnabled(boolean value) {
        enabled = value;
    }
}
