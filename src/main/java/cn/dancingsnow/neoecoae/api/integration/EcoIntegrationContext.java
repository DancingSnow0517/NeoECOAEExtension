package cn.dancingsnow.neoecoae.api.integration;

import java.util.Objects;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/**
 * Runtime registration context handed to active {@link IEcoIntegration} entrypoints.
 */
public record EcoIntegrationContext(
    String targetModId,
    IEventBus modBus,
    ModContainer modContainer
) {
    public EcoIntegrationContext {
        Objects.requireNonNull(targetModId, "targetModId");
        Objects.requireNonNull(modBus, "modBus");
        Objects.requireNonNull(modContainer, "modContainer");
    }

    /** Convenience check for optional sub-integrations (e.g. BiggerAE2 + AppMek/AppFlux). */
    public boolean isModLoaded(String modId) {
        return EcoIntegrationManager.isModLoaded(modId);
    }
}
