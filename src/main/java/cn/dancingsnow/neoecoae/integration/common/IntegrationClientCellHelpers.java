package cn.dancingsnow.neoecoae.integration.common;

import cn.dancingsnow.neoecoae.api.client.EcoCellModels;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InitializeClientRegistriesEvent;

/**
 * Client-only registration utilities for optional storage-cell integrations.
 * Must only be referenced from {@link cn.dancingsnow.neoecoae.api.integration.IEcoIntegration#registerClient}.
 */
public final class IntegrationClientCellHelpers {
    private IntegrationClientCellHelpers() {
    }

    /**
     * Registers 3D drive-bay block models for integration cell items during
     * {@link InitializeClientRegistriesEvent}.
     */
    public static void registerDriveModels(IEventBus modBus, Map<Identifier, Identifier> itemIdToModel) {
        if (itemIdToModel.isEmpty()) {
            return;
        }
        Map<Identifier, Identifier> copy = Map.copyOf(itemIdToModel);
        modBus.addListener((InitializeClientRegistriesEvent event) -> copy.forEach((itemId, modelId) ->
            BuiltInRegistries.ITEM.getOptional(itemId).ifPresent(item -> EcoCellModels.register(item, modelId))
        ));
    }
}
