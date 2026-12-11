package cn.dancingsnow.neoecoae.integration.modernfix;

import org.embeddedt.modernfix.api.entrypoint.ModernFixClientIntegration;

/**
 * Registered as {@code client_entrypoint} under {@code modernfix:integration} in neoforge.mods.toml.
 * ModernFix alone loads this class, while it constructs its client mod, before the first model bake.
 */
public final class NEModernFixClientIntegration implements ModernFixClientIntegration {
    @Override
    public void onDynamicResourcesStatusChange(boolean enabled) {
        ModernFixDynamicResources.setEnabled(enabled);
    }
}
