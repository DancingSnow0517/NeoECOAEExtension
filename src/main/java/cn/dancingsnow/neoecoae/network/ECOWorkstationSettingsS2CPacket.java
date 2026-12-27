package cn.dancingsnow.neoecoae.network;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermalDifficulty;
import cn.dancingsnow.neoecoae.config.NEConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ECOWorkstationSettingsS2CPacket(
        LargeWorkstationThermalDifficulty difficulty, boolean ignoreUpgradeCards
) implements CustomPacketPayload {
    public static final Type<ECOWorkstationSettingsS2CPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(NeoECOAE.MOD_ID, "workstation_settings")
    );
    public static final StreamCodec<FriendlyByteBuf, ECOWorkstationSettingsS2CPacket> STREAM_CODEC =
            StreamCodec.composite(
                    NeoForgeStreamCodecs.enumCodec(LargeWorkstationThermalDifficulty.class),
                    ECOWorkstationSettingsS2CPacket::difficulty,
                    ByteBufCodecs.BOOL, ECOWorkstationSettingsS2CPacket::ignoreUpgradeCards,
                    ECOWorkstationSettingsS2CPacket::new
            );

    public static ECOWorkstationSettingsS2CPacket current() {
        return new ECOWorkstationSettingsS2CPacket(
                NEConfig.largeWorkstationThermalDifficulty, NEConfig.largeWorkstationIgnoreUpgradeCards
        );
    }

    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        // The server rules may have changed since NeoForge sent the config file during login.
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, current());
        }
    }

    public static void handle(ECOWorkstationSettingsS2CPacket packet, IPayloadContext context) {
        // The integrated server shares these fields with its local player.
        if (!context.connection().isMemoryConnection()) {
            NEConfig.largeWorkstationThermalDifficulty = packet.difficulty();
            NEConfig.largeWorkstationIgnoreUpgradeCards = packet.ignoreUpgradeCards();
        }
    }

    @Override
    public Type<ECOWorkstationSettingsS2CPacket> type() {
        return TYPE;
    }
}
