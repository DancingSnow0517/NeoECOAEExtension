package cn.dancingsnow.neoecoae.network;

import cn.dancingsnow.neoecoae.NeoECOAE;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Central registration point for all NeoECOAE {@code CustomPacketPayload} types.
 */
public final class ECONetwork {
    public static final String PROTOCOL_VERSION = "1";

    private ECONetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(NeoECOAE.MOD_ID).versioned(PROTOCOL_VERSION);
        registerPayloads(registrar);
    }

    private static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(
            EcoCraftConfirmSyncPayload.TYPE,
            EcoCraftConfirmSyncPayload.STREAM_CODEC,
            EcoCraftConfirmSyncPayload::handleClient
        );
        registrar.playToClient(
            EcoCraftingStatusSyncPayload.TYPE,
            EcoCraftingStatusSyncPayload.STREAM_CODEC,
            EcoCraftingStatusSyncPayload::handleClient
        );
    }
}
