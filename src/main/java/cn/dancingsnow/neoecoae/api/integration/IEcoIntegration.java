package cn.dancingsnow.neoecoae.api.integration;

/**
 * Contract for optional mod integrations annotated with {@link EcoIntegration}.
 *
 * <p>{@link #registerCommon(EcoIntegrationContext)} runs during common mod construction on both
 * physical sides. {@link #registerClient(EcoIntegrationContext)} runs exclusively on the physical
 * client, allowing client-only hooks (models, colors, tooltips, screens) to stay cleanly separated.</p>
 */
public interface IEcoIntegration {
    default void registerCommon(EcoIntegrationContext context) {
    }

    default void registerClient(EcoIntegrationContext context) {
    }
}
